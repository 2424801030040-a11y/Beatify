package com.example.spotifyclone.service;

import android.os.Handler;
import android.os.Looper;

import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.model.SongRepository;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Fetches Deezer chart/search tracks and iTunes previews off the UI thread. */
public final class MusicApiService {

    public interface Callback {
        void onSuccess(List<Song> songs);
        void onError(Exception error);
    }

    private static final long DEEZER_ID_OFFSET = 1_000_000_000_000L;
    private static final long ITUNES_ID_OFFSET = 2_000_000_000_000L;
    private static final MusicApiService INSTANCE = new MusicApiService();

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .build();

    private MusicApiService() { }

    public static MusicApiService getInstance() {
        return INSTANCE;
    }

    public void fetchChart(Callback callback) {
        executor.execute(() -> {
            try {
                List<Song> songs = requestDeezer(
                        "https://api.deezer.com/chart/0/tracks?limit=30", "Trending");
                deliverSuccess(callback, songs);
            } catch (Exception e) {
                deliverError(callback, e);
            }
        });
    }

    public void searchDeezer(String query, Callback callback) {
        executor.execute(() -> {
            try {
                HttpUrl url = HttpUrl.parse("https://api.deezer.com/search")
                        .newBuilder().addQueryParameter("q", query).addQueryParameter("limit", "30").build();
                List<Song> songs = requestDeezer(url.toString(), query);
                deliverSuccess(callback, songs);
            } catch (Exception e) {
                deliverError(callback, e);
            }
        });
    }

    /** iTunes is preferred for text search; Deezer is queried if it fails or has no previews. */
    public void search(String query, Callback callback) {
        executor.execute(() -> {
            Exception itunesError = null;
            try {
                HttpUrl url = HttpUrl.parse("https://itunes.apple.com/search")
                        .newBuilder()
                        .addQueryParameter("term", query)
                        .addQueryParameter("country", "VN")
                        .addQueryParameter("media", "music")
                        .addQueryParameter("entity", "song")
                        .addQueryParameter("limit", "20")
                        .build();
                List<Song> songs = parseItunes(execute(url.toString()), query);
                if (!songs.isEmpty()) {
                    deliverSuccess(callback, songs);
                    return;
                }
                itunesError = new IOException("iTunes không có bản nghe thử phù hợp.");
            } catch (Exception e) {
                itunesError = e;
            }

            try {
                HttpUrl url = HttpUrl.parse("https://api.deezer.com/search")
                        .newBuilder().addQueryParameter("q", query).addQueryParameter("limit", "30").build();
                List<Song> songs = requestDeezer(url.toString(), query);
                if (songs.isEmpty() && itunesError != null) {
                    deliverError(callback, itunesError);
                } else {
                    deliverSuccess(callback, songs);
                }
            } catch (Exception deezerError) {
                if (itunesError != null) {
                    deezerError.addSuppressed(itunesError);
                }
                deliverError(callback, deezerError);
            }
        });
    }

