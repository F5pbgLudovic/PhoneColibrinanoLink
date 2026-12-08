package fr.f5pbg.phonecolibrinanolink;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Écran principal, même aspect que PhoneSDRLink : la source n'est plus un WebSDR mais ColibrinanoLink (Options > Serveur distant).
 * Ligne 1 : COLIBRI (connexion), SET (filtres de ColibrinanoLink), REC, Muet, Verrou ; ligne 2 : fréquence (appui = clavier) et mode
 * (appui = mode, appui long = largeur) ; ligne 3 : PTT (un appui = émission, un second = réception), Bande, Pas ; ligne 4 : réglette ;
 * puis le spectre et la cascade de ColibrinanoLink (S-mètre en tête, zoom + / −).
 */
public class MainActivity extends Activity implements Net.Listener, SpecView.Host {
    final Net net = LinkService.net;
    SharedPreferences prefs;
    final Handler ui = new Handler(Looper.getMainLooper());
    TextView tvFreq, tvStatus; SpecView spec; FreqBar bar;
    Button btnCol, btnSet, btnRec, btnMute, btnLock, btnMode, btnPtt, btnBand, btnStep;
    boolean locked; double span = 48000; long lastTuneSend;
    Runnable setRefresh;   // fenêtre SET ouverte : remise à jour des boutons

