package com.example.spotifyclone.service;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.model.Song;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Fetches lyrics from the local song/cache first, then LRCLIB off the UI thread. */
public final class LyricsService {
    private static final String TAG = "BeatifyLyrics";
    private static final LyricsService INSTANCE = new LyricsService();
    private static final Pattern FEATURE_SUFFIX = Pattern.compile("(?i)\\s*[\\[(]?(?:feat\\.?|ft\\.?|featuring)\\s+[^)\\]]*[)\\]]?\\s*$");
    private static final Pattern NOISE_TAG = Pattern.compile("(?i)\\s*[\\[(](?:official(?:\\s+(?:mv|music video|audio))?|audio|lyrics?|music video)[)\\]]\\s*");
    private static final Pattern RELEASE_SUFFIX = Pattern.compile("(?i)\\s+[-–]\\s+(?:single|audio|official(?:\\s+music)?\\s+video|official\\s+mv|lyrics?\\s+video)\\s*$");
    private static final Pattern TIMESTAMP = Pattern.compile("\\[(?:\\d{1,2}:)?\\d{1,2}:\\d{2}(?:\\.\\d{1,3})?]");

    public interface Callback {
        void onLyricsLoaded(String lyrics);
        void onLyricsUnavailable();
    }

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS).readTimeout(9, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS).build();

    private LyricsService() { }
    public static LyricsService getInstance() { return INSTANCE; }

    public void fetch(Song song, LibraryStore store, Callback callback) {
        fetch(song, store, callback, false);
    }

    /** Forces a fresh LRCLIB lookup, bypassing both embedded and cached lyrics. */
    public void refetch(Song song, LibraryStore store, Callback callback) {
        fetch(song, store, callback, true);
    }

    private void fetch(Song song, LibraryStore store, Callback callback, boolean forceNetwork) {
        if (song == null || store == null) { unavailable(callback); return; }
        if (!forceNetwork) {
            String embedded = cleanLyrics(song.getLyrics());
            if (!embedded.isEmpty()) {
                store.cacheLyrics(song.getId(), embedded);
                loaded(callback, embedded);
                return;
            }
            String cached = cleanLyrics(store.getCachedLyrics(song.getId()));
            if (!cached.isEmpty()) { loaded(callback, cached); return; }
        }
        if (song.getTitle().trim().isEmpty() || song.getArtist().trim().isEmpty()) {
            unavailable(callback);
            return;
        }
        executor.execute(() -> {
            String lyrics = "";
            try {
                String originalTitle = song.getTitle();
                String alternateArtist = "";
                int prefixSeparator = originalTitle == null ? -1 : originalTitle.indexOf(" - ");
                if (prefixSeparator > 0 && prefixSeparator + 3 < originalTitle.length()) {
                    alternateArtist = cleanTrackName(originalTitle.substring(0, prefixSeparator));
                    originalTitle = originalTitle.substring(prefixSeparator + 3);
                }
                String title = cleanTrackName(originalTitle);
                String artist = cleanTrackName(song.getArtist());
                if (!title.isEmpty()) {
                    if (!artist.isEmpty()) lyrics = fetchExact(title, artist, song.getDurationMs());
                    if (lyrics.isEmpty() && !alternateArtist.isEmpty()
                            && !alternateArtist.equalsIgnoreCase(artist)) {
                        lyrics = fetchExact(title, alternateArtist, song.getDurationMs());
                    }
                    if (lyrics.isEmpty()) lyrics = fetchSearch(title);
                    if (lyrics.isEmpty() && !artist.isEmpty()) lyrics = fetchSearch(title + " " + artist);
                    if (lyrics.isEmpty() && !alternateArtist.isEmpty()
                            && !alternateArtist.equalsIgnoreCase(artist)) {
                        lyrics = fetchSearch(title + " " + alternateArtist);
                    }
                }
            } catch (Exception e) {
                Log.d(TAG, "Lyrics lookup failed", e);
            }
            if (!lyrics.isEmpty()) {
                try { store.cacheLyrics(song.getId(), lyrics); }
                catch (RuntimeException e) { Log.w(TAG, "Could not cache fetched lyrics", e); }
                loaded(callback, lyrics);
            } else {
                unavailable(callback);
            }
        });
    }

    private String fetchExact(String title, String artist, long durationMs) {
        try {
            HttpUrl.Builder url = HttpUrl.parse("https://lrclib.net/api/get").newBuilder()
                    .addQueryParameter("artist_name", artist)
                    .addQueryParameter("track_name", title);
            if (durationMs > 0) url.addQueryParameter("duration", String.valueOf(Math.max(1, Math.round(durationMs / 1000.0))));
            String response = get(url.build().toString());
            if (response == null) return "";
            return lyricsFromObject(JsonParser.parseString(response).getAsJsonObject());
        } catch (Exception e) {
            Log.d(TAG, "Exact LRCLIB lookup missed", e);
            return "";
        }
    }

    private String fetchSearch(String query) {
        try {
            HttpUrl url = HttpUrl.parse("https://lrclib.net/api/search").newBuilder()
                    .addQueryParameter("q", query).build();
            String response = get(url.toString());
            if (response == null) return "";
            JsonElement root = JsonParser.parseString(response);
            if (!root.isJsonArray()) return "";
            JsonArray results = root.getAsJsonArray();
            for (JsonElement element : results) {
                if (element == null || !element.isJsonObject()) continue;
                String lyrics = lyricsFromObject(element.getAsJsonObject());
                if (!lyrics.isEmpty()) return lyrics;
            }
        } catch (Exception e) {
            Log.d(TAG, "LRCLIB search failed", e);
        }
        return "";
    }

    /** A null response indicates HTTP 404; other HTTP errors are safely treated as misses. */
    private String get(String url) throws Exception {
        Request request = new Request.Builder().url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Beatify-Android/1.0")
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (response.code() == 404) return null;
            if (!response.isSuccessful() || body == null) return null;
            return body.string();
        }
    }

    private static String lyricsFromObject(JsonObject object) {
        if (object == null) return "";
        String plain = text(object, "plainLyrics");
        if (!plain.trim().isEmpty()) return cleanLyrics(plain);
        return cleanSyncedLyrics(text(object, "syncedLyrics"));
    }

    private static String text(JsonObject object, String key) {
        try {
            JsonElement value = object.get(key);
            return value == null || value.isJsonNull() ? "" : value.getAsString();
        } catch (RuntimeException e) { return ""; }
    }

    private static String cleanSyncedLyrics(String synced) {
        if (synced == null || synced.trim().isEmpty()) return "";
        return cleanLyrics(TIMESTAMP.matcher(synced).replaceAll(""));
    }

    private static String cleanLyrics(String lyrics) {
        return lyrics == null ? "" : lyrics.replace("\r", "").trim();
    }

    private static String cleanTrackName(String input) {
        if (input == null) return "";
        String value = FEATURE_SUFFIX.matcher(input).replaceAll(" ");
        value = NOISE_TAG.matcher(value).replaceAll(" ");
        value = RELEASE_SUFFIX.matcher(value).replaceAll("");
        value = value.replaceAll("(?i)\\s*[-–]\\s*(?:official\\s+mv|official\\s+music\\s+video|lyrics?\\s+video).*?$", "");
        value = value.replaceAll("\\s+", " ").trim();
        return value;
    }

    private void loaded(Callback callback, String lyrics) {
        if (callback == null) return;
        main.post(() -> { try { callback.onLyricsLoaded(lyrics); } catch (RuntimeException e) { Log.w(TAG, "Lyrics callback failed", e); } });
    }

    private void unavailable(Callback callback) {
        if (callback == null) return;
        main.post(() -> { try { callback.onLyricsUnavailable(); } catch (RuntimeException e) { Log.w(TAG, "Lyrics callback failed", e); } });
    }
}
