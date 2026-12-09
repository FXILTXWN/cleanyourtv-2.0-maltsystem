package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Smoothly dissolves rows right at the top edge as they scroll upward.
 */
final class TopFade extends RecyclerView.ItemDecoration {

    private final float length;
    private final Paint paint = new Paint();
    private float shaderEnd = Float.NaN;

    private TopFade(float length) {
        this.length = length;
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    static void attach(RecyclerView grid, float length) {
        grid.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        grid.addItemDecoration(new TopFade(length));
    }

    static float height(int scrolled, float length) {
        return Math.max(0f, Math.min(length, scrolled * 1.35f));
    }

    @Override
    public void onDrawOver(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int scrolled = parent.computeVerticalScrollOffset();
        float fade = height(scrolled, length);
        if (fade <= 0f) return;

        if (fade != shaderEnd) {
            paint.setShader(new LinearGradient(
                    0f, 0f,
                    0f, fade,
                    new int[]{0xFF000000, 0xD9000000, 0x55000000, 0x00000000},
                    new float[]{0f, 0.25f, 0.65f, 1f},
                    Shader.TileMode.CLAMP
            ));
            shaderEnd = fade;
        }
        c.drawRect(-parent.getWidth() * 0.1f, -20f, parent.getWidth() * 1.1f, fade, paint);
    }
}
