package com.tmax530.dz;

import android.app.Activity;
import android.webkit.JavascriptInterface;

public class UnityAdsBridge {
    private final Activity activity;
    private final UnityAdsManager adsManager;

    public UnityAdsBridge(Activity activity, UnityAdsManager adsManager) {
        this.activity = activity;
        this.adsManager = adsManager;
    }

    @JavascriptInterface
    public void onBikeChanged(String bikeId) {
        activity.runOnUiThread(() -> adsManager.showInterstitialForEvent(activity, "bike_change:" + bikeId));
    }

    @JavascriptInterface
    public void onPageChanged(String pageName) {
        activity.runOnUiThread(() -> adsManager.showInterstitialForEvent(activity, "page_change:" + pageName));
    }

    @JavascriptInterface
    public void onRoomCreated(String roomCode) {
        activity.runOnUiThread(() -> adsManager.showInterstitialForEvent(activity, "room_created:" + roomCode));
    }

    @JavascriptInterface
    public void showOptionalRewarded(String reason) {
        activity.runOnUiThread(() -> adsManager.showOptionalRewarded(activity, reason));
    }

    @JavascriptInterface
    public long getRemainingCooldownSeconds() {
        return (adsManager.getRemainingCooldownMs() + 999L) / 1000L;
    }
}
