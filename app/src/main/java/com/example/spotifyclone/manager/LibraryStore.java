package com.example.spotifyclone.manager;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.spotifyclone.model.Playlist;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.example.spotifyclone.service.SupabaseDatabaseService;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single source of truth for the user's library: Liked Songs, custom playlists and
 * recently played ids. Everything is persisted in SharedPreferences, and every screen
 * that registers a Listener is told when something changes, so the heart icon stays in
 * sync across the mini-player, the player, the lists and the detail screen.
 */
public class LibraryStore {

    public interface Listener {
        void onLibraryChanged();
    }

    private static final String PREFS = "beatify_prefs";
    private static final String KEY_LIKED = "liked";
    private static final String KEY_RECENTS = "recents";
    private static final String KEY_PLAYLISTS = "playlists";
    private static final String KEY_LYRICS = "lyrics_cache";
    private static final int MAX_RECENTS = 10;

    private static LibraryStore instance;

    public static synchronized LibraryStore get(Context context) {
        if (context == null) throw new IllegalArgumentException("Context is required");
        if (instance == null) {
            Context app = context.getApplicationContext();
            instance = new LibraryStore(app == null ? context : app);
        }
        return instance;
    }

    private final SharedPreferences prefs;
    private final Context appContext;
    private final List<Listener> listeners = new ArrayList<>();
    private final List<Long> liked;
    private final List<Long> recents;
    private final List<Playlist> playlists;
    private final Map<Long, String> lyricsCache;

    private LibraryStore(Context context) {
        appContext = context;
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        liked = parseIds(readPreference(KEY_LIKED, ""));
        recents = parseIds(readPreference(KEY_RECENTS, ""));
        playlists = parsePlaylists(readPreference(KEY_PLAYLISTS, "[]"));
        lyricsCache = parseLyrics(readPreference(KEY_LYRICS, "{}"));
    }

