package de.eddy.drop;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;

import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import org.json.JSONArray;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * DROP: Vollbild-WebView mit dem Spiel aus den Assets, plus Brücke "DropNative" für
 * Belohnungsvideos, Banner im Hauptmenü, Vibration und Datenschutz-Einstellungen (UMP).
 */
public class MainActivity extends ComponentActivity {
    private WebView web;
    private FrameLayout root;
    private AdView banner;
    private RewardedAd rewarded;
    private boolean rewardedLoading;
    private boolean bannerWanted;
    private ConsentInformation consent;
    private final AtomicBoolean adsStarted = new AtomicBoolean(false);
    private OnBackPressedCallback backCallback;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int bg = Color.parseColor("#0b0807");

        root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        web = new WebView(this);
        web.setBackgroundColor(bg);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccess(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("file:///android_asset/")) return false;
                try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "DropNative");
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // Ab Android 15 läuft die App randlos: Abstände für Notch und Systemleisten selbst setzen
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int l = 0, t = 0, r = 0, b = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            }
            v.setPadding(l, t, r, b);
            return insets;
        });
        hideBars();

        backCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                web.evaluateJavascript("(window.__swBack && window.__swBack()) ? 1 : 0", v -> {
                    if (!"1".equals(v)) { backCallback.setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); }
                });
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backCallback);

        if (state != null) web.restoreState(state);
        if (state == null || web.getUrl() == null) web.loadUrl("file:///android_asset/index.html");

        startConsent();
    }

    // ───────── Einwilligung (DSGVO) und Werbung ─────────
    private void startConsent() {
        consent = UserMessagingPlatform.getConsentInformation(this);
        ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
        consent.requestConsentInfoUpdate(this, params,
            () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(this, err -> { if (consent.canRequestAds()) startAds(); }),
            err -> { if (consent.canRequestAds()) startAds(); });
        if (consent.canRequestAds()) startAds();
    }

    private void startAds() {
        if (!adsStarted.compareAndSet(false, true)) return;
        new Thread(() -> MobileAds.initialize(this, status -> runOnUiThread(() -> { loadRewarded(); if (bannerWanted) showBanner(true); }))).start();
    }

    private void loadRewarded() {
        if (rewarded != null || rewardedLoading || !adsStarted.get()) return;
        rewardedLoading = true;
        RewardedAd.load(this, getString(R.string.admob_rewarded_id), new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override public void onAdLoaded(RewardedAd ad) { rewarded = ad; rewardedLoading = false; }
            @Override public void onAdFailedToLoad(LoadAdError e) { rewarded = null; rewardedLoading = false; }
        });
    }

    private void showRewarded(String tag) {
        if (rewarded == null) { sendAdResult(tag, false); loadRewarded(); return; }
        final boolean[] earned = {false};
        RewardedAd ad = rewarded; rewarded = null;
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() { sendAdResult(tag, earned[0]); loadRewarded(); hideBars(); }
            @Override public void onAdFailedToShowFullScreenContent(com.google.android.gms.ads.AdError e) { sendAdResult(tag, false); loadRewarded(); }
        });
        ad.show(this, item -> earned[0] = true);
    }

    private void sendAdResult(String tag, boolean ok) {
        String safe = tag.replaceAll("[^a-zA-Z0-9_]", "");
        web.evaluateJavascript("window.__dropAdResult && window.__dropAdResult('" + safe + "', " + ok + ")", null);
    }

    private void showBanner(boolean on) {
        bannerWanted = on;
        if (!on) {
            if (banner != null) banner.setVisibility(View.GONE);
            web.evaluateJavascript("window.__dropBanner && window.__dropBanner(0)", null);
            return;
        }
        if (!adsStarted.get()) return;
        if (banner == null) {
            banner = new AdView(this);
            banner.setAdUnitId(getString(R.string.admob_banner_id));
            banner.setAdSize(AdSize.BANNER);
            banner.setAdListener(new AdListener() {
                @Override public void onAdLoaded() {
                    if (bannerWanted) web.evaluateJavascript("window.__dropBanner && window.__dropBanner(" + (AdSize.BANNER.getHeight() + 6) + ")", null);
                }
            });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            root.addView(banner, lp);
            banner.loadAd(new AdRequest.Builder().build());
        }
        banner.setVisibility(View.VISIBLE);
        web.evaluateJavascript("window.__dropBanner && window.__dropBanner(" + (AdSize.BANNER.getHeight() + 6) + ")", null);
    }

    /** Wird vom Spiel als window.DropNative aufgerufen (läuft nicht im UI-Thread). */
    private class Bridge {
        @JavascriptInterface public void showRewarded(String tag) { runOnUiThread(() -> MainActivity.this.showRewarded(tag == null ? "" : tag)); }
        @JavascriptInterface public void setBanner(boolean on) { runOnUiThread(() -> showBanner(on)); }
        @JavascriptInterface public boolean privacyRequired() {
            return consent != null && consent.getPrivacyOptionsRequirementStatus() == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
        }
        @JavascriptInterface public void showPrivacyOptions() { runOnUiThread(() -> UserMessagingPlatform.showPrivacyOptionsForm(MainActivity.this, err -> { })); }
        @JavascriptInterface public void vibrate(String json) {
            try {
                JSONArray a = new JSONArray(json);
                long[] p = new long[a.length()];
                for (int i = 0; i < p.length; i++) p[i] = Math.max(0, Math.min(1000, a.getLong(i)));
                Vibrator v = Build.VERSION.SDK_INT >= 31
                    ? ((VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator()
                    : (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(p, -1));
            } catch (Exception ignored) { }
        }
    }

    // ───────── Vollbild und Lebenszyklus ─────────
    private void hideBars() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars(); }

    @Override protected void onPause() {
        web.evaluateJavascript("window.__swPause && window.__swPause()", null);
        web.onPause();
        if (banner != null) banner.pause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        web.onResume();
        if (banner != null) banner.resume();
        backCallback.setEnabled(true);
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }

    @Override protected void onDestroy() {
        if (banner != null) banner.destroy();
        web.destroy();
        super.onDestroy();
    }
}
