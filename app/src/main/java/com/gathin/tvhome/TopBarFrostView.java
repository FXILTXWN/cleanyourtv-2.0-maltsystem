package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewParent;

/** Cached pixel-art frost & icicles on top-bar pills + low-frequency animated RGB garland on active VPN pill. */
final class TopBarFrostView extends View {
    private static final int[][] ICICLE_LONG = {
            {1, 2, 1},
            {2, 3, 2},
            {0, 2, 1},
            {0, 3, 2},
            {0, 2, 0},
            {0, 3, 0}
    };

    private static final int[][] ICICLE_MED = {
            {1, 2, 1},
            {2, 3, 2},
            {0, 2, 0},
            {0, 3, 0}
    };

    private static final int[][] ICICLE_SHORT = {
            {1, 3, 1},
            {0, 2, 0},
            {0, 3, 0}
    };

    private static final int[] RGB_BULBS = {
            0xFFFF2E4C,
            0xFF2EE66B,
            0xFF2998FF,
            0xFFFFD629,
            0xFF29F2E4,
            0xFFD44CFF
    };

    private final float density;
    private final Paint paint = new Paint();
    private final Path clipPath = new Path();
    private final RectF btnRect = new RectF();
    private final View root;
    private final View vpnBtn;
    private final View[] targets;
    private final Bitmap[] frostCache;
    private final int[] cachedW;
    private final int[] cachedH;
    private final int[] targetLoc = new int[2];
    private final int[] rootLoc = new int[2];
    private static final long GARLAND_TICK_MS = 650L;
    private boolean vpnActive;
    private boolean garlandScheduled;
    private float lastSignature = -1f;
    private final android.graphics.Rect dirtyVpn = new android.graphics.Rect();
    private final Runnable garlandTicker = new Runnable() {
        @Override
        public void run() {
            garlandScheduled = false;
            if (!vpnActive || getVisibility() != View.VISIBLE || !isAttachedToWindow()) return;
            if (vpnBtn != null && vpnBtn.getVisibility() == View.VISIBLE && vpnBtn.getWidth() > 0) {
                vpnBtn.getLocationInWindow(targetLoc);
                root.getLocationInWindow(rootLoc);
                int pad = Math.round(12 * density);
                int l = targetLoc[0] - rootLoc[0] - pad;
                int t = targetLoc[1] - rootLoc[1] - pad;
                int r = l + Math.round(vpnBtn.getWidth() * vpnBtn.getScaleX()) + pad * 2;
                int b = t + Math.round(vpnBtn.getHeight() * vpnBtn.getScaleY()) + pad * 2;
                dirtyVpn.set(l, t, r, b);
                invalidate(dirtyVpn);
            } else {
                invalidate();
            }
            scheduleGarlandTick();
        }
    };

    private void scheduleGarlandTick() {
        if (garlandScheduled || !vpnActive || getVisibility() != View.VISIBLE || !isAttachedToWindow()) return;
        garlandScheduled = true;
        postDelayed(garlandTicker, GARLAND_TICK_MS);
    }

    private void cancelGarlandTick() {
        if (garlandScheduled) {
            removeCallbacks(garlandTicker);
            garlandScheduled = false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (vpnActive && getVisibility() == View.VISIBLE) scheduleGarlandTick();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelGarlandTick();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == View.VISIBLE && vpnActive) scheduleGarlandTick();
        else cancelGarlandTick();
    }

