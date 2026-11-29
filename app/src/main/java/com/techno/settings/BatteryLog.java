package com.techno.settings;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Small battery history (time, level %, plugged) kept in SharedPreferences. Android gives normal apps no history, so we sample it ourselves. */
final class BatteryLog {
    private BatteryLog() { }

    private static final long KEEP_MS = 3L * 24 * 3600 * 1000;
    private static final long MIN_GAP_MS = 30L * 60 * 1000;

    static synchronized void record(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return;
        long lvl = i.getIntExtra("level", 0) * 100L / Math.max(i.getIntExtra("scale", 100), 1);
        long plug = i.getIntExtra("plugged", 0);
        long now = System.currentTimeMillis();
        List<long[]> h = load(c);
        if (!h.isEmpty()) {
            long[] l = h.get(h.size() - 1);
            if (l[1] == lvl && l[2] == plug && now - l[0] < MIN_GAP_MS) return;
        }
        h.add(new long[]{now, lvl, plug});
        while (h.size() > 1000 || (h.size() > 1 && now - h.get(0)[0] > KEEP_MS)) h.remove(0);
        StringBuilder sb = new StringBuilder();
        for (long[] e : h) sb.append(e[0]).append(',').append(e[1]).append(',').append(e[2]).append(';');
        c.getSharedPreferences("batlog", Context.MODE_PRIVATE).edit().putString("h", sb.toString()).apply();
    }

    static synchronized List<long[]> load(Context c) {
        SharedPreferences sp = c.getSharedPreferences("batlog", Context.MODE_PRIVATE);
        List<long[]> out = new ArrayList<long[]>();
        for (String s : sp.getString("h", "").split(";")) {
            String[] p = s.split(",");
            if (p.length != 3) continue;
            try { out.add(new long[]{Long.parseLong(p[0]), Long.parseLong(p[1]), Long.parseLong(p[2])}); }
            catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /** Time the battery was last unplugged, or -1 if unknown / currently charging. */
    static long lastUnplug(List<long[]> h) {
        if (h.isEmpty() || h.get(h.size() - 1)[2] != 0) return -1;
        for (int i = h.size() - 1; i > 0; i--) if (h.get(i - 1)[2] != 0) return h.get(i)[0];
        return -1;
    }
}
