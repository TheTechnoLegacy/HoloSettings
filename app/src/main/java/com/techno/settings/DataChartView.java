package com.techno.settings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.format.Formatter;
import android.util.AttributeSet;
import android.view.View;

/** One bar per day of the billing cycle. */
public class DataChartView extends View {
    private long[] days = new long[0];
    private int color = 0xFF33B5E5;
    private final Paint bar = new Paint(), grid = new Paint(), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    public DataChartView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        grid.setColor(0x33FFFFFF);
        text.setColor(0xFFAAAAAA);
        text.setTextSize(11 * d);
    }

    public void setData(long[] perDay, int barColor) { days = perDay; color = barColor; invalidate(); }

    @Override protected void onDraw(Canvas cv) {
        float left = 56 * d, bottom = 18 * d, top = 6 * d;
        float w = getWidth() - left, h = getHeight() - top - bottom;
        long max = 1;
        for (long v : days) max = Math.max(max, v);
        cv.drawLine(left, top, left + w, top, grid);
        cv.drawLine(left, top + h / 2, left + w, top + h / 2, grid);
        cv.drawLine(left, top + h, left + w, top + h, grid);
        cv.drawText(Formatter.formatShortFileSize(getContext(), max), 2 * d, top + 10 * d, text);
        cv.drawText(Formatter.formatShortFileSize(getContext(), max / 2), 2 * d, top + h / 2 + 4 * d, text);
        if (days.length == 0) return;
        bar.setColor(color);
        float bw = w / days.length;
        for (int i = 0; i < days.length; i++) {
            float bh = h * days[i] / max;
            cv.drawRect(left + i * bw + 1, top + h - bh, left + (i + 1) * bw - 1, top + h, bar);
        }
        cv.drawText("1", left, getHeight() - 3 * d, text);
        String n = String.valueOf(days.length);
        cv.drawText(n, left + w - text.measureText(n), getHeight() - 3 * d, text);
    }
}
