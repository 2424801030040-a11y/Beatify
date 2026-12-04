package com.example.spotifyclone.model;

import java.util.ArrayList;
import java.util.List;

/** A user-created playlist (stored by LibraryStore). */
public class Playlist {

    private final long id;
    private String name;
    private final List<Long> songIds;
    private String cloudId = "";
    private String coverUrl = "";

    public Playlist(long id, String name, List<Long> songIds) {
        this.id = id;
        this.name = name == null ? "Danh sách phát" : name;
        this.songIds = songIds == null ? new ArrayList<>() : new ArrayList<>(songIds);
    }

    public long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name == null ? "Danh sách phát" : name; }
    public List<Long> getSongIds() { return songIds; }
    public String getCloudId() { return cloudId == null ? "" : cloudId; }
    public void setCloudId(String cloudId) { this.cloudId = cloudId == null ? "" : cloudId; }
    public String getCoverUrl() { return coverUrl == null ? "" : coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl == null ? "" : coverUrl; }
}
