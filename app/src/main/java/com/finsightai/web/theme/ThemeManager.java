package com.finsightai.web.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Global theme manager for FinSight AI.
 * Persists Light Mode, Dark Mode, or System Default locally across restarts,
 * login, and logout, and syncs directly with the website's verified theme system:
 *   localStorage key: "finsight-theme" ("dark" | "light")
 *   body class:       "dark-mode"
 */
public final class ThemeManager {

    public static final String PREFS_NAME = "finsight_theme_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";

    public static final int MODE_SYSTEM = 0;
    public static final int MODE_LIGHT = 1;
    public static final int MODE_DARK = 2;

    private ThemeManager() {}

    public static int getSavedMode(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int mode = prefs.getInt(KEY_THEME_MODE, MODE_LIGHT);
        if (mode != MODE_LIGHT && mode != MODE_DARK && mode != MODE_SYSTEM) {
            return MODE_LIGHT;
        }
        return mode;
    }

    public static void setMode(Context context, int mode) {
        int safeMode = (mode == MODE_LIGHT || mode == MODE_DARK) ? mode : MODE_SYSTEM;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_THEME_MODE, safeMode)
                .apply();
        applyNightMode(safeMode);
    }

    public static void applySavedTheme(Context context) {
        applyNightMode(getSavedMode(context));
    }

    public static void applyNightMode(int mode) {
        if (mode == MODE_LIGHT) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else if (mode == MODE_DARK) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }

    public static boolean isDarkMode(Context context) {
        int mode = getSavedMode(context);
        if (mode == MODE_DARK) return true;
        if (mode == MODE_LIGHT) return false;
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static String getModeLabel(Context context) {
        int mode = getSavedMode(context);
        if (mode == MODE_LIGHT) return "Light Mode";
        if (mode == MODE_DARK) return "Dark Mode";
        return "System Default";
    }

    public static void applySystemBars(ComponentActivity activity) {
        boolean dark = isDarkMode(activity);
        SystemBarStyle barStyle = dark
                ? SystemBarStyle.dark(Color.TRANSPARENT)
                : SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT);
        EdgeToEdge.enable(activity, barStyle, barStyle);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activity.getWindow().setNavigationBarContrastEnforced(false);
        }
    }

    /**
     * Surgical, zero-risk runtime WebView patch (does NOT modify website files):
     * 1. Syncs the exact verified localStorage key ("finsight-theme") and "body.dark-mode"
     *    so all pages & Chart.js graphs update immediately.
     * 2. Hides ONLY the exact verified old hamburger (#menuToggle / .menu-toggle) and
     *    sun/moon theme toggle (#themeToggle) buttons.
     * 3. Adds clean top padding below the Android status bar on app pages (.main-content)
     *    and bottom clearance for the floating Menu | Pay pill.
     */
    public static String buildWebViewThemeSyncJs(boolean dark, int statusBarTopDp) {
        return buildWebViewThemeSyncJs(dark, statusBarTopDp, false);
    }

    public static String buildWebViewThemeSyncJs(boolean dark, int statusBarTopDp, boolean showTopLeftBack) {
        String themeName = dark ? "dark" : "light";
        int safeTopPad = Math.max(24, statusBarTopDp + 10);
        String topLeftOffsetCss = showTopLeftBack
                ? ".topbar-left{padding-left:52px!important;}"
                : ".topbar-left{padding-left:0px!important;}";
        return "(function(){"
                + "try{"
                + "var isDark=" + (dark ? "true" : "false") + ";"
                + "var t='" + themeName + "';"
                + "try{window.localStorage.setItem('finsight-theme',t);}catch(e){}"
                + "if(document.documentElement){document.documentElement.style.colorScheme=t;}"
                + "if(document.body){document.body.classList.toggle('dark-mode',isDark);}"
                + "var st=document.getElementById('finsight-android-native-chrome');"
                + "if(!st){st=document.createElement('style');st.id='finsight-android-native-chrome';"
                + "(document.head||document.documentElement).appendChild(st);}"
                + "st.textContent="
                + "'#menuToggle,.menu-toggle,#themeToggle{display:none!important;pointer-events:none!important;}'"
                + "+'" + topLeftOffsetCss + "'"
                + "+'.main-content{padding-top:" + safeTopPad + "px!important;padding-bottom:20px!important;animation:fsPageIn 0.32s cubic-bezier(0.22,1,0.36,1) both;}'"
                + "+'@keyframes fsPageIn{from{opacity:0;transform:translateY(14px);}to{opacity:1;transform:translateY(0);}}'"
                + "+'@keyframes fsGeminiFloat{0%,100%{transform:translateY(0) scale(1);box-shadow:0 8px 22px rgba(16,185,129,0.42),0 0 0 0 rgba(16,185,129,0.55);}50%{transform:translateY(-8px) scale(1.06);box-shadow:0 16px 32px rgba(16,185,129,0.58),0 0 0 12px rgba(16,185,129,0);}}'"
                + "+'.floating-ai-btn:not(.is-open),.floating-ai-button:not(.is-open){bottom:88px!important;animation:fsGeminiFloat 2.4s ease-in-out infinite!important;will-change:transform,box-shadow;}'"
                + "+'.floating-ai-btn.is-open,.floating-ai-button.is-open{bottom:88px!important;animation:none!important;}'"
                + "+'body.dark-mode .auth-card{background:#10202f!important;color:#f1f5f9!important;border:1px solid rgba(16,185,129,0.28)!important;}'"
                + "+'body.dark-mode{background:#08131e!important;}'"
                + "+'body.dark-mode .form-control{background:#142737!important;color:#f1f5f9!important;border-color:rgba(255,255,255,0.18)!important;}'"
                + "+'body.dark-mode .text-muted{color:#94a3b8!important;}'"
                + "+'section.fs-dev-card{position:relative;max-width:520px;margin:20px auto 112px auto!important;padding:24px 20px 20px 20px!important;border-radius:24px!important;background:linear-gradient(135deg,rgba(255,255,255,0.92),rgba(232,247,238,0.88))!important;border:1.5px solid rgba(16,185,129,0.28)!important;box-shadow:0 12px 30px rgba(16,185,129,0.12),inset 0 1px 0 rgba(255,255,255,0.9)!important;backdrop-filter:blur(12px)!important;-webkit-backdrop-filter:blur(12px)!important;text-align:center!important;overflow:hidden!important;}'"
                + "+'body.dark-mode section.fs-dev-card{background:linear-gradient(135deg,rgba(16,36,51,0.92),rgba(10,27,36,0.92))!important;border:1.5px solid rgba(16,185,129,0.34)!important;box-shadow:0 14px 32px rgba(0,0,0,0.4)!important;}'"
                + "+'section.fs-dev-card::before{content:\"\";position:absolute;top:0;left:0;right:0;height:4px;background:linear-gradient(90deg,#10b981,#0d9488,#059669);}'"
                + "+'.fs-dev-avatar{width:54px;height:54px;margin:0 auto 12px auto;border-radius:18px;background:linear-gradient(135deg,#10b981,#047857);color:#fff;font-weight:800;font-size:19px;letter-spacing:0.04em;display:flex;align-items:center;justify-content:center;box-shadow:0 8px 18px rgba(16,185,129,0.35);}'"
                + "+'.fs-dev-eyebrow{display:inline-block;padding:4px 12px;margin-bottom:8px;border-radius:999px;background:rgba(16,185,129,0.14);color:#047857;font-size:10.5px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;}'"
                + "+'body.dark-mode .fs-dev-eyebrow{background:rgba(16,185,129,0.22);color:#6ee7b7;}'"
                + "+'.fs-dev-name{font-size:19px;font-weight:800;color:#0f1b2e;margin:0 0 6px 0;}'"
                + "+'body.dark-mode .fs-dev-name{color:#f1f5f9;}'"
                + "+'.fs-dev-desc{font-size:12.5px;line-height:1.5;color:#5c6b82;margin:0 auto 14px auto;max-width:300px;}'"
                + "+'body.dark-mode .fs-dev-desc{color:#94a3b8;}'"
                + "+'.fs-dev-chip-row{display:flex;justify-content:center;gap:8px;flex-wrap:wrap;margin-bottom:14px;}'"
                + "+'.fs-dev-chip{padding:4px 10px;border-radius:999px;background:rgba(16,185,129,0.1);border:1px solid rgba(16,185,129,0.22);font-size:11px;font-weight:600;color:#065f46;}'"
                + "+'body.dark-mode .fs-dev-chip{background:rgba(16,185,129,0.16);color:#a7f3d0;}'"
                + "+'.fs-dev-copy{font-size:11px;color:#64748b;padding-top:12px;border-top:1px solid rgba(15,27,46,0.08);}'"
                + "+'body.dark-mode .fs-dev-copy{color:#94a3b8;border-top-color:rgba(255,255,255,0.1);}'"
                + "+'footer.fs-dev-hidden-footer{display:none!important;}';"
                + "var secs=document.querySelectorAll('section');"
                + "for(var i=0;i<secs.length;i++){"
                + "  var s=secs[i];"
                + "  if(s.dataset.fsDevEnhanced==='1') continue;"
                + "  if((s.textContent||'').indexOf('About Developer')!==-1){"
                + "    s.dataset.fsDevEnhanced='1';"
                + "    s.classList.add('fs-dev-card');"
                + "    s.innerHTML='<div class=\"fs-dev-avatar\">JA</div>'"
                + "      +'<div class=\"fs-dev-eyebrow\">About Developer</div>'"
                + "      +'<div class=\"fs-dev-name\">Jay Apale</div>'"
                + "      +'<p class=\"fs-dev-desc\">FinSight AI is crafted to make personal finance tracking, budgeting, and smart splitting effortless.</p>'"
                + "      +'<div class=\"fs-dev-copy\">© 2026 FinSight AI · All Rights Reserved</div>';"
                + "    var footers=document.querySelectorAll('footer');"
                + "    for(var f=0;f<footers.length;f++){"
                + "      if((footers[f].textContent||'').indexOf('All Rights Reserved')!==-1){footers[f].classList.add('fs-dev-hidden-footer');}"
                + "    }"
                + "  }"
                + "}"
                + "}catch(e){}"
                + "})();";
    }
}
