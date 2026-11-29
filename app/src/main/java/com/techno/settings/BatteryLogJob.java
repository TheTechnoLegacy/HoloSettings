package com.techno.settings;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class BatteryLogJob extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        BatteryLog.record(this);
        return false;
    }
    @Override public boolean onStopJob(JobParameters params) { return false; }
}
