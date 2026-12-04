package com.example.spotifyclone.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Tiny animated equalizer (3 bars) shown on the track that is currently loaded.
 * setPlaying(true) animates the bars, setPlaying(false) freezes them.
 */
public class EqualizerView extends View {

    private static final int BARS = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    private float phase = 0f;
    private boolean playing = false;

    public EqualizerView(Context context) {
        this(context, null);
    }

    public EqualizerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(0xFF1DB954);
        paint.setStyle(Paint.Style.FILL);
    }

    public void setPlaying(boolean isPlaying) {
        playing = isPlaying;
        if (isAttachedToWindow()) {
            applyState();
        }
    }

    private void applyState() {
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
            animator.setDuration(900);
            animator.setInterpolator(new LinearInterpolator());
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
        }
        if (playing) {
            if (!animator.isStarted()) {
                animator.start();
            } else if (animator.isPaused()) {
                animator.resume();
            }
        } else if (animator.isStarted() && !animator.isPaused()) {
            animator.pause();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        applyState();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        float barWidth = w / (BARS * 2f - 1f);
        float radius = barWidth / 2f;
        for (int i = 0; i < BARS; i++) {
            float fraction = 0.3f + 0.7f * (float) Math.abs(Math.sin(phase + i * 1.9f));
            float barHeight = h * fraction;
            float left = i * 2f * barWidth;
            canvas.drawRoundRect(left, h - barHeight, left + barWidth, h, radius, radius, paint);
        }
    }
}
