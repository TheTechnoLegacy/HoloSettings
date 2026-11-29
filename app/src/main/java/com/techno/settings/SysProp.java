package com.techno.settings;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

/** Reads Android system properties and the SELinux mode. android.os.SystemProperties is hidden, so try it first, then `getprop`. */
final class SysProp {
    private SysProp() { }

    static String get(String key, String def) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            Method m = c.getMethod("get", String.class, String.class);
            String v = (String) m.invoke(null, key, def);
            if (v != null && v.length() > 0) return v;
        } catch (Throwable ignored) { }
        String v = run("getprop", key);
        return v == null || v.length() == 0 ? def : v;
    }

    /** "Enforcing", "Permissive", "Disabled", or null if it can't be read. */
    static String selinuxMode() {
        String v = run("getenforce", null);
        return v == null || v.length() == 0 ? null : v;
    }

    private static String run(String cmd, String arg) {
        try {
            Process p = arg == null ? new ProcessBuilder(cmd).redirectErrorStream(true).start()
                    : new ProcessBuilder(cmd, arg).redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()), 256);
            String line = r.readLine();
            r.close();
            return line == null ? null : line.trim();
        } catch (Throwable e) { return null; }
    }
}
