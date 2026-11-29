package com.techno.settings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.format.DateFormat;
import android.util.AttributeSet;
import android.view.View;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Battery level over time (blue line), with a green strip while plugged in. */
public class BatteryChartView extends View {
    private List<long[]> pts = new ArrayList<long[]>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(), charge = new Paint(), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public BatteryChartView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        line.setColor(0xFF33B5E5); line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(2 * d);
        grid.setColor(0x33FFFFFF); grid.setStrokeWidth(1);
        charge.setColor(0xFF99CC00);
        text.setColor(0xFFAAAAAA); text.setTextSize(11 * d);
    }

    public void setData(List<long[]> p) { pts = p; invalidate(); }

    @Override protected void onDraw(Canvas cv) {
        float left = 40 * d, right = 8 * d, top = 8 * d, bottom = 22 * d;
        float w = getWidth() - left - right, h = getHeight() - top - bottom;
        for (int pct = 0; pct <= 100; pct += 50) {
            float y = top + h * (100 - pct) / 100f;
            cv.drawLine(left, y, left + w, y, grid);
            cv.drawText(pct + "%", 4 * d, y + 4 * d, text);
        }
        if (pts.size() < 2) {
            cv.drawText("Collecting battery history\u2026", left + 8 * d, top + h / 2, text);
            return;
        }
        long t0 = pts.get(0)[0], now = System.currentTimeMillis();
        float span = Math.max(now - t0, 3600000L);
        Path path = new Path();
        for (int i = 0; i < pts.size(); i++) {
            long[] p = pts.get(i);
            float x = left + w * (p[0] - t0) / span, y = top + h * (100 - p[1]) / 100f;
            long end = i + 1 < pts.size() ? pts.get(i + 1)[0] : now;
            if (p[2] != 0) cv.drawRect(x, top + h - 5 * d, left + w * (end - t0) / span, top + h, charge);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        long[] last = pts.get(pts.size() - 1);
        path.lineTo(left + w * (now - t0) / span, top + h * (100 - last[1]) / 100f);
        cv.drawPath(path, line);
        java.text.DateFormat tf = DateFormat.getTimeFormat(getContext());
        cv.drawText(tf.format(new Date(t0)), left, getHeight() - 4 * d, text);
        String n = tf.format(new Date(now));
        cv.drawText(n, left + w - text.measureText(n), getHeight() - 4 * d, text);
    }
}
