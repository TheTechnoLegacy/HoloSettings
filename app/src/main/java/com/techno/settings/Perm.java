package com.techno.settings;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

final class Perm {
    /** True if the user granted "Usage access" to this app. */
    static boolean usageGranted(Context c) {
        android.app.AppOpsManager ao = (android.app.AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ao.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName())
                == android.app.AppOpsManager.MODE_ALLOWED;
    }

    private Perm() { }

    /** True if the app may write system settings; otherwise opens the permission screen and returns false. */
    static boolean ensureWrite(Context c) {
        if (Settings.System.canWrite(c)) return true;
        Toast.makeText(c, "Allow \"Modify system settings\" for this app", Toast.LENGTH_LONG).show();
        c.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return false;
    }
}
