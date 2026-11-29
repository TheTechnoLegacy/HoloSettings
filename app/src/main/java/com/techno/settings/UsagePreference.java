package com.techno.settings;

import android.content.Context;
import android.preference.Preference;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

/** App row with a percentage bar, in the layout of AOSP PowerGaugePreference. */
public class UsagePreference extends Preference {
    private int barPercent, totalPercent;

    public UsagePreference(Context c) {
        super(c);
        setLayoutResource(R.layout.row_power_gauge);
    }

    public void setPercent(double ofMax, double ofTotal) {
        barPercent = (int) Math.round(ofMax);
        totalPercent = (int) Math.round(ofTotal);
    }

    @Override protected void onBindView(View v) {
        super.onBindView(v);
        ((ProgressBar) v.findViewById(R.id.bar)).setProgress(barPercent);
        ((TextView) v.findViewById(R.id.pct)).setText(totalPercent + "%");
    }
}
