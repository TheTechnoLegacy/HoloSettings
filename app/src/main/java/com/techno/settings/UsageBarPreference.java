package com.techno.settings;

import android.content.Context;
import android.preference.Preference;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Percentage bar inside a preference. Ported from AOSP 4.4 UsageBarPreference. */
public class UsageBarPreference extends Preference {
    private PercentageBarChart mChart = null;
    private final List<PercentageBarChart.Entry> mEntries = new ArrayList<PercentageBarChart.Entry>();

    public UsageBarPreference(Context context) {
        super(context);
        setLayoutResource(R.layout.preference_memoryusage);
        setSelectable(false);
    }

    public void addEntry(int order, float percentage, int color) {
        mEntries.add(PercentageBarChart.createEntry(order, percentage, color));
        Collections.sort(mEntries);
    }

    @Override protected void onBindView(View view) {
        super.onBindView(view);
        mChart = (PercentageBarChart) view.findViewById(R.id.percentage_bar_chart);
        mChart.setEntries(mEntries);
    }

    public void commit() { if (mChart != null) mChart.invalidate(); }
    public void clear() { mEntries.clear(); }
}
