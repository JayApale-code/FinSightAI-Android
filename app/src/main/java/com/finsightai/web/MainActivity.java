package com.finsightai.web;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.finsightai.web.upi.MakePaymentActivity;
import com.finsightai.web.upi.TransactionHistoryActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private LinearProgressIndicator progressBar;
    private LinearLayout loadingOverlay;
    private LinearLayout errorOverlay;
    private TextView loadingSubtitle;

    private String appStartUrl;
    private String appHost;
    private boolean hasLoadedFirstPage = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable wakingMessageTask = () -> {
        if (!hasLoadedFirstPage && loadingSubtitle != null) {
            loadingSubtitle.setText(R.string.waking_subtitle);
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        View rootLayout = findViewById(R.id.rootLayout);
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        webView = findViewById(R.id.webView);
        progressBar = findViewById(R.id.progressBar);
        loadingOverlay = findViewById(R.id.loadingOverlay);
        errorOverlay = findViewById(R.id.errorOverlay);
        loadingSubtitle = findViewById(R.id.loadingSubtitle);
        MaterialButton retryButton = findViewById(R.id.retryButton);
        MaterialButton btnQuickPay = findViewById(R.id.btnQuickPay);
        MaterialButton btnQuickHistory = findViewById(R.id.btnQuickHistory);

        btnQuickPay.setOnClickListener(v -> startActivity(new Intent(this, MakePaymentActivity.class)));
        btnQuickHistory.setOnClickListener(v -> startActivity(new Intent(this, TransactionHistoryActivity.class)));

        appStartUrl = getString(R.string.finsight_web_url).trim();
        Uri parsedUri = Uri.parse(appStartUrl);
        appHost = parsedUri.getHost() != null ? parsedUri.getHost() : "";

        configureWebView();

        retryButton.setOnClickListener(v -> reloadStartPage());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
            hasLoadedFirstPage = true;
            loadingOverlay.setVisibility(View.GONE);
        } else {
            reloadStartPage();
        }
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
                String host = uri.getHost();
                if (host != null && (host.equalsIgnoreCase(appHost)
                        || host.endsWith(".onrender.com")
                        || host.endsWith(".up.railway.app"))) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (ActivityNotFoundException ignored) {
                    // Prevent crash if no external app handles this URI scheme.
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                errorOverlay.setVisibility(View.GONE);
                progressBar.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hasLoadedFirstPage = true;
                mainHandler.removeCallbacks(wakingMessageTask);
                progressBar.setVisibility(View.GONE);
                loadingOverlay.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    mainHandler.removeCallbacks(wakingMessageTask);
                    progressBar.setVisibility(View.GONE);
                    loadingOverlay.setVisibility(View.GONE);
                    errorOverlay.setVisibility(View.VISIBLE);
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