    TopBarFrostView(Context context, View root, View vpnBtn, View... targets) {
        super(context);
        this.density = getResources().getDisplayMetrics().density;
        this.root = root;
        this.vpnBtn = vpnBtn;
        this.targets = targets;
        int len = targets != null ? targets.length : 0;
        this.frostCache = new Bitmap[len];
        this.cachedW = new int[len];
        this.cachedH = new int[len];
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setStyle(Paint.Style.FILL);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setVpnActive(boolean active) {
        if (this.vpnActive != active) {
            this.vpnActive = active;
            lastSignature = -1f;
            if (active) scheduleGarlandTick();
            else cancelGarlandTick();
            invalidate();
        }
    }

    void syncWithTargets() {
        if (getVisibility() != View.VISIBLE || targets == null) return;
        float sig = 0f;
        for (int i = 0; i < targets.length; i++) {
            View btn = targets[i];
            if (btn == null) continue;
            float a = effectiveAlpha(btn);
            sig += a * (i + 1) * 100f + btn.getTranslationY() + btn.getTop()
                    + btn.getWidth() * 13f + btn.getScaleX() * 57f + btn.getScaleY() * 71f;
        }
        if (Math.abs(sig - lastSignature) > 0.05f) {
            lastSignature = sig;
            invalidate();
        }
    }

    private static float effectiveAlpha(View v) {
        float a = 1f;
        View cur = v;
        while (cur != null) {
            if (cur.getVisibility() != View.VISIBLE) return 0f;
            a *= cur.getAlpha();
            if (a <= 0.01f) return 0f;
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return a;
    }

    private static int withAlpha(int argb, float mul) {
        int origA = (argb >>> 24) & 0xFF;
        int newA = Math.max(0, Math.min(255, Math.round(origA * mul)));
        return (newA << 24) | (argb & 0x00FFFFFF);
    }

    private Bitmap getOrBuildFrostCache(int tIdx, int w, int h, int px) {
        int extraH = px * 7;
        int totalH = h + extraH;
        if (frostCache[tIdx] != null && cachedW[tIdx] == w && cachedH[tIdx] == totalH) {
            return frostCache[tIdx];
        }
        if (frostCache[tIdx] != null) {
            frostCache[tIdx].recycle();
        }
        Bitmap bmp = Bitmap.createBitmap(w, totalH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint();
        p.setAntiAlias(false);
        p.setStyle(Paint.Style.FILL);

        RectF localRect = new RectF(0f, 0f, w, h);
        float cornerR = Math.min(w, h) * 0.5f;
        int save = c.save();
        clipPath.reset();
        clipPath.addRoundRect(localRect, cornerR, cornerR, Path.Direction.CW);
        c.clipPath(clipPath);

        p.setColor(0x286EC6FF);
        c.drawRect(localRect, p);

        int cols = Math.max(4, Math.round(w / (float) px));
        int rows = Math.max(4, Math.round(h / (float) px));
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                int edgeDist = Math.min(Math.min(r, rows - 1 - r), Math.min(col, cols - 1 - col));
                if (edgeDist > 3) continue;
                int hash = (col * 17 + r * 31 + tIdx * 13) & 15;
                if (edgeDist == 0 && hash < 11) {
                    p.setColor(0x55DFF4FF);
                } else if (edgeDist == 1 && hash < 7) {
                    p.setColor(0x3DB5E6FF);
                } else if (edgeDist == 2 && hash < 4) {
                    p.setColor(0x2E8AD4FF);
                } else if (edgeDist == 3 && hash < 2) {
                    p.setColor(0x24FFFFFF);
                } else {
                    continue;
                }
                c.drawRect(col * px, r * px, (col + 1) * px, (r + 1) * px, p);
            }
        }
        c.restoreToCount(save);

        int sideInset = Math.max(3, Math.round(cols * 0.24f));
        int usableCols = cols - sideInset * 2;
        if (usableCols >= 3) {
            int stepCols = usableCols <= 6 ? usableCols : Math.max(7, usableCols / 4);
            int idx = 0;
            for (int col = sideInset + 1; col <= cols - sideInset - 3; col += stepCols) {
                int[][] sprite;
                int kind = (idx + tIdx) % 3;
                if (kind == 0) sprite = ICICLE_LONG;
                else if (kind == 1) sprite = ICICLE_MED;
                else sprite = ICICLE_SHORT;
                idx++;

                int baseX = col * px;
                for (int sc = 0; sc < sprite[0].length; sc++) {
                    int x0 = baseX + sc * px;
                    float cx = x0 + px * 0.5f;
                    // Вычисляем нижнюю границу скруглённого контура кнопки в точке cx
                    float bottomY = h;
                    if (cx < cornerR) {
                        float dx = cornerR - cx;
                        bottomY = (h - cornerR) + (float) Math.sqrt(Math.max(0f, cornerR * cornerR - dx * dx));
                    } else if (cx > w - cornerR) {
                        float dx = cx - (w - cornerR);
                        bottomY = (h - cornerR) + (float) Math.sqrt(Math.max(0f, cornerR * cornerR - dx * dx));
                    }
                    int startY = Math.min(h, Math.round(bottomY / px) * px);
                    // Заполняем стык между дугой кнопки и линией h, чтобы не было зазора
                    int topV = sprite[0][sc];
                    if (topV != 0) {
                        p.setColor(topV == 1 ? 0xD98ACCEB : (topV == 2 ? 0xE6BDE8FC : 0xF7FFFFFF));
                        for (int fillY = startY; fillY < h; fillY += px) {
                            c.drawRect(x0, fillY, x0 + px, fillY + px, p);
                        }
                    }
                    for (int r = 0; r < sprite.length; r++) {
                        int v = sprite[r][sc];
                        if (v == 0) continue;
                        if (v == 1) p.setColor(0xD98ACCEB);
                        else if (v == 2) p.setColor(0xE6BDE8FC);
                        else p.setColor(0xF7FFFFFF);
                        int y0 = h + r * px;
                        c.drawRect(x0, y0, x0 + px, y0 + px, p);
                    }
                }
            }
        }

        frostCache[tIdx] = bmp;
        cachedW[tIdx] = w;
        cachedH[tIdx] = totalH;
        return bmp;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getVisibility() != View.VISIBLE || root == null || targets == null) return;
        root.getLocationInWindow(rootLoc);
        int px = Math.max(2, Math.round(2.1f * density));

        for (int tIdx = 0; tIdx < targets.length; tIdx++) {
            View btn = targets[tIdx];
            if (btn == null || btn.getWidth() <= 0 || btn.getHeight() <= 0) continue;
            float alphaMul = effectiveAlpha(btn);
            if (alphaMul <= 0.01f) continue;

            btn.getLocationInWindow(targetLoc);
            int bw = btn.getWidth();
            int bh = btn.getHeight();
            float sx = btn.getScaleX();
            float sy = btn.getScaleY();
            float w = bw * sx;
            float h = bh * sy;
            // getLocationInWindow already accounts for pivot-centered scaleX/scaleY, so left/top is the exact visual top-left
            float left = targetLoc[0] - rootLoc[0];
            float top = targetLoc[1] - rootLoc[1];
            if (top + h <= 0f) continue;

            Bitmap bmp = getOrBuildFrostCache(tIdx, bw, bh, px);
            int save = canvas.save();
            canvas.translate(left, top);
            canvas.scale(sx, sy, 0f, 0f);
            paint.setAlpha(Math.max(0, Math.min(255, Math.round(255f * alphaMul))));
            canvas.drawBitmap(bmp, 0f, 0f, paint);
            canvas.restoreToCount(save);

            if (btn == vpnBtn && vpnActive) {
                btnRect.set(left, top, left + w, top + h);
                drawPixelRgbGarland(canvas, btnRect, Math.min(w, h) * 0.5f, px, alphaMul);
                scheduleGarlandTick();
            }
        }
    }

