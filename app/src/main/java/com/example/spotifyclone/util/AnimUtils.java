package com.example.spotifyclone.util;

import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.BounceInterpolator;
import android.view.animation.OvershootInterpolator;

/** Helpers for the interactive button animations. */
public final class AnimUtils {

    private AnimUtils() { }

    /**
     * Shrinks the view while it is pressed and springs it back on release.
     * The listener returns false, so click / long-click handling still works.
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void applyPressScale(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** Quick pop (grow then shrink), used for the play button. */
    public static void pop(final View view) {
        view.animate()
                .scaleX(1.2f)
                .scaleY(1.2f)
                .setDuration(110)
                .withEndAction(() -> view.animate().scaleX(1f).scaleY(1f).setDuration(110).start())
                .start();
    }

    /** Heart / like bounce: overshoot up, then bounce back to normal size. */
    public static void heartBounce(final View view) {
        view.animate()
                .scaleX(1.4f)
                .scaleY(1.4f)
                .setDuration(140)
                .setInterpolator(new OvershootInterpolator())
                .withEndAction(() -> view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(260)
                        .setInterpolator(new BounceInterpolator())
                        .start())
                .start();
    }
}
