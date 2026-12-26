package com.tmax530.dz;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.unity3d.ads.IUnityAdsInitializationListener;
import com.unity3d.ads.IUnityAdsLoadListener;
import com.unity3d.ads.IUnityAdsShowListener;
import com.unity3d.ads.UnityAds;
import com.unity3d.ads.UnityAdsLoadOptions;
import com.unity3d.ads.UnityAdsShowOptions;

import java.util.concurrent.atomic.AtomicBoolean;

public final class UnityAdsManager {
    private static final String TAG = "TmaxUnityAdsManager";

    public static final String GAME_ID = "800551427";
    public static final String ORGANIZATION_ID = "11270701647109";
    public static final String INTERSTITIAL_UNIT = "BP_Interstitial_Android";
    public static final String REWARDED_UNIT = "BP_Rewarded_Android";
    public static final long COOLDOWN_MS = 300_000L; // 300 seconds (5 minutes)

    private static final String PREFS_NAME = "tmax_unity_ads_prefs";
    private static final String KEY_LAST_AD_TS = "last_ad_timestamp_ms";

    private static UnityAdsManager instance;

    private final Context appContext;
    private final SharedPreferences prefs;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean isShowingAd = new AtomicBoolean(false);
    private final AtomicBoolean interstitialLoaded = new AtomicBoolean(false);
    private final AtomicBoolean rewardedLoaded = new AtomicBoolean(false);

    private volatile boolean isInitialized = false;
    private volatile boolean isInitializing = false;
    private CallbackListener listener;

    public interface CallbackListener {
        void onAdStateChanged(String event, String placement, String detail);
        void onRewardEarned(String placement, String reason);
        void onAdDismissedOrFailed(String placement, String reason, boolean rewarded);
    }

    private UnityAdsManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = this.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized UnityAdsManager getInstance(Context context) {
        if (instance == null) {
            instance = new UnityAdsManager(context);
        }
        return instance;
    }

    public void setListener(CallbackListener listener) {
        this.listener = listener;
    }

    public long getRemainingCooldownMs() {
        long lastTs = prefs.getLong(KEY_LAST_AD_TS, 0L);
        long elapsed = System.currentTimeMillis() - lastTs;
        return Math.max(0L, COOLDOWN_MS - elapsed);
    }

    public boolean isCooldownActive() {
        return getRemainingCooldownMs() > 0L;
    }

    private void recordAdShownTimestamp() {
        prefs.edit().putLong(KEY_LAST_AD_TS, System.currentTimeMillis()).apply();
    }

    public void initialize(Activity activity, boolean testMode) {
        if (isInitialized || isInitializing) {
            preloadAll();
            return;
        }
        isInitializing = true;
        UnityAds.initialize(activity, GAME_ID, testMode, new IUnityAdsInitializationListener() {
            @Override
            public void onInitializationComplete() {
                isInitialized = true;
                isInitializing = false;
                Log.i(TAG, "Unity Ads initialized for gameId=" + GAME_ID);
                preloadAll();
                notifyState("initialized", GAME_ID, "ok");
            }

            @Override
            public void onInitializationFailed(UnityAds.UnityAdsInitializationError error, String message) {
                isInitialized = false;
                isInitializing = false;
                Log.w(TAG, "Unity Ads init failed: " + error + " - " + message);
                notifyState("init_failed", GAME_ID, String.valueOf(message));
            }
        });
    }

    public void preloadAll() {
        if (!isInitialized) return;
        loadInterstitial();
        loadRewarded();
    }

    public void loadInterstitial() {
        if (!isInitialized) return;
        UnityAds.load(INTERSTITIAL_UNIT, new UnityAdsLoadOptions(), new IUnityAdsLoadListener() {
            @Override
            public void onUnityAdsAdLoaded(String placementId) {
                interstitialLoaded.set(true);
                notifyState("loaded", placementId, "interstitial");
            }

            @Override
            public void onUnityAdsFailedToLoad(String placementId, UnityAds.UnityAdsLoadError error, String message) {
                interstitialLoaded.set(false);
                notifyState("load_failed", placementId, String.valueOf(message));
            }
        });
    }

    public void loadRewarded() {
        if (!isInitialized) return;
        UnityAds.load(REWARDED_UNIT, new UnityAdsLoadOptions(), new IUnityAdsLoadListener() {
            @Override
            public void onUnityAdsAdLoaded(String placementId) {
                rewardedLoaded.set(true);
                notifyState("loaded", placementId, "rewarded");
            }

            @Override
            public void onUnityAdsFailedToLoad(String placementId, UnityAds.UnityAdsLoadError error, String message) {
                rewardedLoaded.set(false);
                notifyState("load_failed", placementId, String.valueOf(message));
            }
        });
    }

