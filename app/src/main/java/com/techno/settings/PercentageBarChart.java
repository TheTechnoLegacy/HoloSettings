package com.techno.settings;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import java.util.Collection;

/** Horizontal bar with colored slices. Ported from AOSP 4.4 PercentageBarChart. */
public class PercentageBarChart extends View {
    private final Paint mEmptyPaint = new Paint();
    private Collection<Entry> mEntries;
    private int mMinTickWidth = 1;

    public static class Entry implements Comparable<Entry> {
        public final int order;
        public final float percentage;
        public final Paint paint;
        protected Entry(int order, float percentage, Paint paint) {
            this.order = order; this.percentage = percentage; this.paint = paint;
        }
        @Override public int compareTo(Entry another) { return order - another.order; }
    }

    public PercentageBarChart(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.PercentageBarChart);
        mMinTickWidth = a.getDimensionPixelSize(R.styleable.PercentageBarChart_minTickWidth, 1);
        int emptyColor = a.getColor(R.styleable.PercentageBarChart_emptyColor, Color.BLACK);
        a.recycle();
        mEmptyPaint.setColor(emptyColor);
        mEmptyPaint.setStyle(Paint.Style.FILL);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final int left = getPaddingLeft();
        final int right = getWidth() - getPaddingRight();
        final int top = getPaddingTop();
        final int bottom = getHeight() - getPaddingBottom();
        final int width = right - left;
        float lastX = left;
        if (mEntries != null) {
            for (final Entry e : mEntries) {
                final float entryWidth = e.percentage == 0.0f ? 0.0f : Math.max(mMinTickWidth, width * e.percentage);
                final float nextX = lastX + entryWidth;
                if (nextX > right) {
                    canvas.drawRect(lastX, top, right, bottom, e.paint);
                    return;
                }
                canvas.drawRect(lastX, top, nextX, bottom, e.paint);
                lastX = nextX;
            }
        }
        canvas.drawRect(lastX, top, right, bottom, mEmptyPaint);
    }

    @Override public void setBackgroundColor(int color) { mEmptyPaint.setColor(color); }

    public static Entry createEntry(int order, float percentage, int color) {
        final Paint p = new Paint();
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        return new Entry(order, percentage, p);
    }

    public void setEntries(Collection<Entry> entries) { mEntries = entries; }
}
