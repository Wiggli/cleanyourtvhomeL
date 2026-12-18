package io.github.sumyabazar1.weather;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** A coastal sky drawn behind the forecast. All coordinates use a 960 by 540 TV canvas. */
public final class WeatherSky extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path coast = new Path();
    private final Shader shade = new LinearGradient(0, 0, 450, 0,
            0x9e031326, 0x1003172a, Shader.TileMode.CLAMP);
    private final Shader water = new LinearGradient(0, 275, 0, 540,
            0xff173952, 0xff031120, Shader.TileMode.CLAMP);
    private final Shader mist = new RadialGradient(0, 0, 1, 0x55c5d8eb, 0x00adc9e8, Shader.TileMode.CLAMP);
    private Shader sky, glow;
    private boolean running, day;
    private int code;
    private float altitude;

    public WeatherSky(Context context, AttributeSet attrs) {
        super(context, attrs);
        coast.moveTo(238, 284);
        coast.lineTo(284, 278);
        coast.lineTo(306, 269);
        coast.lineTo(338, 268);
        coast.lineTo(369, 258);
        coast.lineTo(392, 259);
        coast.lineTo(431, 249);
        coast.lineTo(470, 246);
        coast.lineTo(530, 224);
        coast.lineTo(550, 287);
        coast.close();
    }

    void setRunning(boolean enabled) {
        running = enabled;
        if (enabled) invalidate();
    }

    void show(int weather, boolean sunlight, int hour) {
        code = weather;
        day = sunlight;
        boolean twilight = day && (hour < 8 || hour >= 17);
        altitude = day ? 63 + Math.abs(12 - hour) * 15 : 88;
        int top = day ? 0xff0d5799 : 0xff06122e;
        int horizon = day ? 0xff7cc9eb : 0xff36527c;
        if (twilight) {
            top = 0xff474577;
            horizon = 0xffe98d67;
        }
        if (code >= 3) {
            top = day ? 0xff244d70 : 0xff08162f;
            horizon = day ? 0xff80a1b5 : 0xff32496b;
        }
        if (code >= 95) horizon = day ? 0xff736b92 : 0xff302a51;
        sky = new LinearGradient(0, 0, 0, 282, top, horizon, Shader.TileMode.CLAMP);
        glow = new RadialGradient(376, altitude, 112, day ? 0xaffff0a9 : 0x998dbcff,
                0x00c5e0ff, Shader.TileMode.CLAMP);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (sky == null) return;
        canvas.save();
        canvas.scale(getWidth() / 960f, getHeight() / 540f);
        boolean animate = running && isShown() && ValueAnimator.areAnimatorsEnabled();
        float seconds = (SystemClock.uptimeMillis() % 3600000L) / 1000f;
        paintLayer(canvas, sky, 0, 280);
        if (!day && code <= 3) {
            brush.setColor(code == 3 ? 0x50cde6ff : 0xb0deefff);
            for (int i = 0; i < 80; i++) {
                canvas.drawCircle(i * 181 % 960, i * i * 7 % 213, i % 4 == 0 ? 1f : .55f, brush);
            }
        }
        if (code <= 3) {
            paintLayer(canvas, glow, 0, 274);
            brush.setColor(day ? 0xffffe796 : 0xffddecff);
            canvas.drawCircle(376, altitude, day ? 27 : 21, brush);
        }
        if (code > 0) {
            int layers = code < 3 ? 5 : 18;
            for (int i = 0; i < layers; i++) {
                canvas.save();
                canvas.translate((seconds * (2 + i % 4) + i * 287) % 1610 - 325, 45 + i * 57 % 181);
                canvas.scale(134 + i * 31 % 165, code == 45 || code == 48 ? 52 : 15 + i * 19 % 28);
                brush.setShader(mist);
                canvas.drawCircle(0, 0, 1, brush);
                brush.setShader(null);
                canvas.restore();
            }
        }
        paintLayer(canvas, water, 275, 540);
        brush.setColor(0x55a5d9fa);
        for (int i = 0; i < 33; i++) {
            float x = 340 + (i * 43 % 74) + 10 * (float) Math.sin(seconds + i);
            float y = 277 + i * 2.8f;
            canvas.drawRect(x, y, x + 3 + i % 16, y + .8f, brush);
        }
        brush.setColor(0xff102338);
        canvas.drawPath(coast, brush);
        for (int i = 0; i < 19; i++) {
            int x = 338 + i * 8, y = 256 - i * 7 % 12 - i;
            brush.setColor(0xff13293e);
            canvas.drawRect(x, y, x + 9, 271, brush);
            if (!day && i % 3 != 1) {
                brush.setColor(0xffffce87);
                canvas.drawRect(x + 2, y + 3, x + 4, y + 5, brush);
            }
        }
        brush.setColor(0xff102338);
        canvas.drawRect(405, 224, 429, 249, brush);
        canvas.drawArc(405, 213, 429, 237, 180, 180, true, brush);
        canvas.drawRect(416, 208, 418, 216, brush);
        boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        if (code >= 51) {
            brush.setColor(snow ? 0x99ffffff : 0x558ddafa);
            brush.setStrokeWidth(1);
            for (int i = 0; i < 110; i++) {
                float y = (i * 131 + seconds * (snow ? 24 : 190)) % 560;
                float x = (i * 239 % 1050) - y * .14f;
                if (snow) canvas.drawCircle(x, y, 1.6f, brush);
                else canvas.drawLine(x, y, x - 2, y + 13, brush);
            }
        }
        paintLayer(canvas, shade, 0, 540);
        canvas.restore();
        if (animate) postInvalidateDelayed(code >= 51 ? 65 : 125);
    }

    private void paintLayer(Canvas canvas, Shader layer, int top, int bottom) {
        brush.setShader(layer);
        brush.setAlpha(255);
        canvas.drawRect(0, top, 960, bottom, brush);
        brush.setShader(null);
    }
}
