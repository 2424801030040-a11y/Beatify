package com.example.spotifyclone.model;

import android.content.Context;

import com.example.spotifyclone.R;
import com.example.spotifyclone.manager.LibraryStore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds MusicCollection objects (liked songs, playlists, mixes, artists, categories). */
public final class CollectionRepository {

    // Browse-category colours, same order as SongRepository.GENRES
    private static final int[][] GENRE_COLORS = {
            {0xFFE8115B, 0xFFFF6B8F},   // Pop
            {0xFF1E3264, 0xFF4E7BD6},   // Chill
            {0xFF8D67AB, 0xFFC9A8E0},   // Lo-Fi
            {0xFFBA5D07, 0xFFF59B23},   // Workout
            {0xFF148A08, 0xFF4FD04A},   // Indie
            {0xFFE13300, 0xFFFF7A4D}    // Hip-Hop
    };

    private CollectionRepository() { }

    public static int[] genreColors(String genre) {
        for (int i = 0; i < SongRepository.GENRES.length; i++) {
            if (SongRepository.GENRES[i].equals(genre)) {
                return GENRE_COLORS[i];
            }
        }
        return GENRE_COLORS[0];
    }

    public static String genreLabel(Context ctx, String genre) {
        if (genre == null) return "";
        switch (genre) {
            case "Pop": return ctx.getString(R.string.genre_pop);
            case "Chill": return ctx.getString(R.string.genre_chill);
            case "Lo-Fi": return ctx.getString(R.string.genre_lofi);
            case "Workout": return ctx.getString(R.string.genre_workout);
            case "Indie": return ctx.getString(R.string.genre_indie);
            case "Hip-Hop": return ctx.getString(R.string.genre_hiphop);
            case "Uploads": return ctx.getString(R.string.upload_category);
            case "Music": return "Nhạc";
            default: return genre;
        }
    }

    private static String countLabel(Context ctx, int n) {
        return n == 1 ? ctx.getString(R.string.song_count_one) : ctx.getString(R.string.song_count_many, n);
    }

    public static MusicCollection liked(Context ctx) {
        List<Song> songs = SongRepository.getByIds(ctx, LibraryStore.get(ctx).getLikedIds());
        return new MusicCollection(MusicCollection.KIND_LIKED, "liked",
                ctx.getString(R.string.liked_songs), countLabel(ctx, songs.size()),
                0xFF4000F5, 0xFF8E8EE6, songs);
    }

    public static List<MusicCollection> playlists(Context ctx) {
        List<MusicCollection> result = new ArrayList<>();
        for (Playlist p : LibraryStore.get(ctx).getPlaylists()) {
            result.add(fromPlaylist(ctx, p));
        }
        return result;
    }

    private static MusicCollection fromPlaylist(Context ctx, Playlist p) {
        List<Song> songs = SongRepository.getByIds(ctx, p.getSongIds());
        int[] c = SongRepository.PALETTE[(int) (Math.abs(p.getId()) % SongRepository.PALETTE.length)];
        return new MusicCollection(MusicCollection.KIND_PLAYLIST, String.valueOf(p.getId()),
                p.getName(), countLabel(ctx, songs.size()), c[0], c[1], songs, p.getCoverUrl());
    }

    public static List<MusicCollection> mixes(Context ctx) {
        List<Song> all = SongRepository.getAll(ctx);
        List<MusicCollection> result = new ArrayList<>();
        for (String genre : SongRepository.GENRES) {
            MusicCollection mix = buildMix(ctx, all, genre);
            if (!mix.getSongs().isEmpty()) {
                result.add(mix);
            }
        }
        return result;
    }

    private static MusicCollection buildMix(Context ctx, List<Song> all, String genre) {
        List<Song> songs = new ArrayList<>();
        for (Song s : all) {
            if (s.getGenre().equals(genre)) {
                songs.add(s);
            }
        }
        int[] c = genreColors(genre);
        return new MusicCollection(MusicCollection.KIND_MIX, genre,
                ctx.getString(R.string.mix_title, genreLabel(ctx, genre)), joinArtists(songs), c[0], c[1], songs);
    }

    public static List<MusicCollection> artists(Context ctx) {
        Map<String, List<Song>> byArtist = new LinkedHashMap<>();
        for (Song s : SongRepository.getAll(ctx)) {
            List<Song> list = byArtist.get(s.getArtist());
            if (list == null) {
                list = new ArrayList<>();
                byArtist.put(s.getArtist(), list);
            }
            list.add(s);
        }
        List<MusicCollection> result = new ArrayList<>();
        for (Map.Entry<String, List<Song>> e : byArtist.entrySet()) {
            result.add(artistCollection(ctx, e.getKey(), e.getValue()));
        }
        return result;
    }

    private static MusicCollection artistCollection(Context ctx, String artist, List<Song> songs) {
        Song first = songs.get(0);
        return new MusicCollection(MusicCollection.KIND_ARTIST, artist, artist,
                countLabel(ctx, songs.size()), first.getColorA(), first.getColorB(), songs);
    }

    public static List<MusicCollection> categories(Context ctx) {
        List<Song> all = SongRepository.getAll(ctx);
        List<MusicCollection> result = new ArrayList<>();
        for (String genre : SongRepository.GENRES) {
            List<Song> songs = new ArrayList<>();
            for (Song s : all) {
                if (s.getGenre().equals(genre)) {
                    songs.add(s);
                }
            }
            int[] c = genreColors(genre);
            result.add(new MusicCollection(MusicCollection.KIND_CATEGORY, genre, genreLabel(ctx, genre),
                    countLabel(ctx, songs.size()), c[0], c[1], songs));
        }
        return result;
    }

    /** Re-resolves a collection by kind + key (used so open screens always show fresh data). */
    public static MusicCollection find(Context ctx, int kind, String key) {
        switch (kind) {
            case MusicCollection.KIND_LIKED:
                return liked(ctx);
            case MusicCollection.KIND_PLAYLIST:
                for (MusicCollection c : playlists(ctx)) {
                    if (c.getKey().equals(key)) {
                        return c;
                    }
                }
                return null;
            case MusicCollection.KIND_ARTIST:
                for (MusicCollection c : artists(ctx)) {
                    if (c.getKey().equals(key)) {
                        return c;
                    }
                }
                return null;
            case MusicCollection.KIND_MIX:
                for (MusicCollection c : mixes(ctx)) {
                    if (c.getKey().equals(key)) {
                        return c;
                    }
                }
                return null;
            case MusicCollection.KIND_CATEGORY:
                for (MusicCollection c : categories(ctx)) {
                    if (c.getKey().equals(key)) {
                        return c;
                    }
                }
                return null;
            default:
                return null;
        }
    }

    private static String joinArtists(List<Song> songs) {
        List<String> names = new ArrayList<>();
        for (Song s : songs) {
            if (!names.contains(s.getArtist())) {
                names.add(s.getArtist());
            }
            if (names.size() == 2) {
                break;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(names.get(i));
        }
        return sb.toString();
    }
}