    private String execute(String url) throws IOException {
        Request request = new Request.Builder().url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Beatify-Android/1.0")
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
            throw new IOException("Dịch vụ nhạc trực tuyến gặp lỗi (mã " + response.code() + ").");
            }
            return body.string();
        }
    }

    private List<Song> requestDeezer(String url, String genre) throws IOException {
        JsonObject root = JsonParser.parseString(execute(url)).getAsJsonObject();
        if (!root.has("data") || !root.get("data").isJsonArray()) {
            throw new IOException("Danh sách bài hát từ Deezer không hợp lệ.");
        }
        JsonArray data = root.getAsJsonArray("data");
        List<Song> songs = new ArrayList<>();
        for (JsonElement element : data) {
            if (element == null || !element.isJsonObject()) continue;
            try {
            JsonObject track = element.getAsJsonObject();
            String preview = secure(string(track, "preview"));
            String title = string(track, "title");
            if (preview == null || preview.isEmpty() || title == null || title.isEmpty()) continue;

            long rawId = number(track, "id", songs.size() + 1);
            String artist = nestedString(track, "artist", "name", "Nghệ sĩ chưa xác định");
            JsonObject album = object(track, "album");
            String albumName = album == null ? "" : value(album, "title", "");
            String cover = album == null ? null : firstNonEmpty(string(album, "cover_big"), string(album, "cover_medium"));
            int[] colors = palette(rawId);
            songs.add(new Song(DEEZER_ID_OFFSET + rawId, title, artist, albumName,
                    genre == null ? "Nhạc" : genre, 0, "Nghe thử Deezer", 0,
                    number(track, "duration", 30) * 1000L, colors[0], colors[1],
                    artist, "", "", 0, preview, cover, "deezer"));
            } catch (RuntimeException ignored) {
                // Ignore a malformed track and continue with the remaining API response.
            }
        }
        return songs;
    }

    private List<Song> parseItunes(String json, String query) throws IOException {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("results") || !root.get("results").isJsonArray()) {
            throw new IOException("Danh sách kết quả từ iTunes không hợp lệ.");
        }
        List<Song> songs = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("results")) {
            if (element == null || !element.isJsonObject()) continue;
            try {
            JsonObject track = element.getAsJsonObject();
            String preview = secure(string(track, "previewUrl"));
            String title = string(track, "trackName");
            if (preview == null || preview.isEmpty() || title == null || title.isEmpty()) continue;

            long trackId = number(track, "trackId", songs.size() + 1);
            String artwork = string(track, "artworkUrl100");
            if (artwork != null) artwork = artwork.replace("100x100", "600x600");
            String releaseDate = string(track, "releaseDate");
            int year = 0;
            try {
                if (releaseDate != null && releaseDate.length() >= 4) year = Integer.parseInt(releaseDate.substring(0, 4));
            } catch (NumberFormatException ignored) { }
            int[] colors = palette(trackId);
            songs.add(new Song(-(ITUNES_ID_OFFSET + trackId), title,
                    value(track, "artistName", "Nghệ sĩ chưa xác định"), value(track, "collectionName", ""),
                    value(track, "primaryGenreName", query), year, "Nghe thử iTunes", 0,
                    number(track, "trackTimeMillis", 30_000) , colors[0], colors[1],
                    value(track, "artistName", ""), "", "", 0,
                    preview, artwork, "itunes", string(track, "trackViewUrl")));
            } catch (RuntimeException ignored) {
                // Skip malformed entries without losing valid results.
            }
        }
        return songs;
    }

    private void deliverSuccess(Callback callback, List<Song> songs) {
        if (callback == null) return;
        mainHandler.post(() -> {
            try { callback.onSuccess(songs == null ? new ArrayList<>() : songs); }
            catch (RuntimeException ignored) { }
        });
    }

    private void deliverError(Callback callback, Exception error) {
        if (callback == null) return;
        mainHandler.post(() -> {
            try { callback.onError(error == null ? new IOException("Không thể tải nhạc trực tuyến.") : error); }
            catch (RuntimeException ignored) { }
        });
    }

    private static int[] palette(long id) {
        return SongRepository.PALETTE[(int) Math.floorMod(id, SongRepository.PALETTE.length)];
    }

    private static JsonObject object(JsonObject parent, String key) {
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    private static String nestedString(JsonObject parent, String objectKey, String valueKey, String fallback) {
        JsonObject child = object(parent, objectKey);
        return child == null ? fallback : value(child, valueKey, fallback);
    }

    private static String string(JsonObject object, String key) {
        if (object == null) return null;
        JsonElement value = object.get(key);
        try { return value == null || value.isJsonNull() ? null : value.getAsString(); }
        catch (RuntimeException ignored) { return null; }
    }

    private static String value(JsonObject object, String key, String fallback) {
        String value = string(object, key);
        return value == null || value.isEmpty() ? fallback : value;
    }

    private static long number(JsonObject object, String key, long fallback) {
        try {
            JsonElement value = object.get(key);
            return value == null || value.isJsonNull() ? fallback : value.getAsLong();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static String firstNonEmpty(String first, String second) {
        return first == null || first.isEmpty() ? second : first;
    }

    private static String secure(String url) {
        return url != null && url.startsWith("http://") ? "https://" + url.substring(7) : url;
    }
}