    private String readPreference(String key, String fallback) {
        try {
            return prefs.getString(key, fallback);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    // ------------------------------------------------------------ listeners

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged() {
        for (Listener l : new ArrayList<>(listeners)) {
            try { l.onLibraryChanged(); } catch (RuntimeException ignored) { }
        }
    }

    // ------------------------------------------------------------ liked songs

    public synchronized boolean isLiked(long songId) {
        return liked.contains(songId);
    }

    /** Likes or unlikes the song. Returns true if the song is liked after the call. */
    public synchronized boolean toggleLike(long songId) {
        boolean nowLiked;
        if (liked.contains(songId)) {
            liked.remove(Long.valueOf(songId));
            nowLiked = false;
        } else {
            liked.add(0, songId);      // newest first, like Spotify
            nowLiked = true;
        }
        persistIds(KEY_LIKED, liked);
        notifyChanged();
        Song song = SongRepository.getById(appContext, songId);
        if (song != null) SupabaseDatabaseService.get(appContext).syncLike(song, nowLiked);
        return nowLiked;
    }

    public synchronized List<Long> getLikedIds() {
        return new ArrayList<>(liked);
    }

    // ------------------------------------------------------------ recents

    public synchronized void addRecent(long songId) {
        recents.remove(Long.valueOf(songId));
        recents.add(0, songId);
        while (recents.size() > MAX_RECENTS) {
            recents.remove(recents.size() - 1);
        }
        persistIds(KEY_RECENTS, recents);
        notifyChanged();
        Song song = SongRepository.getById(appContext, songId);
        if (song != null) SupabaseDatabaseService.get(appContext).syncRecent(song);
    }

    public synchronized List<Long> getRecentIds() {
        return new ArrayList<>(recents);
    }

    public synchronized String getCachedLyrics(long songId) {
        String lyrics = lyricsCache.get(songId);
        return lyrics == null ? "" : lyrics;
    }

    public synchronized void cacheLyrics(long songId, String lyrics) {
        if (lyrics == null || lyrics.trim().isEmpty()) return;
        lyricsCache.put(songId, lyrics.trim());
        JSONObject json = new JSONObject();
        try {
            for (Map.Entry<Long, String> entry : lyricsCache.entrySet()) json.put(String.valueOf(entry.getKey()), entry.getValue());
            prefs.edit().putString(KEY_LYRICS, json.toString()).apply();
        } catch (JSONException | RuntimeException ignored) { }
    }

    /** Clears locally cached lyrics without changing library data or account state. */
    public synchronized void clearLyricsCache() {
        lyricsCache.clear();
        try { prefs.edit().remove(KEY_LYRICS).apply(); } catch (RuntimeException ignored) { }
    }

    public synchronized void clearCachedLyrics(long songId) {
        if (lyricsCache.remove(songId) == null) return;
        persistLyricsCache();
    }

    private void persistLyricsCache() {
        JSONObject json = new JSONObject();
        try {
            for (Map.Entry<Long, String> entry : lyricsCache.entrySet()) {
                json.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            prefs.edit().putString(KEY_LYRICS, json.toString()).apply();
        } catch (JSONException | RuntimeException ignored) { }
    }

    /** Persists edited online song metadata locally, then updates its cloud library rows. */
    public synchronized void updateSongMetadata(Song song) {
        if (song == null) return;
        SongRepository.cacheRemoteSongs(appContext, java.util.Collections.singletonList(song));
        notifyChanged();
        SupabaseDatabaseService.get(appContext).updateSongMetadata(song);
    }

    // ------------------------------------------------------------ playlists

    public synchronized List<Playlist> getPlaylists() {
        return new ArrayList<>(playlists);
    }

    public synchronized Playlist createPlaylist(String name, List<Long> songIds) {
        Playlist playlist = new Playlist(System.currentTimeMillis(), name, songIds);
        playlists.add(playlist);
        savePlaylists();
        notifyChanged();
        SupabaseDatabaseService.get(appContext).createCloudPlaylist(playlist);
        return playlist;
    }

    /** Returns false when the song was already in the playlist. */
    public synchronized boolean addToPlaylist(long playlistId, long songId) {
        for (Playlist p : playlists) {
            if (p.getId() == playlistId) {
                if (p.getSongIds().contains(songId)) {
                    return false;
                }
                p.getSongIds().add(songId);
                savePlaylists();
                notifyChanged();
                Song song = SongRepository.getById(appContext, songId);
                if (song != null) SupabaseDatabaseService.get(appContext).addCloudPlaylistSong(p, song);
                return true;
            }
        }
        return false;
    }

    public synchronized void deletePlaylist(long playlistId) {
        for (int i = 0; i < playlists.size(); i++) {
            if (playlists.get(i).getId() == playlistId) {
                Playlist removed = playlists.remove(i);
                SupabaseDatabaseService.get(appContext).deleteCloudPlaylist(removed);
                break;
            }
        }
        savePlaylists();
        notifyChanged();
    }

    public synchronized void renamePlaylist(long playlistId, String newName) {
        for (Playlist p : playlists) {
            if (p.getId() == playlistId) {
                p.setName(newName);
                savePlaylists();
                notifyChanged();
                SupabaseDatabaseService.get(appContext).renameCloudPlaylist(p);
                return;
            }
        }
    }

    public synchronized void removeFromPlaylist(long playlistId, long songId) {
        for (Playlist p : playlists) {
            if (p.getId() == playlistId && p.getSongIds().remove(Long.valueOf(songId))) {
                savePlaylists();
                notifyChanged();
                SupabaseDatabaseService.get(appContext).removeCloudPlaylistSong(p, songId);
                return;
            }
        }
    }

    public synchronized void setPlaylistCloudId(long playlistId, String cloudId) {
        if (cloudId == null || cloudId.isEmpty()) return;
        for (Playlist p : playlists) {
            if (p.getId() == playlistId) {
                p.setCloudId(cloudId);
                savePlaylists();
                return;
            }
        }
    }

    public synchronized void setPlaylistCoverUrl(long playlistId, String coverUrl) {
        if (coverUrl == null || coverUrl.trim().isEmpty()) return;
        for (Playlist p : playlists) {
            if (p.getId() == playlistId) {
                p.setCoverUrl(coverUrl);
                savePlaylists();
                notifyChanged();
                SupabaseDatabaseService.get(appContext).updatePlaylistCover(p);
                return;
            }
        }
    }

    /** Merges cloud state into the local-first cache without removing offline-only data. */
    public synchronized void mergeCloudLibrary(List<Long> cloudLiked, List<Playlist> cloudPlaylists,
                                  List<Long> cloudRecents) {
        mergeIds(liked, cloudLiked, false);
        mergeIds(recents, cloudRecents, true);
        if (cloudPlaylists != null) {
            for (Playlist incoming : cloudPlaylists) {
                if (incoming == null) continue;
                Playlist existing = findCloudPlaylist(incoming.getCloudId());
                if (existing == null) {
                    playlists.add(incoming);
                } else {
                    existing.setName(incoming.getName());
                    if (!incoming.getCoverUrl().isEmpty()) existing.setCoverUrl(incoming.getCoverUrl());
                    for (Long id : incoming.getSongIds()) if (!existing.getSongIds().contains(id)) existing.getSongIds().add(id);
                }
            }
        }
        while (recents.size() > MAX_RECENTS) recents.remove(recents.size() - 1);
        persistIds(KEY_LIKED, liked);
        persistIds(KEY_RECENTS, recents);
        savePlaylists();
        notifyChanged();
    }

    private Playlist findCloudPlaylist(String cloudId) {
        if (cloudId == null || cloudId.isEmpty()) return null;
        for (Playlist p : playlists) if (cloudId.equals(p.getCloudId())) return p;
        return null;
    }

    private static void mergeIds(List<Long> local, List<Long> incoming, boolean newestFirst) {
        if (incoming == null) return;
        for (int i = incoming.size() - 1; i >= 0; i--) {
            Long id = incoming.get(i);
            if (id != null && !local.contains(id)) {
                if (newestFirst) local.add(0, id); else local.add(id);
            }
        }
    }

    // ------------------------------------------------------------ persistence helpers

    private void savePlaylists() {
        JSONArray array = new JSONArray();
        try {
            for (Playlist p : playlists) {
                JSONObject o = new JSONObject();
                o.put("id", p.getId());
                o.put("name", p.getName());
                o.put("cloudId", p.getCloudId());
                o.put("coverUrl", p.getCoverUrl());
                JSONArray songs = new JSONArray();
                for (long id : p.getSongIds()) {
                    songs.put(id);
                }
                o.put("songs", songs);
                array.put(o);
            }
        } catch (JSONException ignored) {
            // JSONObject.put only fails for NaN/Infinity numbers, which cannot happen here
        }
        try { prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply(); }
        catch (RuntimeException ignored) { }
    }

    private void persistIds(String key, List<Long> ids) {
        try { prefs.edit().putString(key, joinIds(ids)).apply(); }
        catch (RuntimeException ignored) { }
    }

    private static List<Playlist> parsePlaylists(String json) {
        List<Playlist> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                List<Long> ids = new ArrayList<>();
                JSONArray songs = o.getJSONArray("songs");
                for (int j = 0; j < songs.length(); j++) {
                    ids.add(songs.getLong(j));
                }
                result.add(new Playlist(o.getLong("id"), o.getString("name"), ids));
                if (o.has("cloudId")) result.get(result.size() - 1).setCloudId(o.optString("cloudId", ""));
                if (o.has("coverUrl")) result.get(result.size() - 1).setCoverUrl(o.optString("coverUrl", ""));
            }
        } catch (JSONException | RuntimeException ignored) {
            // corrupted data: start with an empty list
        }
        return result;
    }

    private static String joinIds(List<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    private static List<Long> parseIds(String text) {
        List<Long> ids = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return ids;
        }
        for (String part : text.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // skip bad entry
            }
        }
        return ids;
    }

    private static Map<Long, String> parseLyrics(String text) {
        Map<Long, String> result = new LinkedHashMap<>();
        try {
            JSONObject json = new JSONObject(text);
            JSONArray keys = json.names();
            if (keys == null) return result;
            for (int i = 0; i < keys.length(); i++) {
                String key = keys.optString(i, "");
                try {
                    String lyrics = json.optString(key, "");
                    if (!lyrics.trim().isEmpty()) result.put(Long.parseLong(key), lyrics);
                } catch (NumberFormatException ignored) { }
            }
        } catch (JSONException | RuntimeException ignored) { }
        return result;
    }
}
