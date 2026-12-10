package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/** Draws the tvOS style lighter band behind the first (dock) row and adds a gap below it. */
public class DockDecoration extends RecyclerView.ItemDecoration {

    private final int dockSize;
    private final float density;
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path arrowPath = new android.graphics.Path();
    private final RectF rect = new RectF();

    /** Extra band below the tiles for their names (always_show_names), in px. */
    private final float namesRoom;
    /** Light glass like the top bar's pills (config.xml dock_glass): a white tint that fades downwards. */
    private final boolean lightGlass;
    /** Padding all round the tiles equal to the gap between them (config.xml dock_even_padding). */
    private final boolean evenPadding;
    /** The band's top and bottom the glass gradient was made for; it is remade when they move. */
    private float shaderTop = Float.NaN, shaderBottom = Float.NaN;
    /** Draw the band and its edge (config.xml dock_band); false leaves the tiles floating on the wallpaper. */
    private final boolean bandVisible;
    /** single_row: the tiles after the dock share its row, so they take the same offsets to stay level with it. */
    private final boolean singleRow;
    /** dock_band_all: in a single row, the band runs behind every app instead of the dock apps only. */
    private final boolean bandAll;
    private boolean holidaySnow;
    private final Paint pixelSnowPaint = new Paint();

    void setHolidaySnow(boolean enabled) {
        this.holidaySnow = enabled;
    }

    /**
     * @param translucent the cinematic shelf's band: the artwork and the glow show through it.
     * @param names       the dock tiles show their names, so the band reaches down over them.
     * @param opacity     the plain band's opacity in percent (dock_opacity), so a wallpaper can show through it.
     * @param lightGlass  a light frosted band like the pills, for a sky or wallpaper behind it.
     * @param evenPadding the band's padding is the gap between the tiles on all four sides (dock_even_padding).
     * @param bandVisible false skips the band and its edge, so the tiles float on the wallpaper (dock_band).
     * @param singleRow   every app sits in the dock's row (single_row); the band covers the dock apps only, unless bandAll.
     * @param bandAll     with singleRow, the band runs behind every app in the row (dock_band_all).
     */
    DockDecoration(int dockSize, float density, boolean translucent, boolean names, int opacity, boolean lightGlass,
                   boolean evenPadding, boolean bandVisible, boolean singleRow, boolean bandAll) {
        this.dockSize = dockSize;
        this.singleRow = singleRow;
        this.bandAll = singleRow && bandAll;
        this.density = density;
        this.namesRoom = names ? 22 * density : 0;
        this.lightGlass = lightGlass;
        this.evenPadding = evenPadding;
        this.bandVisible = bandVisible;
        band.setColor(0x0F141416);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(density);
        pixelSnowPaint.setAntiAlias(false);
        pixelSnowPaint.setStyle(Paint.Style.FILL);
        edge.setColor(lightGlass ? 0x38FFFFFF : translucent ? 0x26FFFFFF : 0x1FFFFFFF);
        arrowPaint.setStyle(Paint.Style.STROKE);
        arrowPaint.setStrokeCap(Paint.Cap.ROUND);
        arrowPaint.setStrokeJoin(Paint.Join.ROUND);
        arrowPaint.setStrokeWidth(Math.max(1.5f, 2f * density));
        arrowPaint.setColor(0xCCFFFFFF);
    }

    /** Concentric corners: the band's radius is the tiles' radius plus the band's padding around them. */
    static float radiusPx(float tileRadiusPx, float paddingPx) {
        return tileRadiusPx + paddingPx;
    }

    /**
     * The band's padding on every side for dock_even_padding: the gap between two dock tiles (a cell minus its tile, as
     * AppAdapter.tileWidthPx lays them out), capped by the room the grid leaves at its edges.
     */
    static float evenPaddingPx(int innerWidthPx, int columns, int tileWidthPx, float roomPx) {
        float gap = columns > 0 ? innerWidthPx / (float) columns - tileWidthPx : 0f;
        return Math.max(0f, Math.min(gap, roomPx));
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
                               @NonNull RecyclerView.State state) {
        int pos = parent.getChildAdapterPosition(view);
        if (pos >= 0 && (singleRow || pos < dockSize)) {
            outRect.top = (int) (6 * density);
            outRect.bottom = (int) (12 * density);
        }
    }

