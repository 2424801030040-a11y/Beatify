package com.example.spotifyclone.model;

import android.content.Context;
import android.media.MediaPlayer;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Song catalogue. Audio files are looked up BY NAME in res/raw, so the app still compiles
 * and runs when a file is missing (the song is listed but cannot play).
 */
public final class SongRepository {

    public static final String[] GENRES = {"Pop", "Chill", "Lo-Fi", "Workout", "Indie", "Hip-Hop"};

    /** One gradient pair per song (index = song position). */
    public static final int[][] PALETTE = {
            {0xFFFF512F, 0xFFDD2476}, {0xFFFF6FD8, 0xFF3813C2},
            {0xFF2193B0, 0xFF6DD5ED}, {0xFF283E51, 0xFF4B79A1},
            {0xFF8E54E9, 0xFF4776E6}, {0xFFDA22FF, 0xFF9733EE},
            {0xFFF7971E, 0xFFFFD200}, {0xFFFF416C, 0xFFFF4B2B},
            {0xFF11998E, 0xFF38EF7D}, {0xFFFDC830, 0xFFF37335},
            {0xFF3A3F47, 0xFF5C6A74}, {0xFF0F2027, 0xFF2C5364}
    };

    // title, artist, album, genre, year, raw file name, writer, producer, popularity, lyrics (Vietnamese)
    private static final String[][] DATA = {
            {"Neon Skyline", "Aurora Vale", "Electric Dreams", "Pop", "2022", "neon_skyline",
                    "Aurora Vale, M. Hayes", "Dex Monroe", "92",
                    "Thành phố ngân lên trong ánh tím\nTa đuổi theo ánh sáng giữa đêm\nGiơ tay lên, trái tim cháy lên\nĐêm nay ta là ánh hồng còn lại\n\nChân trời neon, đưa em bay cao\nMỗi nhịp tim thắp lên ngọn lửa"},
            {"Sugar Rush", "Kiko Rae", "Candy Static", "Pop", "2023", "sugar_rush",
                    "Kiko Rae", "Dex Monroe", "88",
                    "Mật ngọt trong nắng ban mai\nTa nhảy như vừa mới bắt đầu\nCơn ngọt ngào, một bất ngờ dịu dàng\nVì sao ẩn trong mắt em\n\nXoay em vòng quanh, đừng chậm lại\nAnh và em làm chủ phố này"},
            {"Ocean Drift", "Luna Waves", "Blue Horizon", "Chill", "2023", "ocean_drift",
                    "Luna Waves, T. Mori", "T. Mori", "75",
                    "Để sóng kéo anh đi thật chậm\nNơi mặt nước lặng yên trôi\nMuối và nắng trên làn da\nĐể bình yên tràn vào lòng\n\nChẳng có gì để đuổi theo, chẳng nơi nào để đến\nChỉ còn chân trời và biển xanh"},
            {"Quiet Rooms", "The Night Owls", "After Hours", "Chill", "2021", "quiet_rooms",
                    "J. Calder", "The Night Owls", "70",
                    "Nến lung linh, rèm khép lại\nThế giới dịu êm đến bình minh\nHít thở thật chậm, để đêm ở lại\nTrong căn phòng yên ta tìm thấy lối đi"},
            {"Rainy Window", "Mellow Mate", "Tape Hiss", "Lo-Fi", "2022", "rainy_window",
                    "Mellow Mate", "Mellow Mate", "81",
                    "Giọt mưa viết lên ô cửa kính\nCà phê nguội dần, giờ trôi qua\nTiếng đĩa than xào xạc, băng cassette rè\nNhững khoảnh khắc nhỏ như thế này"},
            {"Cassette Dreams", "Mellow Mate", "Tape Hiss", "Lo-Fi", "2024", "cassette_dreams",
                    "Mellow Mate, R. Ito", "Mellow Mate", "79",
                    "Tua lại mùa hè, bấm phát\nSắc màu phai nhạt, xa xăm\nCuộn băng giấc mơ trong chiếc hộp cũ\nAnh vẫn thấy gương mặt em"},
            {"Power Hour", "Ironclad", "Max Effort", "Workout", "2023", "power_hour",
                    "D. Stone, Ironclad", "Big Wave", "86",
                    "Thêm một lần nâng, thêm một dặm chạy\nĐẩy mạnh hơn, tìm phong cách của mình\nTim đập thình thịch, ta bắt đầu\nPhiên bản mạnh mẽ nhất của bạn\n\nGiờ bứt phá, phá vỡ bức tường\nDốc hết sức, dốc hết sức"},
            {"Run The Block", "Metro Pulse", "Downtown", "Workout", "2024", "run_the_block",
                    "Metro Pulse", "Big Wave", "90",
                    "Buộc chặt dây giày, ra đường thôi\nMỗi sải chân một nhịp đều\nChạy qua dãy phố, đừng ngoảnh lại\nGiữ vững đường đua"},
            {"Paper Planes", "Wild Meadow", "Open Fields", "Indie", "2020", "paper_planes",
                    "E. Rowan", "Wild Meadow", "68",
                    "Ta gấp điều ước thành đôi cánh\nThả chúng bay khỏi mọi thứ\nMáy bay giấy lướt qua bầu trời\nDạy trái tim bồn chồn biết bay"},
            {"Golden Hour", "Solar Echo", "Daybreak", "Indie", "2021", "golden_hour",
                    "Solar Echo, A. Lind", "A. Lind", "84",
                    "Mặt trời tan chảy thành vàng\nNhững câu chuyện ta chưa kể\nTrong ánh hoàng hôn rực rỡ\nMọi điều ta yêu, ta đều hiểu"},
            {"Midnight Cypher", "MC Verse", "Late Shift", "Hip-Hop", "2022", "midnight_cypher",
                    "MC Verse", "K. Beats", "77",
                    "Nửa đêm trôi, phố sáng đèn\nLời bừng lửa, nhịp dồn dập\nKể câu chuyện, phun cho sạch\nNhững câu rap hay nhất bạn từng nghe"},
            {"City Lights", "Metro Pulse", "Downtown", "Hip-Hop", "2024", "city_lights",
                    "Metro Pulse, K. Beats", "K. Beats", "95",
                    "Chân trời lấp lánh phía trên anh\nĐuổi theo điều anh muốn trở thành\nĐèn thành phố biết tên anh\nỞ đây chẳng gì còn như cũ"}
    };

