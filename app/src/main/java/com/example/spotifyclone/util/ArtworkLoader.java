package com.example.spotifyclone.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.example.spotifyclone.R;
import com.example.spotifyclone.model.Song;

/** Loads remote artwork without letting stale requests or destroyed contexts crash a screen. */
public final class ArtworkLoader {

    private static final class OriginalImageState {
        final int[] padding;
        final ColorStateList tint;

        OriginalImageState(ImageView view) {
            padding = new int[]{view.getPaddingLeft(), view.getPaddingTop(),
                    view.getPaddingRight(), view.getPaddingBottom()};
            tint = view.getImageTintList();
        }
    }

    private ArtworkLoader() { }

    public static void load(ImageView target, Song song, int fallbackDrawable) {
        loadUrl(target, song == null ? null : song.getCoverUrl(), fallbackDrawable);
    }

    public static void loadUrl(ImageView target, String url, int fallbackDrawable) {
        if (target == null) return;

        OriginalImageState state = getState(target);
        Drawable fallback = getFallback(target.getContext(), fallbackDrawable);
        if (url == null || url.trim().isEmpty()) {
            restoreLocalArtwork(target, state, fallback);
            return;
        }

        target.setPadding(0, 0, 0, 0);
        target.setImageTintList(null);
        if (target.getContext() == null) {
            target.setImageDrawable(fallback);
            return;
        }
        try {
            Glide.with(target).load(url.trim())
                    .placeholder(fallback)
                    .error(fallback)
                    .into(target);
        } catch (RuntimeException e) {
            // Glide can reject a view whose Activity is already destroyed or a malformed URL.
            restoreLocalArtwork(target, state, fallback);
        }
    }

    public static void clear(ImageView target) {
        if (target == null) return;
        try {
            Glide.with(target).clear(target);
        } catch (RuntimeException ignored) {
            // A recycled/detached view may outlive its Activity lifecycle owner.
        }
    }

    private static OriginalImageState getState(ImageView target) {
        Object tag = target.getTag(R.id.artwork_loader_state);
        if (tag instanceof OriginalImageState) return (OriginalImageState) tag;
        OriginalImageState state = new OriginalImageState(target);
        target.setTag(R.id.artwork_loader_state, state);
        return state;
    }

    private static void restoreLocalArtwork(ImageView target, OriginalImageState state, Drawable fallback) {
        clear(target);
        target.setPadding(state.padding[0], state.padding[1], state.padding[2], state.padding[3]);
        target.setImageTintList(state.tint);
        target.setImageDrawable(fallback);
    }

    private static Drawable getFallback(Context context, int drawableId) {
        if (context != null) {
            try {
                Drawable drawable = ContextCompat.getDrawable(context, drawableId);
                if (drawable != null) return drawable.mutate();
            } catch (RuntimeException ignored) {
                // Fall through to a non-resource placeholder.
            }
        }
        return new ColorDrawable(0xFF1E2D42);
    }
}
