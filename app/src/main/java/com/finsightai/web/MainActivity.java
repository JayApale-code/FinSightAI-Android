package com.finsightai.web;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.finsightai.web.auth.BiometricAuthConfig;
import com.finsightai.web.auth.BiometricAuthManager;
import com.finsightai.web.auth.BiometricSessionStore;
import com.finsightai.web.auth.JwtUtils;
import com.finsightai.web.auth.LiveSessionHolder;
import com.finsightai.web.nav.FloatingMenuHelper;
import com.finsightai.web.split.SplitDashboardActivity;
import com.finsightai.web.theme.ThemeManager;
import com.finsightai.web.upi.MakePaymentActivity;
import com.finsightai.web.upi.TransactionHistoryActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static final String STATE_LOCKED = "state_biometric_locked";
    private static final long JWT_EXPIRY_SKEW_SECONDS = 60L;

    // Reads exact login.js / dashboard.js keys from localStorage (read-only).
    private static final String JS_READ_SESSION =
            "(function(){"
                    + "try{"
                    + "var token=window.localStorage.getItem('token')||'';"
                    + "var uid=window.localStorage.getItem('userId')||'';"
                    + "var name=window.localStorage.getItem('fullName')||'';"
                    + "var email=window.localStorage.getItem('email')||'';"
                    + "return JSON.stringify({key:'token',value:token,userId:uid,fullName:name,email:email});"
                    + "}catch(e){return JSON.stringify({key:'token',value:'',userId:'',fullName:'',email:''});}"
                    + "})()";

    private WebView webView;
    private LinearProgressIndicator progressBar;
    private LinearLayout loadingOverlay;
    private LinearLayout errorOverlay;
    private TextView loadingSubtitle;
    private View upiQuickNav;
    private View btnWebBack;
    private FloatingMenuHelper floatingMenu;

    private FrameLayout biometricLockOverlay;
    private TextView tvBiometricUnlockSubtitle;

    private String appStartUrl;
    private String appBaseOrigin;
    private String appHost;
    private boolean hasLoadedFirstPage = false;

    private boolean isLocked = false;
    private boolean sawLoggedInSession = false;
    private boolean enforcedInitialDashboard = false;
    private int lastStatusBarTopDp = 28;
    private String livePageUrl = "";
    private BiometricSessionStore.SessionData pendingRestoreSession = null;

    private final ActivityResultLauncher<Intent> settingsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == SettingsActivity.RESULT_LOCK_NOW) {
                    if (BiometricSessionStore.isEnabled(this)) {
                        setLockOverlayVisible(true);
                        triggerUnlockPrompt();
                    }
                } else if (result.getResultCode() == SettingsActivity.RESULT_LOGOUT) {
                    performFullLogout(true);
                }
            });

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable wakingMessageTask = () -> {
        if (!hasLoadedFirstPage && loadingSubtitle != null) {
            loadingSubtitle.setText(R.string.waking_subtitle);
        }
    };
    private final Runnable inspectSessionTask = () -> {
        if (webView != null && !isLocked) {
            inspectWebSession(webView.getUrl());
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applySystemBars(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        View rootLayout = findViewById(R.id.rootLayout);
        upiQuickNav = findViewById(R.id.upiQuickNav);
        int baseNavBottomMargin = ((ViewGroup.MarginLayoutParams) upiQuickNav.getLayoutParams()).bottomMargin;

        View floatingMenuCard = findViewById(R.id.floatingMenuCard);
        int baseMenuBottomMargin = ((ViewGroup.MarginLayoutParams) floatingMenuCard.getLayoutParams()).bottomMargin;

        progressBar = findViewById(R.id.progressBar);
        int baseProgressTopMargin = ((ViewGroup.MarginLayoutParams) progressBar.getLayoutParams()).topMargin;

        btnWebBack = findViewById(R.id.btnWebBack);
        int baseBackTopMargin = ((ViewGroup.MarginLayoutParams) btnWebBack.getLayoutParams()).topMargin;
        int baseBackStartMargin = ((ViewGroup.MarginLayoutParams) btnWebBack.getLayoutParams()).getMarginStart();

        biometricLockOverlay = findViewById(R.id.biometricLockOverlay);
        tvBiometricUnlockSubtitle = findViewById(R.id.tvBiometricUnlockSubtitle);
        AppCompatButton btnBiometricUnlock = findViewById(R.id.btnBiometricUnlock);
        MaterialButton btnBiometricUsePassword = findViewById(R.id.btnBiometricUsePassword);

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (view, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());

            view.setPadding(0, 0, 0, ime.bottom);

            float density = getResources().getDisplayMetrics().density;
            int statusBarTopDp = Math.round(sysBars.top / density);
            if (statusBarTopDp != lastStatusBarTopDp && statusBarTopDp > 0) {
                lastStatusBarTopDp = statusBarTopDp;
                syncWebViewTheme();
            }

            ViewGroup.MarginLayoutParams pParams = (ViewGroup.MarginLayoutParams) progressBar.getLayoutParams();
            pParams.topMargin = baseProgressTopMargin + sysBars.top;
            progressBar.setLayoutParams(pParams);

            ViewGroup.MarginLayoutParams backParams = (ViewGroup.MarginLayoutParams) btnWebBack.getLayoutParams();
            backParams.topMargin = baseBackTopMargin + sysBars.top;
            backParams.setMarginStart(baseBackStartMargin + sysBars.left);
            btnWebBack.setLayoutParams(backParams);

            int navExtra = ime.bottom > 0 ? 0 : sysBars.bottom;
            ViewGroup.MarginLayoutParams navParams = (ViewGroup.MarginLayoutParams) upiQuickNav.getLayoutParams();
            navParams.bottomMargin = baseNavBottomMargin + navExtra;
            upiQuickNav.setLayoutParams(navParams);

            // Size floating popup menu to ~82% of available screen height while respecting status/nav bars.
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            int availableHeight = Math.max(0, screenHeight - sysBars.top - navExtra - baseMenuBottomMargin);
            int targetMenuHeight = Math.round(availableHeight * 0.82f);
            ViewGroup.MarginLayoutParams menuParams = (ViewGroup.MarginLayoutParams) floatingMenuCard.getLayoutParams();
            menuParams.height = targetMenuHeight;
            menuParams.bottomMargin = baseMenuBottomMargin + navExtra;
            floatingMenuCard.setLayoutParams(menuParams);

            biometricLockOverlay.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom);
            return windowInsets;
        });

        webView = findViewById(R.id.webView);
        webView.setBackgroundColor(ContextCompat.getColor(this, R.color.pista_bg_top));
        loadingOverlay = findViewById(R.id.loadingOverlay);
        errorOverlay = findViewById(R.id.errorOverlay);
        loadingSubtitle = findViewById(R.id.loadingSubtitle);
        MaterialButton retryButton = findViewById(R.id.retryButton);
        MaterialButton btnOpenMenu = findViewById(R.id.btnOpenMenu);
        MaterialButton btnQuickPay = findViewById(R.id.btnQuickPay);

        floatingMenu = new FloatingMenuHelper(
                this,
                findViewById(R.id.floatingMenuBackdrop),
                floatingMenuCard,
                findViewById(R.id.floatingMenuItemsContainer),
                findViewById(R.id.btnCloseFloatingMenu),
                this::handleMenuSelection
        );

        btnOpenMenu.setOnClickListener(v -> {
            if (!isLocked) floatingMenu.toggle();
        });
        btnQuickPay.setOnClickListener(v -> {
            floatingMenu.dismissImmediate();
            v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70)
                    .withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
                        startActivity(new Intent(this, MakePaymentActivity.class));
                        overridePendingTransition(R.anim.screen_enter, R.anim.screen_exit);
                    }).start();
        });

        btnWebBack.setOnClickListener(v -> v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(65)
                .withEndAction(() -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(75).start();
                    if (floatingMenu != null && floatingMenu.isOpen()) {
                        floatingMenu.close();
                    } else if (webView.canGoBack() && !isDashboardUrl(webView.getUrl())) {
                        webView.goBack();
                    } else {
                        openWebPath("/dashboard.html");
                    }
                }).start());

        btnBiometricUnlock.setOnClickListener(v -> triggerUnlockPrompt());
        btnBiometricUsePassword.setOnClickListener(v -> performFullLogout(false));

        appStartUrl = getString(R.string.finsight_web_url).trim();
        Uri parsedUri = Uri.parse(appStartUrl);
        appHost = parsedUri.getHost() != null ? parsedUri.getHost() : "";
        String scheme = parsedUri.getScheme() != null ? parsedUri.getScheme() : "https";
        appBaseOrigin = scheme + "://" + appHost;

        configureWebView();

        retryButton.setOnClickListener(v -> reloadStartPage());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (floatingMenu != null && floatingMenu.isOpen()) {
                    floatingMenu.close();
                    return;
                }
                if (isLocked) {
                    finish();
                    return;
                }
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (savedInstanceState != null) {
            isLocked = savedInstanceState.getBoolean(STATE_LOCKED, false);
            webView.restoreState(savedInstanceState);
            hasLoadedFirstPage = true;
            loadingOverlay.setVisibility(View.GONE);
            if (isLocked) setLockOverlayVisible(true);
        } else if (BiometricSessionStore.isEnabled(this)) {
            setLockOverlayVisible(true);
            loadingOverlay.setVisibility(View.GONE);
            triggerUnlockPrompt();
        } else {
            reloadStartPage();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncWebViewTheme();
    }

    /**
     * All 11 destinations mapped to their verified live routes (HTTP 200 checked) or native Activities.
     */
    private void handleMenuSelection(FloatingMenuHelper.MenuDestination dest) {
        switch (dest) {
            case SPLIT_SETTLE:
                startActivity(new Intent(this, SplitDashboardActivity.class));
                overridePendingTransition(R.anim.screen_enter, R.anim.screen_exit);
                break;
            case HISTORY:
                startActivity(new Intent(this, TransactionHistoryActivity.class));
                overridePendingTransition(R.anim.screen_enter, R.anim.screen_exit);
                break;
            case SETTINGS:
                settingsLauncher.launch(new Intent(this, SettingsActivity.class));
                overridePendingTransition(R.anim.screen_enter, R.anim.screen_exit);
                break;
            case DASHBOARD:
                openWebPath("/dashboard.html");
                break;
            case TRANSACTIONS:
                openWebPath("/transactions.html");
                break;
            case BUDGETS:
                openWebPath("/budgets.html");
                break;
            case GOALS:
                openWebPath("/goals.html");
                break;
            case PREDICTIONS:
                openWebPath("/predictions.html");
                break;
            case RECOMMENDATIONS:
                openWebPath("/recommendations.html");
                break;
            case REPORTS:
                openWebPath("/reports.html");
                break;
            case PROFILE:
                openWebPath("/account.html");
                break;
        }
    }

    private void openWebPath(String path) {
        if (webView == null) return;
        errorOverlay.setVisibility(View.GONE);
        String url = appBaseOrigin + path;
        if (!hasLoadedFirstPage) {
            loadingSubtitle.setText(R.string.loading_subtitle);
            loadingOverlay.setVisibility(View.VISIBLE);
        }
        webView.loadUrl(url);
    }

    private void syncWebViewTheme() {
        if (webView == null || !hasLoadedFirstPage) return;
        String currentUrl = webView.getUrl();
        boolean showBack = shouldShowTopLeftBack(currentUrl);
        updateTopLeftBackVisibility(currentUrl);
        boolean dark = ThemeManager.isDarkMode(this);
        webView.evaluateJavascript(ThemeManager.buildWebViewThemeSyncJs(dark, lastStatusBarTopDp, showBack), null);
    }

    private boolean isDashboardUrl(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("/dashboard.html") || lower.endsWith("/dashboard");
    }

    private boolean isAuthUrl(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("/login") || lower.contains("/register");
    }

    private boolean shouldShowTopLeftBack(String url) {
        if (isLocked || url == null || url.isEmpty()) return false;
        return !isDashboardUrl(url) && !isAuthUrl(url);
    }

    private void updateTopLeftBackVisibility(String url) {
        if (btnWebBack == null) return;
        btnWebBack.setVisibility(shouldShowTopLeftBack(url) ? View.VISIBLE : View.GONE);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (isAppHost(uri)) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (ActivityNotFoundException ignored) {}
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                errorOverlay.setVisibility(View.GONE);
                if (!isLocked) {
                    progressBar.setVisibility(View.VISIBLE);
                }
                if (hasLoadedFirstPage) {
                    syncWebViewTheme();
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hasLoadedFirstPage = true;
                mainHandler.removeCallbacks(wakingMessageTask);
                progressBar.setVisibility(View.GONE);
                loadingOverlay.setVisibility(View.GONE);

                if (pendingRestoreSession != null && url != null && isAppHost(Uri.parse(url))) {
                    injectRestoredSessionIfNeeded(pendingRestoreSession);
                }

                syncWebViewTheme();

                mainHandler.removeCallbacks(inspectSessionTask);
                mainHandler.postDelayed(inspectSessionTask, 650);
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                updateTopLeftBackVisibility(url);
                if (!isLocked) {
                    mainHandler.removeCallbacks(inspectSessionTask);
                    mainHandler.postDelayed(inspectSessionTask, 650);
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    mainHandler.removeCallbacks(wakingMessageTask);
                    progressBar.setVisibility(View.GONE);
                    loadingOverlay.setVisibility(View.GONE);
                    if (!isLocked) {
                        errorOverlay.setVisibility(View.VISIBLE);
                    }
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                if (newProgress >= 100) {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.app_name)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(R.string.app_name)
                        .setMessage(message)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result.confirm())
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }
        });
    }

    private void setLockOverlayVisible(boolean visible) {
        isLocked = visible;
        biometricLockOverlay.setVisibility(visible ? View.VISIBLE : View.GONE);
        upiQuickNav.setVisibility(visible ? View.GONE : View.VISIBLE);
        if (visible) {
            if (floatingMenu != null) floatingMenu.dismissImmediate();
            if (btnWebBack != null) btnWebBack.setVisibility(View.GONE);
            tvBiometricUnlockSubtitle.setText(R.string.biometric_unlock_subheading);
            errorOverlay.setVisibility(View.GONE);
            progressBar.setVisibility(View.GONE);
        } else {
            updateTopLeftBackVisibility(webView != null ? webView.getUrl() : null);
        }
    }

    private void triggerUnlockPrompt() {
        BiometricAuthManager.Availability availability = BiometricAuthManager.checkAvailability(this);
        if (availability == BiometricAuthManager.Availability.UNAVAILABLE) {
            Toast.makeText(this, R.string.biometric_not_supported_message, Toast.LENGTH_LONG).show();
            BiometricSessionStore.clearBiometricSession(this);
            setLockOverlayVisible(false);
            reloadStartPage();
            return;
        }
        if (availability == BiometricAuthManager.Availability.NONE_ENROLLED) {
            showNotEnrolledDialog();
            return;
        }

        BiometricAuthManager.authenticate(
                this,
                getString(R.string.biometric_prompt_unlock_title),
                getString(R.string.biometric_prompt_unlock_subtitle),
                new BiometricAuthManager.AuthCallback() {
                    @Override public void onSuccess() { handleUnlockSuccess(); }
                    @Override public void onError(int errorCode, String message) {
                        tvBiometricUnlockSubtitle.setText(R.string.biometric_auth_failed_message);
                    }
                    @Override public void onFailed() {
                        tvBiometricUnlockSubtitle.setText(R.string.biometric_auth_failed_message);
                    }
                }
        );
    }

    private void handleUnlockSuccess() {
        BiometricSessionStore.SessionData session = BiometricSessionStore.loadDecryptedSession(this);
        if (session == null) {
            BiometricSessionStore.clearBiometricSession(this);
            Toast.makeText(this, R.string.biometric_session_expired, Toast.LENGTH_LONG).show();
            setLockOverlayVisible(false);
            reloadStartPage();
            return;
        }

        long nowSeconds = System.currentTimeMillis() / 1000L;
        if (JwtUtils.isExpired(session.jwtToken, nowSeconds, JWT_EXPIRY_SKEW_SECONDS)
                && !BiometricAuthConfig.isRefreshConfigured()) {
            BiometricSessionStore.clearAll(this);
            LiveSessionHolder.clear();
            clearWebViewAuthData();
            Toast.makeText(this, R.string.biometric_session_expired, Toast.LENGTH_LONG).show();
            setLockOverlayVisible(false);
            reloadStartPage();
            return;
        }

        sawLoggedInSession = true;
        livePageUrl = session.lastUrl;
        LiveSessionHolder.set(session.storageKey, session.jwtToken, session.userId,
                session.fullName, session.email, session.lastUrl);
        pendingRestoreSession = session;

        setLockOverlayVisible(false);

        // Always open Dashboard first when unlocking the app with a valid session.
        String targetUrl = appBaseOrigin + "/dashboard.html";

        if (!hasLoadedFirstPage) {
            loadingSubtitle.setText(R.string.loading_subtitle);
            loadingOverlay.setVisibility(View.VISIBLE);
            mainHandler.removeCallbacks(wakingMessageTask);
            mainHandler.postDelayed(wakingMessageTask, 4000);
            webView.loadUrl(targetUrl);
        } else if (webView.getUrl() == null || !webView.getUrl().contains("/dashboard.html")) {
            webView.loadUrl(targetUrl);
        }
    }

    /**
     * Restores ALL 4 keys required by dashboard.js (token, userId, fullName, email).
     */
    private void injectRestoredSessionIfNeeded(BiometricSessionStore.SessionData session) {
        if (session == null || session.jwtToken.isEmpty()) {
            pendingRestoreSession = null;
            return;
        }
        String js = "(function(){try{"
                + "var restored=false;"
                + "function put(k,v){if(v && !window.localStorage.getItem(k)){window.localStorage.setItem(k,v);restored=true;}}"
                + "put('token'," + JSONObject.quote(session.jwtToken) + ");"
                + "put('userId'," + JSONObject.quote(session.userId) + ");"
                + "put('fullName'," + JSONObject.quote(session.fullName) + ");"
                + "put('email'," + JSONObject.quote(session.email) + ");"
                + "return restored?'restored':'present';"
                + "}catch(e){return 'err';}})()";
        pendingRestoreSession = null;
        webView.evaluateJavascript(js, value -> {
            if (value != null && value.contains("restored")) {
                webView.reload();
            }
        });
    }

    private void inspectWebSession(String currentUrl) {
        if (currentUrl == null || !isAppHost(Uri.parse(currentUrl))) {
            return;
        }
        webView.evaluateJavascript(JS_READ_SESSION, rawResult -> {
            String token = "";
            String uid = "";
            String name = "";
            String email = "";
            try {
                Object parsed = new JSONTokener(rawResult).nextValue();
                if (parsed instanceof String) {
                    JSONObject obj = new JSONObject((String) parsed);
                    token = obj.optString("value", "");
                    uid = obj.optString("userId", "");
                    name = obj.optString("fullName", "");
                    email = obj.optString("email", "");
                }
            } catch (Exception ignored) {
                return;
            }

            if (JwtUtils.looksLikeJwt(token)) {
                sawLoggedInSession = true;
                if (!isLoginUrl(currentUrl)) {
                    livePageUrl = currentUrl;
                }
                LiveSessionHolder.set("token", token, uid, name, email,
                        isLoginUrl(currentUrl) ? livePageUrl : currentUrl);

                // Ensure every cold start with a valid session lands on Dashboard first.
                if (!enforcedInitialDashboard && !uid.isEmpty()) {
                    enforcedInitialDashboard = true;
                    if (!currentUrl.toLowerCase(Locale.US).contains("/dashboard.html")) {
                        openWebPath("/dashboard.html");
                        return;
                    }
                }

                if (BiometricSessionStore.isEnabled(this)) {
                    BiometricSessionStore.saveEncryptedSession(
                            this,
                            new BiometricSessionStore.SessionData(
                                    "token", token, uid, name, email,
                                    isLoginUrl(currentUrl) ? livePageUrl : currentUrl,
                                    System.currentTimeMillis()
                            )
                    );
                }
            } else {
                boolean hadSavedBiometric = BiometricSessionStore.isEnabled(this);
                if (sawLoggedInSession || (hadSavedBiometric && isLoginUrl(currentUrl))) {
                    sawLoggedInSession = false;
                    livePageUrl = "";
                    LiveSessionHolder.clear();
                    if (hadSavedBiometric) {
                        BiometricSessionStore.clearAll(this);
                        Toast.makeText(this, R.string.biometric_logout_cleared_toast, Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    private void showNotEnrolledDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.biometric_not_enrolled_title)
                .setMessage(R.string.biometric_not_enrolled_message)
                .setPositiveButton(R.string.biometric_open_settings, (d, w) -> openSecuritySettings())
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void openSecuritySettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startActivity(new Intent(Settings.ACTION_BIOMETRIC_ENROLL));
            } else {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            }
        } catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (ActivityNotFoundException ignored) {}
        }
    }

    private void performFullLogout(boolean showToast) {
        BiometricSessionStore.clearAll(this);
        LiveSessionHolder.clear();
        sawLoggedInSession = false;
        livePageUrl = "";
        pendingRestoreSession = null;
        clearWebViewAuthData();
        setLockOverlayVisible(false);
        reloadStartPage();
        if (showToast) {
            Toast.makeText(this, R.string.biometric_logout_cleared_toast, Toast.LENGTH_SHORT).show();
        }
    }

    private void clearWebViewAuthData() {
        if (webView != null) {
            webView.evaluateJavascript("try{window.localStorage.clear();window.sessionStorage.clear();}catch(e){}", null);
            webView.clearHistory();
        }
        WebStorage.getInstance().deleteAllData();
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
    }

    private boolean isAppHost(Uri uri) {
        if (uri == null || uri.getHost() == null) return false;
        String host = uri.getHost();
        return host.equalsIgnoreCase(appHost)
                || host.endsWith(".onrender.com")
                || host.endsWith(".up.railway.app");
    }

    private boolean isLoginUrl(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.US);
        return lower.contains("/login") || lower.endsWith("login.html");
    }

    private void reloadStartPage() {
        errorOverlay.setVisibility(View.GONE);
        loadingSubtitle.setText(R.string.loading_subtitle);
        if (!hasLoadedFirstPage) {
            loadingOverlay.setVisibility(View.VISIBLE);
            mainHandler.removeCallbacks(wakingMessageTask);
            mainHandler.postDelayed(wakingMessageTask, 4000);
        }
        webView.loadUrl(appStartUrl);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_LOCKED, isLocked);
        webView.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
