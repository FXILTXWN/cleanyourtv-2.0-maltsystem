package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/** Draws cached pixel-art gift bows strictly locked to the scaled top edge of every visible tile. */
final class GiftBowDecoration extends RecyclerView.ItemDecoration {
    private static final int[][] BOW_SPRITE = {
            {0, 0, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 1, 0, 0},
            {0, 1, 2, 3, 2, 1, 0, 1, 0, 1, 2, 3, 2, 1, 0},
            {1, 2, 3, 2, 2, 2, 1, 4, 1, 2, 2, 2, 3, 2, 1},
            {1, 2, 2, 2, 2, 1, 4, 4, 4, 1, 2, 2, 2, 2, 1},
            {0, 1, 2, 2, 1, 0, 1, 4, 1, 0, 1, 2, 2, 1, 0},
            {0, 0, 1, 1, 0, 1, 2, 1, 2, 1, 0, 1, 1, 0, 0},
            {0, 0, 0, 0, 1, 2, 1, 0, 1, 2, 1, 0, 0, 0, 0}
    };

    private final float density;
    private final Paint paint = new Paint();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private int mode; // 0 = off, 1 = santa, 2 = grinch
    private Bitmap bowBitmap;
    private int cachedMode = -1;

    GiftBowDecoration(float density) {
        this.density = density;
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
    }

    int getMode() {
        return mode;
    }

    void setMode(int mode) {
        if (this.mode != mode) {
            this.mode = mode;
            if (mode > 0 && cachedMode != mode) {
                rebuildBowBitmap(mode);
            }
        }
    }

    private void rebuildBowBitmap(int targetMode) {
        if (bowBitmap != null) {
            bowBitmap.recycle();
        }
        boolean grinch = (targetMode == 2);
        int outlineColor = grinch ? 0xFF6E0D0D : 0xFF8C4A00;
        int fillColor = grinch ? 0xFFE53935 : 0xFFFFCA28;
        int highlightColor = grinch ? 0xFFFF8A80 : 0xFFFFF59D;
        int knotColor = grinch ? 0xFF1F9D4C : 0xFFD92638;

        int rows = BOW_SPRITE.length;
        int cols = BOW_SPRITE[0].length;
        int cell = 4;
        bowBitmap = Bitmap.createBitmap(cols * cell, rows * cell, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bowBitmap);
        Paint p = new Paint();
        p.setAntiAlias(false);
        p.setStyle(Paint.Style.FILL);

        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                int v = BOW_SPRITE[r][col];
                if (v == 0) continue;
                switch (v) {
                    case 1: p.setColor(outlineColor); break;
                    case 2: p.setColor(fillColor); break;
                    case 3: p.setColor(highlightColor); break;
                    default: p.setColor(knotColor); break;
                }
                c.drawRect(col * cell, r * cell, (col + 1) * cell, (r + 1) * cell, p);
            }
        }
        srcRect.set(0, 0, bowBitmap.getWidth(), bowBitmap.getHeight());
        cachedMode = targetMode;
    }

    @Override
    public void onDrawOver(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (mode == 0) return;
        if (bowBitmap == null || cachedMode != mode) rebuildBowBitmap(mode);

        int rows = BOW_SPRITE.length;
        int cols = BOW_SPRITE[0].length;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View itemView = parent.getChildAt(i);
            View card = itemView.findViewById(R.id.card);
            if (card == null || card.getVisibility() != View.VISIBLE || card.getWidth() == 0 || card.getHeight() == 0) {
                continue;
            }
            float tileAlpha = itemView.getAlpha() * card.getAlpha();
            if (tileAlpha <= 0.02f) continue;

            float cardScaleX = card.getScaleX();
            float cardScaleY = card.getScaleY();
            float itemScaleX = itemView.getScaleX();
            float itemScaleY = itemView.getScaleY();

            float cardLocalCenterX = card.getLeft() + card.getTranslationX()
                    + card.getPivotX() + (card.getWidth() / 2f - card.getPivotX()) * cardScaleX;
            float cardLocalTopY = card.getTop() + card.getTranslationY()
                    + card.getPivotY() - card.getPivotY() * cardScaleY;

            float cx = itemView.getLeft() + itemView.getTranslationX()
                    + itemView.getPivotX() + (cardLocalCenterX - itemView.getPivotX()) * itemScaleX;
            float topY = itemView.getTop() + itemView.getTranslationY()
                    + itemView.getPivotY() + (cardLocalTopY - itemView.getPivotY()) * itemScaleY;

            float totalScaleX = Math.max(0.5f, cardScaleX * itemScaleX);
            float px = Math.max(2f, 2.4f * density * totalScaleX);
            float totalW = cols * px;
            float totalH = rows * px;
            float startX = cx - totalW / 2f;
            float startY = topY - (rows - 2) * px;

            dstRect.set(startX, startY, startX + totalW, startY + totalH);
            paint.setAlpha(Math.max(0, Math.min(255, Math.round(255f * tileAlpha))));
            canvas.drawBitmap(bowBitmap, srcRect, dstRect, paint);
        }
    }
}
