package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/** Lightweight continuous pixel-art snowfall overlay (~42 FPS, never freezes on scroll). */
final class PixelSnowView extends View {
    private static final int FLAKE_COUNT = 46;
    private static final int TIERS = 3;
    private static final int[] TIER_ALPHA = {230, 180, 125};
    private static final long FRAME_DELAY_MS = 24L;

    private final Paint paint = new Paint();
    private final float density;
    private final float[] x = new float[FLAKE_COUNT];
    private final float[] y = new float[FLAKE_COUNT];
    private final float[] speedY = new float[FLAKE_COUNT];
    private final float[] driftPhase = new float[FLAKE_COUNT];
    private final float[] driftRate = new float[FLAKE_COUNT];
    private final float[] swayAmp = new float[FLAKE_COUNT];
    private final float[] pxSize = new float[FLAKE_COUNT];
    private final int[] tier = new int[FLAKE_COUNT];
    private final float[][] tierRects = new float[TIERS][FLAKE_COUNT * 4];
    private long lastTickMs;
    private boolean initialized;

    PixelSnowView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private void initFlakes(int w, int h) {
        Random rnd = new Random(2026L);
        float basePx = Math.max(2f, 2.4f * density);
        for (int i = 0; i < FLAKE_COUNT; i++) {
            x[i] = rnd.nextFloat() * w;
            y[i] = rnd.nextFloat() * h;
            int t = i % TIERS;
            tier[i] = t;
            float sizeMul = (t == 0) ? 1.85f : (t == 1 ? 1.25f : 0.9f);
            pxSize[i] = basePx * sizeMul;
            speedY[i] = (18f + (2 - t) * 11f + rnd.nextFloat() * 9f) * density;
            driftPhase[i] = rnd.nextFloat() * (float) (Math.PI * 2.0);
            driftRate[i] = 0.75f + (i % 5) * 0.18f;
            swayAmp[i] = (7f + (2 - t) * 3.5f + rnd.nextFloat() * 4f) * density;
        }
        lastTickMs = SystemClock.uptimeMillis();
        initialized = true;
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == View.VISIBLE) {
            lastTickMs = SystemClock.uptimeMillis();
            postInvalidateDelayed(FRAME_DELAY_MS);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getVisibility() != View.VISIBLE) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (!initialized) initFlakes(w, h);

        long now = SystemClock.uptimeMillis();
        float rawDt = (now - lastTickMs) / 1000f;
        lastTickMs = now;
        float dt = (rawDt <= 0f || rawDt > 0.12f) ? 0.024f : rawDt;

        int[] idx = {0, 0, 0};

        for (int i = 0; i < FLAKE_COUNT; i++) {
            y[i] += speedY[i] * dt;
            driftPhase[i] += dt * driftRate[i];
            float drawX = x[i] + (float) Math.sin(driftPhase[i]) * swayAmp[i];
            if (drawX < 0f) drawX += w;
            else if (drawX >= w) drawX -= w;

            float s = pxSize[i];
            if (y[i] > h) {
                y[i] = -s;
                x[i] = (x[i] + w * 0.37f) % w;
            }

            int t = tier[i];
            int off = idx[t];
            float[] buf = tierRects[t];
            buf[off] = drawX;
            buf[off + 1] = y[i];
            buf[off + 2] = drawX + s;
            buf[off + 3] = y[i] + s;
            idx[t] = off + 4;
        }

        for (int t = 0; t < TIERS; t++) {
            int count = idx[t];
            if (count > 0) {
                paint.setAlpha(TIER_ALPHA[t]);
                float[] buf = tierRects[t];
                for (int j = 0; j < count; j += 4) {
                    canvas.drawRect(buf[j], buf[j + 1], buf[j + 2], buf[j + 3], paint);
                }
            }
        }
        postInvalidateDelayed(FRAME_DELAY_MS);
    }
}
