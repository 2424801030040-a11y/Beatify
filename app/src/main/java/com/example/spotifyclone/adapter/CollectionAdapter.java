package com.example.spotifyclone.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.spotifyclone.R;
import com.example.spotifyclone.model.MusicCollection;
import com.example.spotifyclone.util.AnimUtils;
import com.example.spotifyclone.util.ArtworkLoader;
import com.example.spotifyclone.util.CoverUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * One adapter for every collection list:
 * TILE (home quick-access grid), ROW (library), CARD (horizontal "Made For You"),
 * CATEGORY (colourful browse cards in Search).
 */
public class CollectionAdapter extends RecyclerView.Adapter<CollectionAdapter.CollectionViewHolder> {

    public enum Style { TILE, ROW, CARD, CATEGORY }

    public interface Listener {
        void onCollectionClick(MusicCollection collection);

        default void onCollectionLongClick(MusicCollection collection) { }
    }

    private final List<MusicCollection> items = new ArrayList<>();
    private final Style style;
    private final Listener listener;

    public CollectionAdapter(Style style, Listener listener) {
        this.style = style;
        this.listener = listener;
    }

    public void submit(List<MusicCollection> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CollectionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layout;
        switch (style) {
            case TILE:
                layout = R.layout.item_collection_tile;
                break;
            case CARD:
                layout = R.layout.item_collection_card;
                break;
            case CATEGORY:
                layout = R.layout.item_category;
                break;
            default:
                layout = R.layout.item_collection_row;
                break;
        }
        View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
        return new CollectionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CollectionViewHolder holder, int position) {
        final MusicCollection c = items.get(position);

        holder.title.setText(c.getTitle());
        if (holder.subtitle != null) {
            holder.subtitle.setText(c.getSubtitle());
        }

        float radius = style == Style.TILE ? 0 : 6;
        holder.cover.setBackground(CoverUtils.gradient(holder.itemView.getContext(),
                c.getColorA(), c.getColorB(), radius));
        if (holder.cover instanceof ImageView) {
            ImageView cover = (ImageView) holder.cover;
            if (c.getCoverUrl() != null && !c.getCoverUrl().trim().isEmpty()) {
                ArtworkLoader.loadUrl(cover, c.getCoverUrl(), R.drawable.ic_music_note);
            } else if (c.getKind() == MusicCollection.KIND_REMOTE && c.getSongs() != null && !c.getSongs().isEmpty()) {
                ArtworkLoader.load(cover, c.getSongs().get(0), R.drawable.ic_music_note);
            } else {
                ArtworkLoader.loadUrl(cover, null, iconFor(c.getKind()));
            }
        }

        holder.itemView.setOnClickListener(v -> listener.onCollectionClick(c));
        holder.itemView.setOnLongClickListener(v -> {
            listener.onCollectionLongClick(c);
            return true;
        });
        AnimUtils.applyPressScale(holder.itemView);
    }

    private int iconFor(int kind) {
        switch (kind) {
            case MusicCollection.KIND_LIKED:
                return R.drawable.ic_favorite;
            case MusicCollection.KIND_PLAYLIST:
                return R.drawable.ic_library;
            default:
                return R.drawable.ic_music_note;
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class CollectionViewHolder extends RecyclerView.ViewHolder {
        final View cover;
        final TextView title;
        final TextView subtitle;   // null in TILE and CATEGORY styles

        CollectionViewHolder(@NonNull View itemView) {
            super(itemView);
            cover = itemView.findViewById(R.id.cover_bg);
            title = itemView.findViewById(R.id.tv_title);
            subtitle = itemView.findViewById(R.id.tv_subtitle);
        }
    }
}
