package com.wiggli.gozofootball;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class TeamCrests {
    private TeamCrests() {}

    static Bitmap load(int id) {
        HttpURLConnection connection = null;
        try {
            String url = id == -1
                    ? "https://static.wixstatic.com/media/a64b03_043d5e12cf3646f2b03be5e766e16845~mv2.png"
                    : id < 0 ? "https://a.espncdn.com/i/leaguelogos/soccer/500/" + (-id - 1) + ".png"
                    : "https://a.espncdn.com/i/teamlogos/soccer/500/" + id + ".png";
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(2500);
            connection.setReadTimeout(3000);
            if (connection.getResponseCode() != 200) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = id > 0 ? 1 : 4;
            try (InputStream body = connection.getInputStream()) {
                return BitmapFactory.decodeStream(body, null, options);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
