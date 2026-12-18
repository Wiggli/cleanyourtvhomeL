package com.wiggli.gozofootball;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;

final class StadiumView extends FrameLayout {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final View lights;
    private final ObjectAnimator sweep;
    private final java.util.Random random = new java.util.Random();
    private final java.util.WeakHashMap<Bitmap, Integer> colours = new java.util.WeakHashMap<>();
    private Bitmap home, away;
    private boolean details;
    private final RectF target = new RectF();
    private final RectF homeZone = new RectF(343, 10, 455, 122);
    private final RectF awayZone = new RectF(462, 10, 574, 122);

    void headerSpace(float start, float end, float height) {
        float size = Math.min(height - 8, (end - start - 20) / 2);
        if (size <= 0) return;
        float mid = (start + end)/2;
        float y = (height-size)/2;
        homeZone.set(mid-5-size, y, mid-5, y+size);
        awayZone.set(mid+5, y, mid+5+size, y+size);
        invalidate();
    }

    void details(boolean active) {
        details = active;
        invalidate();
    }

    private void drawBadge(Canvas canvas, Bitmap bitmap, RectF zone) {
        if (bitmap == null) return;
        float scale = Math.min(zone.width() / bitmap.getWidth(), zone.height() / bitmap.getHeight());
        float w = bitmap.getWidth() * scale / 2f, h = bitmap.getHeight() * scale / 2f;
        target.set(zone.centerX()-w, zone.centerY()-h, zone.centerX()+w, zone.centerY()+h);
        canvas.drawBitmap(bitmap, null, target, p);
    }
    private int left = 0xff1879b6, right = 0xff4b67c5;

    StadiumView(Context context) {
        super(context);
        setWillNotDraw(false);
        lights = new View(context);
        addView(lights, new LayoutParams(-1,-1));
        sweep = ObjectAnimator.ofFloat(lights, View.TRANSLATION_X, 0, 1);
        sweep.setDuration(14500);
        sweep.setRepeatMode(ObjectAnimator.REVERSE);
        sweep.setRepeatCount(ObjectAnimator.INFINITE);
    }

    void motion(boolean enabled) {
        sweep.cancel();
        if (enabled && ValueAnimator.areAnimatorsEnabled()) sweep.start();
        else lights.setTranslationX(0);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        sweep.setFloatValues(-w*.39f,w*.39f);
        GradientDrawable glow = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x26afeeff,0x00afeeff});
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientRadius(w*.33f);
        glow.setGradientCenter(.5f,.66f);
        lights.setBackground(glow);
    }

    private int colour(Bitmap badge, int fallback) {
        if (badge == null) return fallback;
        Integer hit = colours.get(badge);
        if (hit != null) return hit;
        float[] hsv = new float[3];
        int[] votes = new int[24];
        int best = 0;
        for (int y=0;y<badge.getHeight();y+=Math.max(4,badge.getHeight()/36)) for (int x=0;x<badge.getWidth();x+=Math.max(4,badge.getWidth()/36)) {
            int pixel = badge.getPixel(x,y);
            if (Color.alpha(pixel)<180) continue;
            Color.colorToHSV(pixel,hsv);
            if (hsv[1]<.35f || hsv[2]<.22f) continue;
            int bin = Math.round(hsv[0]/15)%24;
            votes[bin] += Math.round(100*hsv[1]*hsv[2]);
            if (votes[bin]>votes[best]) best=bin;
        }
        int result = votes[best]==0 ? fallback : Color.HSVToColor(new float[]{best*15,.88f,.95f});
        colours.put(badge,result);
        return result;
    }

    int tint(boolean first) {
        int colour = first ? left : right;
        return Color.rgb(8 + Color.red(colour)/3, 18 + Color.green(colour)/3, 32 + Color.blue(colour)/3);
    }

    void teams(Bitmap first, Bitmap second) {
        if (home==first && away==second) return;
        home=first;
        away=second;
        left=colour(first,0xff1879b6);
        right=colour(second,first==null ? 0xff4b67c5 : left);
        invalidate();
    }

    private void wash(Canvas c, float x, float y, float radius, int colour, int alpha) {
        p.setShader(new RadialGradient(x,y,radius,(colour&0xffffff)|(alpha<<24),
                colour&0xffffff,Shader.TileMode.CLAMP));
        c.drawRect(0,0,960,540,p);
        p.setShader(null);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.save();
        c.scale(getWidth()/960f,getHeight()/540f);
        c.drawColor(0xff050d1c);
        p.setStyle(Paint.Style.FILL);
        wash(c,65,20,620,left,113);
        wash(c,905,96,545,right,112);
        if (!details) {
            p.setAlpha(168);
            if (away == null) c.translate((awayZone.centerX()-homeZone.centerX())/2,0);
            drawBadge(c, home, homeZone);
            if (away == null) c.translate((homeZone.centerX()-awayZone.centerX())/2,0);
            drawBadge(c, away, awayZone);
            p.setAlpha(255);
        }
        random.setSeed(512);
        for (int tier=0;tier<3;tier++) {
            for (int x=0;x<960;x+=4) {
                float dx=(x-480)/480f;
                float y=342+tier*39-(100-tier*30)*dx*dx;
                p.setColor(0x9a101d30);
                c.drawRect(x,y,x+4,470,p);
                p.setColor(0x665d7997);
                c.drawRect(x,y,x+4,y+1,p);
                if (x%64<8) continue;
                for (int r=0;r<7;r++) {
                    p.setColor(random.nextInt(18)==0 ? 0x86d6efff : x<480 ? left : right);
                    p.setAlpha(24+random.nextInt(82));
                    c.drawCircle(x+random.nextInt(4),y+6+r*4,1,p);
                }
            }
        }
        for (int x : new int[]{42,918}) {
            wash(c,x,245,145,0xfface4ff,75);
            p.setColor(0x779fcae0);
            c.drawRect(x-2,247,x+2,300,p);
            p.setColor(0x99deefff);
            for (int n=0;n<24;n++) c.drawCircle(x-21+n%8*6,232+n/8*5,1.65f,p);
        }
        p.setShader(new LinearGradient(0,458,0,540,0xff11483e,0xff061d24,Shader.TileMode.CLAMP));
        c.drawRect(0,458,960,540,p);
        p.setShader(null);
        p.setColor(0x1256b798);
        for (int y=459;y<540;y+=(y-450)/3+4) c.drawRect(0,y,960,y+(y-450)/6,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.3f);
        p.setColor(0x357eddb9);
        c.drawLine(0,468,960,468,p);
        c.drawLine(480,468,480,540,p);
        c.drawOval(378,484,582,529,p);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,170,0,540,new int[]{0x00040e1e,0x99040e1e,0x75040e1e},
                new float[]{0f,.26f,1f},Shader.TileMode.CLAMP));
        c.drawRect(0,170,960,540,p);
        p.setShader(null);
        c.restore();
    }
}