    // 13x16 pixel-art Christmas tree sitting at the center of the dock panel
    // 0=empty, 1=outline, 2=dark pine, 3=bright pine, 4=gold star, 5=red bauble, 6=blue/cyan bauble, 7=snow, 8=trunk
    float lastTreeTopX = -1f;
    float lastTreeTopY = -1f;

    private static final int[][] TREE_SPRITE = {
            {0, 0, 0, 0, 0, 0, 4, 0, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 4, 4, 4, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 1, 3, 1, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 1, 3, 5, 3, 1, 0, 0, 0, 0},
            {0, 0, 0, 1, 7, 2, 3, 2, 7, 1, 0, 0, 0},
            {0, 0, 0, 0, 1, 3, 3, 3, 1, 0, 0, 0, 0},
            {0, 0, 0, 1, 2, 6, 3, 2, 3, 1, 0, 0, 0},
            {0, 0, 1, 7, 3, 2, 3, 5, 2, 7, 1, 0, 0},
            {0, 0, 0, 1, 2, 3, 3, 3, 2, 1, 0, 0, 0},
            {0, 0, 1, 3, 5, 2, 3, 2, 6, 3, 1, 0, 0},
            {0, 1, 7, 2, 3, 3, 4, 3, 2, 3, 7, 1, 0},
            {1, 7, 2, 3, 2, 3, 2, 3, 5, 2, 3, 7, 1},
            {0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0},
            {0, 0, 0, 0, 0, 1, 8, 1, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 1, 8, 1, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 7, 7, 7, 7, 7, 0, 0, 0, 0}
    };

    private android.graphics.Bitmap cachedTreeBmp;
    private int cachedTreePx = -1;

    private android.graphics.Bitmap getOrBuildTreeBitmap(int treePx) {
        if (cachedTreeBmp != null && !cachedTreeBmp.isRecycled() && cachedTreePx == treePx) {
            return cachedTreeBmp;
        }
        int tRows = TREE_SPRITE.length;
        int tCols = TREE_SPRITE[0].length;
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                tCols * treePx, tRows * treePx, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas tcCanvas = new Canvas(bmp);
        Paint p = new Paint();
        p.setAntiAlias(false);
        p.setStyle(Paint.Style.FILL);
        for (int tr = 0; tr < tRows; tr++) {
            for (int tc = 0; tc < tCols; tc++) {
                int v = TREE_SPRITE[tr][tc];
                if (v == 0) continue;
                int rgb;
                switch (v) {
                    case 1: rgb = 0x0E331A; break;
                    case 2: rgb = 0x1B6E32; break;
                    case 3: rgb = 0x2EA84A; break;
                    case 4: rgb = 0xFFD54F; break;
                    case 5: rgb = 0xFF3B4E; break;
                    case 6: rgb = 0x38C6FF; break;
                    case 7: rgb = 0xFFFFFF; break;
                    default: rgb = 0x6D4C41; break;
                }
                p.setColor(0xFF000000 | rgb);
                tcCanvas.drawRect(tc * treePx, tr * treePx, (tc + 1) * treePx, (tr + 1) * treePx, p);
            }
        }
        cachedTreeBmp = bmp;
        cachedTreePx = treePx;
        return bmp;
    }

