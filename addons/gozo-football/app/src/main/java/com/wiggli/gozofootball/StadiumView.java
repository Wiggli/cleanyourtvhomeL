package com.wiggli.gozofootball;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;

final class StadiumView extends FrameLayout {
    private final View lights;
    private final ObjectAnimator sweep;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

    StadiumView(Context context) {
        super(context);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff102944, 0xff08192e, 0xff041421}));
        lights = new View(context);
        addView(lights, new LayoutParams(-1, -1));
        sweep = ObjectAnimator.ofFloat(lights, View.TRANSLATION_X, 0, 1);
        sweep.setDuration(24000);
        sweep.setRepeatMode(ObjectAnimator.REVERSE);
        sweep.setRepeatCount(ObjectAnimator.INFINITE);
    }

    void motion(boolean enabled) {
        sweep.cancel();
        if (enabled && android.animation.ValueAnimator.areAnimatorsEnabled()) sweep.start();
        else lights.setTranslationX(0);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        sweep.setFloatValues(-w*.26f,w*.26f);
        GradientDrawable glow = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x433bb9ff,0x003bb9ff});
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientRadius(w*.34f);
        glow.setGradientCenter(.5f,.69f);
        lights.setBackground(glow);
    }

    private final java.util.Random crowd = new java.util.Random();

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.save();
        c.scale(getWidth()/960f,getHeight()/540f);
        pen.setStyle(Paint.Style.FILL);
        for (int side = 100; side <= 860; side += 760) {
            pen.setColor(0x54a6dfff);
            for (int j = 0; j < 20; j++) c.drawCircle(side-27+(j%10)*6,343+j/10*6,1.8f,pen);
        }
        crowd.setSeed(42);
        for (int i = 0; i < 1450; i++) {
            float x = crowd.nextFloat()*960;
            pen.setColor(i%9 == 0 ? 0x54aadfff : 0x283270a2);
            c.drawCircle(x, 375+crowd.nextFloat()*68-55*(x/480-1)*(x/480-1),.85f,pen);
        }
        pen.setColor(0x65104748);
        c.drawRect(0,444,960,540,pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setColor(0x3559aeb1);
        c.drawLine(0,453,960,453,pen);
        c.drawLine(480,453,480,540,pen);
        c.drawOval(378,471,582,514,pen);
        c.restore();
    }
}
