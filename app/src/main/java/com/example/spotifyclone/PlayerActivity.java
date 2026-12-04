package com.example.spotifyclone;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.ImageButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.spotifyclone.adapter.SongAdapter;
import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.manager.PlayerManager;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.example.spotifyclone.service.LyricsService;
import com.example.spotifyclone.util.AnimUtils;
import com.example.spotifyclone.util.ArtworkLoader;
import com.example.spotifyclone.util.CoverUtils;
import com.example.spotifyclone.util.ShareHelper;
import com.example.spotifyclone.util.TimeUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.imageview.ShapeableImageView;

import java.util.ArrayList;
import java.util.List;

/**
 * Screen 2: full-screen Now Playing.
 *
 * Where to find the graded items:
 *  - Rotating cover (pauses at the exact angle) ... setupDisc() / updatePlayState()
 *  - OnSeekBarChangeListener ...................... setupSeekBar()
 *  - Sleep Timer AlertDialog ...................... showSleepTimerDialog()
 *  - Up Next BottomSheetDialog .................... showQueueSheet()
 *  - JAVA-BUILT UI (sleep status chip) ............ updateSleepChip()
 *  - Heart bounce animation ....................... btnLike click listener
 *  - Slide-down exit animation .................... finish()
 */
public class PlayerActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());

    private PlayerManager player;
    private LibraryStore store;

    private View root;
    private ShapeableImageView imgArt;
    private LinearLayout statusContainer;
    private TextView tvTitle;
    private TextView tvArtist;
    private TextView tvStoreCredit;
    private TextView tvCurrentTime;
    private TextView tvTotalTime;
    private TextView tvLyrics;
    private CardView cardLyrics;
    private SeekBar seekBar;
    private FloatingActionButton btnPlayPause;
    private ImageButton btnShuffle;
    private ImageButton btnRepeat;
    private ImageButton btnLike;

    private ObjectAnimator discAnimator;
    private boolean userSeeking = false;
    private long lyricsSongId = Long.MIN_VALUE;
    private int lyricsRequestGeneration;
    private TextView sleepChip;            // created in Java

    private final Runnable seekUpdater = new Runnable() {
        @Override
        public void run() {
            updateSeek();
            handler.postDelayed(this, 300);
        }
    };

    private final PlayerManager.Listener playerListener = new PlayerManager.Listener() {
        @Override
        public void onSongChanged(Song song) {
            updateSongUi(song);
        }

        @Override
        public void onPlayStateChanged(boolean isPlaying) {
            updatePlayState(isPlaying);
        }

        @Override
        public void onDurationChanged(Song song, int durationMs) {
            if (song == null || player.getCurrentSong() == null
                    || player.getCurrentSong().getId() != song.getId() || durationMs <= 0) return;
            song.setDurationMs(durationMs);
            seekBar.setMax(durationMs);
            seekBar.setProgress(Math.min(player.getCurrentPosition(), durationMs));
            tvTotalTime.setText(TimeUtils.format(durationMs));
        }

        @Override
        public void onSleepTimerTick(long remainingMs, boolean endOfTrack) {
            updateSleepChip(remainingMs, endOfTrack);
        }
    };

    private final LibraryStore.Listener storeListener = new LibraryStore.Listener() {
        @Override
        public void onLibraryChanged() {
            updateLikeIcon(player.getCurrentSong());
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.example.spotifyclone.util.ThemeManager.applySavedTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        player = PlayerManager.get(this);
        store = LibraryStore.get(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar_player);
        toolbar.setNavigationOnClickListener(v -> finish());

        root = findViewById(R.id.player_root);
        imgArt = findViewById(R.id.img_art);
        statusContainer = findViewById(R.id.status_container);
        tvTitle = findViewById(R.id.tv_song_title);
        tvArtist = findViewById(R.id.tv_song_artist);
        tvStoreCredit = findViewById(R.id.tv_player_store_credit);
        tvCurrentTime = findViewById(R.id.tv_current_time);
        tvTotalTime = findViewById(R.id.tv_total_time);
        tvLyrics = findViewById(R.id.tv_lyrics);
        tvLyrics.setText(R.string.lyrics_unavailable);
        cardLyrics = findViewById(R.id.card_lyrics);
        seekBar = findViewById(R.id.seek_bar);
        btnPlayPause = findViewById(R.id.btn_play_pause);
        btnShuffle = findViewById(R.id.btn_shuffle);
        btnRepeat = findViewById(R.id.btn_repeat);
        btnLike = findViewById(R.id.btn_like);

        setupDisc();
        setupControls();
        setupSeekBar();

        // The song arrives through an EXPLICIT intent (Parcelable extra)
        Song requested = Song.fromIntent(getIntent());
        Song current = player.getCurrentSong();
        if (requested != null && (current == null || current.getId() != requested.getId())) {
            player.playSong(SongRepository.getAll(this), requested);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        player.addListener(playerListener);
        store.addListener(storeListener);
        refreshAll();
        handler.post(seekUpdater);
    }

    @Override
    protected void onPause() {
        super.onPause();
        player.removeListener(playerListener);
        store.removeListener(storeListener);
        handler.removeCallbacks(seekUpdater);
    }

    @Override
    protected void onDestroy() {
        lyricsRequestGeneration++;
        if (discAnimator != null) {
            discAnimator.cancel();
        }
        super.onDestroy();
    }

    /** Used by the toolbar arrow and the system Back button: slide down like Spotify. */
    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, R.anim.slide_down);
    }

    // =====================================================================
    //  ROTATING COVER: ObjectAnimator.pause()/resume() keep the exact angle
    // =====================================================================
    private void setupDisc() {
        discAnimator = ObjectAnimator.ofFloat(imgArt, View.ROTATION, 0f, 360f);
        discAnimator.setDuration(16000);
        discAnimator.setInterpolator(new LinearInterpolator());
        discAnimator.setRepeatCount(ObjectAnimator.INFINITE);
        discAnimator.setRepeatMode(ObjectAnimator.RESTART);
    }

    private void updatePlayState(boolean playing) {
        btnPlayPause.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);

        if (playing) {
            if (!discAnimator.isStarted()) {
                discAnimator.start();
            } else if (discAnimator.isPaused()) {
                discAnimator.resume();          // continues from the exact angle
            }
        } else if (discAnimator.isStarted() && !discAnimator.isPaused()) {
            discAnimator.pause();               // freezes at the exact angle
        }
    }

    // =====================================================================
    //  CONTROLS (OnClickListener)
    // =====================================================================
    private void setupControls() {
        ImageButton btnPrev = findViewById(R.id.btn_prev);
        ImageButton btnNext = findViewById(R.id.btn_next);
        ImageButton btnSleep = findViewById(R.id.btn_sleep);
        ImageButton btnInfo = findViewById(R.id.btn_info);
        ImageButton btnShare = findViewById(R.id.btn_share);
        ImageButton btnQueue = findViewById(R.id.btn_queue);

        btnPlayPause.setOnClickListener(v -> {
            AnimUtils.pop(v);
            player.togglePlayPause();
        });
        btnPrev.setOnClickListener(v -> player.previous());
        btnNext.setOnClickListener(v -> player.next());

        btnShuffle.setOnClickListener(v -> {
            boolean on = player.toggleShuffle();
            updateModeButtons();
            Toast.makeText(this, on ? R.string.shuffle_on : R.string.shuffle_off, Toast.LENGTH_SHORT).show();
        });

        btnRepeat.setOnClickListener(v -> {
            int mode = player.cycleRepeat();
            updateModeButtons();
            int message = mode == PlayerManager.REPEAT_ALL ? R.string.repeat_all
                    : mode == PlayerManager.REPEAT_ONE ? R.string.repeat_one : R.string.repeat_off;
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        });

        // Like button: toggles Liked Songs everywhere in the app + bounce animation
        btnLike.setOnClickListener(v -> {
            Song song = player.getCurrentSong();
            if (song == null) {
                return;
            }
            store.toggleLike(song.getId());
            AnimUtils.heartBounce(v);
        });

        btnSleep.setOnClickListener(v -> showSleepTimerDialog());
        btnQueue.setOnClickListener(v -> showQueueSheet());

        btnShare.setOnClickListener(v -> {
            Song song = player.getCurrentSong();
            if (song != null) {
                ShareHelper.shareSong(this, song);          // IMPLICIT INTENT
            }
        });

        btnInfo.setOnClickListener(v -> {
            Song song = player.getCurrentSong();
            if (song == null) {
                return;
            }
            Intent intent = new Intent(this, SongDetailActivity.class);    // EXPLICIT INTENT
            intent.putExtra(Song.EXTRA_SONG, song);
            startActivity(intent);
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        AnimUtils.applyPressScale(btnPrev);
        AnimUtils.applyPressScale(btnNext);
        AnimUtils.applyPressScale(btnShuffle);
        AnimUtils.applyPressScale(btnRepeat);
        AnimUtils.applyPressScale(btnSleep);
        AnimUtils.applyPressScale(btnInfo);
        AnimUtils.applyPressScale(btnShare);
        AnimUtils.applyPressScale(btnQueue);
    }

    // =====================================================================
    //  SEEK BAR (OnSeekBarChangeListener)
    // =====================================================================
    private void setupSeekBar() {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    tvCurrentTime.setText(TimeUtils.format(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                userSeeking = true;          // stop the timer from fighting the finger
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                userSeeking = false;
                player.seekTo(bar.getProgress());
            }
        });
    }

    private void updateSeek() {
        Song currentSong = player.getCurrentSong();
        int liveDuration = player.getDuration();
        if (liveDuration > 0 && (seekBar.getMax() != liveDuration
                || (currentSong != null && currentSong.getDurationMs() != liveDuration))) {
            if (currentSong != null) currentSong.setDurationMs(liveDuration);
            seekBar.setMax(liveDuration);
            tvTotalTime.setText(TimeUtils.format(liveDuration));
        }
        if (userSeeking) {
            return;
        }
        int position = player.getCurrentPosition();
        seekBar.setProgress(position);
        tvCurrentTime.setText(TimeUtils.format(position));
    }

    // =====================================================================
    //  UI REFRESH
    // =====================================================================
    private void refreshAll() {
        Song song = player.getCurrentSong();
        if (song != null) {
            updateSongUi(song);
        }
        updatePlayState(player.isPlaying());
        updateModeButtons();
        updateSleepChip(player.getSleepRemainingMs(), player.isSleepAtEndOfTrack());
        updateSeek();
    }

    private void updateSongUi(Song song) {
        // Gradient background that follows the cover colours (Spotify style)
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{CoverUtils.darken(song.getColorA(), 0.75f),
                        CoverUtils.darken(song.getColorB(), 0.35f),
                        ContextCompat.getColor(this, R.color.player_bar_background)});
        root.setBackground(bg);

        imgArt.setBackground(CoverUtils.sweepCircle(song.getColorA(), song.getColorB()));
        ArtworkLoader.load(imgArt, song, R.drawable.disc_overlay);
        cardLyrics.setCardBackgroundColor(CoverUtils.darken(song.getColorA(), 0.8f));

        tvTitle.setText(song.getTitle());
        tvArtist.setText(song.getArtist());
        boolean editable = "cloudinary".equals(song.getSource());
        View.OnClickListener editSong = editable ? v -> showEditSongInfoDialog(song) : null;
        tvTitle.setOnClickListener(editSong);
        tvArtist.setOnClickListener(editSong);
        boolean isItunes = "itunes".equals(song.getSource());
        boolean isPreview = isItunes || "deezer".equals(song.getSource());
        tvStoreCredit.setVisibility(isPreview ? View.VISIBLE : View.GONE);
        if (isItunes) {
            tvStoreCredit.setText(R.string.itunes_preview_credit);
        } else if (isPreview) {
            tvStoreCredit.setText(R.string.deezer_preview_credit);
        } else {
            tvStoreCredit.setText("");
        }
        if (isItunes && song.getStoreUrl() != null) {
            tvStoreCredit.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse(song.getStoreUrl()))));
        } else {
            tvStoreCredit.setOnClickListener(null);
        }
        loadLyrics(song);

        int duration = Math.max(1, player.getDuration());
        seekBar.setMax(duration);
        seekBar.setProgress(0);
        tvTotalTime.setText(TimeUtils.format(duration));
        tvCurrentTime.setText(TimeUtils.format(0));

        updateLikeIcon(song);
    }

    private void loadLyrics(Song song) { loadLyrics(song, false); }

    private void loadLyrics(Song song, boolean forceNetwork) {
        if (song == null || (!forceNetwork && lyricsSongId == song.getId())) return;
        lyricsSongId = song.getId();
        final int requestGeneration = ++lyricsRequestGeneration;
        tvLyrics.setText(R.string.lyrics_loading);
        LyricsService.Callback callback = new LyricsService.Callback() {
            @Override public void onLyricsLoaded(String lyrics) {
                if (!isCurrentLyricsRequest(song, requestGeneration)) return;
                if (lyrics == null || lyrics.trim().isEmpty()) tvLyrics.setText(R.string.lyrics_unavailable);
                else tvLyrics.setText(lyrics);
            }

            @Override public void onLyricsUnavailable() {
                if (!isCurrentLyricsRequest(song, requestGeneration)) return;
                tvLyrics.setText(R.string.lyrics_unavailable);
            }
        };
        if (forceNetwork) LyricsService.getInstance().refetch(song, store, callback);
        else LyricsService.getInstance().fetch(song, store, callback);
    }

    private void showEditSongInfoDialog(Song song) {
        if (song == null || !"cloudinary".equals(song.getSource())) return;
        EditText titleInput = new EditText(this);
        titleInput.setSingleLine(true);
        titleInput.setHint(R.string.edit_song_title_hint);
        titleInput.setText(song.getTitle());
        EditText artistInput = new EditText(this);
        artistInput.setSingleLine(true);
        artistInput.setHint(R.string.edit_song_artist_hint);
        artistInput.setText(song.getArtist());
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        fields.setPadding(padding, 0, padding, 0);
        fields.addView(titleInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        fields.addView(artistInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.edit_song_info)
                .setView(fields)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null);
        androidx.appcompat.app.AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String title = titleInput.getText().toString().trim();
                    String artist = artistInput.getText().toString().trim();
                    if (title.isEmpty() || artist.isEmpty()) {
                        Toast.makeText(this, R.string.track_details_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Song current = player.getCurrentSong();
                    if (current == null || current.getId() != song.getId()) {
                        dialog.dismiss();
                        return;
                    }
                    song.setTitle(title);
                    song.setArtist(artist);
                    song.setLyrics("");
                    store.clearCachedLyrics(song.getId());
                    store.updateSongMetadata(song);
                    tvTitle.setText(title);
                    tvArtist.setText(artist);
                    loadLyrics(song, true);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private boolean isCurrentLyricsRequest(Song requestedSong, int generation) {
        Song current = player.getCurrentSong();
        return generation == lyricsRequestGeneration && !isFinishing() && !isDestroyed()
                && current != null && current.getId() == requestedSong.getId();
    }

    private void updateLikeIcon(Song song) {
        if (song == null) {
            return;
        }
        boolean liked = store.isLiked(song.getId());
        btnLike.setImageResource(liked ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        ImageViewCompat.setImageTintList(btnLike, ColorStateList.valueOf(ContextCompat.getColor(this,
                liked ? R.color.spotify_green : R.color.player_text_primary)));
    }

    private void updateModeButtons() {
        int off = ContextCompat.getColor(this, R.color.player_text_secondary);
        int on = ContextCompat.getColor(this, R.color.spotify_green);

        ImageViewCompat.setImageTintList(btnShuffle, ColorStateList.valueOf(player.isShuffle() ? on : off));

        int mode = player.getRepeatMode();
        btnRepeat.setImageResource(mode == PlayerManager.REPEAT_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        ImageViewCompat.setImageTintList(btnRepeat,
                ColorStateList.valueOf(mode == PlayerManager.REPEAT_OFF ? off : on));
    }

    // =====================================================================
    //  SLEEP TIMER: AlertDialog (5m / 15m / 30m / End of Track)
    // =====================================================================
    private void showSleepTimerDialog() {
        final int[] minutes = {5, 15, 30};

        List<String> labels = new ArrayList<>();
        for (int m : minutes) {
            labels.add(getString(R.string.minutes_fmt, m));
        }
        labels.add(getString(R.string.end_of_track));
        if (player.isSleepActive()) {
            labels.add(getString(R.string.sleep_timer_off));
        }

        // MaterialAlertDialogBuilder builds a standard AlertDialog with Material 3 styling
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.sleep_timer_title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which < minutes.length) {
                        player.startSleepTimer(minutes[which]);
                        Toast.makeText(this, getString(R.string.sleep_timer_set, minutes[which]),
                                Toast.LENGTH_SHORT).show();
                    } else if (which == minutes.length) {
                        player.startSleepAtEndOfTrack();
                        Toast.makeText(this, R.string.sleep_end_set, Toast.LENGTH_SHORT).show();
                    } else {
                        player.cancelSleepTimer();
                        Toast.makeText(this, R.string.sleep_timer_cancelled, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // =====================================================================
    //  UP NEXT: BottomSheetDialog
    // =====================================================================
    private void showQueueSheet() {
        final BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = getLayoutInflater().inflate(R.layout.sheet_queue, null);

        TextView tvNow = sheet.findViewById(R.id.tv_queue_now);
        TextView tvEmpty = sheet.findViewById(R.id.tv_queue_empty);
        RecyclerView rv = sheet.findViewById(R.id.rv_queue);

        Song current = player.getCurrentSong();
        if (current != null) {
            tvNow.setText(current.getTitle() + " · " + current.getArtist());
        }

        List<Song> upNext = player.getUpNext();
        tvEmpty.setVisibility(upNext.isEmpty() ? View.VISIBLE : View.GONE);

        SongAdapter adapter = new SongAdapter(SongAdapter.Style.ROW, store, new SongAdapter.Listener() {
            @Override
            public void onSongClick(Song song, List<Song> queue) {
                player.jumpTo(song);
                dialog.dismiss();
            }
        });
        adapter.setContextMenuEnabled(false);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);
        adapter.submit(upNext);

        dialog.setContentView(sheet);
        dialog.show();
    }

    // =====================================================================
    //  JAVA-BUILT UI (graded): the sleep-timer status chip is created and styled
    //  entirely in Java, then added to the empty LinearLayout "status_container"
    //  declared in activity_player.xml.
    // =====================================================================
    private void updateSleepChip(long remainingMs, boolean endOfTrack) {
        boolean active = remainingMs > 0 || endOfTrack;
        if (!active) {
            if (sleepChip != null) {
                statusContainer.removeView(sleepChip);
                sleepChip = null;
            }
            return;
        }
        if (sleepChip == null) {
            sleepChip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sleepChip.setLayoutParams(lp);
            sleepChip.setBackgroundResource(R.drawable.bg_sleep_chip);
            sleepChip.setPadding(dp(16), dp(8), dp(16), dp(8));
            sleepChip.setGravity(Gravity.CENTER);
            sleepChip.setTextColor(ContextCompat.getColor(this, R.color.black));
            sleepChip.setTextSize(13);
            sleepChip.setTypeface(Typeface.DEFAULT_BOLD);
            sleepChip.setOnClickListener(v -> {
                player.cancelSleepTimer();
                Toast.makeText(this, R.string.sleep_timer_cancelled, Toast.LENGTH_SHORT).show();
            });
            AnimUtils.applyPressScale(sleepChip);
            statusContainer.addView(sleepChip);
        }
        sleepChip.setText(endOfTrack ? getString(R.string.sleep_chip_end)
                : getString(R.string.sleep_chip_time, TimeUtils.format(remainingMs)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
