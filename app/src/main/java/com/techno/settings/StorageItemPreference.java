package com.techno.settings;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.preference.Preference;

/** A row with a colored square matching its slice of the usage bar. Ported from AOSP 4.4 StorageItemPreference. */
public class StorageItemPreference extends Preference {
    public final int color;

    public StorageItemPreference(Context context, CharSequence title, int colorRes) {
        super(context);
        final Resources res = context.getResources();
        if (colorRes != 0) {
            color = res.getColor(colorRes);
            int w = res.getDimensionPixelSize(R.dimen.device_memory_usage_button_width);
            int h = res.getDimensionPixelSize(R.dimen.device_memory_usage_button_height);
            ShapeDrawable shape = new ShapeDrawable(new RectShape());
            shape.setIntrinsicWidth(w);
            shape.setIntrinsicHeight(h);
            shape.getPaint().setColor(color);
            setIcon(shape);
        } else {
            color = 0;
        }
        setTitle(title);
        setSummary("Calculating\u2026");
    }
}
