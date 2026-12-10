package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

/** Pixel pet: dances on the top edge of the focused tile or button and hops to the next one when focus moves. */
class PigView extends View {
    private static final int CELL = 38;
    private static final int HOP_MS = 230;
    private static final float ARC_DP = 28f;
    private static final float FEET_DP = 0f;
    private static final float SQUASH_END = 0.04f;
    private static final float LAND_START = 0.80f;

    private final ViewGroup root;
    private final View grid;
    private final View topButtons;
    private final float density;
    private final int size;
    private Bitmap atlas;
    private int cell = CELL;
    private final Paint paint = new Paint();
    private final Paint notePaint = new Paint();
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private final Rect tmp = new Rect();

    private int frame;
    private int idle;
    private boolean shown;
    private boolean hopping;
    private boolean faceLeft;
    private boolean atlasFacesRight;
    private View anchor;
    private View holdAnchor;
    private long hopStart;
    private float startX, startTop, curX, curTop;

    private boolean discoOnTree;
    private float treeTargetX = -1f;
    private float treeTargetY = -1f;
    private static final int[] NOTE_COLORS = {
            0xFF00F5D4, 0xFFFF2A85, 0xFFFEE440, 0xFF00BBF9, 0xFF39FF14, 0xFFD44CFF
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (shown && !hopping) {
                idle = (idle + 1) & 3;
                setFrame(idle);
            }
            postDelayed(this, discoOnTree ? 150 : 500);
        }
    };

    PigView(Context context, ViewGroup root, View glass, View grid, View topButtons) {
        super(context);
        this.root = root;
        this.grid = grid;
        this.topButtons = topButtons;
        density = getResources().getDisplayMetrics().density;
        int scale = Math.max(2, Math.round(1.6f * density));
        size = CELL * scale;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        atlas = BitmapFactory.decodeResource(getResources(), R.drawable.pig_atlas, o);
        if (atlas != null && atlas.getHeight() > 0) cell = atlas.getHeight();
        paint.setFilterBitmap(false);
        paint.setAntiAlias(false);
        notePaint.setFilterBitmap(false);
        notePaint.setAntiAlias(false);
        setAlpha(0f);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    int sizePx() {
        return size;
    }

    /** Swaps the sprite sheet: 16 square frames in a row (0..3 dance, 4..9 hop right, 10..15 hop left). */
    void setPetId(String id) {
        atlasFacesRight = "bird".equals(id) || "santa".equals(id);
        invalidate();
    }

    void setAtlas(Bitmap b) {
        if (b == null || b.getHeight() <= 0) return;
        atlas = b;
        cell = b.getHeight();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(tick);
        postDelayed(tick, 500);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    void setHoldAnchor(View hold) {
        this.holdAnchor = hold;
    }

    void setDiscoOnTree(boolean active, float treeX, float treeY) {
        this.treeTargetX = treeX;
        this.treeTargetY = treeY;
        if (this.discoOnTree != active) {
            this.discoOnTree = active;
            anchor = null; // заставляем прыгнуть на ёлку или обратно на фокус
            removeCallbacks(tick);
            postDelayed(tick, active ? 150 : 500);
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (atlas == null) return;
        src.set(frame * cell, 0, (frame + 1) * cell, cell);
        dst.set(0, 0, getWidth(), getHeight());
        boolean shouldFlip = atlasFacesRight ? faceLeft : !faceLeft;
        float danceTilt = discoOnTree ? (float) Math.sin(SystemClock.uptimeMillis() / 110.0) * 8f : 0f;
        canvas.save();
        if (danceTilt != 0f) {
            canvas.rotate(danceTilt, getWidth() / 2f, getHeight() * 0.85f);
        }
        if (shouldFlip) {
            canvas.scale(-1f, 1f, getWidth() / 2f, getHeight() / 2f);
        }
        canvas.drawBitmap(atlas, src, dst, paint);
        canvas.restore();

        if (discoOnTree) {
            drawDancingNotes(canvas);
            postInvalidateOnAnimation();
        }
    }

    private void drawDancingNotes(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        int px = Math.max(2, Math.round(2.2f * density));
        for (int i = 0; i < 4; i++) {
            float cycle = ((now + i * 380L) % 1520L) / 1520f;
            float side = (i % 2 == 0) ? -1f : 1f;
            float nx = getWidth() * (0.5f + side * (0.28f + cycle * 0.42f)) + (float) Math.sin(cycle * 6.28f) * px * 2f;
            float ny = getHeight() * (0.55f - cycle * 0.55f);
            int alpha = Math.round(255 * (cycle < 0.2f ? cycle / 0.2f : (1f - cycle) / 0.8f));
            int color = (NOTE_COLORS[(i + (int) (now / 300L)) % NOTE_COLORS.length] & 0x00FFFFFF)
                    | (Math.max(0, Math.min(255, alpha)) << 24);
            notePaint.setColor(color);
            int gx = Math.round(nx);
            int gy = Math.round(ny);
            // Пиксельная нота (головка + штиль + флажок)
            canvas.drawRect(gx, gy + px * 2, gx + px * 2, gy + px * 4, notePaint);
            canvas.drawRect(gx + px, gy, gx + px * 2, gy + px * 3, notePaint);
            canvas.drawRect(gx + px * 2, gy, gx + px * 3, gy + px, notePaint);
        }
    }

    private void setFrame(int f) {
        if (frame != f) {
            frame = f;
            invalidate();
        }
    }

    private void startIdle() {
        idle = 0;
        setFrame(0);
        removeCallbacks(tick);
        postDelayed(tick, 500);
    }

    private int frameFor(float p) {
        int k = p < SQUASH_END ? 0 : p < 0.28f ? 1 : p < 0.55f ? 2 : p < LAND_START ? 3 : p < 0.92f ? 4 : 5;
        return 4 + k;
    }

    private static boolean isInside(View v, View ancestor) {
        ViewParent p = v.getParent();
        while (p != null) {
            if ((Object) p == (Object) ancestor) return true;
            p = p.getParent();
        }
        return false;
    }

    private void hide() {
        if (shown) {
            shown = false;
            setAlpha(0f);
        }
        anchor = null;
        hopping = false;
    }

    void update(boolean calm, float tileScale) {
        float tx;
        float ttop;
        boolean tile = false;
        View targetAnchor;

        if (discoOnTree && treeTargetX > 0f && treeTargetY > 0f) {
            int[] gLoc = new int[2];
            int[] rLoc = new int[2];
            grid.getLocationInWindow(gLoc);
            root.getLocationInWindow(rLoc);
            tx = (gLoc[0] - rLoc[0]) + treeTargetX;
            ttop = (gLoc[1] - rLoc[1]) + treeTargetY;
            targetAnchor = grid;
        } else {
            View f = root.findFocus();
            View playerBox = root.findViewById(R.id.spotifyMiniPlayer);
            tile = f != null && isInside(f, grid);
            boolean inPlayer = f != null && !tile && playerBox != null && playerBox.getVisibility() == View.VISIBLE
                    && (f == playerBox || isInside(f, playerBox));
            boolean button = f != null && !tile && (isInside(f, topButtons) || f.getId() == R.id.btnVpn || inPlayer);
            if (!tile && !button && holdAnchor != null && holdAnchor.getVisibility() == View.VISIBLE) {
                f = holdAnchor;
                button = true;
            }
            if ((!tile && !button) || f == null || f.getWidth() == 0 || f.getHeight() == 0) {
                hide();
                return;
            }
            tmp.set(0, 0, f.getWidth(), f.getHeight());
            root.offsetDescendantRectToMyCoords(f, tmp);
            int[] fLoc = new int[2];
            int[] rLoc = new int[2];
            f.getLocationInWindow(fLoc);
            root.getLocationInWindow(rLoc);
            float leftInRoot = fLoc[0] - rLoc[0];
            float topInRoot = fLoc[1] - rLoc[1];
            float wInRoot = f.getWidth() > 0 ? f.getWidth() * f.getScaleX() : tmp.width();
            tx = (fLoc[0] != 0 || fLoc[1] != 0) ? (leftInRoot + wInRoot / 2f) : tmp.exactCenterX();
            float rawTop = (fLoc[0] != 0 || fLoc[1] != 0) ? topInRoot : tmp.top;
            ttop = rawTop;
            targetAnchor = f;
        }
        float minX = size / 2f + 4f * density;
        float maxX = Math.max(minX, root.getWidth() - size / 2f - 4f * density);
        tx = Math.max(minX, Math.min(maxX, tx));
        float minTop = 0f;
        float maxTop = Math.max(minTop, root.getHeight() - 4f * density);
        ttop = Math.max(minTop, Math.min(maxTop, ttop));
        long now = SystemClock.uptimeMillis();

        if (targetAnchor != anchor) {
            boolean wasShown = shown && (curX != 0f || curTop != 0f);
            anchor = targetAnchor;
            setVisibility(View.VISIBLE);
            setAlpha(1f);
            if (!wasShown) {
                curX = tx;
                curTop = ttop;
                startX = tx;
                startTop = ttop;
                hopping = false;
                startIdle();
            } else {
                startX = curX;
                startTop = curTop;
                float dx = tx - startX;
                if (dx > 1f * density) faceLeft = false;
                else if (dx < -1f * density) faceLeft = true;
                hopping = true;
                hopStart = now;
                setFrame(frameFor(0f));
                postInvalidateOnAnimation();
            }
            shown = true;
        } else if (shown) {
            setVisibility(View.VISIBLE);
            if (getAlpha() < 1f) setAlpha(1f);
        }

        float arc = 0f;
        if (hopping) {
            float p = Math.min(1f, (now - hopStart) / (float) HOP_MS);
            // Мгновенный старт (ease-out cubic) + плавное мягкое приземление без дёрганий
            float inv = 1f - p;
            float e = 1f - inv * inv * inv;
            curX = startX + (tx - startX) * e;
            curTop = startTop + (ttop - startTop) * e;
            arc = ARC_DP * density * (float) Math.sin(Math.PI * p);
            setFrame(frameFor(p));
            if (p >= 1f) {
                hopping = false;
                curX = tx;
                curTop = ttop;
                arc = 0f;
                startIdle();
            } else {
                postInvalidateOnAnimation();
            }
        } else {
            curX = tx;
            curTop = ttop;
        }
        setTranslationX(curX - size / 2f);
        float discoBounce = (discoOnTree && !hopping) ? (float) Math.abs(Math.sin(now / 150.0)) * 5f * density : 0f;
        setTranslationY(curTop - arc - discoBounce - size + (FEET_DP * density) + (tile ? 3f * density : 0f));
        if (getAlpha() < 1f) setAlpha(1f);
    }
}
