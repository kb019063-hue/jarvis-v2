package org.robolectric;

import android.content.Context;

/** Returns the stub Context so test sources typecheck off-device. */
public class RuntimeEnvironment {

    private static final Context APPLICATION = new Context();

    public static Context getApplication() {
        return APPLICATION;
    }
}
