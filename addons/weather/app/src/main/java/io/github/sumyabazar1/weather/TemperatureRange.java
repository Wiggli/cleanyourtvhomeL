package io.github.sumyabazar1.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** All days share one scale, independent of the displayed unit. */
public final class TemperatureRange extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float start, end;
    private LinearGradient colours;

    public TemperatureRange(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void bind(Forecast.Day day, double low, double high) {
        start = high > low ? (float) ((day.minC - low) / (high - low)) : .5f;
        end = high > low ? (float) ((day.maxC - low) / (high - low)) : .5f;
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        colours = width == 0 ? null : new LinearGradient(0, 0, width, 0,
                0xff66cbff, 0xffffce76, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        float h = getHeight(), w = getWidth();
        paint.setShader(null);
        paint.setColor(0x33ffffff);
        canvas.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        paint.setAlpha(255);
        paint.setShader(colours);
        canvas.drawRoundRect(start * (w - h), 0, end * (w - h) + h, h, h / 2, h / 2, paint);
    }
}
