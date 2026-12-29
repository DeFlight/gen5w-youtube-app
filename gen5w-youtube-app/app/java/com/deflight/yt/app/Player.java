package com.deflight.yt.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.MediaSession;
import org.mozilla.geckoview.WebExtension;

import java.lang.reflect.Method;
import java.net.URLEncoder;

/**
 * Gen5W YouTube: YouTube's mobile site on the car's screen, in the app's own engine (GeckoView 118,
 * from Gen5W Web Browser), with big buttons, the app's own keyboard, and the car's day or night.
 * Parked: a video goes full screen by itself. Driving: the video is covered by a "now playing" screen
 * and the sound keeps going. Closing the app while a video plays keeps the sound until another source
 * takes over.
 */
public class Player extends Activity {

    static final String SITE = "https://m.youtube.com/";
    static final String SUBS = "https://m.youtube.com/feed/subscriptions";
    static final String YOU = "https://m.youtube.com/feed/library";
    static final String SEARCH = "https://m.youtube.com/results?search_query=";

    static final String ENTER_REG = "android.mobis.regulation.ACTION_ENTER_REGULATION";
    static final String EXIT_REG = "android.mobis.regulation.ACTION_EXIT_REGULATION";

    // colours: the car's day or night, as in Gen5W Web Browser / Basic Seat Comfort / Button Mapper
    int BG, BG2, CARD, EDGE, TEXT, DIM, OFF, GONE, ACCENT, ON_ACCENT, KEY, KEY2, PILL;
    boolean builtNight;

    void palette(boolean night) {
        builtNight = night;
        if (runtime != null) try {
            runtime.getSettings().setPreferredColorScheme(night ? GeckoRuntimeSettings.COLOR_SCHEME_DARK : GeckoRuntimeSettings.COLOR_SCHEME_LIGHT);
        } catch (Throwable t) { }
        if (night) {
            BG = 0xFF0E121A; BG2 = 0xFF06080C; CARD = 0xFF161C27; EDGE = 0xFF263042;
            TEXT = 0xFFF2F5F8; DIM = 0xFF9AA4B2; OFF = 0xFF677180; GONE = 0xFF3A4456;
            ACCENT = 0xFF35C9DC; ON_ACCENT = 0xFF061016;
            KEY = 0xFF161C27; KEY2 = 0xFF263042; PILL = 0xEB0E121A;
        } else {
            BG = 0xFFF1F4F8; BG2 = 0xFFE1E6ED; CARD = 0xFFFFFFFF; EDGE = 0xFFD2D9E2;
            TEXT = 0xFF121821; DIM = 0xFF4A5563; OFF = 0xFF66707E; GONE = 0xFFB8C0CC;
            ACCENT = 0xFF087D8F; ON_ACCENT = 0xFFFFFFFF;
            KEY = 0xFFFFFFFF; KEY2 = 0xFFDCE2EA; PILL = 0xEBFFFFFF;
        }
    }

    boolean night() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    float dp;
    Handler h = new Handler();

    Icon bBack, bHome, bSubs, bYou, bQuality, bFull, bVol, bKb, bClose, fsBack;
    LinearLayout volPill;
    TextView volText, npVolText;
    LinearLayout bar, searchBox;
    EditText search;
    FrameLayout content, root;
    View barLine, kbSide, nowPlaying;
    LinearLayout kbRows;
    TextView npTitle, npArtist, notice;
    View npFill;
    LinearLayout npTrack;
    Icon npPlay;

    // one engine, one page and one helper port per app process, kept while the screen is rebuilt or reopened
    static GeckoRuntime runtime;
    static GeckoSession session;
    static WebExtension helper;
    static WebExtension.Port port;
    static String url;
    static boolean canBack;
    static MediaSession media;
    static boolean playing;
    static String mediaTitle, mediaArtist;
    static double duration, position;
    static long positionAt;

    GeckoView gv;
    InputConnection pageInput;
    boolean fullScreen, ready, kbOpen, upper, numbers, driving, typedFocus;
    EditText kbField;   // where the app's keyboard types: the search box, or null = the page

    // ---------------------------------------------------------------- setup

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        dp = getResources().getDisplayMetrics().density;
        boolean fresh = session == null;
        host = new FrameLayout(this);
        setContentView(host);
        makeEngine();
        build();

