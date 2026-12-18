package com.wiggli.gozofootball;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import static com.wiggli.gozofootball.MatchdayFeed.child;

final class PitchView extends View {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<List<Formation.Player>> lines;
    private final int kit;

    static PitchView create(Context context, JSONObject team) {
        JSONArray players = MatchdayFeed.array(team, "roster");
        List<Formation.Player> starters = new ArrayList<>();
        for (int j = 0; j < players.length(); j++) {
            JSONObject player = players.optJSONObject(j);
            if (player == null || !player.optBoolean("starter")) continue;
            JSONObject athlete = child(player, "athlete");
            String name = athlete.optString("lastName");
            if (name.isEmpty()) name = athlete.optString("shortName", athlete.optString("displayName"));
            if (name.isEmpty()) continue;
            starters.add(new Formation.Player(child(player, "position").optString("abbreviation"),
                    name, player.optString("jersey")));
        }
        List<List<Formation.Player>> rows = Formation.arrange(MatchdayFeed.object(team, "formation"), starters);
        if (rows.isEmpty()) return null;
        String colour = child(team, "uniform").optString("color");
        int kit = colour.matches("[0-9a-fA-F]{6}") ? Color.parseColor("#" + colour)
                : "home".equals(team.optString("homeAway")) ? 0xff2280da : 0xffaf2842;
        return new PitchView(context, rows, kit);
    }

    private PitchView(Context context, List<List<Formation.Player>> lines, int kit) {
        super(context);
        this.lines = lines;
        this.kit = kit;
        pen.setTypeface(Typeface.DEFAULT_BOLD);
        pen.setTextAlign(Paint.Align.CENTER);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), unit = getResources().getDisplayMetrics().density;
        pen.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 10; i++) {
            pen.setColor(i % 2 == 0 ? 0xff105547 : 0xff125f50);
            c.drawRect(0, i*h/10, w, (i+1)*h/10, pen);
        }
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1.3f*unit);
        pen.setColor(0x70d2ffef);
        float edge = 7*unit;
        c.drawRect(edge, edge, w-edge, h-edge, pen);
        c.drawLine(edge,h/2,w-edge,h/2,pen);
        c.drawCircle(w/2,h/2,h*.105f,pen);
        for (int i = 0; i < 2; i++) {
            c.save();
            if (i == 1) c.rotate(180,w/2,h/2);
            c.drawRect(w*.27f,edge,w*.73f,h*.18f,pen);
            c.drawRect(w*.39f,edge,w*.61f,h*.09f,pen);
            c.restore();
        }
        float r = Math.min(13*unit, h/lines.size()*.23f);
        for (int i = 0; i < lines.size(); i++) {
            List<Formation.Player> line = lines.get(i);
            float y = h-(i+.5f)*h/lines.size()-r*.57f;
            float cell = (w-2*edge)/line.size();
            for (int j = 0; j < line.size(); j++) {
                Formation.Player player = line.get(j);
                float x = edge+(j+.5f)*cell;
                pen.setStyle(Paint.Style.FILL);
                pen.setColor(0xffefffff);
                c.drawCircle(x,y,r+1.4f*unit,pen);
                pen.setColor(i == 0 ? 0xfffcd871 : kit);
                c.drawCircle(x,y,r,pen);
                pen.setColor(Color.luminance(pen.getColor()) > .32 ? 0xff061528 : 0xffffffff);
                pen.setTextSize(r);
                c.drawText(player.number,x,y+r*.36f,pen);
                pen.setTextSize(14*unit);
                float width = pen.measureText(player.name);
                if (width > cell-5*unit) pen.setTextSize(14*unit*(cell-5*unit)/width);
                float half = pen.measureText(player.name)/2+2*unit;
                pen.setColor(0xe6092827);
                c.drawRoundRect(x-half,y+r,x+half,y+r+18*unit,3*unit,3*unit,pen);
                pen.setColor(0xffffffff);
                c.drawText(player.name,x,y+r+13*unit,pen);
            }
        }
    }
}
