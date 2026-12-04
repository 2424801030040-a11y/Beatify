package com.example.spotifyclone.model;

import java.util.List;
import java.util.ArrayList;

/**
 * Any group of songs shown as a tile/card/row: Liked Songs, a custom playlist,
 * an artist, a genre mix, or a browse category.
 */
public class MusicCollection {

    public static final int KIND_LIKED = 0;
    public static final int KIND_PLAYLIST = 1;
    public static final int KIND_ARTIST = 2;
    public static final int KIND_MIX = 3;
    public static final int KIND_CATEGORY = 4;
    public static final int KIND_REMOTE = 5;

    private final int kind;
    private final String key;       // liked / playlist id / artist name / genre
    private final String title;
    private final String subtitle;
    private final int colorA;
    private final int colorB;
    private final List<Song> songs;
    private final String coverUrl;

    public MusicCollection(int kind, String key, String title, String subtitle,
                           int colorA, int colorB, List<Song> songs) {
        this(kind, key, title, subtitle, colorA, colorB, songs, null);
    }

    public MusicCollection(int kind, String key, String title, String subtitle,
                           int colorA, int colorB, List<Song> songs, String coverUrl) {
        this.kind = kind;
        this.key = key == null ? "" : key;
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.colorA = colorA;
        this.colorB = colorB;
        this.songs = songs == null ? new ArrayList<>() : new ArrayList<>(songs);
        this.coverUrl = coverUrl == null ? "" : coverUrl;
    }

    public int getKind() { return kind; }
    public String getKey() { return key; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public int getColorA() { return colorA; }
    public int getColorB() { return colorB; }
    public List<Song> getSongs() { return songs; }
    public String getCoverUrl() { return coverUrl; }
}
