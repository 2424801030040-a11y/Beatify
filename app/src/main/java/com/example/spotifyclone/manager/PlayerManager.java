package com.example.spotifyclone.manager;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.example.spotifyclone.R;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Singleton that owns the one and only MediaPlayer, so MainActivity (mini-player),
 * PlayerActivity and SongDetailActivity all control the same playback session and the
 * music keeps playing while the user moves between screens.
 * It also owns the queue, shuffle / repeat state and the sleep timer.
 */
public class PlayerManager {

    /** UI callbacks, always delivered on the main thread. */
    public interface Listener {
        default void onSongChanged(Song song) { }
        default void onPlayStateChanged(boolean isPlaying) { }
        default void onDurationChanged(Song song, int durationMs) { }
        /** No timer is running when remainingMs <= 0 and endOfTrack is false. */
        default void onSleepTimerTick(long remainingMs, boolean endOfTrack) { }
    }

    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_ALL = 1;
    public static final int REPEAT_ONE = 2;

    private static PlayerManager instance;

    public static synchronized PlayerManager get(Context context) {
        if (context == null) throw new IllegalArgumentException("Context is required");
        if (instance == null) {
            Context app = context.getApplicationContext();
            instance = new PlayerManager(app == null ? context : app);
        }
        return instance;
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final Random random = new Random();

    private MediaPlayer player;
    private boolean playerPrepared;
    private List<Song> queue = new ArrayList<>();
    private int index = -1;
    private Song currentSong;
    private boolean shuffle = false;
    private int repeatMode = REPEAT_OFF;

    private CountDownTimer sleepTimer;
    private long sleepRemainingMs = 0;
    private boolean sleepAtEndOfTrack = false;

    private PlayerManager(Context appContext) {
        this.appContext = appContext;
    }

    // ------------------------------------------------------------------ listeners

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifySong(Song song) {
        for (Listener l : new ArrayList<>(listeners)) {
            try { l.onSongChanged(song); } catch (RuntimeException ignored) { }
        }
    }

    private void notifyState(boolean playing) {
        for (Listener l : new ArrayList<>(listeners)) {
            try { l.onPlayStateChanged(playing); } catch (RuntimeException ignored) { }
        }
    }

    private void notifyDuration(Song song, int durationMs) {
        for (Listener l : new ArrayList<>(listeners)) {
            try { l.onDurationChanged(song, durationMs); } catch (RuntimeException ignored) { }
        }
    }

    private void notifySleep(long remaining, boolean endOfTrack) {
        for (Listener l : new ArrayList<>(listeners)) {
            try { l.onSleepTimerTick(remaining, endOfTrack); } catch (RuntimeException ignored) { }
        }
    }

    // ------------------------------------------------------------------ playback

    /**
     * Replaces the queue and plays the given song. If that song is already the current one,
     * playback is simply resumed, so opening the player never restarts a running track.
     */
    public void playSong(List<Song> newQueue, Song song) {
        if (song == null) return;
        Song previous = currentSong;
        queue = new ArrayList<>(newQueue == null ? Collections.emptyList() : newQueue);
        int i = indexOfId(song.getId(), 0);
        if (i < 0) {
            queue.add(song);
            i = queue.size() - 1;
        }
        index = i;

        if (previous != null && previous.getId() == song.getId() && player != null) {
            if (playerPrepared) safeStart(player, song);
            return;
        }
        startCurrent();
    }

    private int indexOfId(long id, int from) {
        for (int i = Math.max(0, from); i < queue.size(); i++) {
            if (queue.get(i).getId() == id) {
                return i;
            }
        }
        return -1;
    }

    private void startCurrent() {
        if (index < 0 || index >= queue.size()) {
            return;
        }
        Song song = queue.get(index);
        releasePlayer();
        currentSong = song;
        notifySong(song);
        notifyState(false);

        if (song.getAudioUrl() != null && !song.getAudioUrl().isEmpty()) {
            MediaPlayer streamingPlayer = null;
            try {
                streamingPlayer = new MediaPlayer();
                player = streamingPlayer;
                streamingPlayer.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
                setPlayerListeners(streamingPlayer, song);
                streamingPlayer.setOnPreparedListener(mp -> {
                    if (player != mp) return;
                    playerPrepared = true;
                    try {
                        int realDurationMs = mp.getDuration();
                        if (realDurationMs > 0) {
                            song.setDurationMs(realDurationMs);
                            if ("cloudinary".equals(song.getSource())) {
                                SongRepository.cacheRemoteSongs(appContext, Collections.singletonList(song));
                            }
                            mainHandler.post(() -> notifyDuration(song, realDurationMs));
                        }
                        mp.start();
                        onPlaybackStarted(song);
                    } catch (RuntimeException e) {
                        recoverToLocal(song);
                    }
                });
                streamingPlayer.setDataSource(song.getAudioUrl());
                streamingPlayer.prepareAsync();
            } catch (Exception e) {
                recoverToLocal(song);
            }
            return;
        }

        try {
            player = song.getResId() == 0 ? null : MediaPlayer.create(appContext, song.getResId());
            if (player == null) {
                showMissingAudio(song);
                notifyState(false);
                return;
            }
            setPlayerListeners(player, song);
            playerPrepared = true;
            player.start();
            onPlaybackStarted(song);
        } catch (Exception e) {
            recoverToLocal(song);
        }
    }

    private void setPlayerListeners(MediaPlayer target, Song song) {
        target.setOnCompletionListener(mp -> {
            if (player == mp) {
                try {
                    onTrackCompleted();
                } catch (RuntimeException e) {
                    recoverToLocal(song);
                }
            }
        });
        target.setOnErrorListener((mp, what, extra) -> {
            if (player == mp) recoverToLocal(song);
            return true;
        });
    }

    private void safeStart(MediaPlayer target, Song song) {
        try {
            if (!target.isPlaying()) {
                target.start();
                notifyState(true);
            }
        } catch (RuntimeException e) {
            recoverToLocal(song);
        }
    }

    private void onPlaybackStarted(Song song) {
        LibraryStore.get(appContext).addRecent(song.getId());
        notifySong(song);
        notifyState(true);
    }

    private void recoverToLocal(Song unavailable) {
        if (currentSong == null || currentSong.getId() != unavailable.getId()) return;
        releasePlayer();
        Song fallback = SongRepository.getLocalFallback(appContext, unavailable);
        if (fallback != null && fallback.getId() != unavailable.getId()
                && index >= 0 && index < queue.size()) {
            queue.set(index, fallback);
            currentSong = fallback;
            startCurrent();
        } else {
            showMissingAudio(unavailable);
            notifyState(false);
        }
    }

    private void showMissingAudio(Song song) {
        try {
            Toast.makeText(appContext, appContext.getString(R.string.missing_audio, song.getTitle()),
                    Toast.LENGTH_LONG).show();
        } catch (RuntimeException ignored) { }
    }

    private void onTrackCompleted() {
        if (player == null || !playerPrepared) {
            return;
        }
        // Sleep timer set to "End of track"
        if (sleepAtEndOfTrack) {
            sleepAtEndOfTrack = false;
            player.seekTo(0);
            notifyState(false);
            Toast.makeText(appContext, R.string.sleep_timer_done, Toast.LENGTH_LONG).show();
            notifySleep(0, false);
            return;
        }
        if (repeatMode == REPEAT_ONE) {
            player.seekTo(0);
            player.start();
            return;
        }
        boolean lastTrack = !shuffle && index == queue.size() - 1;
        if (lastTrack && repeatMode == REPEAT_OFF) {
            player.seekTo(0);
            notifyState(false);
            return;
        }
        next();
    }

    public void togglePlayPause() {
        if (player == null) {
            if (currentSong != null) {
                startCurrent();
            }
            return;
        }
        if (!playerPrepared) return;
        Song song = currentSong;
        try {
            if (player.isPlaying()) {
                player.pause();
                notifyState(false);
            } else {
                player.start();
                notifyState(true);
            }
        } catch (RuntimeException e) {
            if (song != null) recoverToLocal(song);
        }
    }

    public void pause() {
        if (player != null && playerPrepared) {
            try {
                if (player.isPlaying()) {
                    player.pause();
                    notifyState(false);
                }
            } catch (RuntimeException e) {
                if (currentSong != null) recoverToLocal(currentSong);
            }
        }
    }

    public void next() {
        if (queue.isEmpty()) {
            return;
        }
        if (shuffle && queue.size() > 1) {
            int n;
            do {
                n = random.nextInt(queue.size());
            } while (n == index);
            index = n;
        } else {
            index = (index + 1) % queue.size();
        }
        startCurrent();
    }

    public void previous() {
        if (queue.isEmpty()) {
            return;
        }
        // Like Spotify: after a few seconds, "previous" restarts the current track first
        if (player != null && playerPrepared) {
            try {
                if (player.getCurrentPosition() > 3000) {
                    player.seekTo(0);
                    return;
                }
            } catch (RuntimeException e) {
                if (currentSong != null) recoverToLocal(currentSong);
                return;
            }
        }
        index = (index - 1 + queue.size()) % queue.size();
        startCurrent();
    }

    public void seekTo(int positionMs) {
        if (player != null && playerPrepared) {
            try {
                player.seekTo(Math.max(0, positionMs));
            } catch (RuntimeException e) {
                if (currentSong != null) recoverToLocal(currentSong);
            }
        }
    }

    private void releasePlayer() {
        playerPrepared = false;
        MediaPlayer oldPlayer = player;
        player = null;
        if (oldPlayer != null) {
            try {
                oldPlayer.release();
            } catch (RuntimeException ignored) { }
        }
    }

    // ------------------------------------------------------------------ queue

    /** Inserts the song right after the current one ("Play Next"). */
    public void playNext(Song song) {
        if (song == null) return;
        if (currentSong == null || queue.isEmpty()) {
            playSong(Collections.singletonList(song), song);
            return;
        }
        queue.add(index + 1, song);
    }

    /** Appends the song to the end of the queue ("Add to Queue"). */
    public void addToQueue(Song song) {
        if (song == null) return;
        if (currentSong == null || queue.isEmpty()) {
            playSong(Collections.singletonList(song), song);
            return;
        }
        queue.add(song);
    }

    /** Songs that come after the current one (what the "Up Next" sheet shows). */
    public List<Song> getUpNext() {
        if (index < 0 || index + 1 >= queue.size()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(queue.subList(index + 1, queue.size()));
    }

    /** Jumps to a song that is already in the queue. */
    public void jumpTo(Song song) {
        if (song == null) return;
        int i = indexOfId(song.getId(), index + 1);
        if (i < 0) {
            i = indexOfId(song.getId(), 0);
        }
        if (i >= 0) {
            index = i;
            startCurrent();
        }
    }

    // ------------------------------------------------------------------ state getters

    public Song getCurrentSong() {
        return currentSong;
    }

    public boolean isPlaying() {
        try {
            return player != null && playerPrepared && player.isPlaying();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public int getCurrentPosition() {
        try {
            return player != null && playerPrepared ? Math.max(0, player.getCurrentPosition()) : 0;
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    public int getDuration() {
        if (player != null && playerPrepared) {
            try {
                return Math.max(0, player.getDuration());
            } catch (RuntimeException ignored) {
                return 0;
            }
        }
        return currentSong != null ? (int) currentSong.getDurationMs() : 0;
    }

    // ------------------------------------------------------------------ shuffle / repeat

    public boolean isShuffle() {
        return shuffle;
    }

    public void setShuffle(boolean enabled) {
        shuffle = enabled;
    }

    public boolean toggleShuffle() {
        shuffle = !shuffle;
        return shuffle;
    }

    public int getRepeatMode() {
        return repeatMode;
    }

    /** Cycles OFF -> ALL -> ONE -> OFF and returns the new mode. */
    public int cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3;
        return repeatMode;
    }

    // ------------------------------------------------------------------ sleep timer

    public void startSleepTimer(int minutes) {
        stopSleepTimerInternal();
        sleepAtEndOfTrack = false;
        long total = Math.max(1, minutes) * 60_000L;
        sleepRemainingMs = total;
        sleepTimer = new CountDownTimer(total, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                sleepRemainingMs = millisUntilFinished;
                notifySleep(millisUntilFinished, false);
            }

            @Override
            public void onFinish() {
                sleepTimer = null;
                sleepRemainingMs = 0;
                pause();
                Toast.makeText(appContext, R.string.sleep_timer_done, Toast.LENGTH_LONG).show();
                notifySleep(0, false);
            }
        }.start();
        notifySleep(total, false);
    }

    /** Stops playback when the current track finishes. */
    public void startSleepAtEndOfTrack() {
        stopSleepTimerInternal();
        sleepRemainingMs = 0;
        sleepAtEndOfTrack = true;
        notifySleep(0, true);
    }

    public void cancelSleepTimer() {
        stopSleepTimerInternal();
        sleepRemainingMs = 0;
        sleepAtEndOfTrack = false;
        notifySleep(0, false);
    }

    private void stopSleepTimerInternal() {
        if (sleepTimer != null) {
            sleepTimer.cancel();
            sleepTimer = null;
        }
    }

    public boolean isSleepActive() {
        return sleepTimer != null || sleepAtEndOfTrack;
    }

    public long getSleepRemainingMs() {
        return sleepRemainingMs;
    }

    public boolean isSleepAtEndOfTrack() {
        return sleepAtEndOfTrack;
    }
}