    private void drawDockPixelSnow(Canvas c, RectF r, float radius, float alphaMul) {
        int px = Math.max(2, Math.round(2.5f * density));
        int snowWhite = (Math.round(245 * alphaMul) << 24) | 0x00FFFFFF;
        int snowShadow = (Math.round(210 * alphaMul) << 24) | 0x00CBE8FF;

        // Пиксельные сугробы только по краям панели дока, без снега в центре и с плавными краями
        float insetTop = Math.max(radius * 0.92f, 20f * density);
        float topLeft = r.left + insetTop;
        float topRight = r.right - insetTop;
        int cols = Math.max(1, Math.round((topRight - topLeft) / px));
        int baseTopY = Math.round(r.top);

        // Ширина одного бокового сугроба (~16% от ширины верхней кромки с каждой стороны)
        int sideCols = Math.max(8, Math.round(cols * 0.16f));
        for (int side = 0; side < 2; side++) {
            for (int k = 0; k < sideCols; k++) {
                int colIdx = (side == 0) ? k : (cols - 1 - k);
                if (colIdx < 0 || colIdx >= cols) continue;

                // Плавная огибающая от 0 на краях сугроба до 1 в его центре (без резких вертикальных обрывов)
                float t = (k + 0.5f) / (float) sideCols; // 0..1
                float arch = (float) Math.sin(t * Math.PI); // 0 -> 1 -> 0
                float ripple = 0.85f + 0.15f * (float) Math.sin(k * 0.85f + side * 1.4f);
                int pileH = Math.round(arch * ripple * 4.6f);
                if (pileH <= 0) continue;

                int x0 = Math.round(topLeft) + colIdx * px;
                // Основная белая шапка сугроба вверх от верхней кромки
                pixelSnowPaint.setColor(snowWhite);
                c.drawRect(x0, baseTopY - pileH * px, x0 + px, baseTopY, pixelSnowPaint);

                // Нижняя ледяная тень: на самых крайних 1-блоковых ступеньках делаем её тоньше, чтобы край сходил на нет
                int shadowH = (pileH == 1) ? Math.max(1, px / 2) : px;
                pixelSnowPaint.setColor(snowShadow);
                c.drawRect(x0, baseTopY, x0 + px, baseTopY + shadowH, pixelSnowPaint);
            }
        }

        // Небольшой аккуратный пиксельный сугроб под центральной ёлкой с плавными краями
        int treePx = Math.max(3, Math.round(4.3f * density));
        int tRows = TREE_SPRITE.length;
        int tCols = TREE_SPRITE[0].length;
        int underCols = 11;
        int underStartX = Math.round(r.centerX() - (underCols * px) / 2f);
        for (int uk = 0; uk < underCols; uk++) {
            float ut = (uk + 0.5f) / (float) underCols;
            float uArch = (float) Math.sin(ut * Math.PI);
            int uH = Math.round(uArch * 2.6f);
            if (uH <= 0) continue;
            int ux0 = underStartX + uk * px;
            pixelSnowPaint.setColor(snowWhite);
            c.drawRect(ux0, baseTopY - uH * px, ux0 + px, baseTopY, pixelSnowPaint);
            int uShadowH = (uH == 1) ? Math.max(1, px / 2) : px;
            pixelSnowPaint.setColor(snowShadow);
            c.drawRect(ux0, baseTopY, ux0 + px, baseTopY + uShadowH, pixelSnowPaint);
        }

        // Пиксельная новогодняя ёлка (кэшированная в Bitmap) по центру верхнего края панели дока
        int aInt = Math.round(255 * alphaMul);
        int treeStartX = Math.round(r.centerX() - (tCols * treePx) / 2f);
        int treeStartY = baseTopY - (tRows - 1) * treePx;
        lastTreeTopX = r.centerX();
        lastTreeTopY = treeStartY + treePx;
        android.graphics.Bitmap treeBmp = getOrBuildTreeBitmap(treePx);
        pixelSnowPaint.setAlpha(aInt);
        c.drawBitmap(treeBmp, treeStartX, treeStartY, pixelSnowPaint);
        pixelSnowPaint.setAlpha(255);
    }

