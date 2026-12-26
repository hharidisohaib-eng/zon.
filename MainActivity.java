package com.tmax530.dz;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

public class MainActivity extends AppCompatActivity implements UnityAdsManager.CallbackListener {
    private static final String ASSET_URL = "file:///android_asset/index.html";

    private WebView webView;
    private UnityAdsManager adsManager;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0a0c10"));
        setContentView(webView);

        enableImmersiveFullscreen();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, false);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                syncCooldownToJs();
            }
        });
        webView.setWebChromeClient(new WebChromeClient());

        adsManager = UnityAdsManager.getInstance(this);
        adsManager.setListener(this);
        adsManager.initialize(this, false);

        webView.addJavascriptInterface(new UnityAdsBridge(this, adsManager), "AndroidUnityAds");
        webView.loadUrl(ASSET_URL);
    }

    private void enableImmersiveFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
        }
    }

    private void syncCooldownToJs() {
        if (webView == null) return;
        long remainingMs = adsManager.getRemainingCooldownMs();
        String js = "if(window.TmaxAdManager&&window.TmaxAdManager.syncCooldownFromNative){window.TmaxAdManager.syncCooldownFromNative(" + remainingMs + ");}";
        webView.evaluateJavascript(js, null);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableImmersiveFullscreen();
        }
    }

    @Override
    public void onAdStateChanged(String event, String placement, String detail) {
        syncCooldownToJs();
    }

    @Override
    public void onRewardEarned(String placement, String reason) {
        syncCooldownToJs();
        if (webView != null) {
            webView.evaluateJavascript("if(typeof window.__onUnityAdRewarded==='function'){window.__onUnityAdRewarded();}", null);
        }
    }

    @Override
    public void onAdDismissedOrFailed(String placement, String reason, boolean rewarded) {
        syncCooldownToJs();
        if (webView != null && !rewarded) {
            String safeReason = reason == null ? "" : reason.replace("'", "\'");
            webView.evaluateJavascript("if(typeof window.__onUnityAdFailed==='function'){window.__onUnityAdFailed('" + safeReason + "');}", null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        enableImmersiveFullscreen();
        adsManager.preloadAll();
        syncCooldownToJs();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
