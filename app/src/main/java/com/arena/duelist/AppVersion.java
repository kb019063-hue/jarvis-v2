package com.arena.duelist;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

/** Installed APK metadata, independent of the debug application-id suffix. */
final class AppVersion {
    private AppVersion() { }

    private static PackageInfo info(Context context) {
        if (context == null) return null;
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return null;
        }
    }

    static String name(Context context) {
        PackageInfo info = info(context);
        return info == null || info.versionName == null || info.versionName.isEmpty()
                ? "unknown" : info.versionName;
    }

    @SuppressWarnings("deprecation")
    static int code(Context context) {
        PackageInfo info = info(context);
        return info == null ? 0 : info.versionCode;
    }
}