        IntentFilter f = new IntentFilter();
        f.addAction(ENTER_REG);
        f.addAction(EXIT_REG);
        registerReceiver(regRx, f);
        registerReceiver(netRx, new IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION));
        blocked = modem();    // the current state, applied before anything loads
        commitPref(proxyType, Integer.valueOf(blocked ? 1 : 0));
        L(blocked ? "car modem active: blocked" : "car modem not active: allowed");
        sync();

        L("start, fresh engine " + fresh);
        if (fresh) load(SITE);
    }

    FrameLayout host;

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        L("config change, night " + night() + " (was " + builtNight + ")");
        if (night() == builtNight) return;
        String typed = search != null && search.hasFocus() ? search.getText().toString() : null;
        typedFocus = typed != null;
        build();
        typedFocus = false;
        if (typed != null) { search.setText(typed); search.setSelection(typed.length()); }
    }

    @Override public java.io.File getFilesDir() { return getApplicationContext().getFilesDir(); }
    @Override public java.io.File getExternalFilesDir(String type) { return App.internal(getFilesDir(), type); }
    @Override public java.io.File getExternalCacheDir() { return App.internal(getCacheDir(), null); }

    int px(float v) { return Math.round(v * dp); }

    GradientDrawable round(int fill, float radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(px(radius));
        if (stroke != 0) g.setStroke(Math.max(1, px(1)), stroke);
        return g;
    }

    View line() {
        View v = new View(this);
        v.setBackgroundColor(EDGE);
        return v;
    }

    void build() {
        palette(night());
        getWindow().setBackgroundDrawable(new ColorDrawable(BG2));
        if (gv.getParent() != null) ((ViewGroup) gv.getParent()).removeView(gv);

        root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG, BG2}));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        buildBar();
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        barLine = line();
        col.addView(barLine, new LinearLayout.LayoutParams(-1, Math.max(1, (int) dp)));

        content = new FrameLayout(this);
        col.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        content.addView(gv, new FrameLayout.LayoutParams(-1, -1));

        // full screen: our own Back, top left, shown for a few seconds after a tap
        fsBack = new Icon(this, Icon.BACK);
        fsBack.color = Color.WHITE;
        fsBack.shadow = true;
        fsBack.shape();
        fsBack.scale = 32f / 28f;
        fsBack.setVisibility(View.GONE);
        fsBack.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { leaveFullScreen(); } });
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(px(56), px(56), Gravity.TOP | Gravity.LEFT);
        bp.leftMargin = px(20);
        bp.topMargin = px(16);
        content.addView(fsBack, bp);

        volPill = buildVolumePill();
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        vp.topMargin = px(12);
        vp.rightMargin = px(16);
        content.addView(volPill, vp);

        nowPlaying = buildNowPlaying();
        content.addView(nowPlaying, new FrameLayout.LayoutParams(-1, -1));
        blockedView = buildBlocked();
        content.addView(blockedView, new FrameLayout.LayoutParams(-1, -1));
        content.addView(buildNotice());

        kbSide = buildKeyboard();
        col.addView(kbSide, new LinearLayout.LayoutParams(-1, -2));

        root.setFocusableInTouchMode(true);
        root.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        ready = false;
        host.removeAllViews();
        host.addView(root, new FrameLayout.LayoutParams(-1, -1));
        if (typedFocus) search.requestFocus(); else root.requestFocus();
        h.post(new Runnable() { public void run() { ready = true; } });
        showMedia();
        showVolumeText();
        sync();
    }

    Icon iconButton(int kind, View.OnClickListener l) {
        Icon i = new Icon(this, kind);
        i.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(56), px(56));
        p.leftMargin = px(3);
        p.rightMargin = px(3);
        bar.addView(i, p);
        return i;
    }

    void buildBar() {
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(13), px(10), px(13), px(10));

        bBack = iconButton(Icon.BACK, new View.OnClickListener() { public void onClick(View v) { if (canBack) session.goBack(); } });
        bHome = iconButton(Icon.HOME, new View.OnClickListener() { public void onClick(View v) { load(SITE); } });
        bSubs = iconButton(Icon.SUBS, new View.OnClickListener() { public void onClick(View v) { load(SUBS); } });
        bYou = iconButton(Icon.LIBRARY, new View.OnClickListener() { public void onClick(View v) { load(YOU); } });

        searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(px(20), 0, px(20), 0);
        Icon mag = new Icon(this, Icon.SEARCH);
        mag.color = DIM;
        mag.scale = 22f / 28f;
        mag.setClickable(false);
        searchBox.addView(mag, new LinearLayout.LayoutParams(px(24), px(24)));
        search = new EditText(this);
        search.setBackground(null);
        search.setTextColor(TEXT);
        search.setHintTextColor(OFF);
        search.setHint("Search YouTube");
        search.setTextSize(19);
        search.setSingleLine(true);
        search.setSelectAllOnFocus(true);
        search.setPadding(px(12), 0, 0, 0);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        noCarKeyboard(search);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int id, KeyEvent e) {
                if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) go();
                return true;
            }
        });
        search.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                searchBox.setBackground(round(CARD, 26, has ? ACCENT : EDGE));
                hideCarKeyboard();
                if (has && ready) { kbField = search; showKeyboard(true); }
            }
        });
        search.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { hideCarKeyboard(); kbField = search; showKeyboard(true); }
        });
        searchBox.setBackground(round(CARD, 26, EDGE));
        searchBox.addView(search, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, px(52), 1);
        sp.leftMargin = px(8);
        sp.rightMargin = px(8);
        bar.addView(searchBox, sp);

        bQuality = iconButton(Icon.QUALITY, new View.OnClickListener() { public void onClick(View v) { send("quality"); } });
        bFull = iconButton(Icon.FULL, new View.OnClickListener() { public void onClick(View v) { send("full"); } });
        bVol = iconButton(Icon.SPEAKER, new View.OnClickListener() { public void onClick(View v) { showVolume(volPill.getVisibility() != View.VISIBLE); } });
        bKb = iconButton(Icon.KEYBOARD, new View.OnClickListener() { public void onClick(View v) { showKeyboard(!kbOpen); } });
        bClose = iconButton(Icon.CLOSE, new View.OnClickListener() { public void onClick(View v) { close(); } });
    }

    void noCarKeyboard(EditText e) {
        try {
            Method m = android.widget.TextView.class.getMethod("setShowSoftInputOnFocus", boolean.class);
            m.invoke(e, false);
        } catch (Throwable t) {
            try {
                Method m = android.widget.TextView.class.getDeclaredMethod("setShowSoftInputOnFocus", boolean.class);
                m.setAccessible(true);
                m.invoke(e, false);
            } catch (Throwable t2) { }
        }
    }

    void hideCarKeyboard() {
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null && getWindow() != null && getWindow().getDecorView() != null)
            im.hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
    }

    // ---------------------------------------------------------------- log

    /* What the app does, no web addresses: /data/nemesis/logs/deflight.yt.app/youtube.log (NEMESIS Manager -> Logs). */
    static void L(String what) {
        String line = new java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(new java.util.Date()) + " " + what;
        android.util.Log.i("Gen5WYouTube", what);
        try {
            java.io.File f = new java.io.File("/data/nemesis/logs/deflight.yt.app/youtube.log");
            if (f.getParentFile().canWrite()) {
                if (f.length() > 1024 * 1024) f.renameTo(new java.io.File(f.getParentFile(), "youtube.log.1"));
                java.io.FileWriter w = new java.io.FileWriter(f, true);
                w.write(line + "\n");
                w.close();
            }
        } catch (Throwable t) { }
    }

    // ---------------------------------------------------------------- engine

    /* Engine prefs GeckoView has no setter for, passed the way the Browser does (its config file is skipped below Android 5). */
    static Object enginePref(GeckoRuntimeSettings settings, String name, Object value) {
        try {
            Class<?> pref = Class.forName("org.mozilla.geckoview.RuntimeSettings$Pref");
            java.lang.reflect.Constructor<?> c = pref.getDeclaredConstructor(
                    Class.forName("org.mozilla.geckoview.RuntimeSettings"), String.class, Object.class);
            c.setAccessible(true);
            Object o = c.newInstance(settings, name, value);
            L("engine pref " + name + " = " + value);
            return o;
        } catch (Throwable t) {
            L("engine pref " + name + " failed: " + t);
            return null;
        }
    }

    /* Changes an engine pref while the engine runs (RuntimeSettings$Pref.commit, as GeckoView's own setters do). */
    static void commitPref(Object pref, Object value) {
        if (pref == null) return;
        try {
            Method m = pref.getClass().getDeclaredMethod("commit", Object.class);
            m.setAccessible(true);
            m.invoke(pref, value);
            L("engine pref now " + value + " (" + pref.getClass().getField("name").get(pref) + ")");
        } catch (Throwable t) {
            L("engine pref change failed: " + t);
        }
    }

    // ---------------------------------------------------------------- the car's built-in modem

    /*
     * The app never uses the car's built-in mobile data. A connection is the modem when Android reports it as mobile
     * data, or its network interface is rmnet (the car's cellular link, as HMG-API names it). Wi-Fi, a phone's
     * Bluetooth connection and anything else are allowed. Android 4.4 can't tie one app to one network, so while the
     * modem is the active connection every request the engine makes goes to a proxy that doesn't exist
     * (127.0.0.1:9) and nothing gets out; the page is covered and paused. When Wi-Fi or the phone is back, the proxy
     * is lifted and the page reloads. Checked on every network change and every second (the poll).
     */
    static Object proxyType;
    static boolean blocked;
    View blockedView;

    boolean modem() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo n = cm.getActiveNetworkInfo();
            if (n == null || !n.isConnected()) return false;   // no connection: nothing to block
            int t = n.getType();
            if (t == android.net.ConnectivityManager.TYPE_MOBILE || t == android.net.ConnectivityManager.TYPE_MOBILE_DUN
                    || t == android.net.ConnectivityManager.TYPE_MOBILE_HIPRI || t == android.net.ConnectivityManager.TYPE_MOBILE_MMS
                    || t == android.net.ConnectivityManager.TYPE_MOBILE_SUPL) return true;
            try {
                Object lp = cm.getClass().getMethod("getActiveLinkProperties").invoke(cm);
                Object ifn = lp == null ? null : lp.getClass().getMethod("getInterfaceName").invoke(lp);
                if (ifn != null && ifn.toString().startsWith("rmnet")) return true;
            } catch (Throwable t2) { }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    void checkNetwork() {
        boolean m = modem();
        if (m == blocked) return;
        blocked = m;
        L(m ? "car modem active: blocked" : "car modem not active: allowed");
        commitPref(proxyType, Integer.valueOf(m ? 1 : 0));
        if (m) {
            if (media != null) media.pause();
            if (fullScreen) leaveFullScreen();
            kbOpen = false;
        } else if (session != null) {
            session.reload();
        }
        sync();
    }

    final BroadcastReceiver netRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { checkNetwork(); }
    };

    View buildBlocked() {
        LinearLayout cover = new LinearLayout(this);
        cover.setOrientation(LinearLayout.VERTICAL);
        cover.setGravity(Gravity.CENTER);
        cover.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG, BG2}));
        cover.setClickable(true);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(px(48), px(28), px(48), px(28));
        card.setBackground(round(CARD, 16, EDGE));
        card.addView(text("No Wi-Fi or phone connection", 30, TEXT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = px(12);
        TextView why = text("YouTube doesn't use the car's built-in mobile data. Connect the head unit to Wi-Fi or your phone.", 18, DIM);
        why.setGravity(Gravity.CENTER);
        why.setMaxWidth(px(720));
        card.addView(why, lp);
        cover.addView(card, new LinearLayout.LayoutParams(-2, -2));
        return cover;
    }

    class Gecko extends GeckoView {
        Gecko(Context c) { super(c); }
        @Override public boolean onCheckIsTextEditor() { return false; }
    }

    boolean online() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo n = cm.getActiveNetworkInfo();
            return n != null && n.isConnected();
        } catch (Throwable t) { return true; }
    }

    void load(String u) {
        if (u == null) return;
        if (!online()) say("No internet. Connect the head unit to Wi-Fi or your phone.");
        session.loadUri(u);
    }

    void makeEngine() {
        if (runtime == null) {
            GeckoRuntimeSettings settings = new GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .consoleOutput(false)
                    .remoteDebuggingEnabled(false)
                    .inputAutoZoomEnabled(false)
                    .doubleTapZoomingEnabled(false)
                    .loginAutofillEnabled(false)
                    .preferredColorScheme(night() ? GeckoRuntimeSettings.COLOR_SCHEME_DARK : GeckoRuntimeSettings.COLOR_SCHEME_LIGHT)
                    .build();
            // the Mali driver flickers without these (see Gen5W Web Browser)
            enginePref(settings, "gfx.webrender.max-partial-present-rects", Integer.valueOf(0));
            enginePref(settings, "gfx.webrender.allow-partial-present-buffer-age", Boolean.FALSE);
            // the page helper may go full screen without a tap (a video that starts while parked)
            enginePref(settings, "full-screen-api.allow-trusted-requests-only", Boolean.FALSE);
            enginePref(settings, "full-screen-api.warning.timeout", Integer.valueOf(0));
            // the car's modem: a proxy that goes nowhere, switched on while the modem is the connection (checkNetwork)
            proxyType = enginePref(settings, "network.proxy.type", Integer.valueOf(0));
            enginePref(settings, "network.proxy.http", "127.0.0.1");
            enginePref(settings, "network.proxy.http_port", Integer.valueOf(9));
            enginePref(settings, "network.proxy.ssl", "127.0.0.1");
            enginePref(settings, "network.proxy.ssl_port", Integer.valueOf(9));
            enginePref(settings, "network.proxy.share_proxy_settings", Boolean.FALSE);
            enginePref(settings, "network.proxy.no_proxies_on", "");
            // nothing goes out behind the page: no video calls, link lookups ahead of time, connectivity checks or DNS over HTTPS
            enginePref(settings, "media.peerconnection.enabled", Boolean.FALSE);
            enginePref(settings, "network.prefetch-next", Boolean.FALSE);
            enginePref(settings, "network.dns.disablePrefetch", Boolean.TRUE);
            enginePref(settings, "network.predictor.enabled", Boolean.FALSE);
            enginePref(settings, "network.http.speculative-parallel-limit", Integer.valueOf(0));
            enginePref(settings, "network.connectivity-service.enabled", Boolean.FALSE);
            enginePref(settings, "network.captive-portal-service.enabled", Boolean.FALSE);
            enginePref(settings, "network.trr.mode", Integer.valueOf(5));
            runtime = GeckoRuntime.create(getApplicationContext(), settings);
        }
        if (session == null) {
            session = new GeckoSession(new GeckoSessionSettings.Builder()
                    .suspendMediaWhenInactive(false)
                    .useTrackingProtection(true)
                    .build());
            session.open(runtime);
            port = null;
        }
        if (helper == null) {
            runtime.getWebExtensionController().ensureBuiltIn("resource://android/assets/yt/", "yt@deflight.yt.app")
                    .accept(new GeckoResult.Consumer<WebExtension>() {
                        public void accept(WebExtension e) { helper = e; L("helper ready"); hookHelper(); }
                    }, new GeckoResult.Consumer<Throwable>() {
                        public void accept(Throwable t) { L("helper failed: " + t); }
                    });
        } else hookHelper();

        gv = new Gecko(this);
        gv.setSession(session);
        gv.setAutofillEnabled(false);
        gv.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    if (search != null && search.hasFocus()) gv.requestFocus();
                    if (fullScreen) flashBack();
                }
                return false;
            }
        });

        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public void onLocationChange(GeckoSession s, String u, java.util.List<GeckoSession.PermissionDelegate.ContentPermission> perms) { url = u; sync(); }
            @Override public void onCanGoBack(GeckoSession s, boolean v) { canBack = v; sync(); }
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, GeckoSession.NavigationDelegate.LoadRequest r) {
                String u = r.uri == null ? "" : r.uri.toLowerCase();
                boolean web = u.startsWith("http:") || u.startsWith("https:") || u.startsWith("about:")
                        || u.startsWith("data:") || u.startsWith("blob:") || u.startsWith("javascript:");
                return GeckoResult.fromValue(web ? AllowOrDeny.ALLOW : AllowOrDeny.DENY); // intent:, market: have nowhere to go
            }
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s, final String u) {
                h.post(new Runnable() { public void run() { load(u); } });
                return null;
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession s, boolean on) {
                L("full screen " + on);
                fullScreen = on && !driving;
                if (!fullScreen) fsBack.setVisibility(View.GONE); else flashBack();
                sync();
            }
            @Override public void onCrash(GeckoSession s) { restartSession(); }
            @Override public void onKill(GeckoSession s) { restartSession(); }
        });
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s, ContentPermission p) {
                boolean autoplay = p.permission == PERMISSION_AUTOPLAY_AUDIBLE || p.permission == PERMISSION_AUTOPLAY_INAUDIBLE;
                return GeckoResult.fromValue(autoplay ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY);
            }
        });
        session.setMediaSessionDelegate(new MediaSession.Delegate() {
            @Override public void onActivated(GeckoSession s, MediaSession m) { media = m; }
            @Override public void onDeactivated(GeckoSession s, MediaSession m) { if (media == m) { media = null; playing = false; showMedia(); } }
            @Override public void onMetadata(GeckoSession s, MediaSession m, MediaSession.Metadata md) {
                mediaTitle = md == null ? null : md.title;
                mediaArtist = md == null ? null : md.artist;
                showMedia();
            }
            @Override public void onPositionState(GeckoSession s, MediaSession m, MediaSession.PositionState p) {
                duration = p.duration; position = p.position; positionAt = SystemClock.uptimeMillis();
                showMedia();
            }
            @Override public void onPlay(GeckoSession s, MediaSession m) {
                L("media play"); media = m; playing = true; positionAt = SystemClock.uptimeMillis(); takeCarAudio(); showMedia(); }
            @Override public void onPause(GeckoSession s, MediaSession m) { L("media pause"); playing = false; showMedia(); }
            @Override public void onStop(GeckoSession s, MediaSession m) { playing = false; showMedia(); }
        });
        session.getTextInput().setDelegate(new GeckoSession.TextInputDelegate() {
            @Override public void restartInput(GeckoSession s, int reason) { pageInput = null; }
            @Override public void showSoftInput(GeckoSession s) {
                if (driving) return;
                if (search != null && search.hasFocus()) return;
                kbField = null;
                showKeyboard(true);
            }
            @Override public void hideSoftInput(GeckoSession s) { if (kbField == null && kbOpen) showKeyboard(false); }
        });
    }

    /* messages from the page helper (assets/yt/page.js) come through a port it opens */
    void hookHelper() {
        if (helper == null || session == null) return;
        session.getWebExtensionController().setMessageDelegate(helper, new WebExtension.MessageDelegate() {
            @Override public void onConnect(WebExtension.Port p) {
                port = p;
                L("helper connected");
                p.setDelegate(new WebExtension.PortDelegate() {
                    @Override public void onPortMessage(Object m, WebExtension.Port from) { }
                    @Override public void onDisconnect(WebExtension.Port from) { if (port == from) port = null; }
                });
                send("driving", driving);
                sendVolume();
            }
        }, "yt");
    }

    void send(String cmd) { send(cmd, null); }

    void send(String cmd, Boolean on) {
        if (port == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("cmd", cmd);
            if (on != null) o.put("on", on.booleanValue());
            port.postMessage(o);
        } catch (Throwable t) { L("send " + cmd + " failed: " + t); }
    }

    // ---------------------------------------------------------------- YouTube's own volume

    /*
     * YouTube's sound on its own, 0-200% of the car's media volume, in steps of 10%. The car's knob still sets the
     * car's level. The page helper (assets/yt/page.js) turns the video down with its own volume, and up past 100%
     * through a gain stage (Web Audio). Kept in /data/nemesis/yt.app/settings.properties, so it stays through updates.
     */
    static final int VOL_MIN = 0, VOL_MAX = 200, VOL_STEP = 10;
    static int volume = -1;
    static final java.io.File SETTINGS = new java.io.File("/data/nemesis/yt.app/settings.properties");

    static int volume() {
        if (volume >= 0) return volume;
        volume = 100;
        try {
            java.util.Properties pr = new java.util.Properties();
            java.io.FileInputStream in = new java.io.FileInputStream(SETTINGS);
            pr.load(in);
            in.close();
            volume = Math.max(VOL_MIN, Math.min(VOL_MAX, Integer.parseInt(pr.getProperty("volume", "100").trim())));
        } catch (Throwable t) { }
        return volume;
    }

    void setVolume(int v) {
        volume = Math.max(VOL_MIN, Math.min(VOL_MAX, v));
        try {
            java.util.Properties pr = new java.util.Properties();
            pr.setProperty("volume", String.valueOf(volume));
            java.io.FileOutputStream out = new java.io.FileOutputStream(SETTINGS);
            pr.store(out, "Gen5W YouTube App");
            out.close();
        } catch (Throwable t) { L("volume not saved: " + t); }
        L("volume " + volume + "%");
        sendVolume();
        showVolumeText();
        if (volPill != null && volPill.getVisibility() == View.VISIBLE) { h.removeCallbacks(hideVolume); h.postDelayed(hideVolume, 5000); }
    }

    void sendVolume() {
        if (port == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("cmd", "volume");
            o.put("level", volume());
            port.postMessage(o);
        } catch (Throwable t) { L("send volume failed: " + t); }
    }

    void showVolumeText() {
        String t = volume() + "%";
        if (volText != null) volText.setText(t);
        if (npVolText != null) npVolText.setText("Volume " + t);
    }

    final Runnable hideVolume = new Runnable() { public void run() { showVolume(false); } };

    void showVolume(boolean show) {
        if (volPill == null) return;
        volPill.setVisibility(show ? View.VISIBLE : View.GONE);
        h.removeCallbacks(hideVolume);
        if (show) h.postDelayed(hideVolume, 5000);
        sync();
    }

    /** minus, the level, plus */
    LinearLayout volumeRow(int size) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Icon minus = new Icon(this, Icon.MINUS);
        minus.ring = true;
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { setVolume(volume() - VOL_STEP); } });
        Icon plus = new Icon(this, Icon.PLUS);
        plus.ring = true;
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { setVolume(volume() + VOL_STEP); } });
        TextView level = text("", 20, TEXT);
        level.setGravity(Gravity.CENTER);
        level.setMinWidth(px(150));
        row.addView(minus, new LinearLayout.LayoutParams(px(size), px(size)));
        row.addView(level, new LinearLayout.LayoutParams(-2, -2));
        row.addView(plus, new LinearLayout.LayoutParams(px(size), px(size)));
        return row;
    }

    LinearLayout buildVolumePill() {
        LinearLayout pill = volumeRow(56);
        volText = (TextView) pill.getChildAt(1);
        pill.setPadding(px(12), px(8), px(12), px(8));
        pill.setBackground(round(PILL, 36, EDGE));
        pill.setClickable(true);
        pill.setVisibility(View.GONE);
        return pill;
    }

    void restartSession() {
        h.post(new Runnable() { public void run() {
            try { gv.releaseSession(); } catch (Throwable t) { }
            try { session.close(); } catch (Throwable t) { }
            session = null;
            media = null;
            playing = false;
            String back = url;
            makeEngine();
            build();
            load(back != null ? back : SITE);
        } });
    }

    InputConnection pageInput() {
        if (pageInput == null) pageInput = session.getTextInput().onCreateInputConnection(new EditorInfo());
        return pageInput;
    }

    // ---------------------------------------------------------------- search, full screen

    void go() {
        String t = search.getText().toString().trim();
        if (t.length() == 0) return;
        try { load(SEARCH + URLEncoder.encode(t, "UTF-8")); } catch (Exception e) { load(SITE); }
        search.setText("");
        gv.requestFocus();
        showKeyboard(false);
    }

    boolean watching() { return url != null && url.contains("youtube.com/watch"); }

    final Runnable hideBack = new Runnable() { public void run() { if (fsBack != null) fsBack.setVisibility(View.GONE); } };

    void flashBack() {
        if (fsBack == null) return;
        fsBack.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideBack);
        h.postDelayed(hideBack, 3000);
    }

    void leaveFullScreen() {
        send("exitfull");
        session.exitFullScreen();
    }

    /** bar, keyboard and covers to match the state */
    void sync() {
        if (bar == null) return;
        boolean on = !driving;
        bBack.color = !on ? GONE : canBack ? TEXT : OFF;
        for (Icon i : new Icon[]{bHome, bSubs, bYou, bVol, bKb}) i.color = on ? TEXT : GONE;
        bQuality.color = bFull.color = !on ? GONE : watching() ? TEXT : OFF;
        bKb.active = kbOpen && on;
        bClose.color = DIM;
        bVol.active = on && volPill != null && volPill.getVisibility() == View.VISIBLE;
        if (!on && volPill != null) volPill.setVisibility(View.GONE);
        for (Icon i : new Icon[]{bBack, bHome, bSubs, bYou, bQuality, bFull, bVol, bKb, bClose}) {
            i.setEnabled(on || i == bClose);
            i.invalidate();
        }
        search.setEnabled(on);
        search.setHint(on ? "Search YouTube" : "Driving: sound only");
        kbSide.setVisibility(kbOpen && on && !fullScreen ? View.VISIBLE : View.GONE);
        nowPlaying.setVisibility(on ? View.GONE : View.VISIBLE);
        if (blockedView != null) blockedView.setVisibility(blocked ? View.VISIBLE : View.GONE);
        bar.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
        barLine.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
    }

    // ---------------------------------------------------------------- now playing (driving)

    View buildNowPlaying() {
        LinearLayout cover = new LinearLayout(this);
        cover.setOrientation(LinearLayout.VERTICAL);
        cover.setGravity(Gravity.CENTER);
        cover.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{BG, BG2}));
        cover.setClickable(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(px(48), px(24), px(48), px(24));
        card.setBackground(round(CARD, 16, EDGE));

        TextView label = text("NOW PLAYING", 15, ACCENT);
        label.setTypeface(null, Typeface.BOLD);
        card.addView(label);
        npTitle = text("", 30, TEXT);
        npTitle.setSingleLine(true);
        npTitle.setEllipsize(TextUtils.TruncateAt.END);
        npTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(px(720), -2);
        tp.topMargin = px(8);
        card.addView(npTitle, tp);
        npArtist = text("", 19, DIM);
        npArtist.setSingleLine(true);
        npArtist.setEllipsize(TextUtils.TruncateAt.END);
        npArtist.setGravity(Gravity.CENTER);
        card.addView(npArtist, new LinearLayout.LayoutParams(px(720), -2));

        npTrack = new LinearLayout(this);
        npTrack.setBackground(round(KEY2, 3, 0));
        npTrack.setWeightSum(1000);
        npFill = new View(this);
        npFill.setBackground(round(ACCENT, 3, 0));
        npTrack.addView(npFill, new LinearLayout.LayoutParams(0, -1, 0));
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(px(720), px(6));
        trp.topMargin = px(12);
        trp.bottomMargin = px(12);
        card.addView(npTrack, trp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Icon prev = new Icon(this, Icon.PREV);
        prev.ring = true;
        prev.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (media != null) media.previousTrack(); } });
        npPlay = new Icon(this, Icon.PAUSE);
        npPlay.active = true;
        npPlay.scale = 44f / 28f;
        npPlay.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (media == null) return;
            if (playing) media.pause(); else { takeCarAudio(); media.play(); }
        } });
        Icon next = new Icon(this, Icon.NEXT);
        next.ring = true;
        next.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (media != null) media.nextTrack(); } });
        row.addView(prev, new LinearLayout.LayoutParams(px(80), px(80)));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(px(104), px(104));
        pp.leftMargin = px(40);
        pp.rightMargin = px(40);
        row.addView(npPlay, pp);
        row.addView(next, new LinearLayout.LayoutParams(px(80), px(80)));
        card.addView(row);

        // YouTube's own volume, also while driving
        LinearLayout vrow = volumeRow(56);
        npVolText = (TextView) vrow.getChildAt(1);
        LinearLayout.LayoutParams vrp = new LinearLayout.LayoutParams(-2, -2);
        vrp.topMargin = px(10);
        card.addView(vrow, vrp);

        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-2, -2);
        hp.topMargin = px(10);
        card.addView(text("Video comes back at the same spot when you shift to Park.", 16, DIM), hp);
        cover.addView(card, new LinearLayout.LayoutParams(-2, -2));
        return cover;
    }

    void showMedia() {
        if (npTitle == null) return;
        npTitle.setText(TextUtils.isEmpty(mediaTitle) ? "Nothing playing" : mediaTitle);
        npArtist.setText(mediaArtist == null ? "" : mediaArtist);
        npPlay.kind = playing ? Icon.PAUSE : Icon.PLAY;
        npPlay.shape();
        npPlay.invalidate();
        double pos = position + (playing ? (SystemClock.uptimeMillis() - positionAt) / 1000.0 : 0);
        int w = duration > 0 ? (int) Math.max(0, Math.min(1000, pos * 1000 / duration)) : 0;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) npFill.getLayoutParams();
        lp.weight = w;
        npFill.setLayoutParams(lp);
    }

    // ---------------------------------------------------------------- notice

    void say(final String msg) {
        h.post(new Runnable() { public void run() {
            if (notice == null) return;
            notice.setText(msg);
            notice.setVisibility(View.VISIBLE);
            h.removeCallbacks(hideNotice);
            h.postDelayed(hideNotice, 5000);
        } });
    }

    final Runnable hideNotice = new Runnable() { public void run() { if (notice != null) notice.setVisibility(View.GONE); } };

    View buildNotice() {
        notice = text("", 18, TEXT);
        notice.setBackground(round(PILL, 24, EDGE));
        notice.setPadding(px(28), px(12), px(28), px(12));
        notice.setVisibility(View.GONE);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = px(20);
        notice.setLayoutParams(p);
        return notice;
    }

    // ---------------------------------------------------------------- keyboard

    static final String SHIFT = "\u0001shift", BKSP = "\u0001bksp", ENTER = "\u0001enter", HIDE = "\u0001hide",
            NUM = "\u0001num", SPACE = " ";

    String[][] layout() {
        if (numbers) return new String[][]{
                {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
                {"-", "_", ":", ";", "(", ")", "&", "?", "!", BKSP},
                {"#", "$", "%", "=", "+", "'", "\"", ",", ".", "/"},
                {NUM, "@", SPACE, ENTER, HIDE}};
        return new String[][]{
                {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
                {"a", "s", "d", "f", "g", "h", "j", "k", "l", BKSP},
                {SHIFT, "z", "x", "c", "v", "b", "n", "m", ",", "."},
                {NUM, "'", SPACE, ENTER, HIDE}};
    }

    View buildKeyboard() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(BG);
        panel.setPadding(px(16), px(6), px(16), px(8));
        panel.setClickable(true);
        kbRows = panel;
        fillKeyboard();
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(panel, new FrameLayout.LayoutParams(-1, -2));
        wrap.addView(line(), new FrameLayout.LayoutParams(-1, Math.max(1, (int) dp), Gravity.TOP));
        return wrap;
    }

    void fillKeyboard() {
        kbRows.removeAllViews();
        for (String[] keys : layout()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            for (final String k : keys) {
                int w = k.equals(SPACE) ? 380 : k.equals(ENTER) ? 160 : k.equals(HIDE) || k.equals(NUM) ? 100
                        : k.equals(BKSP) || k.equals(SHIFT) ? 90 : 68;
                Key key = new Key(this, k);
                key.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { press(k); } });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(w), px(40));
                p.leftMargin = px(3);
                p.rightMargin = px(3);
                row.addView(key, p);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = px(5);
            kbRows.addView(row, rp);
        }
    }

    void showKeyboard(boolean show) {
        kbOpen = show;
        if (show) { hideCarKeyboard(); fillKeyboard(); } // the Enter key reads Search or Enter, by where it types
        else if (search.hasFocus()) gv.requestFocus();
        sync();
    }

    void press(String k) {
        if (search.hasFocus()) kbField = search;
        if (k.equals(HIDE)) { showKeyboard(false); return; }
        if (k.equals(SHIFT)) { upper = !upper; fillKeyboard(); return; }
        if (k.equals(NUM)) { numbers = !numbers; fillKeyboard(); return; }
        if (k.equals(BKSP)) {
            EditText f = kbField;
            if (f != null) {
                int s = f.getSelectionStart(), e = f.getSelectionEnd();
                if (s < 0) s = e = f.length();
                if (s != e) f.getText().delete(Math.min(s, e), Math.max(s, e));
                else if (s > 0) f.getText().delete(s - 1, s);
            } else pageKey(KeyEvent.KEYCODE_DEL);
            return;
        }
        if (k.equals(ENTER)) {
            if (kbField == search) go();
            else { pageKey(KeyEvent.KEYCODE_ENTER); showKeyboard(false); }
            return;
        }
        String t = k.length() == 1 && Character.isLetter(k.charAt(0)) && upper ? k.toUpperCase() : k;
        EditText f = kbField;
        if (f != null) {
            if (!f.hasFocus()) f.requestFocus();
            int s = f.getSelectionStart(), e = f.getSelectionEnd();
            if (s < 0) s = e = f.length();
            f.getText().replace(Math.min(s, e), Math.max(s, e), t);
        } else {
            InputConnection ic = pageInput();
            if (ic != null) ic.commitText(t, 1);
        }
        if (upper && t.length() == 1 && Character.isLetter(t.charAt(0))) { upper = false; fillKeyboard(); }
    }

    void pageKey(int code) {
        InputConnection ic = pageInput();
        if (ic == null) return;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    class Key extends View {
        final String k;
        final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
                words = new Paint(Paint.ANTI_ALIAS_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path icon = new Path();

        Key(Context c, String k) {
            super(c);
            this.k = k;
            setClickable(true);
            boolean special = k.length() > 1 || k.equals(SPACE);
            boolean lit = (k.equals(SHIFT) && upper) || (k.equals(NUM) && numbers);
            boolean go = k.equals(ENTER);
            bg.setColor(lit || go ? ACCENT : special && !k.equals(SPACE) ? KEY2 : KEY);
            edge.setColor(EDGE);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, dp));
            int fg = lit || go ? ON_ACCENT : TEXT;
            words.setColor(fg);
            words.setTextAlign(Paint.Align.CENTER);
            words.setTextSize((k.length() > 1 ? 16 : 20) * getResources().getDisplayMetrics().scaledDensity);
            if (go) words.setTypeface(Typeface.DEFAULT_BOLD);
            ink.setColor(fg);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
            if (k.equals(SHIFT)) { icon.moveTo(12, 4); icon.lineTo(4, 12); icon.lineTo(8, 12); icon.lineTo(8, 19); icon.lineTo(16, 19); icon.lineTo(16, 12); icon.lineTo(20, 12); icon.close(); }
            else if (k.equals(BKSP)) { icon.moveTo(21, 5); icon.lineTo(9, 5); icon.lineTo(3, 12); icon.lineTo(9, 19); icon.lineTo(21, 19); icon.close(); icon.moveTo(12, 9); icon.lineTo(18, 15); icon.moveTo(18, 9); icon.lineTo(12, 15); }
            else if (k.equals(HIDE)) { icon.addRoundRect(new RectF(3, 3, 21, 13), 2, 2, Path.Direction.CW); icon.moveTo(7, 8); icon.lineTo(17, 8); icon.moveTo(8, 17); icon.lineTo(12, 21); icon.lineTo(16, 17); }
        }

        String label() {
            if (k.equals(NUM)) return numbers ? "abc" : "123";
            if (k.equals(SPACE)) return "Space";
            if (k.equals(ENTER)) return kbField == search ? "Search" : "Enter"; // the page's own fields (sign-in...) get Enter
            return upper && k.length() == 1 ? k.toUpperCase() : k;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), r = 8 * dp;
            RectF box = new RectF(0.5f, 0.5f, w - 0.5f, hh - 0.5f);
            c.drawRoundRect(box, r, r, bg);
            c.drawRoundRect(box, r, r, edge);
            if (!icon.isEmpty()) {
                float s = 24 * dp / 24f;
                c.save();
                c.translate((w - 24 * dp) / 2, (hh - 24 * dp) / 2);
                c.scale(s, s);
                c.drawPath(icon, ink);
                c.restore();
            } else {
                Paint.FontMetrics fm = words.getFontMetrics();
                c.drawText(label(), w / 2, hh / 2 - (fm.ascent + fm.descent) / 2, words);
            }
        }

        @Override public void setPressed(boolean p) { super.setPressed(p); setAlpha(p ? 0.6f : 1f); }
    }

    // ---------------------------------------------------------------- driving

    final BroadcastReceiver regRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            setDriving(ENTER_REG.equals(i.getAction()) || readRegulation() == 1);
        }
    };

    final Runnable poll = new Runnable() {
        public void run() {
            int s = readRegulation();
            if (s >= 0) setDriving(s == 1);
            checkNetwork();
            if (carAudio) openGate(); // the car rewrites the gate on every source change
            if (playing) showMedia();
            h.postDelayed(this, 1000);
        }
    };

    Object regMgr;
    Method regStatus;
    boolean regTried;

    /** com.hkmc.regulation.RegulationActivityManager: 1 = restricted (driving), -1 = unknown */
    int readRegulation() {
        try {
            if (!regTried) {
                regTried = true;
                Class<?> c = Class.forName("com.hkmc.regulation.RegulationActivityManager");
                Method gi = null;
                for (Method m : c.getMethods()) if (m.getName().equals("getInstance")) { gi = m; if (m.getParameterTypes().length == 1) break; }
                if (gi != null) regMgr = gi.getParameterTypes().length == 1 ? gi.invoke(null, getApplicationContext()) : gi.invoke(null);
                regStatus = c.getMethod("getStatus");
            }
            if (regMgr == null || regStatus == null) return -1;
            Object v = regStatus.invoke(regMgr);
            return v instanceof Number ? ((Number) v).intValue() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** driving: the video is covered by "now playing" and the sound keeps going; parked: the video comes back, full screen */
    void setDriving(boolean d) {
        if (d == driving) return;
        L("driving " + d);
        driving = d;
        send("driving", d);
        if (d) {
            kbOpen = false;
            if (fullScreen) leaveFullScreen();
            fullScreen = false;
            fsBack.setVisibility(View.GONE);
            hideCarKeyboard();
            if (search.hasFocus()) gv.requestFocus();
            showMedia();
        } else if (watching()) {
            h.postDelayed(new Runnable() { public void run() { if (!driving) send("full"); } }, 500);
        }
        sync();
    }

    // ---------------------------------------------------------------- car audio

    /*
     * As in Gen5W Web Browser: take audio focus with the Music Streaming mode (130), unmute AV
     * (MicomAudioManager.setMute(3)), open the gate ("track_exclusive=50", re-applied every second).
     * Another source taking focus pauses the video; closing the app gives the previous source back
     * only when nothing is playing.
     */
    static final int MODE_MUSICSTREAMING = 130;
    static boolean carAudio;
    Object micom;

    final android.media.AudioManager.OnAudioFocusChangeListener focusListener = new android.media.AudioManager.OnAudioFocusChangeListener() {
        public void onAudioFocusChange(int change) {
            L("audio focus change " + change);
            if (change < 0) { // another source took over (radio, CarPlay, a call...)
                carAudio = false;
                if (media != null) media.pause();
            }
        }
    };

    android.media.AudioManager am() { return (android.media.AudioManager) getApplicationContext().getSystemService(AUDIO_SERVICE); }

    void takeCarAudio() {
        if (carAudio) { openGate(); return; }
        android.media.AudioManager am = am();
        try { am.getClass().getMethod("setPermitAudioFocusOnCallState", boolean.class).invoke(am, true); } catch (Throwable t) { }
        int r = 0;
        try {
            r = (Integer) am.getClass().getMethod("requestAudioFocus", android.media.AudioManager.OnAudioFocusChangeListener.class,
                    int.class, int.class, int.class).invoke(am, focusListener, android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.AUDIOFOCUS_GAIN, MODE_MUSICSTREAMING);
        } catch (Throwable t) {
            r = am.requestAudioFocus(focusListener, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN);
        }
        L("audio focus request (mode 130): " + r);
        if (r != android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        carAudio = true;
        h.postDelayed(new Runnable() { public void run() { unmute(); openGate(); } }, 300);
        h.postDelayed(new Runnable() { public void run() { unmute(); openGate(); } }, 1000);
    }

    void unmute() {
        try {
            if (micom == null) micom = Class.forName("com.hkmc.media.MicomAudioManager").getConstructor(Context.class).newInstance(getApplicationContext());
            micom.getClass().getMethod("setMute", int.class).invoke(micom, 3);
        } catch (Throwable t) { }
    }

    void openGate() {
        try { am().setParameters("track_exclusive=50"); } catch (Throwable t) { }
    }

    void giveCarAudio() {
        if (!carAudio) return;
        carAudio = false;
        try { am().abandonAudioFocus(focusListener); } catch (Throwable t) { }
    }

    // ---------------------------------------------------------------- lifecycle

    /** Close: while a video plays the app goes behind and the sound keeps going; otherwise it closes */
    void close() {
        if (playing && carAudio) { L("close: keep playing"); moveTaskToBack(true); }
        else finish();
    }

    @Override protected void onResume() {
        super.onResume();
        L("resume");
        session.setActive(true);
        h.removeCallbacks(poll);
        h.post(poll);
    }

    @Override protected void onPause() {
        L("pause, playing " + playing);
        if (fullScreen) { session.exitFullScreen(); fullScreen = false; }
        // a playing video keeps going behind other screens (the gate is re-opened by the poll)
        if (!(playing && carAudio)) { h.removeCallbacks(poll); session.setActive(false); }
        super.onPause();
    }

    @Override protected void onDestroy() {
        try { unregisterReceiver(regRx); } catch (Exception e) { }
        try { unregisterReceiver(netRx); } catch (Exception e) { }
        h.removeCallbacksAndMessages(null);
        if (media != null) media.pause();
        giveCarAudio(); // the car's previous source comes back
        try { gv.releaseSession(); } catch (Throwable t) { }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (fullScreen) leaveFullScreen();
        else if (kbOpen) showKeyboard(false);
        else if (!driving && canBack) session.goBack();
        else close();
    }

    // ---------------------------------------------------------------- views

    TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** Round button with a line icon drawn on a 24-unit grid, like the mockup. */
    class Icon extends View {
        static final int BACK = 0, HOME = 1, SUBS = 2, LIBRARY = 3, SEARCH = 4, QUALITY = 5, FULL = 6, KEYBOARD = 7,
                CLOSE = 8, PREV = 9, PLAY = 10, PAUSE = 11, NEXT = 12, SPEAKER = 13, MINUS = 14, PLUS = 15;
        int kind;
        int color = TEXT;
        float stroke = 2, scale = 1;
        boolean active, ring, shadow, solid;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();

        Icon(Context c, int kind) {
            super(c);
            this.kind = kind;
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            setClickable(true);
            shape();
        }

        void shape() {
            Path q = path;
            q.reset();
            solid = false;
            switch (kind) {
                case BACK: q.moveTo(15, 5); q.lineTo(8, 12); q.lineTo(15, 19); break;
                case HOME: q.moveTo(4, 11); q.lineTo(12, 4); q.lineTo(20, 11); q.moveTo(6, 10); q.lineTo(6, 20); q.lineTo(18, 20); q.lineTo(18, 10); break;
                case SUBS: q.addRoundRect(new RectF(3, 7, 21, 20), 2, 2, Path.Direction.CW); q.moveTo(7, 3.5f); q.lineTo(17, 3.5f);
                    q.moveTo(10.5f, 11); q.lineTo(14.5f, 13.5f); q.lineTo(10.5f, 16); q.close(); break;
                case LIBRARY: q.moveTo(5, 4); q.lineTo(5, 20); q.moveTo(9.5f, 4); q.lineTo(9.5f, 20); q.moveTo(14, 5); q.lineTo(19, 20); break;
                case SEARCH: q.addCircle(11, 11, 6, Path.Direction.CW); q.moveTo(20, 20); q.lineTo(15.5f, 15.5f); break;
                case QUALITY: q.moveTo(4, 7); q.lineTo(13, 7); q.moveTo(19, 7); q.lineTo(20, 7); q.moveTo(4, 17); q.lineTo(7, 17); q.moveTo(13, 17); q.lineTo(20, 17);
                    q.addCircle(16, 7, 2.5f, Path.Direction.CW); q.addCircle(10, 17, 2.5f, Path.Direction.CW); break;
                case FULL: q.moveTo(4, 9); q.lineTo(4, 4); q.lineTo(9, 4); q.moveTo(20, 9); q.lineTo(20, 4); q.lineTo(15, 4);
                    q.moveTo(4, 15); q.lineTo(4, 20); q.lineTo(9, 20); q.moveTo(20, 15); q.lineTo(20, 20); q.lineTo(15, 20); break;
                case KEYBOARD: q.addRoundRect(new RectF(2, 6, 22, 18), 2, 2, Path.Direction.CW); q.moveTo(8, 14); q.lineTo(16, 14); break;
                case CLOSE: q.moveTo(6, 6); q.lineTo(18, 18); q.moveTo(18, 6); q.lineTo(6, 18); break;
                case PREV: solid = true; q.addRect(5, 5, 7.5f, 19, Path.Direction.CW); q.moveTo(19, 5); q.lineTo(9, 12); q.lineTo(19, 19); q.close(); break;
                case PLAY: solid = true; q.moveTo(8, 5); q.lineTo(19, 12); q.lineTo(8, 19); q.close(); break;
                case PAUSE: solid = true; q.addRect(6, 5, 10, 19, Path.Direction.CW); q.addRect(14, 5, 18, 19, Path.Direction.CW); break;
                case SPEAKER: q.moveTo(4, 9.5f); q.lineTo(8, 9.5f); q.lineTo(13, 5); q.lineTo(13, 19); q.lineTo(8, 14.5f); q.lineTo(4, 14.5f); q.close();
                    q.moveTo(16, 9); q.quadTo(18, 12, 16, 15); q.moveTo(18.5f, 6.5f); q.quadTo(22.5f, 12, 18.5f, 17.5f); break;
                case MINUS: q.moveTo(6, 12); q.lineTo(18, 12); break;
                case PLUS: q.moveTo(6, 12); q.lineTo(18, 12); q.moveTo(12, 6); q.lineTo(12, 18); break;
                case NEXT: solid = true; q.moveTo(5, 5); q.lineTo(15, 12); q.lineTo(5, 19); q.close(); q.addRect(16.5f, 5, 19, 19, Path.Direction.CW); break;
            }
            if (shadow) {
                setLayerType(View.LAYER_TYPE_SOFTWARE, null);
                p.setShadowLayer(3 * dp, 0, dp, 0xCC000000);
            }
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight();
            if (active) { bg.setColor(ACCENT); bg.setStyle(Paint.Style.FILL); c.drawCircle(w / 2, hh / 2, Math.min(w, hh) / 2, bg); }
            if (ring) { bg.setColor(EDGE); bg.setStyle(Paint.Style.STROKE); bg.setStrokeWidth(Math.max(1, dp)); c.drawCircle(w / 2, hh / 2, Math.min(w, hh) / 2 - dp, bg); }
            int col = active ? ON_ACCENT : color;
            float box = 28 * dp * scale * (ring ? 34f / 28f : 1);
            float s = box / 24f;
            c.save();
            c.translate((w - box) / 2, (hh - box) / 2);
            c.scale(s, s);
            p.setColor(col);
            if (shadow) p.setShadowLayer(3 * dp / s, 0, dp / s, 0xCC000000);
            if (solid) { p.setStyle(Paint.Style.FILL); c.drawPath(path, p); }
            else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                c.drawPath(path, p);
                if (kind == KEYBOARD) {
                    p.setStyle(Paint.Style.FILL);
                    for (int x = 6; x <= 18; x += 4) c.drawCircle(x, 10, 1.1f, p);
                }
            }
            c.restore();
        }

        @Override public void setPressed(boolean pr) { super.setPressed(pr); setAlpha(pr ? 0.6f : 1f); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!isEnabled()) return true;
            return super.onTouchEvent(e);
        }
    }
}
