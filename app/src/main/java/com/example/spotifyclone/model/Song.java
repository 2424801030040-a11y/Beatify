package com.example.spotifyclone.model;

import android.content.Intent;
import android.os.Build;
import android.os.Parcel;
import android.os.Parcelable;

/**
 * Song metadata model. Parcelable, so it travels between Activities inside an
 * EXPLICIT Intent: intent.putExtra(Song.EXTRA_SONG, song).
 */
public class Song implements Parcelable {

    public static final String EXTRA_SONG = "extra_song";

    private final long id;
    private String title;
    private String artist;
    private final String album;
    private final String genre;
    private final int year;
    private final String rawName;     // file name in res/raw (without extension)
    private final int resId;          // resolved R.raw id, 0 when the file is missing
    private long durationMs;
    private final int colorA;         // cover gradient (start)
    private final int colorB;         // cover gradient (end)
    private final String writer;
    private final String producer;
    private String lyrics;
    private final int popularity;
    private final String audioUrl;
    private final String coverUrl;
    private final String source;
    private final String storeUrl;

    public Song(long id, String title, String artist, String album, String genre, int year,
                String rawName, int resId, long durationMs, int colorA, int colorB,
                String writer, String producer, String lyrics, int popularity) {
        this(id, title, artist, album, genre, year, rawName, resId, durationMs, colorA, colorB,
                writer, producer, lyrics, popularity, null, null, "local", null);
    }

    public Song(long id, String title, String artist, String album, String genre, int year,
                String rawName, int resId, long durationMs, int colorA, int colorB,
                String writer, String producer, String lyrics, int popularity,
                String audioUrl, String coverUrl, String source) {
        this(id, title, artist, album, genre, year, rawName, resId, durationMs, colorA, colorB,
                writer, producer, lyrics, popularity, audioUrl, coverUrl, source, null);
    }

    public Song(long id, String title, String artist, String album, String genre, int year,
                String rawName, int resId, long durationMs, int colorA, int colorB,
                String writer, String producer, String lyrics, int popularity,
                String audioUrl, String coverUrl, String source, String storeUrl) {
        this.id = id;
        this.title = safeText(title, "Chưa rõ tên bài hát");
        this.artist = safeText(artist, "Nghệ sĩ chưa xác định");
        this.album = safeText(album, "");
        this.genre = safeText(genre, "Nhạc");
        this.year = year;
        this.rawName = safeText(rawName, "");
        this.resId = resId;
        this.durationMs = durationMs;
        this.colorA = colorA;
        this.colorB = colorB;
        this.writer = safeText(writer, "");
        this.producer = safeText(producer, "");
        this.lyrics = safeText(lyrics, "");
        this.popularity = popularity;
        this.audioUrl = optionalText(audioUrl);
        this.coverUrl = optionalText(coverUrl);
        this.source = safeText(source, "local");
        this.storeUrl = optionalText(storeUrl);
    }

    private static String safeText(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static String optionalText(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    protected Song(Parcel in) {
        id = in.readLong();
        title = safeText(in.readString(), "Chưa rõ tên bài hát");
        artist = safeText(in.readString(), "Nghệ sĩ chưa xác định");
        album = safeText(in.readString(), "");
        genre = safeText(in.readString(), "Nhạc");
        year = in.readInt();
        rawName = safeText(in.readString(), "");
        resId = in.readInt();
        durationMs = in.readLong();
        colorA = in.readInt();
        colorB = in.readInt();
        writer = safeText(in.readString(), "");
        producer = safeText(in.readString(), "");
        lyrics = safeText(in.readString(), "");
        popularity = in.readInt();
        audioUrl = optionalText(in.readString());
        coverUrl = optionalText(in.readString());
        source = safeText(in.readString(), "local");
        storeUrl = optionalText(in.readString());
    }

    public static final Creator<Song> CREATOR = new Creator<Song>() {
        @Override
        public Song createFromParcel(Parcel in) {
            return new Song(in);
        }

        @Override
        public Song[] newArray(int size) {
            return new Song[size];
        }
    };

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeLong(id);
        dest.writeString(title);
        dest.writeString(artist);
        dest.writeString(album);
        dest.writeString(genre);
        dest.writeInt(year);
        dest.writeString(rawName);
        dest.writeInt(resId);
        dest.writeLong(durationMs);
        dest.writeInt(colorA);
        dest.writeInt(colorB);
        dest.writeString(writer);
        dest.writeString(producer);
        dest.writeString(lyrics);
        dest.writeInt(popularity);
        dest.writeString(audioUrl);
        dest.writeString(coverUrl);
        dest.writeString(source);
        dest.writeString(storeUrl);
    }

    /** Reads the Song extra from an Intent on every API level. */
    @SuppressWarnings("deprecation")
    public static Song fromIntent(Intent intent) {
        if (intent == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getParcelableExtra(EXTRA_SONG, Song.class);
        }
        return intent.getParcelableExtra(EXTRA_SONG);
    }

    public long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = safeText(title, "Chưa rõ tên bài hát"); }
    public String getArtist() { return artist; }
    public void setArtist(String artist) { this.artist = safeText(artist, "Nghệ sĩ chưa xác định"); }
    public String getAlbum() { return album; }
    public String getGenre() { return genre; }
    public int getYear() { return year; }
    public String getRawName() { return rawName; }
    public int getResId() { return resId; }
    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) {
        if (durationMs > 0) this.durationMs = durationMs;
    }
    public int getColorA() { return colorA; }
    public int getColorB() { return colorB; }
    public String getWriter() { return writer; }
    public String getProducer() { return producer; }
    public String getLyrics() { return lyrics; }
    public void setLyrics(String lyrics) { this.lyrics = safeText(lyrics, ""); }
    public int getPopularity() { return popularity; }
    public String getAudioUrl() { return audioUrl; }
    public String getCoverUrl() { return coverUrl; }
    public String getSource() { return source; }
    public String getStoreUrl() { return storeUrl; }
}