    private static List<Song> cache;
    private static final Map<Long, Song> remoteCache = new LinkedHashMap<>();
    private static boolean remoteCacheLoaded;
    private static final String REMOTE_PREFS = "remote_music_catalog";
    private static final String REMOTE_SONGS = "songs_json";

    private SongRepository() { }

    /** Returns a fresh copy of the catalogue (safe for callers to sort or modify). */
    public static synchronized List<Song> getAll(Context context) {
        if (context == null) return new ArrayList<>();
        if (cache == null) {
            Context app = context.getApplicationContext();
            cache = build(app == null ? context : app);
        }
        return new ArrayList<>(cache);
    }

    /** Returns bundled songs and persisted online/cloud tracks without duplicate IDs. */
    public static synchronized List<Song> getAllIncludingRemote(Context context) {
        List<Song> result = new ArrayList<>(getAll(context));
        if (context == null) return result;
        loadRemoteCache(context);
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (Song song : result) ids.add(song.getId());
        for (Song song : remoteCache.values()) if (song != null && ids.add(song.getId())) result.add(song);
        return result;
    }

    public static Song getById(Context context, long id) {
        for (Song s : getAll(context)) {
            if (s.getId() == id) {
                return s;
            }
        }
        loadRemoteCache(context);
        synchronized (SongRepository.class) {
            return remoteCache.get(id);
        }
    }

    /** Resolves ids to songs, keeping the given order and skipping unknown ids. */
    public static List<Song> getByIds(Context context, List<Long> ids) {
        List<Song> result = new ArrayList<>();
        if (ids == null || context == null) return result;
        for (long id : ids) {
            Song song = getById(context, id);
            if (song != null) result.add(song);
        }
        return result;
    }

