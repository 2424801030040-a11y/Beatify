package com.example.spotifyclone.adapter;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.spotifyclone.R;
import com.example.spotifyclone.manager.LibraryStore;
import com.example.spotifyclone.model.Song;
import com.example.spotifyclone.util.AnimUtils;
import com.example.spotifyclone.util.ArtworkLoader;
import com.example.spotifyclone.util.CoverUtils;
import com.example.spotifyclone.util.TimeUtils;
import com.example.spotifyclone.view.EqualizerView;

import java.util.ArrayList;
import java.util.List;

/**
 * One adapter for every song list: vertical rows (ROW) and horizontal cover cards (CARD).
 * Highlights the loaded track and shows the animated equalizer next to it.
 */
public class SongAdapter extends RecyclerView.Adapter<SongAdapter.SongViewHolder> {

    public enum Style { ROW, CARD }

    public interface Listener {
        /** queue = the list the song was tapped in (becomes the playback queue). */
        void onSongClick(Song song, List<Song> queue);

        /** Called on long click, right before the context menu appears. */
        default void onSongLongClick(Song song) { }
    }

    private final List<Song> items = new ArrayList<>();
    private final Style style;
    private final LibraryStore store;
    private final Listener listener;

    private long playingId = -1;
    private boolean playing = false;
    private boolean contextMenuEnabled = true;

    public SongAdapter(Style style, LibraryStore store, Listener listener) {
        this.style = style;
        this.store = store;
        this.listener = listener;
    }

    public void submit(List<Song> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    /** Tells the adapter which song is loaded and whether it is playing (drives the equalizer). */
    public void setPlayback(long songId, boolean isPlaying) {
        if (playingId != songId || playing != isPlaying) {
            playingId = songId;
            playing = isPlaying;
            notifyDataSetChanged();
        }
    }

    public void setContextMenuEnabled(boolean enabled) {
        contextMenuEnabled = enabled;
    }

    @NonNull
    @Override
    public SongViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout = style == Style.ROW ? R.layout.item_song_row : R.layout.item_song_card;
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new SongViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SongViewHolder holder, int position) {
        final Song song = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.title.setText(song.getTitle());
        holder.artist.setText(song.getArtist());
        CoverUtils.applyCover(holder.art, song, 6);
        ArtworkLoader.load(holder.art, song, R.drawable.ic_music_note);
        if (holder.storeCredit != null) {
            boolean isItunes = "itunes".equals(song.getSource());
            boolean isPreview = isItunes || "deezer".equals(song.getSource());
            holder.storeCredit.setVisibility(isPreview ? View.VISIBLE : View.GONE);
            // Keep the resource-id overload separate from the null/CharSequence branch.
            // Mixing int and null in this ternary creates an Integer that setText(int)
            // may unbox, which crashes for every non-iTunes (Deezer/local) track.
            if (isItunes) {
                holder.storeCredit.setText(R.string.itunes_preview_credit);
            } else if (isPreview) {
                holder.storeCredit.setText(R.string.deezer_preview_credit);
            } else {
                holder.storeCredit.setText("");
            }
            if (isItunes && song.getStoreUrl() != null) {
                holder.storeCredit.setOnClickListener(v -> v.getContext().startActivity(
                        new Intent(Intent.ACTION_VIEW, Uri.parse(song.getStoreUrl()))));
            } else {
                holder.storeCredit.setOnClickListener(null);
            }
        }

        boolean isCurrent = song.getId() == playingId;
        holder.title.setTextColor(ctx.getColor(isCurrent ? R.color.spotify_green : R.color.text_primary));

        if (holder.duration != null) {
            holder.duration.setText(song.getDurationMs() > 0 ? TimeUtils.format(song.getDurationMs()) : "--:--");
        }
        if (holder.fav != null) {
            holder.fav.setVisibility(store.isLiked(song.getId()) ? View.VISIBLE : View.GONE);
        }
        if (holder.equalizer != null) {
            holder.equalizer.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
            holder.equalizer.setPlaying(isCurrent && playing);
        }

        // ---- OnClickListener: play this song (the visible list becomes the queue) ----
        holder.itemView.setOnClickListener(v -> listener.onSongClick(song, new ArrayList<>(items)));

        // ---- OnLongClickListener: remember the song; returning false lets Android show
        //      the context menu that is created below ----
        holder.itemView.setOnLongClickListener(v -> {
            listener.onSongLongClick(song);
            return false;
        });

        // ---- CONTEXT MENU (long click). Item clicks go to MainActivity.onContextItemSelected ----
        if (contextMenuEnabled) {
            holder.itemView.setOnCreateContextMenuListener((menu, v, menuInfo) -> {
                new MenuInflater(v.getContext()).inflate(R.menu.menu_context, menu);
                menu.setHeaderTitle(song.getTitle());
                if (store.isLiked(song.getId())) {
                    menu.findItem(R.id.ctx_like).setTitle(R.string.ctx_remove_liked);
                }
            });
        } else {
            holder.itemView.setOnCreateContextMenuListener(null);
        }

        AnimUtils.applyPressScale(holder.itemView);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class SongViewHolder extends RecyclerView.ViewHolder {
        final ImageView art;
        final TextView title;
        final TextView artist;
        final TextView duration;      // null in CARD style
        final TextView storeCredit;
        final ImageView fav;          // null in CARD style
        final EqualizerView equalizer; // null in CARD style

        SongViewHolder(@NonNull View itemView) {
            super(itemView);
            art = itemView.findViewById(R.id.img_art);
            title = itemView.findViewById(R.id.tv_title);
            artist = itemView.findViewById(R.id.tv_artist);
            duration = itemView.findViewById(R.id.tv_duration);
            storeCredit = itemView.findViewById(R.id.tv_store_credit);
            fav = itemView.findViewById(R.id.img_fav);
            equalizer = itemView.findViewById(R.id.equalizer);
        }
    }
}
