package com.techno.settings;

import android.content.Context;
import android.preference.Preference;
import android.view.View;

public class BatteryChartPreference extends Preference {
    public BatteryChartPreference(Context c) {
        super(c);
        setLayoutResource(R.layout.pref_battery_chart);
        setSelectable(false);
    }

    public void notifyChanged2() { notifyChanged(); }

    @Override protected void onBindView(View v) {
        super.onBindView(v);
        ((BatteryChartView) v.findViewById(R.id.chart)).setData(BatteryLog.load(getContext()));
    }
}
