package com.example.spotifyclone.util;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import com.example.spotifyclone.model.Song;

/** Generates cover art in code (gradients), so the app needs no image files. */
public final class CoverUtils {

    private CoverUtils() { }

    public static GradientDrawable gradient(Context context, int colorA, int colorB, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colorA, colorB});
        g.setCornerRadius(radiusDp * context.getResources().getDisplayMetrics().density);
        return g;
    }

    public static void applyCover(View view, Song song, float radiusDp) {
        view.setBackground(gradient(view.getContext(), song.getColorA(), song.getColorB(), radiusDp));
    }

    /** Circular sweep gradient: the colour seam makes the rotation visible. */
    public static GradientDrawable sweepCircle(int colorA, int colorB) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setGradientType(GradientDrawable.SWEEP_GRADIENT);
        g.setColors(new int[]{colorA, colorB, colorA});
        return g;
    }

    public static int darken(int color, float factor) {
        return Color.rgb(
                (int) (Color.red(color) * factor),
                (int) (Color.green(color) * factor),
                (int) (Color.blue(color) * factor));
    }
}
