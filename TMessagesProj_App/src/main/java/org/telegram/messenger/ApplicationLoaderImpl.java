package org.telegram.messenger;

import org.telegram.messenger.regular.BuildConfig;

public class ApplicationLoaderImpl extends ApplicationLoader {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        try { org.telegram.messenger.liquidgram.LgCrashGuard.init(this); } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        org.telegram.messenger.liquidgram.LgCrashGuard.mark("ApplicationLoader.onCreate start");
        super.onCreate();
        org.telegram.messenger.liquidgram.LgCrashGuard.mark("ApplicationLoader.onCreate done");
    }

    @Override
    protected String onGetApplicationId() {
        return BuildConfig.APPLICATION_ID;
    }
}