    static final String[] MODE_NAMES = { "LSB", "USB", "CW", "DIG", "AM", "SAM", "FM" };
    static final int[] MODE_ORDER = { 0, 1, 2, 3, 4, 5, 6 };
    static final int[] STEPS = { 1, 10, 100, 1000, 2500, 5000, 6250, 8333, 9000, 10000, 12500, 20000, 25000, 50000, 100000, 1000000 };
    static final String[] AGC = { "AGC arrêt", "AGC rapide", "AGC moyen", "AGC lent" };
    static final Object[][] BANDS = {
        { "160 m", 1840000.0, 0 }, { "80 m", 3650000.0, 0 }, { "60 m", 5354500.0, 1 }, { "40 m", 7100000.0, 0 }, { "30 m", 10120000.0, 2 },
        { "20 m", 14200000.0, 1 }, { "17 m", 18120000.0, 1 }, { "15 m", 21200000.0, 1 }, { "12 m", 24940000.0, 1 }, { "10 m", 28500000.0, 1 },
        { "27 MHz (CB)", 27205000.0, 4 }, { "6 m", 50150000.0, 1 }, { "2 m", 144300000.0, 1 }, { "70 cm", 432200000.0, 1 } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("remote", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);   // volume = touches du téléphone, comme PhoneSDRLink
        span = prefs.getFloat("span", 48000f);
        net.audioMode = prefs.getInt("audio", 1); net.fps = prefs.getInt("fps", 15);   // par défaut : son compressé, 15 images/s (Wi-Fi comme 4G)
        build();
        net.listener = this;
        LinkService.onStopped = () -> ui.post(this::finishAndRemoveTask);
        List<String> perm = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) perm.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) perm.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!perm.isEmpty()) requestPermissions(perm.toArray(new String[0]), 1);
        applyExtras(getIntent());
        if (!net.isRunning()) { if (prefs.getString("host", "").isEmpty()) connectDialog(); else connect(); }
        ui.post(tick);
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (applyExtras(i)) connect(); }

    /** Essais par adb : am start … -e host 127.0.0.1 --ei port 7830 -e pw xxx [--ez set true] */
    boolean applyExtras(Intent i) {
        if (i == null) return false;
        if (i.getBooleanExtra("set", false)) { final int tab = i.getIntExtra("tab", 0); ui.postDelayed(() -> filtersDialog(tab), 2500); }
        if (!i.hasExtra("host")) return false;
        prefs.edit().putString("host", i.getStringExtra("host")).putInt("port", i.getIntExtra("port", 7830)).putString("pw", i.hasExtra("pw") ? i.getStringExtra("pw") : prefs.getString("pw", "")).apply();
        return true;
    }

    void connect() {
        String h = prefs.getString("host", ""); if (h.isEmpty()) return;
        LinkService.begin(this);
        net.start(h, prefs.getInt("port", 7830), prefs.getString("pw", ""));
    }

    @Override protected void onDestroy() { ui.removeCallbacks(tick); if (net.listener == this) net.listener = null; super.onDestroy(); }

    boolean blocked() { if (locked) Ui.toast(this, "🔒 Verrouillé : appuyez sur Verrou pour modifier"); return locked; }

    // ------------------------------------------------------------------ interface (disposition de PhoneSDRLink)
    void build() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Ui.bg());
        LinearLayout controls = new LinearLayout(this); controls.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 6); controls.setPadding(p, p, p, p);

        // Ligne 1 : COLIBRI, SET, REC, Muet, Verrou
        LinearLayout r1 = Ui.row(this);
        btnCol = Ui.button(this, "COLIBRI", v -> { if (!blocked()) connectDialog(); }); btnCol.setTypeface(Typeface.DEFAULT_BOLD);
        btnSet = Ui.button(this, "SET", v -> { if (!blocked()) filtersDialog(); }); btnSet.setTypeface(Typeface.DEFAULT_BOLD);
        btnRec = Ui.button(this, "● REC", v -> onRec());
        btnRec.setOnLongClickListener(v -> { Ui.message(this, "Enregistrements", "Les enregistrements (WAV, son reçu) sont dans :\n" + recDir().getAbsolutePath()); return true; });
        btnMute = Ui.button(this, "Muet", v -> { net.mute = !net.mute; updateButtons(); });
        btnLock = Ui.button(this, "", v -> { locked = !locked; updateButtons(); });
        btnLock.setOnLongClickListener(v -> { askQuit(); return true; });
        for (Button x : new Button[] { btnCol, btnSet, btnRec, btnMute, btnLock }) { x.setTextSize(13); x.setPadding(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0); }
        r1.addView(btnCol, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f, this, 2));
        r1.addView(btnSet, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f, this, 2));
        r1.addView(btnRec, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.95f, this, 2));
        r1.addView(btnMute, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f, this, 2));
        r1.addView(btnLock, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f, this, 2));
        controls.addView(r1);

        // Ligne 2 : fréquence (appui = clavier) et mode
        LinearLayout r2 = Ui.row(this);
        tvFreq = new TextView(this) {
            final Paint tiny = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {   // nom de l'application en tout petit sous la fréquence (comme PhoneSDRLink)
                super.onDraw(c);
                android.text.Layout l = getLayout(); if (l == null || getText().length() == 0) return;
                String s = "PhoneColibrinanoLink V" + version() + " @F5PBG 2026";
                float dm = getResources().getDisplayMetrics().scaledDensity, dp = getResources().getDisplayMetrics().density;
                float top = (getHeight() - l.getHeight()) / 2f + l.getLineBaseline(0);
                tiny.setColor(Ui.sub());
                for (float sz = 7; sz >= 5.5f; sz -= 0.5f) {
                    tiny.setTextSize(sz * dm); float base = getHeight() - 2 * dp - tiny.descent();
                    if (base + tiny.ascent() >= top + dp && tiny.measureText(s) <= getWidth() - 8 * dp) { c.drawText(s, getScrollX() + (getWidth() - tiny.measureText(s)) / 2f, getScrollY() + base, tiny); return; }
                }
            }
        };
        tvFreq.setTextColor(Ui.freqTx()); tvFreq.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); tvFreq.setGravity(Gravity.CENTER);
        tvFreq.setTextSize(36); tvFreq.setSingleLine(true); tvFreq.setBackground(Ui.round(Ui.freqBg(), 10, this));
        tvFreq.setOnClickListener(v -> { if (!blocked()) keypad(); });
        btnMode = Ui.button(this, "", v -> { if (!blocked()) chooseMode(); });
        btnMode.setOnLongClickListener(v -> { if (!blocked()) chooseBandwidth(); return true; });
        btnMode.setTextSize(18); btnMode.setTypeface(Typeface.DEFAULT_BOLD);
        r2.addView(tvFreq, Ui.lp(0, Ui.dp(this, 64), 1, this, 2));
        r2.addView(btnMode, Ui.lp(Ui.dp(this, 92), Ui.dp(this, 64), 0, this, 2));
        controls.addView(r2);

        // Ligne 3 : PTT, Bande, Pas
        LinearLayout r3 = Ui.row(this);
        btnPtt = Ui.button(this, "PTT", v -> onPtt()); btnPtt.setTypeface(Typeface.DEFAULT_BOLD);
        btnBand = Ui.button(this, "Bande", v -> { if (!blocked()) chooseBand(); });
        btnStep = Ui.button(this, "", v -> { if (!blocked()) chooseStep(); });
        for (Button x : new Button[] { btnPtt, btnBand, btnStep }) { x.setTextSize(13); x.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0); }
        r3.addView(btnPtt, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2.05f, this, 2));
        r3.addView(btnBand, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f, this, 2));
        r3.addView(btnStep, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f, this, 2));
        controls.addView(r3);

        // Ligne 4 : réglette, sur toute la largeur
        LinearLayout r4 = Ui.row(this);
        bar = new FreqBar(this); bar.listener = (n, ms) -> { if (!locked) tuneSteps(n, ms); };
        r4.addView(bar, Ui.lp(0, Ui.dp(this, 52), 1, this, 2));
        controls.addView(r4);
        tvStatus = Ui.small(this, ""); tvStatus.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 4)); tvStatus.setSingleLine(true);
        controls.addView(tvStatus);

        // Spectre et cascade de ColibrinanoLink, boutons ronds de zoom par-dessus (comme les + / − de PhoneSDRLink)
        FrameLayout frame = new FrameLayout(this); frame.setBackgroundColor(Color.BLACK);
        spec = new SpecView(this, net); spec.host = this;
        frame.addView(spec, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout zoom = new LinearLayout(this); zoom.setOrientation(LinearLayout.VERTICAL);
        zoom.addView(roundButton("+", v -> setSpan(span / 2)));
        zoom.addView(roundButton("−", v -> setSpan(span * 2)));
        FrameLayout.LayoutParams zl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START); zl.setMargins(Ui.dp(this, 8), 0, 0, Ui.dp(this, 10));
        frame.addView(zoom, zl);

        root.addView(controls);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        updateButtons();
    }

    View roundButton(String t, View.OnClickListener l) {
        TextView b = new TextView(this); b.setText(t); b.setTextColor(Color.WHITE); b.setTextSize(26); b.setGravity(Gravity.CENTER); b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(0xB02B3540); b.setBackground(g);
        b.setOnClickListener(v -> { if (!blocked()) l.onClick(v); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)); lp.setMargins(0, Ui.dp(this, 6), 0, 0); b.setLayoutParams(lp);
        return b;
    }

    final Runnable tick = new Runnable() { @Override public void run() { refresh(); ui.postDelayed(this, 150); } };

    void refresh() {
        boolean on = net.isConnected();
        double rx = net.get("rx", 0);
        String f = on && rx > 0 ? formatFreq(Math.round(rx)) : "-.---.---";
        if (!f.equals(tvFreq.getText().toString())) tvFreq.setText(f);
        int md = (int) net.get("mode", 1);
        String mt = (on ? modeName(md) : "—") + "\n" + (on ? bwText() : "");
        if (!mt.equals(btnMode.getText().toString())) btnMode.setText(mt);
        btnStep.setText(stepName((int) net.get("step", 1000)));
        updateButtons();
        int w = spec.lineW(); if (rx > 0 && w > 0) net.setView(rx, span, w, false);
        if (setRefresh != null) setRefresh.run();
    }

    void updateButtons() {
        Ui.paint(btnMute, net.mute, Ui.danger());
        btnLock.setText(locked ? "🔒 Verrou" : "🔓 Verrou"); Ui.paint(btnLock, locked, Ui.danger());
        Ui.paint(btnRec, net.recording(), Ui.danger()); btnRec.setText(net.recording() ? "■ REC" : "● REC");
        boolean on = net.isConnected();
        Ui.paint(btnCol, false, 0); btnCol.setTextColor(on ? 0xFF66E08A : 0xFFFF8A70);
        boolean tx = net.ptt;
        btnPtt.setBackground(Ui.round(tx ? Ui.danger() : 0xFF5A1A1A, 10, this)); btnPtt.setTextColor(Color.WHITE);
        btnPtt.setText(tx ? (net.on("tx") ? "ÉMISSION — appui = réception" : "PTT demandé… (appui = annuler)") : "PTT  (émission)");
    }

    String modeName(int md) { int m = md % 100; String[] alt = { "DATA-L", "DATA-U", "CW-R", "DIG", "AM", "SAM", "FM" }; return m >= 0 && m < 7 ? (md >= 100 ? alt[m] : MODE_NAMES[m]) : "?"; }

    String bwText() {
        int m = (int) net.get("mode", 1) % 100; double lo = net.get("bwlo", 0), hi = net.get("bwhi", 0);
        return fpLabel(m, lo, hi);
    }

    static String formatFreq(long h) {
        String s = Long.toString(Math.abs(h)); StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) { if (i > 0 && (s.length() - i) % 3 == 0) b.append('.'); b.append(s.charAt(i)); }
        return b.toString();
    }

    static String fpLabel(int m, double lo, double hi) {
        double w = (m == 0 || m == 1 || m == 3) ? hi - lo : 2.0 * hi;
        if (w <= 0) return "—";
        return w >= 1000 ? String.format(Locale.FRANCE, "%.1fk", w / 1000.0) : String.valueOf((int) Math.round(w));
    }

    static String stepName(int s) {
        if (s >= 1000000) return (s / 1000000) + " MHz";
        if (s == 8333) return "8,33 kHz";
        if (s >= 1000 && s % 1000 != 0) { String t = String.format(Locale.FRANCE, "%.2f", s / 1000.0); while (t.endsWith("0")) t = t.substring(0, t.length() - 1); return t + " kHz"; }
        if (s >= 1000) return (s / 1000) + " kHz";
        return s + " Hz";
    }

    String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    // ------------------------------------------------------------------ accord
    double stepHz() { int s = (int) net.get("step", 1000); return s == 8333 ? 25000.0 / 3.0 : Math.max(1, s); }

    /** Accélération de la réglette (comme PhoneSDRLink) : geste rapide = pas multiplié, seulement pour les pas de moins de 1 kHz. */
    static double accelerate(double step, double msPerStep) {
        if (step >= 1000) return step;
        if (msPerStep < 30) return step * 10; if (msPerStep < 60) return step * 5; if (msPerStep < 100) return step * 2;
        return step;
    }

    void tuneSteps(int n, double ms) {
        if (!net.isConnected() || n == 0) return;
        double st = accelerate(stepHz(), ms), rx = net.get("rx", 0);
        double f = n > 0 ? (Math.floor(rx / st + 1e-9) + n) * st : (Math.ceil(rx / st - 1e-9) + n) * st;
        if (f > 0) net.set("rx", Math.round(f));
    }

    @Override public void tuneTo(double hz, boolean snap) {
        if (locked || !net.isConnected() || hz <= 0) return;
        if (snap) { double st = stepHz(); hz = Math.floor(hz / st + 0.5) * st; }
        long now = System.currentTimeMillis(); if (!snap && now - lastTuneSend < 50) { net.vals.put("rx", Net.fmt(Math.round(hz))); return; }
        lastTuneSend = now; net.set("rx", Math.round(hz));
    }

    @Override public double span() { return span; }
    @Override public void setSpan(double s) { if (locked) return; span = Math.max(2000, Math.min(4000000, s)); prefs.edit().putFloat("span", (float) span).apply(); }

    // ------------------------------------------------------------------ fenêtres
    void chooseMode() {
        Ui.choose(this, "Mode", MODE_NAMES, i -> net.set("mode", MODE_ORDER[i]));
    }

    /** Largeurs : les 4 filtres rapides du mode et USER, tels que réglés dans ColibrinanoLink. */
    void chooseBandwidth() {
        int md = (int) net.get("mode", 1) % 100; String[] n = new String[5];
        for (int i = 0; i < 4; i++) n[i] = fpLabel(md, net.get("fp" + md + "_" + i + "_0", 0), net.get("fp" + md + "_" + i + "_1", 0));
        n[4] = "USER (" + fpLabel(md, net.get("ub" + md + "_0", 0), net.get("ub" + md + "_1", 0)) + ")";
        Ui.choose(this, "Largeur du filtre — " + modeName(md), n, this::preset);
    }

    void preset(int i) {
        int md = (int) net.get("mode", 1) % 100; double lo, hi;
        if (i < 4) { lo = net.get("fp" + md + "_" + i + "_0", 0); hi = net.get("fp" + md + "_" + i + "_1", 0); }
        else { lo = net.get("ub" + md + "_0", 0); hi = net.get("ub" + md + "_1", 0); }
        if (hi <= lo && hi <= 0) return;
        net.set("bwlo", lo); net.set("bwhi", hi);
    }

    void chooseStep() {
        String[] n = new String[STEPS.length]; for (int i = 0; i < n.length; i++) n[i] = stepName(STEPS[i]);
        Ui.choose(this, "Pas d'accord", n, i -> net.set("step", STEPS[i]));
    }

    void chooseBand() {
        String[] n = new String[BANDS.length]; for (int i = 0; i < n.length; i++) n[i] = (String) BANDS[i][0];
        Ui.choose(this, "Bande", n, i -> { net.set("mode", (Integer) BANDS[i][2]); net.set("rx", (Double) BANDS[i][1]); });
    }

    /** SET : réglages de ColibrinanoLink en 5 onglets, commandés directement sur le serveur (étape 5). */
    static final String[] SET_TABS = { "Filtres", "Niveaux", "Égaliseur", "Clé", "Poste" };
    int setTab;
    interface Get { double g(); }
    interface Put { void p(double v); }
    interface Fmt { String f(double v); }

    void filtersDialog() { filtersDialog(setTab); }

    void filtersDialog(int tab) {
        if (!net.isConnected()) { Ui.toast(this, "Pas de liaison avec ColibrinanoLink"); return; }
        setTab = Math.max(0, Math.min(SET_TABS.length - 1, tab));
        LinearLayout col = Ui.column(this);
        LinearLayout tabs = Ui.row(this); col.addView(tabs);
        final Button[] tb = new Button[SET_TABS.length];
        final LinearLayout body = Ui.column(this); body.setPadding(0, 0, 0, 0); col.addView(body);
        final List<Runnable> upd = new ArrayList<>();
        final Runnable[] show = new Runnable[1];
        for (int i = 0; i < SET_TABS.length; i++) {
            final int k = i; tb[i] = Ui.button(this, SET_TABS[i], v -> { setTab = k; show[0].run(); });
            tb[i].setTextSize(11); tb[i].setPadding(0, 0, 0, 0); tb[i].setAllCaps(false);
            tabs.addView(tb[i], Ui.lp(0, Ui.dp(this, 44), 1, this, 1));
        }
        show[0] = () -> {
            body.removeAllViews(); upd.clear();
            for (int i = 0; i < tb.length; i++) Ui.paint(tb[i], i == setTab, Ui.accent());
            switch (setTab) {
                case 0: pageFilters(body, upd); break;
                case 1: pageLevels(body, upd); break;
                case 2: pageEq(body, upd); break;
                case 3: pageKey(body, upd); break;
                default: pageRig(body, upd); break;
            }
            for (Runnable r : upd) r.run();
        };
        LinearLayout rc = Ui.row(this); rc.setGravity(Gravity.END);
        final Dialog d = Ui.window(this, "SET — Réglages de ColibrinanoLink", Ui.scroll(this, col), true);
        rc.addView(Ui.button(this, "Fermer", v -> d.dismiss())); col.addView(rc);
        show[0].run();
        setRefresh = () -> { for (Runnable r : upd) r.run(); };
        d.setOnDismissListener(x -> setRefresh = null);
        d.show();
    }

    // ---------- éléments communs des pages ----------
    void head(LinearLayout col, String s) { TextView t = Ui.small(this, s); t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2)); col.addView(t); }

    /** Bouton marche / arrêt d'une clé du serveur. */
    Button toggle(LinearLayout row, List<Runnable> upd, String name, final String key) {
        final Button b = Ui.button(this, name, v -> net.set(key, net.on(key) ? 0 : 1)); b.setTextSize(13); b.setPadding(0, 0, 0, 0); b.setAllCaps(false);
        row.addView(b, Ui.lp(0, Ui.dp(this, 50), 1, this, 2)); upd.add(() -> Ui.paint(b, net.on(key), Ui.on())); return b;
    }

    /** Rangée de choix exclusifs (valeurs d'une clé). */
    void choices(LinearLayout col, List<Runnable> upd, String[] names, final double[] values, final Get get, final Put put) {
        LinearLayout r = null;
        int per = names.length > 5 ? 4 : names.length;
        for (int i = 0; i < names.length; i++) {
            if (i % per == 0) { r = Ui.row(this); col.addView(r); }
            final int k = i; final Button b = Ui.button(this, names[i], v -> put.p(values[k])); b.setTextSize(12); b.setPadding(0, 0, 0, 0); b.setAllCaps(false);
            r.addView(b, Ui.lp(0, Ui.dp(this, 46), 1, this, 2));
            upd.add(() -> Ui.paint(b, Math.abs(get.g() - values[k]) < 1e-6, Ui.on()));
        }
    }

    /** Réglette : nom + valeur, appliquée en direct sur le serveur pendant le glisser. */
    void slider(LinearLayout col, List<Runnable> upd, final String name, final double min, final double max, final double step, final Get get, final Put put, final Fmt fmt) {
        final TextView lab = Ui.label(this, name); col.addView(lab);
        final android.widget.SeekBar sb = new android.widget.SeekBar(this);
        sb.setMax((int) Math.round((max - min) / step));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.accent()));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.accent()));
        sb.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
        final boolean[] touch = { false };
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                double v = min + p * step; lab.setText(name + " : " + fmt.f(v)); if (user) put.p(v); }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { touch[0] = true; }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { touch[0] = false; }
        });
        col.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)));
        upd.add(() -> { if (touch[0]) return; double v = Math.max(min, Math.min(max, get.g())); int p = (int) Math.round((v - min) / step); if (sb.getProgress() != p) sb.setProgress(p); lab.setText(name + " : " + fmt.f(v)); });
    }

    Get g(final String k, final double d) { return () -> net.get(k, d); }
    Put s(final String k) { return v -> net.set(k, v); }
    static String dec(double v, int n) { return String.format(Locale.FRANCE, "%." + n + "f", v); }

    // ---------- Filtres ----------
    void pageFilters(LinearLayout col, List<Runnable> upd) {
        head(col, "Largeur du filtre (appui long sur le mode : liste complète)");
        LinearLayout rw = Ui.row(this);
        for (int i = 0; i < 5; i++) {
            final int k = i; final Button b = Ui.button(this, "", v -> preset(k)); b.setTextSize(13); b.setPadding(0, 0, 0, 0);
            rw.addView(b, Ui.lp(0, Ui.dp(this, 48), 1, this, 2));
            upd.add(() -> {
                int md = (int) net.get("mode", 1) % 100; double lo = net.get("bwlo", 0), hi = net.get("bwhi", 0);
                double fl = k < 4 ? net.get("fp" + md + "_" + k + "_0", 0) : net.get("ub" + md + "_0", 0), fh = k < 4 ? net.get("fp" + md + "_" + k + "_1", 0) : net.get("ub" + md + "_1", 0);
                String t = k < 4 ? fpLabel(md, fl, fh) : "USER"; if (!t.equals(b.getText().toString())) b.setText(t);
                boolean on = Math.abs(lo - fl) < 0.5 && Math.abs(hi - fh) < 0.5; if (k == 4) { on = true; for (int j = 0; j < 4; j++) if (Math.abs(lo - net.get("fp" + md + "_" + j + "_0", 0)) < 0.5 && Math.abs(hi - net.get("fp" + md + "_" + j + "_1", 0)) < 0.5) on = false; }
                Ui.paint(b, on, Ui.on()); });
        }
        col.addView(rw);
        head(col, "Réducteurs de bruit et notchs (niveaux : onglet Niveaux)");
        String[][] tg = { { "NR", "nr" }, { "NB RF", "nbRf" }, { "NB IF", "nbIf" }, { "ANotch", "anotch" }, { "Notch", "notch" }, { "AFC", "afc" } };
        LinearLayout rt = null;
        for (int i = 0; i < tg.length; i++) { if (i % 3 == 0) { rt = Ui.row(this); col.addView(rt); } toggle(rt, upd, tg[i][0], tg[i][1]); }
        head(col, "AGC");
        LinearLayout ra = Ui.row(this); String[] an = { "Arrêt", "Rapide", "Moyen", "Lent", "Auto" };
        for (int i = 0; i < 5; i++) {
            final int k = i; final Button b = Ui.button(this, an[i], v -> { if (k == 4) net.set("agcAuto", net.on("agcAuto") ? 0 : 1); else { net.set("agcAuto", 0); net.set("agc", k); } });
            b.setTextSize(12); b.setPadding(0, 0, 0, 0);
            ra.addView(b, Ui.lp(0, Ui.dp(this, 48), 1, this, 2));
            upd.add(() -> Ui.paint(b, k == 4 ? net.on("agcAuto") : !net.on("agcAuto") && (int) net.get("agc", 2) == k, Ui.on()));
        }
        col.addView(ra);
        slider(col, upd, "Seuil de l'AGC", -130, -20, 1, () -> net.on("agcAuto") ? net.get("agcAutoDb", -100) : net.get("agcThr", -100), v -> { net.set("agcAuto", 0); net.set("agcThr", v); }, v -> dec(v, 0) + " dB");
        slider(col, upd, "Squelch", -141, -20, 1, () -> { double v = net.get("sq", -200); return v < -140 ? -141 : v; }, v -> net.set("sq", v <= -140.5 ? -200 : v), v -> v <= -140.5 ? "coupé" : dec(v, 0) + " dB");
    }

    // ---------- Niveaux ----------
    void pageLevels(LinearLayout col, List<Runnable> upd) {
        head(col, "NR : type (délai ajouté)");
        choices(col, upd, new String[] { "Adaptatif 0 ms", "IA 20 ms", "Wiener 21 ms", "MMSE 21 ms" }, new double[] { 0, 1, 2, 3 }, g("nrType", 0), s("nrType"));
        slider(col, upd, "NR : niveau", 1, 10, 1,
            () -> net.get("nrType", 0) == 0 ? 1 + Math.round(net.get("nrAmt", 0.5) * 9) : net.get("nrLvl", 5),
            v -> { if (net.get("nrType", 0) == 0) net.set("nrAmt", (v - 1) / 9.0); else net.set("nrLvl", v); }, v -> dec(v, 0) + " / 10");
        head(col, "NB : plus la valeur est basse, plus il coupe fort");
        slider(col, upd, "NB RF : seuil", 2, 20, 0.5, g("nbLvl", 6), s("nbLvl"), v -> dec(v, 1));
        slider(col, upd, "NB IF : seuil", 2, 20, 0.5, g("nbIfLvl", 6), s("nbIfLvl"), v -> dec(v, 1));
        head(col, "ANotch : type");
        choices(col, upd, new String[] { "Auto", "SDRLink", "NLMS", "Spectral 43 ms" }, new double[] { 0, 1, 2, 3 }, g("dnfType", 0), s("dnfType"));
        slider(col, upd, "ANotch : niveau", 1, 10, 1, g("dnfLvl", 5), s("dnfLvl"), v -> dec(v, 0) + " / 10");
        head(col, "Notch manuel (les notchs se posent dans ColibrinanoLink, spectre BF)");
        slider(col, upd, "Largeur des notchs", 10, 1000, 10, g("notchBw", 50), s("notchBw"), v -> dec(v, 0) + " Hz");
        head(col, "CW");
        slider(col, upd, "Tonalité CW", 300, 1200, 10, g("cwPitch", 800), s("cwPitch"), v -> dec(v, 0) + " Hz");
    }

    // ---------- Égaliseur ----------
    static final String[] EQ_NAMES = { "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "12 kHz" };
    void pageEq(LinearLayout col, List<Runnable> upd) {
        LinearLayout r = Ui.row(this); col.addView(r);
        toggle(r, upd, "Égaliseur actif", "eq");
        Button z = Ui.button(this, "Tout à 0 dB", v -> { for (int k = 0; k < 10; k++) net.set("eq" + k, 0); }); z.setTextSize(13); z.setAllCaps(false);
        r.addView(z, Ui.lp(0, Ui.dp(this, 50), 1, this, 2));
        for (int k = 0; k < 10; k++) slider(col, upd, EQ_NAMES[k], -20, 20, 1, g("eq" + k, 0), s("eq" + k), v -> (v > 0 ? "+" : "") + dec(v, 0) + " dB");
    }

    // ---------- Clé et spectre ----------
    void pageKey(LinearLayout col, List<Runnable> upd) {
        head(col, "Atténuateur / préampli de la clé");
        LinearLayout r = Ui.row(this); col.addView(r); toggle(r, upd, "ATT Auto", "attAuto");
        slider(col, upd, "ATT", -31.5, 6, 0.5, g("att", 0), v -> { net.set("attAuto", 0); net.set("att", v); }, v -> (v > 0 ? "+" : "") + dec(v, 1) + " dB");
        head(col, "Cadence IQ de la clé (redémarre la réception sur le PC)");
        choices(col, upd, new String[] { "96 k", "192 k", "384 k", "768 k", "1,536 M", "1,92 M", "2,56 M" }, new double[] { 1, 2, 3, 4, 5, 6, 7 }, g("rate", 4), s("rate"));
        head(col, "Spectre calculé par le PC");
        slider(col, upd, "Moyenne", 0, 95, 1, g("avg", 79), s("avg"), v -> dec(v, 0) + " %");
        choices(col, upd, new String[] { "FFT 4096", "8192", "16384", "32768", "65536" }, new double[] { 4096, 8192, 16384, 32768, 65536 }, g("fftN", 32768), s("fftN"));
    }

    // ---------- Poste ----------
    void pageRig(LinearLayout col, List<Runnable> upd) {
        head(col, "Liaison avec le poste (HamRadioLink, sur le PC)");
        TextView st = Ui.small(this, ""); col.addView(st);
        upd.add(() -> st.setText(net.on("hrl") ? "HamRadioLink : connecté" + (net.on("ctl") ? ", ColibrinanoLink pilote le poste" : "") : "HamRadioLink : non connecté (émission impossible)"));
        LinearLayout r1 = Ui.row(this); col.addView(r1);
        btnState(r1, upd, "HamRadioLink", 55, "hrlOn"); btnState(r1, upd, "Piloter", 56, "ctl"); btnState(r1, upd, "Sync", 78, "sync");
        LinearLayout r2 = Ui.row(this); col.addView(r2);
        final Button vfo = Ui.button(this, "VFO A", v -> net.cmd("btn 77")); vfo.setTextSize(13); vfo.setAllCaps(false); r2.addView(vfo, Ui.lp(0, Ui.dp(this, 50), 1, this, 2));
        upd.add(() -> { vfo.setText(net.on("vfoB") ? "VFO B" : "VFO A"); Ui.paint(vfo, net.on("vfoB"), Ui.on()); });
        toggle(r2, upd, "Mute en émission", "muteTx");
        head(col, "Sync (comme le clic droit sur Sync dans ColibrinanoLink)");
        LinearLayout r3 = Ui.row(this); col.addView(r3);
        toggle(r3, upd, "Ignorer l'émission", "syncNoTx"); toggle(r3, upd, "Fréquence seule", "syncNoMode");
        TextView n = Ui.small(this, "PTT : un appui sur PTT = émission, un second = réception. Sécurité : sans nouvelles du téléphone pendant 1 s, le PC repasse en réception.");
        n.setPadding(0, Ui.dp(this, 10), 0, 0); col.addView(n);
    }

    /** Bouton qui envoie un clic de bouton de ColibrinanoLink (numéro du protocole) ; allumé selon une clé d'état. */
    void btnState(LinearLayout row, List<Runnable> upd, String name, final int id, final String key) {
        final Button b = Ui.button(this, name, v -> net.cmd("btn " + id)); b.setTextSize(13); b.setPadding(0, 0, 0, 0); b.setAllCaps(false);
        row.addView(b, Ui.lp(0, Ui.dp(this, 50), 1, this, 2)); upd.add(() -> Ui.paint(b, net.on(key), Ui.on()));
    }
    /** Clavier de fréquence (même aspect que celui de PhoneSDRLink), en kHz. */
    void keypad() {
        if (!net.isConnected()) return;
        final StringBuilder txt = new StringBuilder(kHz(net.get("rx", 0)));
        final boolean[] fresh = { true };
        LinearLayout col = Ui.column(this);
        final TextView shown = new TextView(this); shown.setTextSize(34); shown.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); shown.setTextColor(Ui.accent()); shown.setGravity(Gravity.END);
        final TextView preview = Ui.small(this, ""); preview.setGravity(Gravity.END);
        col.addView(shown); col.addView(preview);
        final Dialog d = Ui.window(this, "Fréquence (kHz) :", Ui.scroll(this, col), false);
        final Runnable refresh = () -> { shown.setText(txt.length() == 0 ? "0" : txt.toString()); long hz = parseKHz(txt.toString()); preview.setText(hz > 0 ? "= " + formatFreq(hz) + " Hz" : ""); };
        refresh.run();
        String[][] keys = { { "7", "8", "9" }, { "4", "5", "6" }, { "1", "2", "3" }, { ".", "0", "⌫" } };
        for (String[] rowKeys : keys) {
            LinearLayout r = Ui.row(this);
            for (final String k : rowKeys) {
                Button b = Ui.button(this, k, v -> {
                    if (k.equals("⌫")) { if (txt.length() > 0) txt.deleteCharAt(txt.length() - 1); fresh[0] = false; }
                    else { if (fresh[0]) { txt.setLength(0); fresh[0] = false; } if (k.equals(".") && txt.indexOf(".") >= 0) return; if (txt.length() < 11) txt.append(k.equals(".") && txt.length() == 0 ? "0." : k); }
                    refresh.run(); });
                b.setTextSize(24);
                if (k.equals("⌫")) b.setOnLongClickListener(v -> { txt.setLength(0); refresh.run(); return true; });
                r.addView(b, Ui.lp(0, Ui.dp(this, 58), 1, this, 3));
            }
            col.addView(r);
        }
        LinearLayout r = Ui.row(this); r.setGravity(Gravity.END);
        r.addView(Ui.button(this, "Annuler", v -> d.dismiss()));
        r.addView(Ui.button(this, "OK", v -> { long hz = parseKHz(txt.toString()); if (hz <= 0) { Ui.toast(this, "Fréquence invalide : tapez une valeur en kHz, par ex. 7074 ou 14074.5"); return; } d.dismiss(); net.set("rx", hz); }));
        col.addView(r);
        d.show();
    }

    static String kHz(double hz) { String s = String.format(Locale.ROOT, "%.3f", hz / 1000.0); while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1); return s; }
    static long parseKHz(String s) { try { return Math.round(Double.parseDouble(s) * 1000.0); } catch (Exception e) { return 0; } }

    void connectDialog() {
        LinearLayout col = Ui.column(this);
        col.addView(Ui.small(this, "Sur le PC de la station : ColibrinanoLink > Options > Serveur distant (adresse IP affichée dans la fenêtre, port, mot de passe)."));
        final EditText h = Ui.edit(this, prefs.getString("host", ""), "Adresse IP du PC (ex. 192.168.1.20)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final EditText p = Ui.edit(this, String.valueOf(prefs.getInt("port", 7830)), "Port", InputType.TYPE_CLASS_NUMBER);
        final EditText w = Ui.edit(this, prefs.getString("pw", ""), "Mot de passe", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        col.addView(Ui.label(this, "Adresse")); col.addView(h); col.addView(Ui.label(this, "Port")); col.addView(p); col.addView(Ui.label(this, "Mot de passe")); col.addView(w);
        // débit de la liaison : appliqué tout de suite, même pendant la liaison
        col.addView(Ui.label(this, "Son"));
        LinearLayout rs = Ui.row(this); final Button[] bs = new Button[3]; String[] sn = { "Normal", "Économe", "Très économe" };
        LinearLayout rf = Ui.row(this); final Button[] bf = new Button[3]; final int[] fv = { 0, 15, 8 }; String[] fn = { "Toutes", "15", "8" };
        final Runnable paintOpts = () -> { for (int i = 0; i < 3; i++) { Ui.paint(bs[i], net.audioMode == i, Ui.on()); Ui.paint(bf[i], net.fps == fv[i], Ui.on()); } };
        for (int i = 0; i < 3; i++) {
            final int k = i;
            bs[i] = Ui.button(this, sn[i], v -> { net.audioMode = k; prefs.edit().putInt("audio", k).apply(); net.sendOpts(); paintOpts.run(); }); bs[i].setTextSize(12); bs[i].setPadding(0, 0, 0, 0);
            rs.addView(bs[i], Ui.lp(0, Ui.dp(this, 46), 1, this, 2));
            bf[i] = Ui.button(this, fn[i], v -> { net.fps = fv[k]; prefs.edit().putInt("fps", fv[k]).apply(); net.sendOpts(); paintOpts.run(); }); bf[i].setTextSize(12); bf[i].setPadding(0, 0, 0, 0);
            rf.addView(bf[i], Ui.lp(0, Ui.dp(this, 46), 1, this, 2));
        }
        col.addView(rs); col.addView(Ui.small(this, "Normal ≈ 400 kbit/s (Wi-Fi de la maison) ; Économe ≈ 100 kbit/s (Internet) ; Très économe ≈ 50 kbit/s, bande 5 kHz (4G faible)."));
        col.addView(Ui.label(this, "Spectre : images par seconde")); col.addView(rf);
        col.addView(Ui.small(this, "La liaison est toujours chiffrée (AES-256). Par Internet : redirection du port sur la box du PC, mot de passe long."));
        paintOpts.run();
        TextView st = Ui.small(this, tvStatus.getText().toString()); st.setPadding(0, Ui.dp(this, 8), 0, 0); col.addView(st);
        final Dialog d = Ui.window(this, "Connexion à ColibrinanoLink", Ui.scroll(this, col), false);
        LinearLayout r = Ui.row(this); r.setGravity(Gravity.END);
        r.addView(Ui.button(this, "Aide", v -> showHelp()));
        r.addView(Ui.button(this, "Annuler", v -> d.dismiss()));
        r.addView(Ui.button(this, "Connecter", v -> {
            int port = 7830; try { port = Integer.parseInt(p.getText().toString().trim()); } catch (NumberFormatException e) { }
            prefs.edit().putString("host", h.getText().toString().trim()).putInt("port", port).putString("pw", w.getText().toString()).apply();
            d.dismiss(); connect(); }));
        col.addView(r);
        d.show();
    }

    void showHelp() {
        Ui.message(this, "Aide — PhoneColibrinanoLink " + version(),
            "Le récepteur, c'est ColibrinanoLink (1.42 ou suivante) sur le PC de la station.\n\n"
            + "• Sur le PC : Options > Serveur distant : activer, port (7830), mot de passe, sortie audio « vers le poste » pour le micro. La fenêtre affiche l'adresse IP du PC.\n"
            + "• Ici : COLIBRI : adresse IP, port, mot de passe, Connecter.\n\n"
            + "• Fréquence : appui = clavier (kHz). Réglette : glisser pour accorder. Spectre : toucher ou glisser = accord, pincer ou + / − = zoom.\n"
            + "• Mode : appui = mode, appui long = largeur. Bande, Pas : listes.\n"
            + "• SET : réglages de ColibrinanoLink en 5 onglets (Filtres, Niveaux, Égaliseur, Clé, Poste), appliqués en direct sur le PC.\n"
            + "• PTT : un appui = émission, un second = réception (par HamRadioLink, « Piloter » actif). Sans nouvelles du téléphone pendant 1 s, le PC repasse en réception.\n"
            + "• REC : enregistre le son en WAV (appui long : dossier). Muet : coupe le son. Verrou : bloque les commandes (appui long : quitter). Volume : touches du téléphone.\n\n"
            + "Par Internet : la liaison est toujours chiffrée (AES-256). Rediriger le port sur la box du PC, saisir ici l'adresse publique (ou un nom DynDNS), mot de passe long (12 caractères ou plus), son « Économe » ou « Très économe » et 15 ou 8 images/s.");
    }

    // ------------------------------------------------------------------ PTT, REC, quitter
    void onPtt() {   // un appui = émission, un second = retour en réception (demande de F5PBG)
        if (net.ptt) { net.pttOff(); updateButtons(); return; }
        if (!net.isConnected()) { Ui.toast(this, "Pas de liaison avec ColibrinanoLink"); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 2); return; }
        net.pttOn(); updateButtons();
    }

    File recDir() { File d = getExternalFilesDir(Environment.DIRECTORY_MUSIC); if (d == null) d = getFilesDir(); d.mkdirs(); return d; }

    void onRec() {
        if (net.recording()) { double s = net.recStop(); File f = net.recFile; Ui.toast(this, String.format(Locale.FRANCE, "Enregistré : %s (%.0f s)", f != null ? f.getName() : "", s)); updateButtons(); return; }
        if (!net.isConnected()) { Ui.toast(this, "Pas de liaison avec ColibrinanoLink"); return; }
        File f = new File(recDir(), "ColibrinanoLink-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + "-" + kHz(net.get("rx", 0)) + "kHz.wav");
        try { net.recStart(f); Ui.toast(this, "Enregistrement : " + f.getName()); } catch (Exception e) { Ui.toast(this, "REC impossible : " + e.getMessage()); }
        updateButtons();
    }

    void askQuit() { Ui.confirm(this, "Quitter", "Fermer PhoneColibrinanoLink (liaison et son arrêtés) ?", "Quitter", "Annuler", this::quit); }

    void quit() { net.pttOff(); net.recStop(); LinkService.end(this); finishAndRemoveTask(); }

    // ------------------------------------------------------------------ événements de la liaison (autres fils)
    @Override public void onState(String text, boolean connected) { ui.post(() -> { tvStatus.setText(text); tvStatus.setTextColor(connected ? Ui.sub() : 0xFFFF8A70); spec.invalidate(); updateButtons(); }); }
    @Override public void onVals() { }
    @Override public void onLine() { }
    @Override public void onMsg(String m) { ui.post(() -> Ui.toast(this, m)); }
}
