package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.SparseArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Globally cached pixel-art gift border following rounded app icons (zero bitmap rebuilds during scroll/focus). */
final class GiftWrapDrawable extends Drawable {

    private static final SparseArray<Bitmap> SHARED_CACHE = new SparseArray<>();

    private final float density;
    private final boolean grinchTheme;
    boolean isGrinchTheme() { return grinchTheme; }
    private final Paint paint = new Paint();

    private final int outlineColor;
    private final int mainColor;
    private final int ribbonColor;

    GiftWrapDrawable(float density, boolean grinchTheme) {
        this.density = density;
        this.grinchTheme = grinchTheme;
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setStyle(Paint.Style.FILL);

        if (grinchTheme) {
            outlineColor = 0xFF0B3D1C;
            mainColor = 0xFF22A84E;
            ribbonColor = 0xFFE53935;
        } else {
            outlineColor = 0xFF6B0F1A;
            mainColor = 0xFFD92638;
            ribbonColor = 0xFFFFC107;
        }
    }

    private Bitmap getSharedFrameBitmap(int w, int h) {
        int key = ((grinchTheme ? 1 : 0) << 28) | ((w & 0x3FFF) << 14) | (h & 0x3FFF);
        Bitmap cached = SHARED_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;

        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint();
        p.setAntiAlias(false);
        p.setStyle(Paint.Style.FILL);

        int px = Math.max(2, Math.round(2.5f * density));
        int borderThickness = px * 3;
        float cornerR = AppAdapter.cornerRadius(w, density);
        float rOuter = cornerR + px * 0.6f;
        float rInner = Math.max(0f, cornerR - borderThickness * 0.85f);

        int cols = (w + px - 1) / px;
        int rows = (h + px - 1) / px;

        for (int row = 0; row < rows; row++) {
            int y0 = row * px;
            int y1 = Math.min(h, y0 + px);
            float cy = (y0 + y1) * 0.5f;

            for (int col = 0; col < cols; col++) {
                int x0 = col * px;
                int x1 = Math.min(w, x0 + px);
                float cx = (x0 + x1) * 0.5f;

                boolean insideOuter = isInsideRoundRect(cx, cy, -px * 0.5f, -px * 0.5f, w + px * 0.5f, h + px * 0.5f, rOuter);
                if (!insideOuter) continue;

                boolean insideInner = isInsideRoundRect(
                        cx, cy,
                        borderThickness, borderThickness,
                        w - borderThickness, h - borderThickness,
                        rInner
                );
                if (insideInner) continue;

                boolean isOuterEdge = !isInsideRoundRect(
                        cx, cy,
                        px * 0.75f, px * 0.75f,
                        w - px * 0.75f, h - px * 0.75f,
                        Math.max(0f, rOuter - px * 1.1f)
                );

                boolean onCenterH = Math.abs(cx - w * 0.5f) <= px * 1.8f;
                boolean onCenterV = Math.abs(cy - h * 0.5f) <= px * 1.8f;

                if (onCenterH || onCenterV) {
                    p.setColor(isOuterEdge ? outlineColor : ribbonColor);
                } else {
                    p.setColor(isOuterEdge ? outlineColor : mainColor);
                }
                c.drawRect(x0, y0, x1, y1, p);
            }
        }
        SHARED_CACHE.put(key, bmp);
        return bmp;
    }

    private static boolean isInsideRoundRect(float x, float y, float l, float t, float r, float b, float radius) {
        if (x < l || x > r || y < t || y > b) return false;
        float rad = Math.min(radius, Math.min((r - l) * 0.5f, (b - t) * 0.5f));
        if (rad <= 0f) return true;

        float dx = 0f;
        float dy = 0f;
        if (x < l + rad) dx = (l + rad) - x;
        else if (x > r - rad) dx = x - (r - rad);

        if (y < t + rad) dy = (t + rad) - y;
        else if (y > b - rad) dy = y - (b - rad);

        return (dx * dx + dy * dy) <= (rad * rad);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        int w = b.width();
        int h = b.height();
        if (w <= 0 || h <= 0) return;

        Bitmap frame = getSharedFrameBitmap(w, h);
        if (frame != null) {
            canvas.drawBitmap(frame, b.left, b.top, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
