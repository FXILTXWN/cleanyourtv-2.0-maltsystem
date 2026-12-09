package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Optimized full-screen pixel-art laser disco show with grouped paint state changes. */
final class DiscoShowView extends View {
    private static final int[] LASER_COLORS = {
            0xFF00F5D4,
            0xFFFF2A85,
            0xFF00BBF9,
            0xFFFEE440,
            0xFF9B5DE5,
            0xFF39FF14
    };

    private final float density;
    private final Paint paint = new Paint();
    private final float[] beamCoreRects = new float[64 * 4];
    private final float[] beamHaloRects = new float[64 * 4];

    DiscoShowView(Context context) {
        super(context);
        this.density = getResources().getDisplayMetrics().density;
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setStyle(Paint.Style.FILL);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getVisibility() != View.VISIBLE || getAlpha() <= 0.01f) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        float t = now / 1000f;
        int beat = (int) (now / 280L);
        int px = Math.max(5, Math.round(6f * density));

        paint.setColor(0xFF0B0D1C);
        canvas.drawRect(0, 0, w, h, paint);

        int bandH = Math.max(px * 5, h / 14);
        for (int y = 0; y < h; y += bandH) {
            float rowRatio = y / (float) h;
            int idx = (beat + (y / bandH)) % LASER_COLORS.length;
            int baseColor = LASER_COLORS[idx] & 0x00FFFFFF;
            int alpha = Math.round((32 + 36 * (1f - Math.abs(rowRatio - 0.55f))) * (0.75f + 0.25f * (float) Math.sin(t * 6f + rowRatio * 4f)));
            paint.setColor((Math.max(16, Math.min(92, alpha)) << 24) | baseColor);
            canvas.drawRect(0, y, w, Math.min(h, y + bandH), paint);
        }

        for (int s = 0; s < 2; s++) {
            float originX = (s == 0) ? w * 0.12f : w * 0.88f;
            for (int beam = 0; beam < 3; beam++) {
                int color = LASER_COLORS[(beat + s * 2 + beam) % LASER_COLORS.length];
                float phase = t * (2.2f + beam * 0.45f) + beam * 1.25f + (s * 1.7f);
                float targetX = w * (0.5f + 0.46f * (float) Math.sin(phase));
                drawPixelBeamGrouped(canvas, originX, 0f, targetX, h * 0.96f, px, color);
            }
        }

        int cols = Math.max(10, w / (px * 4));
        int colW = w / cols;
        for (int c = 0; c < cols; c++) {
            double wave = Math.abs(Math.sin(t * 7.2 + c * 0.55) * Math.cos(t * 3.0 - c * 0.25));
            int blocks = 2 + (int) Math.round(wave * 8);
            int color = LASER_COLORS[(c + beat) % LASER_COLORS.length];
            paint.setColor((color & 0x00FFFFFF) | 0x48000000);
            int bx = c * colW + px;
            int bw = colW - px * 2;
            for (int b = 0; b < blocks; b++) {
                int by = h - (b + 1) * (px * 2);
                canvas.drawRect(bx, by, bx + bw, by + px + 1, paint);
            }
        }

        for (int i = 0; i < 18; i++) {
            int sx = ((i * 197 + beat * 29) % Math.max(1, w / px)) * px;
            int sy = ((i * 131 + (int) (t * 26)) % Math.max(1, h / px)) * px;
            int color = LASER_COLORS[(i + beat) % LASER_COLORS.length];
            paint.setColor((color & 0x00FFFFFF) | 0xCC000000);
            canvas.drawRect(sx, sy, sx + px, sy + px, paint);
        }

        postInvalidateDelayed(55L);
    }

    private void drawPixelBeamGrouped(Canvas canvas, float x0, float y0, float x1, float y1, int px, int color) {
        int steps = Math.min(63, Math.max(16, (int) (Math.hypot(x1 - x0, y1 - y0) / (px * 1.8f))));
        int off = 0;
        for (int i = 0; i <= steps; i++) {
            float p = i / (float) steps;
            int gx = Math.round((x0 + (x1 - x0) * p) / px) * px;
            int gy = Math.round((y0 + (y1 - y0) * p) / px) * px;

            beamHaloRects[off] = gx - px;
            beamHaloRects[off + 1] = gy;
            beamHaloRects[off + 2] = gx + px * 2;
            beamHaloRects[off + 3] = gy + px;

            beamCoreRects[off] = gx;
            beamCoreRects[off + 1] = gy;
            beamCoreRects[off + 2] = gx + px;
            beamCoreRects[off + 3] = gy + px;
            off += 4;
        }
        paint.setColor((color & 0x00FFFFFF) | 0x38000000);
        for (int j = 0; j < off; j += 4) {
            canvas.drawRect(beamHaloRects[j], beamHaloRects[j + 1], beamHaloRects[j + 2], beamHaloRects[j + 3], paint);
        }
        paint.setColor((color & 0x00FFFFFF) | 0xB8000000);
        for (int j = 0; j < off; j += 4) {
            canvas.drawRect(beamCoreRects[j], beamCoreRects[j + 1], beamCoreRects[j + 2], beamCoreRects[j + 3], paint);
        }
    }
}