    @Override
    public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (!bandVisible) return;
        boolean any = false;
        int cardWidth = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(child);
            if (pos < 0 || (!bandAll && pos >= dockSize)) continue;
            RecyclerView.ViewHolder vh = parent.getChildViewHolder(child);
            View card = vh instanceof AppAdapter.Holder ? ((AppAdapter.Holder) vh).card : child.findViewById(R.id.card);
            if (card == null) continue;
            float l = child.getLeft() + card.getLeft();
            float t = child.getTop() + card.getTop() + child.getTranslationY();
            float r = l + card.getWidth();
            float b = t + card.getHeight();
            cardWidth = card.getWidth();
            if (!any) {
                rect.set(l, t, r, b);
                any = true;
            } else {
                rect.union(l, t, r, b);
            }
        }
        if (!any) return;
        float pad = 14 * density;
        // The band can only draw inside the grid, and the first and last dock tiles sit 12dp in from its
        // edges: a full 14dp at the sides sliced the rounded ends flat (#454). Keep the sides, with the
        // 1dp edge line, inside the grid; the top and bottom have room.
        // 22dp at the sides (the grid's 10dp padding makes room): a focused first or last tile grows about 7dp
        // outwards and still keeps about the band's top margin from its rounded end.
        float sidePad = 22 * density;
        float side = Math.max(0f, Math.min(sidePad, Math.min(rect.left, parent.getWidth() - rect.right) - density));
        float radius = AppAdapter.cornerRadius(cardWidth, density);
        if (evenPadding) {
            // The same padding on all four sides, so the band's corners are concentric with the tiles' everywhere.
            int inner = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
            // A single row's tiles can run off the screen, so only its top limits the padding; its ends are clamped below.
            float room = (singleRow ? rect.top : Math.min(rect.top, Math.min(rect.left, parent.getWidth() - rect.right))) - density;
            float even = evenPaddingPx(inner, dockSize, cardWidth, room);
            rect.inset(-even, -even);
            radius = radiusPx(radius, even);
        } else {
            // dock_even_padding off: the band as before, with its fixed 26 dp corners.
            rect.inset(singleRow ? -sidePad : -side, -pad);
            radius = 26 * density;
        }
        if (singleRow) {
            // Tiles past the screen's edge: the band stops at the grid's edge with its rounded end instead of being
            // sliced square there.
            rect.left = Math.max(rect.left, density);
            rect.right = Math.min(rect.right, parent.getWidth() - density);
        }
        rect.bottom += namesRoom;
        if (lightGlass && (rect.top != shaderTop || rect.bottom != shaderBottom)) {
            // The pills' glass (pill_bg: white, 18% fading to 8%), a little fainter over this much larger area.
            band.setShader(new LinearGradient(0, rect.top, 0, rect.bottom, 0x24FFFFFF, 0x0DFFFFFF,
                    Shader.TileMode.CLAMP));
            shaderTop = rect.top;
            shaderBottom = rect.bottom;
        }
        int scrollOffset = Math.max(0, parent.computeVerticalScrollOffset());
        float dockFadeDistance = 120f * density;
        float dockAlpha = 1f - Math.min(1f, Math.max(0f, scrollOffset / dockFadeDistance));
        if (dockAlpha <= 0.01f) return;

        int prevBandAlpha = band.getAlpha();
        int prevEdgeAlpha = edge.getAlpha();
        band.setAlpha(Math.round(prevBandAlpha * dockAlpha));
        edge.setAlpha(Math.round(prevEdgeAlpha * dockAlpha));
        c.drawRoundRect(rect, radius, radius, band);
        c.drawRoundRect(rect, radius, radius, edge);
        if (holidaySnow) {
            drawDockPixelSnow(c, rect, radius, dockAlpha);
        }
        if (!singleRow && state.getItemCount() > dockSize && parent.canScrollVertically(1)) {
            float phase = (android.os.SystemClock.uptimeMillis() % 1600L) / 1600f;
            float bobOffset = (float) Math.sin(phase * Math.PI * 2.0) * 3.5f * density;
            float cx = rect.centerX();
            float topY = rect.bottom + 18f * density + Math.max(0f, bobOffset);
            float halfW = 7f * density;
            float hArrow = 4.5f * density;
            arrowPath.reset();
            arrowPath.moveTo(cx - halfW, topY);
            arrowPath.lineTo(cx, topY + hArrow);
            arrowPath.lineTo(cx + halfW, topY);
            int prevArrowAlpha = arrowPaint.getAlpha();
            float pulse = 0.72f + 0.28f * (float) (0.5 + 0.5 * Math.sin(phase * Math.PI * 2.0));
            arrowPaint.setAlpha(Math.round(prevArrowAlpha * dockAlpha * pulse));
            c.drawPath(arrowPath, arrowPaint);
            arrowPaint.setAlpha(prevArrowAlpha);
            parent.postInvalidateDelayed(48L);
        }
        band.setAlpha(prevBandAlpha);
        edge.setAlpha(prevEdgeAlpha);
    }
}
