package com.clockiscool.standalone.settings;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

final class Perm {
    /** Registers a broadcast receiver safely across Android 6–16 (targetSdk 34+). */
    static Intent register(Context c, BroadcastReceiver rx, IntentFilter f) {
        if (Build.VERSION.SDK_INT >= 33) {
            return c.registerReceiver(rx, f, Context.RECEIVER_EXPORTED);
        }
        return c.registerReceiver(rx, f);
    }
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