    public void showInterstitialForEvent(Activity activity, String triggerEvent) {
        if (activity == null || activity.isFinishing()) return;
        if (!isShowingAd.compareAndSet(false, true)) {
            notifyDismissed(INTERSTITIAL_UNIT, "ad_already_showing", false);
            return;
        }
        if (isCooldownActive()) {
            isShowingAd.set(false);
            long remSec = (getRemainingCooldownMs() + 999L) / 1000L;
            notifyDismissed(INTERSTITIAL_UNIT, "cooldown_active:" + remSec + "s:" + triggerEvent, false);
            return;
        }
        if (!isInitialized) {
            isShowingAd.set(false);
            initialize(activity, false);
            notifyDismissed(INTERSTITIAL_UNIT, "not_initialized", false);
            return;
        }
        if (!interstitialLoaded.get()) {
            isShowingAd.set(false);
            loadInterstitial();
            notifyDismissed(INTERSTITIAL_UNIT, "not_loaded", false);
            return;
        }

        recordAdShownTimestamp();
        interstitialLoaded.set(false);
        UnityAds.show(activity, INTERSTITIAL_UNIT, new UnityAdsShowOptions(), new IUnityAdsShowListener() {
            @Override
            public void onUnityAdsShowFailure(String placementId, UnityAds.UnityAdsShowError error, String message) {
                isShowingAd.set(false);
                loadInterstitial();
                notifyDismissed(placementId, "show_failure:" + message, false);
            }

            @Override
            public void onUnityAdsShowStart(String placementId) {
                notifyState("show_start", placementId, triggerEvent);
            }

            @Override
            public void onUnityAdsShowClick(String placementId) {
                notifyState("show_click", placementId, triggerEvent);
            }

            @Override
            public void onUnityAdsShowComplete(String placementId, UnityAds.UnityAdsShowCompletionState state) {
                isShowingAd.set(false);
                loadInterstitial();
                notifyDismissed(placementId, "completed:" + state, false);
            }
        });
    }

    public void showOptionalRewarded(Activity activity, String reason) {
        if (activity == null || activity.isFinishing()) return;
        if (!isShowingAd.compareAndSet(false, true)) {
            notifyDismissed(REWARDED_UNIT, "ad_already_showing", false);
            return;
        }
        if (!isInitialized) {
            isShowingAd.set(false);
            initialize(activity, false);
            notifyDismissed(REWARDED_UNIT, "not_initialized", false);
            return;
        }
        if (!rewardedLoaded.get()) {
            isShowingAd.set(false);
            loadRewarded();
            notifyDismissed(REWARDED_UNIT, "not_loaded", false);
            return;
        }

        final AtomicBoolean rewardedEarned = new AtomicBoolean(false);
        recordAdShownTimestamp();
        rewardedLoaded.set(false);

        UnityAds.show(activity, REWARDED_UNIT, new UnityAdsShowOptions(), new IUnityAdsShowListener() {
            @Override
            public void onUnityAdsShowFailure(String placementId, UnityAds.UnityAdsShowError error, String message) {
                isShowingAd.set(false);
                loadRewarded();
                notifyDismissed(placementId, "show_failure:" + message, false);
            }

            @Override
            public void onUnityAdsShowStart(String placementId) {
                notifyState("rewarded_start", placementId, reason);
            }

            @Override
            public void onUnityAdsShowClick(String placementId) {
                notifyState("rewarded_click", placementId, reason);
            }

            @Override
            public void onUnityAdsShowComplete(String placementId, UnityAds.UnityAdsShowCompletionState state) {
                isShowingAd.set(false);
                loadRewarded();
                boolean completed = state == UnityAds.UnityAdsShowCompletionState.COMPLETED;
                rewardedEarned.set(completed);
                if (completed) {
                    notifyRewardEarned(placementId, reason);
                }
                notifyDismissed(placementId, "completed:" + state, completed);
            }
        });
    }

    private void notifyState(String event, String placement, String detail) {
        mainHandler.post(() -> {
            if (listener != null) listener.onAdStateChanged(event, placement, detail);
        });
    }

    private void notifyRewardEarned(String placement, String reason) {
        mainHandler.post(() -> {
            if (listener != null) listener.onRewardEarned(placement, reason);
        });
    }

    private void notifyDismissed(String placement, String reason, boolean rewarded) {
        mainHandler.post(() -> {
            if (listener != null) listener.onAdDismissedOrFailed(placement, reason, rewarded);
        });
    }
}
