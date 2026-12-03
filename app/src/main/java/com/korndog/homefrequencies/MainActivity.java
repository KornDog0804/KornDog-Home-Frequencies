package com.korndog.homefrequencies;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * KornDog Home Frequencies.
 *
 * A thin, full-screen shell around the same radio page the website serves
 * (https://korndogrecords.com/rac-radio.html?app=1). The playback engine, station lists, shuffle and
 * sayings all live in that page, so they are exactly what the website runs. This shell adds what a web page
 * cannot do by itself: TV launcher support, immersive full screen, keeping the screen on only while music
 * plays, and the Back button.
 */
public class MainActivity extends Activity {

    private static final String SITE_HOST = "korndogrecords.com";
    private static final String BASE_URL = "https://korndogrecords.com/rac-radio.html";
    private static final String SIGN_IN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&hl=en&continue="
                    + "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3D%252F";
    private static final String[] ALLOWED_DOMAINS = {
            SITE_HOST, "google.com", "youtube.com", "gstatic.com", "googleusercontent.com", "ytimg.com", "googlevideo.com"
    };

    private WebView web;
    private boolean tv;
    private boolean signingIn;   // true from the moment the sign-in page is opened until we are back on the radio
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable retryLoad = new Runnable() {
        @Override
        public void run() {
            if (web != null) web.loadUrl(homeUrl());
        }
    };

    private String homeUrl() {
        return BASE_URL + "?app=1&device=" + (tv ? "tv&autoplay=1" : "phone");
    }

    private boolean detectTv() {
        UiModeManager um = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        boolean uiTv = um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
        return uiTv || getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
    }

    private static boolean hostIn(String host, String domain) {
        return host != null && (host.equals(domain) || host.endsWith("." + domain));
    }

    private static boolean isAllowed(Uri u) {
        if (u == null || !"https".equals(u.getScheme())) return false;
        String host = u.getHost();
        for (String d : ALLOWED_DOMAINS) {
            if (hostIn(host, d)) return true;
        }
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        tv = detectTv();

        web = new WebView(this);
        web.setBackgroundColor(0xFF0B0710);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);                    // remembers the last station
        s.setMediaPlaybackRequiresUserGesture(false);    // lets the TV resume music on launch
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setSupportMultipleWindows(false);
        // Look like normal Chrome rather than an embedded WebView (YouTube and Google sign-in both prefer that).
        String ua = s.getUserAgentString();
        if (ua != null) s.setUserAgentString(ua.replace("; wv", "").replace("Version/4.0 ", ""));

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);        // the YouTube player lives in an iframe

        web.addJavascriptInterface(new Bridge(), "HFApp");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (isAllowed(u)) return false;
                if (!tv) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (ActivityNotFoundException ignored) {
                    }
                }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showOffline();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();     // keep the YouTube sign-in
                // Sign-in done: Google sends us on to youtube.com, so go straight back to the radio.
                if (signingIn && url != null) {
                    String host = Uri.parse(url).getHost();
                    if (host != null && host.endsWith("youtube.com") && !url.contains("signin")) {
                        signingIn = false;
                        view.loadUrl(homeUrl());
                    }
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                recreate();
                return true;
            }
        });

        hideSystemUi();
        web.loadUrl(homeUrl());
        web.requestFocus();
    }

    private void showOffline() {
        String html = "<html><body style='margin:0;background:#0b0710;color:#f4efff;font-family:sans-serif;"
                + "display:flex;align-items:center;justify-content:center;height:100vh;text-align:center'>"
                + "<div><h1 style='color:#b8ff2e'>KornDog Home Frequencies</h1>"
                + "<p style='font-size:1.4em'>Waiting for the internet. Trying again&hellip;</p></div></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
        main.removeCallbacks(retryLoad);
        main.postDelayed(retryLoad, 5000);
    }

    /** Full-screen immersive mode: no status bar, no navigation bar, swipe from the edge to peek. */
    private void hideSystemUi() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    /** Rotation and other configuration changes arrive here instead of restarting the activity, so music keeps playing. */
    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        hideSystemUi();
    }

    private void js(String code) {
        if (web != null) web.evaluateJavascript(code, null);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                case KeyEvent.KEYCODE_MEDIA_PLAY:
                case KeyEvent.KEYCODE_MEDIA_PAUSE:
                    js("window.homeTogglePause && homeTogglePause()");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    js("window.skipSong && skipSong()");
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    js("window.previousStation && previousStation()");
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    /** Back leaves the player first; from the station list it closes the app. After YouTube sign-in it returns to the radio. */
    @Override
    public void onBackPressed() {
        String url = web.getUrl();
        if (url == null || url.startsWith("data:") || url.equals("about:blank")) {
            finish();
            return;
        }
        Uri u = Uri.parse(url);
        if (!SITE_HOST.equals(u.getHost())) {
            web.loadUrl(homeUrl());
            return;
        }
        web.evaluateJavascript("(function(){return !!(window.hfBack && window.hfBack());})()", value -> {
            if (!"true".equals(value)) finish();
        });
    }

    @Override
    protected void onPause() {
        CookieManager.getInstance().flush();             // write the login to disk whenever the app leaves the screen
        super.onPause();
    }

    @Override
    protected void onStop() {
        CookieManager.getInstance().flush();
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        hideSystemUi();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacks(retryLoad);
        if (web != null) {
            web.removeJavascriptInterface("HFApp");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** What the page can ask the app to do. Nothing else is exposed. */
    public class Bridge {
        @JavascriptInterface
        public void setPlaying(final boolean playing) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (playing) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            });
        }

        /** True when the YouTube/Google login cookies are present (the page shows "signed in" with this). */
        @JavascriptInterface
        public boolean isSignedIn() {
            CookieManager cm = CookieManager.getInstance();
            String c = (cm.getCookie("https://www.youtube.com") + ";" + cm.getCookie("https://accounts.google.com"));
            return c.contains("SAPISID=") || c.contains("__Secure-3PSID=") || c.contains("SID=");
        }

        @JavascriptInterface
        public void signIn() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    signingIn = true;
                    if (web != null) web.loadUrl(SIGN_IN_URL);
                }
            });
        }
    }
}
