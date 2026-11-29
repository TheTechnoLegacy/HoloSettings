package com.techno.settings;

import android.app.Activity;
import android.app.ActionBar;
import android.app.Application;
import android.os.Bundle;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Date;

/** Writes uncaught exceptions to Android/data/com.techno.settings/files/crash.log */
public class App extends Application {
    /** Appends a handled problem (e.g. from the widget) to the same crash.log the viewer shows. */
    static void log(android.content.Context c, String where, Throwable e) {
        try {
            File f = new File(c.getExternalFilesDir(null), "crash.log");
            PrintWriter w = new PrintWriter(new FileWriter(f, true));
            w.println("---- " + new Date() + " (handled, " + where + ")");
            e.printStackTrace(w);
            w.close();
        } catch (Throwable ignored) { }
    }

    @Override public void onCreate() {
        super.onCreate();
        // The action bar icon follows the 4.3 / 4.4 theme switch (4.3 sliders icon, 4.4 gear icon).
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(Activity a) {
                ActionBar ab = a.getActionBar();
                if (ab != null) ab.setIcon(Larp.actionBarIcon(a));
            }
            @Override public void onActivityCreated(Activity a, Bundle b) { }
            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    File f = new File(getExternalFilesDir(null), "crash.log");
                    PrintWriter w = new PrintWriter(new FileWriter(f, true));
                    w.println("---- " + new Date());
                    e.printStackTrace(w);
                    w.close();
                } catch (Throwable ignored) { }
                if (old != null) old.uncaughtException(t, e);
            }
        });
    }
}