    /** Keeps API results resolvable by liked songs, playlists and recently played IDs. */
    public static synchronized void cacheRemoteSongs(Context context, List<Song> songs) {
        if (context == null || songs == null) return;
        loadRemoteCache(context);
        for (Song song : songs) {
            // Library metadata is still useful even when a cloud row has no playable URL;
            // PlayerManager can then use its local fallback when the user taps the track.
            if (song != null) remoteCache.put(song.getId(), song);
        }
        while (remoteCache.size() > 250) {
            Long oldest = remoteCache.keySet().iterator().next();
            remoteCache.remove(oldest);
        }
        JSONArray json = new JSONArray();
        for (Song song : remoteCache.values()) {
            try {
                JSONObject item = new JSONObject();
                item.put("id", song.getId());
                item.put("title", song.getTitle());
                item.put("artist", song.getArtist());
                item.put("album", song.getAlbum());
                item.put("genre", song.getGenre());
                item.put("year", song.getYear());
                item.put("duration", song.getDurationMs());
                item.put("colorA", song.getColorA());
                item.put("colorB", song.getColorB());
                item.put("audioUrl", song.getAudioUrl());
                item.put("coverUrl", song.getCoverUrl());
                item.put("source", song.getSource());
                item.put("storeUrl", song.getStoreUrl());
                item.put("lyrics", song.getLyrics());
                json.put(item);
            } catch (JSONException ignored) { }
        }
        try {
            Context app = context.getApplicationContext();
            (app == null ? context : app).getSharedPreferences(REMOTE_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(REMOTE_SONGS, json.toString()).apply();
        } catch (RuntimeException ignored) { }
    }

    private static synchronized void loadRemoteCache(Context context) {
        if (remoteCacheLoaded) return;
        remoteCacheLoaded = true;
        try {
            if (context == null) return;
            Context app = context.getApplicationContext();
            String text = (app == null ? context : app)
                    .getSharedPreferences(REMOTE_PREFS, Context.MODE_PRIVATE).getString(REMOTE_SONGS, "[]");
            JSONArray songs = new JSONArray(text);
            for (int i = 0; i < songs.length(); i++) {
                JSONObject item = songs.getJSONObject(i);
                Song song = new Song(item.getLong("id"), item.optString("title"), item.optString("artist"),
                        item.optString("album"), item.optString("genre"), item.optInt("year"), "", 0,
                        item.optLong("duration"), item.optInt("colorA"), item.optInt("colorB"),
                        item.optString("artist"), "", item.optString("lyrics", ""), 0, item.optString("audioUrl"),
                        item.optString("coverUrl", null), item.optString("source", "local"),
                        item.optString("storeUrl", null));
                remoteCache.put(song.getId(), song);
            }
        } catch (JSONException | RuntimeException ignored) {
            remoteCache.clear();
        }
    }

    /** Selects the closest bundled track if a preview URL cannot be played. */
    public static Song getLocalFallback(Context context, Song unavailable) {
        if (unavailable == null) return null;
        List<Song> localSongs = getAll(context);
        for (Song local : localSongs) {
            if (local.getTitle().equalsIgnoreCase(unavailable.getTitle())) return local;
        }
        for (Song local : localSongs) {
            if (local.getArtist().equalsIgnoreCase(unavailable.getArtist())) return local;
        }
        for (Song local : localSongs) {
            if (local.getGenre().equalsIgnoreCase(unavailable.getGenre())) return local;
        }
        return localSongs.isEmpty() ? null : localSongs.get(0);
    }

    private static List<Song> build(Context context) {
        List<Song> list = new ArrayList<>();
        for (int i = 0; i < DATA.length; i++) {
            String[] d = DATA[i];
            try {
                int resId = context.getResources().getIdentifier(d[5], "raw", context.getPackageName());
                long duration = readDuration(context, resId);
                list.add(new Song(i + 1, d[0], d[1], d[2], d[3], Integer.parseInt(d[4]), d[5], resId,
                        duration, PALETTE[i % PALETTE.length][0], PALETTE[i % PALETTE.length][1],
                        d[6], d[7], d[9], Integer.parseInt(d[8])));
            } catch (RuntimeException ignored) {
                // Skip a malformed catalog row instead of failing application startup.
            }
        }
        return list;
    }

    private static long readDuration(Context context, int resId) {
        if (resId == 0) {
            return 0;
        }
        MediaPlayer mp = null;
        try {
            mp = MediaPlayer.create(context, resId);
            return mp == null ? 0 : Math.max(0, mp.getDuration());
        } catch (RuntimeException ignored) {
            return 0;
        } finally {
            if (mp != null) {
                try {
                    mp.release();
                } catch (RuntimeException ignored) { }
            }
        }
    }
}
