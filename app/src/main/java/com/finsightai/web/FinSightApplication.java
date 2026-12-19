package com.finsightai.web;

import android.app.Application;

import com.finsightai.web.theme.ThemeManager;

/**
 * Applies the saved Light / Dark / System Default theme globally before any Activity is created.
 */
public class FinSightApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);
    }
}