    private void drawPixelRgbGarland(Canvas canvas, RectF rect, float radius, int px, float alphaMul) {
        int tick = (int) (SystemClock.uptimeMillis() / GARLAND_TICK_MS);
        float straight = Math.max(0f, rect.width() - 2f * radius);
        float arcLen = (float) (Math.PI * radius);
        float perimeter = 2f * straight + 2f * arcLen;
        float step = Math.max(px * 4.5f, 10f * density);
        int count = Math.max(8, Math.round(perimeter / step));

        for (int i = 0; i < count; i++) {
            float d = (i / (float) count) * perimeter;
            float pxX;
            float pxY;

            if (d < straight) {
                pxX = rect.left + radius + d;
                pxY = rect.top;
            } else if (d < straight + arcLen) {
                float a = -((float) Math.PI / 2f) + ((d - straight) / arcLen) * (float) Math.PI;
                pxX = rect.right - radius + (float) Math.cos(a) * radius;
                pxY = rect.centerY() + (float) Math.sin(a) * radius;
            } else if (d < 2f * straight + arcLen) {
                pxX = rect.right - radius - (d - straight - arcLen);
                pxY = rect.bottom;
            } else {
                float a = ((float) Math.PI / 2f) + ((d - 2f * straight - arcLen) / arcLen) * (float) Math.PI;
                pxX = rect.left + radius + (float) Math.cos(a) * radius;
                pxY = rect.centerY() + (float) Math.sin(a) * radius;
            }

            int gx = Math.round(pxX / px) * px - px / 2;
            int gy = Math.round(pxY / px) * px - px / 2;

            int color = RGB_BULBS[(i + tick) % RGB_BULBS.length];
            paint.setColor(withAlpha((color & 0x00FFFFFF) | 0x55000000, alphaMul));
            canvas.drawRect(gx - px, gy - px, gx + px * 2, gy + px * 2, paint);

            paint.setColor(withAlpha(color, alphaMul));
            canvas.drawRect(gx, gy, gx + px, gy + px, paint);
        }
    }
}
