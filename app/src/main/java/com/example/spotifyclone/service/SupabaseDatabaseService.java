package com.example.spotifyclone.service;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.manager.SessionManager;
import com.example.spotifyclone.model.Playlist;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.HttpUrl;

/** Supabase PostgREST integration for Beatify's local-first library. */
public final class SupabaseDatabaseService {
    private static final String TAG = "BeatifySupabase";
    private static SupabaseDatabaseService instance;

    public interface SyncCallback { void onComplete(boolean success); }
    public interface ProfileUpdateCallback { void onComplete(boolean success); }

    private final Context appContext;
    private final SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Set<Long> playlistsBeingCreated = ConcurrentHashMap.newKeySet();
    private final Handler main = new Handler(Looper.getMainLooper());

    private SupabaseDatabaseService(Context context) {
        Context app = context.getApplicationContext();
        appContext = app == null ? context : app;
        session = SessionManager.get(appContext);
    }

    public static synchronized SupabaseDatabaseService get(Context context) {
        if (instance == null) {
            if (context == null) throw new IllegalArgumentException("Context is required");
            instance = new SupabaseDatabaseService(context);
        }
        return instance;
    }

    public void upsertProfile(String displayName) {
        if (!session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                JsonObject row = new JsonObject();
                row.addProperty("id", session.getUserId());
                row.addProperty("display_name", empty(displayName));
                SupabaseRestClient.execute("POST", "/rest/v1/profiles?on_conflict=id", row,
                        session.getAccessToken(), "resolution=merge-duplicates,return=minimal");
            } catch (Exception e) { log("Profile upsert failed", e); }
        });
    }

    public void fetchOrUpsertProfile(String fallbackDisplayName) {
        if (!session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                String path = "/rest/v1/profiles?id=eq." + encode(session.getUserId()) + "&select=*";
                String response = SupabaseRestClient.execute("GET", path, null, session.getAccessToken(), null);
                JsonElement parsed = JsonParser.parseString(response);
                String displayName = fallbackDisplayName;
                String avatarUrl = "";
                if (parsed.isJsonArray() && !parsed.getAsJsonArray().isEmpty()) {
                    JsonObject row = object(parsed.getAsJsonArray().get(0));
                    String fromProfile = string(row, "display_name");
                    if (!fromProfile.isEmpty()) displayName = fromProfile;
                    avatarUrl = string(row, "avatar_url");
                } else {
                    JsonObject row = new JsonObject();
                    row.addProperty("id", session.getUserId());
                    row.addProperty("display_name", empty(fallbackDisplayName));
                    SupabaseRestClient.execute("POST", "/rest/v1/profiles?on_conflict=id", row,
                            session.getAccessToken(), "resolution=merge-duplicates,return=minimal");
                }
                session.saveSession(session.getAccessToken(), session.getRefreshToken(), session.getUserId(),
                        session.getEmail(), empty(displayName));
                session.setAvatarUrl(avatarUrl);
            } catch (Exception e) { log("Profile fetch/upsert failed", e); }
        });
    }

    /** Downloads cloud rows, merges them with local cache, then uploads local-only rows. */
    public void syncLibrary(LibraryStore store, SyncCallback callback) {
        if (store == null || !session.isLoggedIn()) {
            complete(callback, false);
            return;
        }
        executor.execute(() -> {
            boolean success = false;
            try {
                String userId = session.getUserId();
                String token = session.getAccessToken();
                JsonArray likedRows = getRows("liked_songs", "user_id", userId, token, "created_at.desc");
                JsonArray playlistRows = getRows("playlists", "user_id", userId, token, "created_at.desc");
                JsonArray recentRows = getRows("recently_played", "user_id", userId, token, "played_at.desc");

                List<Long> cloudLikes = new ArrayList<>();
                List<Song> cloudSongs = new ArrayList<>();
                for (JsonElement element : likedRows) {
                    JsonObject row = object(element);
                    if (row == null) continue;
                    Song song = songFromRow(row);
                    if (song != null) { cloudLikes.add(song.getId()); cloudSongs.add(song); }
                }

                List<Playlist> cloudPlaylists = new ArrayList<>();
                List<String> playlistIds = new ArrayList<>();
                for (JsonElement element : playlistRows) {
                    JsonObject row = object(element);
                    if (row == null) continue;
                    String cloudId = string(row, "id");
                    if (cloudId.isEmpty()) continue;
                    long localId = stableLocalId(cloudId);
                    Playlist p = new Playlist(localId, string(row, "name"), Collections.emptyList());
                    p.setCloudId(cloudId);
                    p.setCoverUrl(string(row, "cover_url"));
                    cloudPlaylists.add(p);
                    playlistIds.add(cloudId);
                }

                if (!playlistIds.isEmpty()) {
                    JsonArray trackRows = getPlaylistTracks(playlistIds, token);
                    for (JsonElement element : trackRows) {
                        JsonObject row = object(element);
                        if (row == null) continue;
                        Song song = songFromRow(row);
                        String playlistId = string(row, "playlist_id");
                        if (song != null) {
                            cloudSongs.add(song);
                            for (Playlist p : cloudPlaylists) {
                                if (p.getCloudId().equals(playlistId)) p.getSongIds().add(song.getId());
                            }
                        }
                    }
                }

                List<Long> cloudRecents = new ArrayList<>();
                for (JsonElement element : recentRows) {
                    JsonObject row = object(element);
                    if (row == null) continue;
                    Song song = songFromRow(row);
                    if (song != null) { cloudRecents.add(song.getId()); cloudSongs.add(song); }
                }
                SongRepository.cacheRemoteSongs(appContext, cloudSongs);
                main.post(() -> store.mergeCloudLibrary(cloudLikes, cloudPlaylists, cloudRecents));
                success = true;

                // Local-only items are retained and uploaded so sync is a union, not destructive.
                for (Long id : store.getLikedIds()) {
                    if (!cloudLikes.contains(id)) {
                        Song song = SongRepository.getById(appContext, id);
                        if (song != null) postSong("liked_songs", "user_id", userId, song);
                    }
                }
                for (Playlist p : store.getPlaylists()) {
                    if (p.getCloudId().isEmpty()) createCloudPlaylist(p);
                    else for (Long songId : p.getSongIds()) {
                        if (!containsSong(cloudPlaylists, p.getCloudId(), songId)) {
                            Song song = SongRepository.getById(appContext, songId);
                            if (song != null) postPlaylistSong(p, song);
                        }
                    }
                }
            } catch (Exception e) { log("Library sync failed", e); }
            complete(callback, success);
        });
    }

    public void syncLike(Song song, boolean liked) {
        if (song == null || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                if (liked) postSong("liked_songs", "user_id", session.getUserId(), song);
                else request("DELETE", query("liked_songs", "user_id", session.getUserId(),
                        "song_id", Long.toString(song.getId())), null, "return=minimal");
            } catch (Exception e) { log("Like sync failed", e); }
        });
    }

    public void syncRecent(Song song) {
        if (song == null || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try { postSong("recently_played", "user_id", session.getUserId(), song); }
            catch (Exception e) { log("Recent-play sync failed", e); }
        });
    }

    public void createCloudPlaylist(Playlist playlist) {
        if (playlist == null || !session.isLoggedIn() || !playlist.getCloudId().isEmpty()
                || !playlistsBeingCreated.add(playlist.getId())) return;
        executor.execute(() -> {
            try {
                JsonObject row = new JsonObject();
                row.addProperty("user_id", session.getUserId());
                row.addProperty("name", playlist.getName());
                row.addProperty("cover_url", playlist.getCoverUrl().isEmpty() ? null : playlist.getCoverUrl());
                String response = request("POST", "/rest/v1/playlists", row, "return=representation");
                JsonArray rows = JsonParser.parseString(response).getAsJsonArray();
                if (!rows.isEmpty()) {
                    String cloudId = string(object(rows.get(0)), "id");
                    LibraryStore.get(appContext).setPlaylistCloudId(playlist.getId(), cloudId);
                    for (Long id : playlist.getSongIds()) {
                        Song song = SongRepository.getById(appContext, id);
                        if (song != null) postPlaylistSong(playlist, song);
                    }
                }
            } catch (Exception e) { log("Playlist create sync failed", e); }
            finally { playlistsBeingCreated.remove(playlist.getId()); }
        });
    }

    public void renameCloudPlaylist(Playlist playlist) {
        if (playlist == null || playlist.getCloudId().isEmpty() || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                JsonObject body = new JsonObject(); body.addProperty("name", playlist.getName());
                request("PATCH", "/rest/v1/playlists?id=eq." + encode(playlist.getCloudId()), body, "return=minimal");
            } catch (Exception e) { log("Playlist rename sync failed", e); }
        });
    }

    public void updatePlaylistCover(Playlist playlist) {
        if (playlist == null || playlist.getCloudId().isEmpty() || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                JsonObject body = new JsonObject(); body.addProperty("cover_url", playlist.getCoverUrl());
                request("PATCH", "/rest/v1/playlists?id=eq." + encode(playlist.getCloudId()), body, "return=minimal");
            } catch (Exception e) { log("Playlist cover update failed", e); }
        });
    }

    public void updateProfileAvatar(String avatarUrl) {
        if (avatarUrl == null || avatarUrl.isEmpty() || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                JsonObject body = new JsonObject(); body.addProperty("avatar_url", avatarUrl);
                request("PATCH", "/rest/v1/profiles?id=eq." + encode(session.getUserId()), body, "return=minimal");
            } catch (Exception e) { log("Profile avatar update failed", e); }
        });
    }

    public void updateProfileDisplayName(String displayName, ProfileUpdateCallback callback) {
        if (displayName == null || displayName.trim().isEmpty() || !session.isLoggedIn()) {
            completeProfile(callback, false);
            return;
        }
        executor.execute(() -> {
            boolean success = false;
            try {
                JsonObject body = new JsonObject();
                body.addProperty("display_name", displayName.trim());
                request("PATCH", "/rest/v1/profiles?id=eq." + encode(session.getUserId()), body, "return=minimal");
                success = true;
            } catch (Exception e) { log("Profile display name update failed", e); }
            completeProfile(callback, success);
        });
    }

    /** Updates every user-owned cloud library row that references this song. */
    public void updateSongMetadata(Song song) {
        if (song == null || !session.isLoggedIn()) return;
        executor.execute(() -> {
            JsonObject body = new JsonObject();
            body.addProperty("title", song.getTitle());
            body.addProperty("artist", song.getArtist());
            body.addProperty("source", song.getSource());
            body.addProperty("cover_url", song.getCoverUrl());
            body.addProperty("audio_url", song.getAudioUrl());
            String songId = Long.toString(song.getId());
            String userId = encode(session.getUserId());
            try {
                request("PATCH", "/rest/v1/liked_songs?user_id=eq." + userId + "&song_id=eq." + songId,
                        body, "return=minimal");
            } catch (Exception e) { log("Liked song metadata update failed", e); }
            try {
                request("PATCH", "/rest/v1/playlist_songs?song_id=eq." + songId, body, "return=minimal");
            } catch (Exception e) { log("Playlist song metadata update failed", e); }
            try {
                request("PATCH", "/rest/v1/recently_played?user_id=eq." + userId + "&song_id=eq." + songId,
                        body, "return=minimal");
            } catch (Exception e) { log("Recently played metadata update failed", e); }
        });
    }

    public void deleteCloudPlaylist(Playlist playlist) {
        if (playlist == null || playlist.getCloudId().isEmpty() || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                request("DELETE", "/rest/v1/playlist_songs?playlist_id=eq." + encode(playlist.getCloudId()), null, "return=minimal");
                request("DELETE", "/rest/v1/playlists?id=eq." + encode(playlist.getCloudId()), null, "return=minimal");
            } catch (Exception e) { log("Playlist delete sync failed", e); }
        });
    }

    public void addCloudPlaylistSong(Playlist playlist, Song song) {
        if (playlist == null || song == null || !session.isLoggedIn()) return;
        if (playlist.getCloudId().isEmpty()) createCloudPlaylist(playlist);
        else executor.execute(() -> {
            try { postPlaylistSong(playlist, song); }
            catch (Exception e) { log("Playlist track sync failed", e); }
        });
    }

    public void removeCloudPlaylistSong(Playlist playlist, long songId) {
        if (playlist == null || playlist.getCloudId().isEmpty() || !session.isLoggedIn()) return;
        executor.execute(() -> {
            try {
                request("DELETE", "/rest/v1/playlist_songs?playlist_id=eq." + encode(playlist.getCloudId())
                        + "&song_id=eq." + songId, null, "return=minimal");
            } catch (Exception e) { log("Playlist track removal failed", e); }
        });
    }

    private JsonArray getRows(String table, String field, String value, String token, String order) throws IOException {
        String path = "/rest/v1/" + table + "?" + field + "=eq." + encode(value) + "&select=*";
        if (!order.isEmpty()) path += "&order=" + encode(order);
        String response = SupabaseRestClient.execute("GET", path, null, token, null);
        JsonElement parsed = JsonParser.parseString(response);
        return parsed.isJsonArray() ? parsed.getAsJsonArray() : new JsonArray();
    }

    private JsonArray getPlaylistTracks(List<String> ids, String token) throws IOException {
        StringBuilder in = new StringBuilder("in.(");
        for (int i = 0; i < ids.size(); i++) { if (i > 0) in.append(','); in.append(ids.get(i)); }
        in.append(')');
        String response = SupabaseRestClient.execute("GET", "/rest/v1/playlist_songs?playlist_id="
                + encode(in.toString()) + "&select=*", null, token, null);
        JsonElement parsed = JsonParser.parseString(response);
        return parsed.isJsonArray() ? parsed.getAsJsonArray() : new JsonArray();
    }

    private void postSong(String table, String userField, String userId, Song song) throws IOException {
        JsonObject row = songRow(song);
        row.addProperty(userField, userId);
        String conflict = "liked_songs".equals(table) ? "?on_conflict=user_id,song_id" : "";
        request("POST", "/rest/v1/" + table + conflict, row, "resolution=merge-duplicates,return=minimal");
    }

    private void postPlaylistSong(Playlist playlist, Song song) throws IOException {
        if (playlist.getCloudId().isEmpty()) return;
        JsonObject row = songRow(song);
        row.addProperty("playlist_id", playlist.getCloudId());
        request("POST", "/rest/v1/playlist_songs?on_conflict=playlist_id,song_id", row,
                "resolution=merge-duplicates,return=minimal");
    }

    private String request(String method, String path, JsonObject body, String prefer) throws IOException {
        return SupabaseRestClient.execute(method, path, body, session.getAccessToken(), prefer);
    }

    private static JsonObject songRow(Song song) {
        JsonObject row = new JsonObject();
        row.addProperty("song_id", song.getId());
        row.addProperty("source", song.getSource());
        row.addProperty("title", song.getTitle());
        row.addProperty("artist", song.getArtist());
        row.addProperty("cover_url", song.getCoverUrl());
        row.addProperty("audio_url", song.getAudioUrl());
        return row;
    }

    private static Song songFromRow(JsonObject row) {
        long id = longValue(row.get("song_id"), 0);
        if (id == 0) return null;
        String title = string(row, "title"), artist = string(row, "artist");
        String source = string(row, "source"), cover = string(row, "cover_url"), audio = string(row, "audio_url");
        int[] colors = SongRepository.PALETTE[(int) Math.floorMod(id, SongRepository.PALETTE.length)];
        return new Song(id, title, artist, "", "Music", 0, "", 0, 0, colors[0], colors[1],
                artist, "", "", 0, audio, cover, source.isEmpty() ? "local" : source);
    }

    private static JsonObject object(JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }
    private static String string(JsonObject row, String key) {
        if (row == null || !row.has(key) || row.get(key).isJsonNull()) return "";
        try { return row.get(key).getAsString(); } catch (RuntimeException ignored) { return ""; }
    }
    private static long longValue(JsonElement element, long fallback) {
        try { return element == null || element.isJsonNull() ? fallback : element.getAsLong(); }
        catch (RuntimeException ignored) { return fallback; }
    }
    private static String empty(String value) { return value == null ? "" : value.trim(); }
    private static long stableLocalId(String id) { return 1_000_000_000L + (id.hashCode() & 0x7fffffffL); }
    private static String encode(String value) {
        String encodedQuery = HttpUrl.parse("https://placeholder.invalid/").newBuilder()
                .addQueryParameter("v", value).build().encodedQuery();
        return encodedQuery == null ? "" : encodedQuery.substring(encodedQuery.indexOf('=') + 1);
    }
    private static String query(String table, String f1, String v1, String f2, String v2) {
        return "/rest/v1/" + table + "?" + f1 + "=eq." + encode(v1) + "&" + f2 + "=eq." + encode(v2);
    }
    private static boolean containsSong(List<Playlist> lists, String cloudId, long songId) {
        for (Playlist p : lists) if (cloudId.equals(p.getCloudId()) && p.getSongIds().contains(songId)) return true;
        return false;
    }
    private void complete(SyncCallback callback, boolean success) {
        if (callback != null) main.post(() -> { try { callback.onComplete(success); } catch (RuntimeException ignored) { } });
    }
    private void completeProfile(ProfileUpdateCallback callback, boolean success) {
        if (callback != null) main.post(() -> { try { callback.onComplete(success); } catch (RuntimeException ignored) { } });
    }
    private static void log(String message, Exception error) { Log.w(TAG, message, error); }
}
