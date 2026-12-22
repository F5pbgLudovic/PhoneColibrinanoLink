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
import android.view.MotionEvent;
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
 * Ligne 1 : COLIBRI (connexion et réglages de ColibrinanoLink), SET (fonctions du téléphone, comme PhoneSDRLink), REC, Muet, Verrou ; ligne 2 : fréquence (appui = clavier) et mode
 * (appui = mode, appui long = largeur) ; ligne 3 : PTT (un appui = émission, un second = réception), Bande, Pas ; ligne 4 : réglette ;
 * puis le spectre et la cascade de ColibrinanoLink (S-mètre en tête, zoom + / −).
 */
public class MainActivity extends Activity implements Net.Listener, SpecView.Host {
    final Net net = LinkService.net;
    SharedPreferences prefs; boolean noNet; String tHost, tPw; int tPort; long tFreq;   // essais : --el tfreq 1296500000 (affichage seul)   // essais : --ez nonet true
    final Handler ui = new Handler(Looper.getMainLooper());
    Handler h;      // nom utilisé par les fenêtres reprises de PhoneSDRLink
    Store st;       // réglages du téléphone (1.02)
    LinearLayout controls, barRow, root; FrameLayout frame;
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
        { "11 m", 27555000.0, 1 }, { "6 m", 50150000.0, 1 }, { "2 m", 144300000.0, 1 }, { "70 cm", 432200000.0, 1 } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("remote", MODE_PRIVATE);
        h = ui;
        if (Store.I == null) Store.init(this);
        st = Store.I;
        String testLang = getIntent() != null ? getIntent().getStringExtra("lang") : null;   // essais par adb : --es lang de (langue de cette session seulement, rien n'est enregistré)
        noNet = getIntent() != null && getIntent().getBooleanExtra("nonet", false);
        tFreq = getIntent() != null ? getIntent().getLongExtra("tfreq", 0) : 0;
        if (getIntent() != null && getIntent().hasExtra("thost")) { tHost = getIntent().getStringExtra("thost"); tPort = getIntent().getIntExtra("tport", 7830); tPw = getIntent().getStringExtra("tpw"); }   // essais par adb : liaison temporaire, rien n'est enregistré         // essais par adb : --ez nonet true (aucune connexion au PC)
        Lang.set(this, testLang != null ? testLang : st.language);
        Ui.dark = st.dark;
        Ui.loadColors(st);
        applyKeepScreen(); applyAudio(); net.bufMs = st.bufMs; net.volAuto = st.volAuto;
        setVolumeControlStream(AudioManager.STREAM_MUSIC);   // volume = touches du téléphone, comme PhoneSDRLink
        span = prefs.getFloat("span", 48000f);
        net.audioMode = prefs.getInt("audio", 1); net.fps = prefs.getInt("fps", 15);   // par défaut : son compressé, 15 images/s (Wi-Fi comme 4G)
        build();
        if (st.spectrumZoom) applySpectrumZoom();
        net.listener = this;
        if (Ui.reopenSet) { Ui.reopenSet = false; ui.post(() -> DlgSettings.show(this)); }
        if (Ui.reopenColors) { Ui.reopenColors = false; ui.post(() -> DlgSettings.showColors(this)); }
        if (st.checkUpdates && b == null) ui.postDelayed(() -> checkUpdate(false), 4000);
        if (!noNet) maybeStartAuto();
        LinkService.onStopped = () -> ui.post(this::finishAndRemoveTask);
        List<String> perm = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) perm.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) perm.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!perm.isEmpty()) requestPermissions(perm.toArray(new String[0]), 1);
        applyExtras(getIntent());
        if (!noNet && !net.isRunning()) { if (tHost == null && prefs.getString("host", "").isEmpty()) connectDialog(); else connect(); }
        ui.post(tick);
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (applyExtras(i)) connect(); }

    /** Essais par adb : --es dlg NOM ouvre une fenêtre sans rien appuyer (captures de traduction). */
    void testDialog(String n) {
        if (n == null) return;
        Button dummy = new Button(this);
        try {
            if (n.equals("mode")) chooseMode(); else if (n.equals("width")) chooseBandwidth(); else if (n.equals("step")) chooseStep();
            else if (n.equals("band")) chooseBand(); else if (n.equals("keypad")) keypad(); else if (n.equals("zoomside")) chooseZoomSide();
            else if (n.equals("barplace")) chooseBarPlace(); else if (n.equals("squelch")) squelchDialog(); else if (n.equals("eq")) eqDialog();
            else if (n.equals("timer")) onMuteLongPress(); else if (n.equals("connect")) connectDialog(); else if (n.equals("quit")) askQuit();
            else if (n.equals("eco")) DlgSettings.showEco(this, dummy); else if (n.equals("freedv")) DlgSettings.showFreedv(this, dummy);
            else if (n.equals("buffer")) DlgSettings.showBuffer(this, dummy); else if (n.equals("limiter")) DlgSettings.showLimiter(this, dummy);
            else if (n.equals("sony")) DlgSettings.showSony(this); else if (n.equals("ring")) DlgSettings.showRing(this);
            else if (n.equals("colors")) DlgSettings.showColors(this); else if (n.equals("apps")) DlgApps.show(this);
            else if (n.equals("perf")) DlgPerf.show(this); else if (n.equals("translate")) DlgTranslate.show(this);
            else if (n.equals("decoder")) DlgDecoder.show(this); else if (n.equals("dnf")) serverFilterDialog(true); else if (n.equals("nr")) serverFilterDialog(false);
            else if (n.equals("import")) DlgSettings.importSettings(this); else if (n.equals("reset")) DlgSettings.reset(this);
            else if (n.equals("pick")) DlgSettings.pick(this, null, 0);
            else if (n.startsWith("decset")) DlgDecoder.settings(this, Integer.parseInt(n.substring(6)));
        } catch (Throwable t) { DiagLog.add("testDialog " + n + " : " + t); }
    }

    /** Essais par adb : am start … -e host 127.0.0.1 --ei port 7830 -e pw xxx [--ez set true] */
    boolean applyExtras(Intent i) {
        if (i == null) return false;
        if (i.hasExtra("trkey")) { Translator.saveKey(this, i.getStringExtra("trkey")); i.removeExtra("trkey"); Ui.toast(this, Lang.T("Clé de traduction enregistrée", "Translation key saved")); }   // adb : clé Gemini reprise de SDRLink
        if (i.getBooleanExtra("set", false)) { final int tab = i.getIntExtra("tab", 0); ui.postDelayed(() -> colibriDialog(tab), 2500); }
        if (i.getBooleanExtra("setp", false)) ui.postDelayed(() -> DlgSettings.show(this), 2500);   // essais : fenêtre SET
        if (i.hasExtra("dlg")) { final String dn = i.getStringExtra("dlg"); ui.postDelayed(() -> testDialog(dn), 2500); }   // essais : ouvre une fenêtre précise (rien n'est enregistré)
        if (i.hasExtra("decwav")) decWavTest(i.getStringExtra("decwav"));                          // essais : décodeur sur un fichier WAV
        if (!i.hasExtra("host")) return false;
        prefs.edit().putString("host", i.getStringExtra("host")).putInt("port", i.getIntExtra("port", 7830)).putString("pw", i.hasExtra("pw") ? i.getStringExtra("pw") : prefs.getString("pw", "")).apply();
        return true;
    }

    void connect() {
        String h = tHost != null ? tHost : prefs.getString("host", ""); if (h.isEmpty()) return;
        LinkService.begin(this);
        net.start(h, tHost != null ? tPort : prefs.getInt("port", 7830), tHost != null ? (tPw != null ? tPw : "") : prefs.getString("pw", ""));
    }

    @Override protected void onDestroy() { ui.removeCallbacks(tick); trStop(false); decoderStop(false); if (net.listener == this) net.listener = null; super.onDestroy(); }

    boolean blocked() { if (locked) Ui.toast(this, Lang.T("🔒 Verrouillé : appuyez sur Verrou pour modifier", "🔒 Locked: press Lock to change settings")); return locked; }

    // ------------------------------------------------------------------ interface (disposition de PhoneSDRLink)
    void build() {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Ui.bg());
        controls = new LinearLayout(this); controls.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 6); controls.setPadding(p, p, p, p);

        // Ligne 1 : COLIBRI, SET, REC, Muet, Verrou
        LinearLayout r1 = Ui.row(this);
        btnCol = Ui.button(this, "COLIBRI", v -> { if (!blocked()) colibriDialog(); }); btnCol.setTypeface(Typeface.DEFAULT_BOLD);
        btnSet = Ui.button(this, "SET", v -> { if (blocked()) return; if (decMode != 0 && !radeAuto) DlgDecoder.show(this); else DlgSettings.show(this); }); btnSet.setTypeface(Typeface.DEFAULT_BOLD);
        btnSet.setOnLongClickListener(v -> { if (!blocked()) trToggle(); return true; });   // appui long : traduction marche / arrêt (comme PhoneSDRLink)
        btnRec = Ui.button(this, "● REC", v -> onRec());
        btnRec.setOnLongClickListener(v -> { openRecordings(); return true; });
        btnMute = Ui.button(this, Lang.T("Muet", "Mute"), v -> { if (sleepFired) return; muted = !muted; applyVolume(); updateButtons(); });
        btnMute.setOnLongClickListener(v -> { onMuteLongPress(); return true; });   // minuterie : couper le son et fermer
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
                if (decMode != 0) {   // décodeur en marche : son nom en petit, en haut à gauche
                    tiny.setColor(Ui.decCol()); tiny.setTextSize(10 * getResources().getDisplayMetrics().scaledDensity); tiny.setFakeBoldText(true);
                    c.drawText(decName(decMode), getScrollX() + 8 * getResources().getDisplayMetrics().density, getScrollY() - tiny.ascent() + 3 * getResources().getDisplayMetrics().density, tiny);
                    tiny.setFakeBoldText(false);
                }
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
        btnBand = Ui.button(this, Lang.T("Bande", "Band"), v -> { if (!blocked()) chooseBand(); });
        btnStep = Ui.button(this, "", v -> { if (!blocked()) chooseStep(); });
        btnStep.setOnLongClickListener(v -> { if (!blocked()) eqDialog(); return true; });   // appui long : égaliseur
        for (Button x : new Button[] { btnPtt, btnBand, btnStep }) { x.setTextSize(13); x.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0); }
        r3.addView(btnPtt, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2.05f, this, 2));
        r3.addView(btnBand, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f, this, 2));
        r3.addView(btnStep, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f, this, 2));
        controls.addView(r3);

        // Ligne 4 : réglette, sur toute la largeur
        barRow = Ui.row(this);
        bar = new FreqBar(this); bar.listener = (n, ms) -> { if (!locked) tuneSteps(n, ms); };
        bar.onLong = this::chooseBarPlace;   // appui long : réglette en haut ou en bas, squelch
        barRow.addView(bar, Ui.lp(0, Ui.dp(this, 52), 1, this, 2));
        controls.addView(barRow);
        tvStatus = Ui.small(this, ""); tvStatus.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 4)); tvStatus.setSingleLine(true);
        controls.addView(tvStatus);

        // Spectre et cascade de ColibrinanoLink, boutons ronds de zoom par-dessus (comme les + / − de PhoneSDRLink)
        frame = new FrameLayout(this); frame.setBackgroundColor(Color.BLACK);
        spec = new SpecView(this, net); spec.host = this;
        frame.addView(spec, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout zoom = new LinearLayout(this); zoom.setOrientation(LinearLayout.VERTICAL);
        View plus = roundButton("+", v -> setSpan(span / 2)), minus = roundButton("−", v -> setSpan(span * 2));
        zoom.addView(plus);
        zoom.addView(minus);
        holdThen(plus, this::chooseZoomSide);    // appui long (2 s) sur + ou − : choix du coin et du sens, comme dans PhoneSDRLink
        holdThen(minus, this::chooseZoomSide);
        zoomBox = zoom;
        buildDecViews();
        placeZoom();

        root.addView(controls);
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        placeBar();
        updateButtons();
    }

    View roundButton(String t, View.OnClickListener l) {
        TextView b = new TextView(this); b.setText(t); b.setTextColor(Color.WHITE); b.setTextSize(26); b.setGravity(Gravity.CENTER); b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(0xB02B3540); b.setBackground(g);
        b.setOnClickListener(v -> { if (!blocked()) l.onClick(v); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)); lp.setMargins(0, Ui.dp(this, 6), 0, 0); b.setLayoutParams(lp);
        return b;
    }

    /** Fréquence trop longue pour son cadre (au-delà de 1 GHz, 13 caractères) : la taille du texte est réduite juste ce qu'il faut. */
    void fitFreq() {
        int w = tvFreq.getWidth() - tvFreq.getPaddingLeft() - tvFreq.getPaddingRight() - Ui.dp(this, 16);
        if (w <= 0) { tvFreq.post(this::fitFreq); return; }
        float dm = getResources().getDisplayMetrics().scaledDensity;
        android.graphics.Paint p = new android.graphics.Paint(tvFreq.getPaint()); p.setTextSize(36 * dm);
        float need = p.measureText(tvFreq.getText().toString()), sp = need > w ? Math.max(14f, 36f * w / need) : 36f;
        if (Math.abs(tvFreq.getTextSize() / dm - sp) > 0.3f) tvFreq.setTextSize(sp);
    }

    final Runnable tick = new Runnable() { @Override public void run() { refresh(); ui.postDelayed(this, 150); } };

    void refresh() {
        boolean on = net.isConnected();
        double rx = net.get("rx", 0);
        String f = tFreq > 0 ? formatFreq(tFreq) : on && rx > 0 ? formatFreq(Math.round(rx)) : "-.---.---";
        if (!f.equals(tvFreq.getText().toString())) { tvFreq.setText(f); fitFreq(); }
        int md = (int) net.get("mode", 1);
        String mt = (on ? modeName(md) : "—") + "\n" + (on ? bwText() : "");
        if (!mt.equals(btnMode.getText().toString())) btnMode.setText(mt);
        String stn = stepName((int) net.get("step", 1000));
        String eqW = Lang.T("Égaliseur", "Equalizer"); if (!(stn + "\n" + eqW).equals(btnStep.getText().toString())) { btnStep.setText(twoLines(stn, eqW)); tightButton(btnStep); }
        updateButtons();
        int w = spec.lineW(); if (rx > 0 && w > 0) net.setView(rx, span, w, false);
        if (setRefresh != null) setRefresh.run();
    }

    void updateButtons() {
        String mt = muted ? Lang.T("🔇 Muet", "🔇 Muted") : sleepAt != 0 ? "⏱ " + sleepText() : Lang.T("Muet", "Mute");
        String tmW = Lang.T("Minuterie", "Timer"); if (!(mt + "\n" + tmW).equals(btnMute.getText().toString())) { btnMute.setText(twoLines(mt, tmW)); tightButton(btnMute); }
        Ui.paint(btnMute, muted, Ui.danger());
        String trW = Lang.T("Traducteur", "Translator"); if (!("SET\n" + trW).equals(btnSet.getText().toString())) { btnSet.setText(twoLines("SET", trW)); tightButton(btnSet); }
        Ui.paint(btnSet, tr != null, trQuota ? 0xFFC86400 : Ui.on());   // vert : traduction en marche (orange : quota du jour épuisé)
        btnLock.setText(locked ? Lang.T("🔒 Verrou", "🔒 Lock") : Lang.T("🔓 Verrou", "🔓 Lock")); Ui.paint(btnLock, locked, Ui.danger());
        Ui.paint(btnRec, net.recording(), Ui.danger()); btnRec.setText(net.recording() ? "■ " + recTime() : "● REC");
        boolean on = net.isConnected();
        Ui.paint(btnCol, false, 0); btnCol.setTextColor(on ? 0xFF66E08A : 0xFFFF8A70);
        boolean tx = net.ptt;
        btnPtt.setBackground(Ui.round(tx ? Ui.danger() : 0xFF5A1A1A, 10, this)); btnPtt.setTextColor(Color.WHITE);
        btnPtt.setText(tx ? (net.on("tx") ? Lang.T("ÉMISSION — appui = réception", "TRANSMIT — tap = receive") : Lang.T("PTT demandé… (appui = annuler)", "PTT requested… (tap = cancel)")) : Lang.T("PTT  (émission)", "PTT  (transmit)"));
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
        Ui.choose(this, Lang.T("Mode", "Mode"), MODE_NAMES, i -> net.set("mode", MODE_ORDER[i]));
    }

    /** Largeurs : les 4 filtres rapides du mode et USER, tels que réglés dans ColibrinanoLink. */
    void chooseBandwidth() {
        int md = (int) net.get("mode", 1) % 100; String[] n = new String[5];
        for (int i = 0; i < 4; i++) n[i] = fpLabel(md, net.get("fp" + md + "_" + i + "_0", 0), net.get("fp" + md + "_" + i + "_1", 0));
        n[4] = "USER (" + fpLabel(md, net.get("ub" + md + "_0", 0), net.get("ub" + md + "_1", 0)) + ")";
        Ui.choose(this, Lang.T("Largeur du filtre — ", "Filter width — ") + modeName(md), n, this::preset);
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
        Ui.choose(this, Lang.T("Pas d'accord", "Tuning step"), n, i -> net.set("step", STEPS[i]));
    }

    void chooseBand() {
        String[] n = new String[BANDS.length]; for (int i = 0; i < n.length; i++) n[i] = (String) BANDS[i][0];
        Ui.choose(this, Lang.T("Bande", "Band"), n, i -> { net.set("mode", (Integer) BANDS[i][2]); net.set("rx", (Double) BANDS[i][1]); });
    }

    /** COLIBRI : connexion (sous-fenêtre) et réglages de ColibrinanoLink en 5 onglets, commandés directement sur le serveur. */
    static final String[] SET_TABS = { "Filtres", "Niveaux", "Égaliseur", "Clé", "Poste" };
    static final String[] SET_TABS_EN = { "Filters", "Levels", "Equalizer", "Key", "Radio" };
    int setTab;
    interface Get { double g(); }
    interface Put { void p(double v); }
    interface Fmt { String f(double v); }

    void colibriDialog() { colibriDialog(setTab); }

    void colibriDialog(int tab) {
        setTab = Math.max(0, Math.min(SET_TABS.length - 1, tab));
        LinearLayout col = Ui.column(this);
        final Button conB = Ui.add(col, this, "", v -> connectDialog());
        conB.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout tabs = Ui.row(this); col.addView(tabs);
        final Button[] tb = new Button[SET_TABS.length];
        final LinearLayout body = Ui.column(this); body.setPadding(0, 0, 0, 0); col.addView(body);
        final List<Runnable> upd = new ArrayList<>();
        final Runnable[] show = new Runnable[1];
        for (int i = 0; i < SET_TABS.length; i++) {
            final int k = i; tb[i] = Ui.button(this, Lang.T(SET_TABS[i], SET_TABS_EN[i]), v -> { setTab = k; show[0].run(); });
            tb[i].setTextSize(10); tb[i].setPadding(0, 0, 0, 0); tb[i].setAllCaps(false);
            tabs.addView(tb[i], Ui.lp(0, Ui.dp(this, 44), 1, this, 1));
        }
        show[0] = () -> {
            body.removeAllViews(); upd.clear();
            for (int i = 0; i < tb.length; i++) Ui.paint(tb[i], i == setTab, Ui.accent());
            if (!net.isConnected()) { TextView t = Ui.small(this, Lang.T("Pas de liaison avec ColibrinanoLink : les réglages apparaîtront une fois connecté.", "No link with ColibrinanoLink: the settings will appear once connected.")); t.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12)); body.addView(t); }
            else switch (setTab) {
                case 0: pageFilters(body, upd); break;
                case 1: pageLevels(body, upd); break;
                case 2: pageEq(body, upd); break;
                case 3: pageKey(body, upd); break;
                default: pageRig(body, upd); break;
            }
            upd.add(() -> { conB.setText(Lang.T("Connexion à ColibrinanoLink… (", "Connection to ColibrinanoLink… (") + (net.isConnected() ? Lang.T("connecté", "connected") : Lang.T("non connecté", "not connected")) + ")"); conB.setTextColor(net.isConnected() ? 0xFF66E08A : 0xFFFF8A70); });
            for (Runnable r : upd) r.run();
        };
        LinearLayout rc = Ui.row(this); rc.setGravity(Gravity.END);
        final Dialog d = Ui.window(this, "COLIBRI — ColibrinanoLink", Ui.scroll(this, col), true);
        final boolean[] wasOn = { net.isConnected() };
        upd.add(() -> { conB.setText(Lang.T("Connexion à ColibrinanoLink… (", "Connection to ColibrinanoLink… (") + (net.isConnected() ? Lang.T("connecté", "connected") : Lang.T("non connecté", "not connected")) + ")"); conB.setTextColor(net.isConnected() ? 0xFF66E08A : 0xFFFF8A70); });
        final Runnable conWatch = () -> { if (net.isConnected() != wasOn[0]) { wasOn[0] = net.isConnected(); show[0].run(); } };
        rc.addView(Ui.button(this, Lang.T("Fermer", "Close"), v -> d.dismiss())); col.addView(rc);
        show[0].run();
        setRefresh = () -> { conWatch.run(); for (Runnable r : upd) r.run(); };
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
        head(col, Lang.T("Largeur du filtre (appui long sur le mode : liste complète)", "Filter width (long press on the mode: full list)"));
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
        head(col, Lang.T("Antiparasites et notch (NR et notch automatique : SET)", "Noise blankers and notch (NR and automatic notch: SET)"));
        String[][] tg = { { "NB RF", "nbRf" }, { "NB IF", "nbIf" }, { "Notch", "notch" }, { "AFC", "afc" } };
        LinearLayout rt = null;
        for (int i = 0; i < tg.length; i++) { if (i % 2 == 0) { rt = Ui.row(this); col.addView(rt); } toggle(rt, upd, tg[i][0], tg[i][1]); }
        head(col, "AGC");
        LinearLayout ra = Ui.row(this); String[] an = { Lang.T("Arrêt", "Off"), Lang.T("Rapide", "Fast"), Lang.T("Moyen", "Medium"), Lang.T("Lent", "Slow"), "Auto" };
        for (int i = 0; i < 5; i++) {
            final int k = i; final Button b = Ui.button(this, an[i], v -> { if (k == 4) net.set("agcAuto", net.on("agcAuto") ? 0 : 1); else { net.set("agcAuto", 0); net.set("agc", k); } });
            b.setTextSize(12); b.setPadding(0, 0, 0, 0);
            ra.addView(b, Ui.lp(0, Ui.dp(this, 48), 1, this, 2));
            upd.add(() -> Ui.paint(b, k == 4 ? net.on("agcAuto") : !net.on("agcAuto") && (int) net.get("agc", 2) == k, Ui.on()));
        }
        col.addView(ra);
        slider(col, upd, Lang.T("Seuil de l'AGC", "AGC threshold"), -130, -20, 1, () -> net.on("agcAuto") ? net.get("agcAutoDb", -100) : net.get("agcThr", -100), v -> { net.set("agcAuto", 0); net.set("agcThr", v); }, v -> dec(v, 0) + " dB");
        slider(col, upd, Lang.T("Signal/bruit de l'AGC Auto", "AGC Auto signal/noise"), 6, 60, 1, () -> net.get("agcSnr", 20), v -> net.set("agcSnr", v), v -> dec(v, 0) + " dB");   // 1.05 : clé agcSnr de ColibrinanoLink 1.61
        slider(col, upd, "Squelch", -141, -20, 1, () -> { double v = net.get("sq", -200); return v < -140 ? -141 : v; }, v -> net.set("sq", v <= -140.5 ? -200 : v), v -> v <= -140.5 ? Lang.T("coupé", "off") : dec(v, 0) + " dB");
    }

    // ---------- Niveaux ----------
    void pageLevels(LinearLayout col, List<Runnable> upd) {
        head(col, Lang.T("NB : plus la valeur est basse, plus il coupe fort", "NB: the lower the value, the harder it cuts"));
        slider(col, upd, Lang.T("NB RF : seuil", "NB RF: threshold"), 2, 20, 0.5, g("nbLvl", 6), s("nbLvl"), v -> dec(v, 1));
        slider(col, upd, Lang.T("NB IF : seuil", "NB IF: threshold"), 2, 20, 0.5, g("nbIfLvl", 6), s("nbIfLvl"), v -> dec(v, 1));
        head(col, Lang.T("Notch manuel (les notchs se posent dans ColibrinanoLink, spectre BF)", "Manual notch (notches are placed in ColibrinanoLink, AF spectrum)"));
        slider(col, upd, Lang.T("Largeur des notchs", "Notch width"), 10, 1000, 10, g("notchBw", 50), s("notchBw"), v -> dec(v, 0) + " Hz");
        head(col, "CW");
        slider(col, upd, Lang.T("Tonalité CW", "CW pitch"), 300, 1200, 10, g("cwPitch", 800), s("cwPitch"), v -> dec(v, 0) + " Hz");
    }

    // ---------- Égaliseur ----------
    static final String[] EQ_NAMES = { "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "12 kHz" };
    void pageEq(LinearLayout col, List<Runnable> upd) {
        LinearLayout r = Ui.row(this); col.addView(r);
        toggle(r, upd, Lang.T("Égaliseur actif", "Equalizer on"), "eq");
        Button z = Ui.button(this, Lang.T("Tout à 0 dB", "All at 0 dB"), v -> { for (int k = 0; k < 10; k++) net.set("eq" + k, 0); }); z.setTextSize(13); z.setAllCaps(false);
        r.addView(z, Ui.lp(0, Ui.dp(this, 50), 1, this, 2));
        for (int k = 0; k < 10; k++) slider(col, upd, EQ_NAMES[k], -20, 20, 1, g("eq" + k, 0), s("eq" + k), v -> (v > 0 ? "+" : "") + dec(v, 0) + " dB");
    }

    // ---------- Clé et spectre ----------
    void pageKey(LinearLayout col, List<Runnable> upd) {
        head(col, Lang.T("Atténuateur / préampli de la clé", "Key attenuator / preamp"));
        LinearLayout r = Ui.row(this); col.addView(r); toggle(r, upd, "ATT Auto", "attAuto");
        slider(col, upd, "ATT", -31.5, 6, 0.5, g("att", 0), v -> { net.set("attAuto", 0); net.set("att", v); }, v -> (v > 0 ? "+" : "") + dec(v, 1) + " dB");
        head(col, Lang.T("Cadence IQ de la clé (redémarre la réception sur le PC)", "Key IQ rate (restarts reception on the PC)"));
        choices(col, upd, new String[] { "96 k", "192 k", "384 k", "768 k", "1,536 M", "1,92 M", "2,56 M" }, new double[] { 1, 2, 3, 4, 5, 6, 7 }, g("rate", 4), s("rate"));
        head(col, Lang.T("Spectre calculé par le PC", "Spectrum computed by the PC"));
        slider(col, upd, Lang.T("Moyenne", "Averaging"), 0, 95, 1, g("avg", 79), s("avg"), v -> dec(v, 0) + " %");
        choices(col, upd, new String[] { "FFT 4096", "8192", "16384", "32768", "65536" }, new double[] { 4096, 8192, 16384, 32768, 65536 }, g("fftN", 32768), s("fftN"));
    }

    // ---------- Poste ----------
    void pageRig(LinearLayout col, List<Runnable> upd) {
        head(col, Lang.T("Liaison avec le poste (HamRadioLink, sur le PC)", "Link with the radio (HamRadioLink, on the PC)"));
        TextView st = Ui.small(this, ""); col.addView(st);
        upd.add(() -> st.setText(net.on("hrl") ? Lang.T("HamRadioLink : connecté", "HamRadioLink: connected") + (net.on("ctl") ? Lang.T(", ColibrinanoLink pilote le poste", ", ColibrinanoLink controls the radio") : "") : Lang.T("HamRadioLink : non connecté (émission impossible)", "HamRadioLink: not connected (no transmit)")));
        LinearLayout r1 = Ui.row(this); col.addView(r1);
        btnState(r1, upd, "HamRadioLink", 55, "hrlOn"); btnState(r1, upd, Lang.T("Piloter", "Control"), 56, "ctl"); btnState(r1, upd, "Sync", 78, "sync");
        LinearLayout r2 = Ui.row(this); col.addView(r2);
        final Button vfo = Ui.button(this, "VFO A", v -> net.cmd("btn 77")); vfo.setTextSize(13); vfo.setAllCaps(false); r2.addView(vfo, Ui.lp(0, Ui.dp(this, 50), 1, this, 2));
        upd.add(() -> { vfo.setText(net.on("vfoB") ? "VFO B" : "VFO A"); Ui.paint(vfo, net.on("vfoB"), Ui.on()); });
        toggle(r2, upd, Lang.T("Mute en émission", "Mute on transmit"), "muteTx");
        head(col, Lang.T("Sync (comme le clic droit sur Sync dans ColibrinanoLink)", "Sync (like the right-click on Sync in ColibrinanoLink)"));
        LinearLayout r3 = Ui.row(this); col.addView(r3);
        toggle(r3, upd, Lang.T("Ignorer l'émission", "Ignore transmit"), "syncNoTx"); toggle(r3, upd, Lang.T("Fréquence seule", "Frequency only"), "syncNoMode");
        TextView n = Ui.small(this, Lang.T("PTT : un appui sur PTT = émission, un second = réception. Sécurité : sans nouvelles du téléphone pendant 1 s, le PC repasse en réception.", "PTT: one tap on PTT = transmit, a second = receive. Safety: with no news from the phone for 1 s, the PC returns to receive."));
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
        final Dialog d = Ui.window(this, Lang.T("Fréquence (kHz) :", "Frequency (kHz):"), Ui.scroll(this, col), false);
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
        r.addView(Ui.button(this, Lang.T("Annuler", "Cancel"), v -> d.dismiss()));
        r.addView(Ui.button(this, "OK", v -> { long hz = parseKHz(txt.toString()); if (hz <= 0) { Ui.toast(this, Lang.T("Fréquence invalide : tapez une valeur en kHz, par ex. 7074 ou 14074.5", "Invalid frequency: type a value in kHz, e.g. 7074 or 14074.5")); return; } d.dismiss(); net.set("rx", hz); }));
        col.addView(r);
        d.show();
    }

    static String kHz(double hz) { String s = String.format(Locale.ROOT, "%.3f", hz / 1000.0); while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1); return s; }
    static long parseKHz(String s) { try { return Math.round(Double.parseDouble(s) * 1000.0); } catch (Exception e) { return 0; } }

    void connectDialog() {
        LinearLayout col = Ui.column(this);
        col.addView(Ui.small(this, Lang.T("Sur le PC de la station : ColibrinanoLink > Options > Serveur distant (adresse IP affichée dans la fenêtre, port, mot de passe).", "On the station PC: ColibrinanoLink > Options > Remote server / Client choice (IP address shown in the window, port, password).")));
        final EditText h = Ui.edit(this, prefs.getString("host", ""), Lang.T("Adresse IP du PC (ex. 192.168.1.20)", "PC IP address (e.g. 192.168.1.20)"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final EditText p = Ui.edit(this, String.valueOf(prefs.getInt("port", 7830)), "Port", InputType.TYPE_CLASS_NUMBER);
        final EditText w = Ui.edit(this, prefs.getString("pw", ""), Lang.T("Mot de passe", "Password"), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        col.addView(Ui.label(this, Lang.T("Adresse", "Address"))); col.addView(h); col.addView(Ui.label(this, "Port")); col.addView(p); col.addView(Ui.label(this, Lang.T("Mot de passe", "Password"))); col.addView(w);
        col.addView(Ui.small(this, Lang.T("La liaison est toujours chiffrée (AES-256). Par Internet : redirection du port sur la box du PC, mot de passe long.", "The link is always encrypted (AES-256). Over the Internet: port forwarding on the PC's router, long password.")));
        col.addView(Ui.small(this, Lang.T("Débit du son et images par seconde : SET › Mode économie.", "Sound data rate and frames per second: SET › Economy mode.")));
        TextView st = Ui.small(this, tvStatus.getText().toString()); st.setPadding(0, Ui.dp(this, 8), 0, 0); col.addView(st);
        final Dialog d = Ui.window(this, Lang.T("Connexion à ColibrinanoLink", "Connection to ColibrinanoLink"), Ui.scroll(this, col), false);
        LinearLayout r = Ui.row(this); r.setGravity(Gravity.END);
        r.addView(Ui.button(this, Lang.T("Aide", "Help"), v -> showHelp()));
        r.addView(Ui.button(this, Lang.T("Annuler", "Cancel"), v -> d.dismiss()));
        r.addView(Ui.button(this, Lang.T("Connecter", "Connect"), v -> {
            int port = 7830; try { port = Integer.parseInt(p.getText().toString().trim()); } catch (NumberFormatException e) { }
            prefs.edit().putString("host", h.getText().toString().trim()).putInt("port", port).putString("pw", w.getText().toString()).apply();
            d.dismiss(); connect(); }));
        col.addView(r);
        d.show();
    }

    void showHelp() {
        Ui.message(this, Lang.T("Aide", "Help") + " — PhoneColibrinanoLink " + version(),
            Lang.T("Le récepteur, c'est ColibrinanoLink (1.42 ou suivante) sur le PC de la station.\n\n• Sur le PC : Options > Choix Serveur distant / Client : activer le serveur, port (7830), mot de passe, sortie audio « vers le poste » pour le micro. La fenêtre affiche l'adresse IP du PC.\n• Ici : COLIBRI › Connexion à ColibrinanoLink : adresse IP, port, mot de passe, Connecter.\n\n• Fréquence : appui = clavier (kHz). Réglette : glisser pour accorder. Spectre : toucher ou glisser = accord, pincer ou + / − = zoom.\n• Mode : appui = mode, appui long = largeur. Bande, Pas : listes.\n• COLIBRI : connexion à ColibrinanoLink (sous-fenêtre) et réglages de ColibrinanoLink en 5 onglets (Filtres, Niveaux, Égaliseur, Clé, Poste), appliqués en direct sur le PC.\n• SET : comme dans PhoneSDRLink : décodeurs (FT8, FT4, WSPR, JT9, JS8, CW, RTTY, PSK31, SSTV, Olivia, Hell, WEFAX, FreeDV), FreeDV auto, mode économie (débit du son, images/s), mode sombre, écran, zoom du spectre, notch automatique et réducteur de bruit (ceux du PC), mémoire tampon, limiteur, écoute de contrôle, casque Sony, bague JX-11, traduction, applications récentes, couleurs, langue, mises à jour, ressources, export / import, réinitialisation. Appui long sur SET : traduction marche / arrêt.\n• Pas : appui long = égaliseur (préréglages). Réglette : appui de 2 s sans bouger = en haut ou en bas de l'écran, squelch.\n• PTT : un appui = émission, un second = réception (par HamRadioLink, « Piloter » actif). Sans nouvelles du téléphone pendant 1 s, le PC repasse en réception.\n• REC : enregistre le son en WAV dans Musique/PhoneColibrinanoLink (appui long : ouvrir le dossier). Muet : coupe le son ; appui long = minuterie (couper le son et fermer l'application, REC en cours compris). Verrou : bloque les commandes (appui long : quitter). Volume : touches du téléphone.\n\nPar Internet : la liaison est toujours chiffrée (AES-256). Rediriger le port sur la box du PC, saisir ici l'adresse publique (ou un nom DynDNS), mot de passe long (12 caractères ou plus), et dans SET › Mode économie : son « Économe » ou « Très économe », 15 ou 8 images/s.",
            "The receiver is ColibrinanoLink (1.42 or later) on the station PC.\n\n• On the PC: Options > Remote server / Client choice: enable the server, port (7830), password, audio output \"to the radio\" for the microphone. The window shows the PC IP address.\n• Here: COLIBRI › Connection to ColibrinanoLink: IP address, port, password, Connect.\n\n• Frequency: tap = keypad (kHz). Tuning bar: drag to tune. Spectrum: touch or drag = tune, pinch or + / − = zoom.\n• Mode: tap = mode, long press = bandwidth. Band, Step: lists.\n• COLIBRI: connection to ColibrinanoLink (sub-window) and ColibrinanoLink settings in 5 tabs (Filters, Levels, Equalizer, Key, Radio), applied live on the PC.\n• SET: as in PhoneSDRLink: decoders (FT8, FT4, WSPR, JT9, JS8, CW, RTTY, PSK31, SSTV, Olivia, Hell, WEFAX, FreeDV), FreeDV auto, economy mode (sound data rate, frames/s), dark mode, screen, spectrum zoom, automatic notch and noise reduction (those of the PC), buffer, limiter, monitoring, Sony headset, JX-11 ring, translation, recent apps, colors, language, updates, resources, export / import, reset. Long press on SET: translation on / off.\n• Step: long press = equalizer (presets). Tuning bar: hold 2 s without moving = top or bottom of the screen, squelch.\n• PTT: one tap = transmit, a second = receive (through HamRadioLink, \"Control\" on). With no news from the phone for 1 s, the PC returns to receive.\n• REC: records the sound as WAV in Music/PhoneColibrinanoLink (long press: open the folder). Mute: mutes the sound; long press = timer (mute the sound and close the app, including a running REC). Lock: blocks the controls (long press: quit). Volume: phone keys.\n\nOver the Internet: the link is always encrypted (AES-256). Forward the port on the PC's router, enter the public address here (or a DynDNS name), a long password (12 characters or more), and in SET › Economy mode: \"Economy\" or \"High economy\" sound, 15 or 8 frames/s."));;
    }

    // ------------------------------------------------------------------ PTT, REC, quitter
    void onPtt() {   // un appui = émission, un second = retour en réception (demande de F5PBG)
        if (net.ptt) { net.pttOff(); updateButtons(); return; }
        if (!net.isConnected()) { Ui.toast(this, Lang.T("Pas de liaison avec ColibrinanoLink", "No link with ColibrinanoLink")); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 2); return; }
        net.pttOn(); updateButtons();
    }

    File recDir() { File d = getExternalFilesDir(Environment.DIRECTORY_MUSIC); if (d == null) d = getFilesDir(); d.mkdirs(); return d; }

    void onRec() {
        if (net.recording()) {
            double s = net.recStop(); File f = net.recFile; String pub = publishRec(f);
            Ui.toast(this, String.format(Locale.FRANCE, Lang.T("Enregistré : %s (%.0f s)%s", "Saved: %s (%.0f s)%s"), f != null ? f.getName() : "", s, pub != null ? Lang.T(" dans Musique/PhoneColibrinanoLink", " in Music/PhoneColibrinanoLink") : ""));
            updateButtons(); return; }
        if (!net.isConnected()) { Ui.toast(this, Lang.T("Pas de liaison avec ColibrinanoLink", "No link with ColibrinanoLink")); return; }
        File f = new File(recDir(), "ColibrinanoLink-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + "-" + kHz(net.get("rx", 0)) + "kHz.wav");
        try { net.recStart(f); recStart = System.currentTimeMillis(); ui.postDelayed(recTick, 1000); status(Lang.T("Enregistrement : ", "Recording: ") + f.getName() + Lang.T(" (appuyez sur REC pour arrêter)", " (press REC to stop)")); } catch (Exception e) { Ui.toast(this, Lang.T("REC impossible : ", "REC failed: ") + e.getMessage()); }
        updateButtons();
    }

    void askQuit() { Ui.confirm(this, Lang.T("Quitter", "Quit"), Lang.T("Fermer PhoneColibrinanoLink (liaison et son arrêtés) ?", "Close PhoneColibrinanoLink (link and sound stopped)?"), Lang.T("Quitter", "Quit"), Lang.T("Annuler", "Cancel"), this::quit); }

    void quit() {
        net.pttOff(); if (net.recording()) { net.recStop(); publishRec(net.recFile); }
        trStop(false); ui.removeCallbacks(sleepRun); ui.removeCallbacks(recStopRun); ui.removeCallbacks(sleepTick);
        decoderStop(false); muted = false; applyVolume(); LinkService.end(this); finishAndRemoveTask(); }

    // ================================================================== 1.02 : mêmes fonctions que PhoneSDRLink

    static CharSequence twoLines(String main, String small) {   // texte principal + petite ligne dessous (couleur de la fréquence)
        android.text.SpannableString sp = new android.text.SpannableString(main + "\n" + small);
        sp.setSpan(new android.text.style.RelativeSizeSpan(0.65f), main.length() + 1, sp.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sp.setSpan(new android.text.style.ForegroundColorSpan(Ui.freqTx()), main.length() + 1, sp.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sp;
    }

    void tightButton(Button b) { b.setLineSpacing(0, 0.9f); b.setIncludeFontPadding(false); }

    void status(String s) { if (tvStatus != null) { tvStatus.setText(s); tvStatus.setTextColor(Ui.sub()); } }

    void applyKeepScreen() {
        if (st.keepScreen) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** Réglages du son du téléphone vers la liaison (limiteur, passe-haut, écoute de contrôle). */
    void applyAudio() { net.hpOn = st.hpOn; net.limOn = st.limOn; net.limThr = st.limThr; net.limRel = st.limRel; net.monOn = st.monOn; applyVolume(); }

    // ---------- réglette : en haut (sous les boutons) ou tout en bas de l'écran ----------
    LinearLayout zoomBox;

    void holdThen(final View v, final Runnable r) {
        final boolean[] fired = { false };
        final Runnable fire = () -> { fired[0] = true; v.setPressed(false); r.run(); };
        v.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            public boolean onTouch(View b, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: fired[0] = false; x0 = e.getX(); y0 = e.getY(); ui.postDelayed(fire, 2000); break;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getX() - x0) > Ui.dp(MainActivity.this, 12) || Math.abs(e.getY() - y0) > Ui.dp(MainActivity.this, 12)) ui.removeCallbacks(fire);
                        break;
                    case MotionEvent.ACTION_UP: ui.removeCallbacks(fire); if (fired[0]) { fired[0] = false; return true; } break;
                    case MotionEvent.ACTION_CANCEL: ui.removeCallbacks(fire); break;
                }
                return false;
            }
        });
    }

    // Les ronds + et − : dans l'un des quatre coins du spectre, en colonne ou en ligne (st.zoomPos : bits 0-1 = coin, bit 2 = horizontal).
    void placeZoom() {
        if (zoomBox == null || frame == null) return;
        if (zoomBox.getParent() != null) ((ViewGroup) zoomBox.getParent()).removeView(zoomBox);
        int corner = st.zoomPos & 3;
        boolean horiz = (st.zoomPos & 4) != 0, left = corner == 1 || corner == 3, top = corner >= 2;
        zoomBox.setOrientation(horiz ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int i = 0; i < zoomBox.getChildCount(); i++) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) zoomBox.getChildAt(i).getLayoutParams();
            lp.setMargins(horiz && i > 0 ? Ui.dp(this, 6) : 0, !horiz && i > 0 ? Ui.dp(this, 6) : 0, 0, 0);
            zoomBox.getChildAt(i).setLayoutParams(lp);
        }
        FrameLayout.LayoutParams zp = new FrameLayout.LayoutParams(-2, -2, (top ? Gravity.TOP : Gravity.BOTTOM) | (left ? Gravity.START : Gravity.END));
        int m = Ui.dp(this, 8);
        zp.setMargins(left ? m : 0, top ? m : 0, left ? 0 : m, top ? 0 : Ui.dp(this, 10));
        frame.addView(zoomBox, zp);
        placeDecOverlay();
    }

    void chooseZoomSide() {
        if (blocked()) return;
        String[] c = { Lang.T("Bas à droite", "Bottom right"), Lang.T("Bas à gauche", "Bottom left"), Lang.T("Haut à droite", "Top right"), Lang.T("Haut à gauche", "Top left") };
        String[] items = new String[8];
        for (int i = 0; i < 4; i++) { items[i] = c[i] + Lang.T(" — vertical", " — vertical") + (i == 1 ? Lang.T(" (position d'origine)", " (original position)") : ""); items[4 + i] = c[i] + Lang.T(" — horizontal", " — horizontal"); }
        Ui.choose(this, Lang.T("Boutons + −", "+ − buttons"), items, i -> { st.zoomPos = i; st.zoomLeft = (i & 3) == 1 || (i & 3) == 3; st.save(); placeZoom(); });
    }

    void placeBar() {
        if (barRow == null) return;
        if (barRow.getParent() != null) ((ViewGroup) barRow.getParent()).removeView(barRow);
        if (st.barBottom) {
            int p = Ui.dp(this, 6); barRow.setPadding(p, p / 2, p, p);
            root.addView(barRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else { barRow.setPadding(0, 0, 0, 0); controls.addView(barRow, 3); }
    }

    void chooseBarPlace() {
        if (blocked()) return;
        Ui.choose(this, Lang.T("Barre de réglage", "Tuning bar"), new String[] { Lang.T("Haut de l'écran", "Top of the screen"), Lang.T("Bas de l'écran", "Bottom of the screen"), "Squelch…" }, i -> {
            if (i == 2) { squelchDialog(); return; }
            st.barBottom = i == 1; st.save(); placeBar();
        });
    }

    /** Squelch de ColibrinanoLink (comme le squelch FM de PhoneSDRLink, ouvert depuis la réglette). */
    void squelchDialog() {
        if (!net.isConnected()) { Ui.toast(this, Lang.T("Pas de liaison avec ColibrinanoLink", "No link with ColibrinanoLink")); return; }
        LinearLayout col = Ui.column(this); final List<Runnable> upd = new ArrayList<>();
        slider(col, upd, "Squelch", -141, -20, 1, () -> { double v = net.get("sq", -200); return v < -140 ? -141 : v; }, v -> net.set("sq", v <= -140.5 ? -200 : v), v -> v <= -140.5 ? Lang.T("coupé", "off") : dec(v, 0) + " dB");
        col.addView(Ui.small(this, Lang.T("Tout à gauche = squelch coupé. Le réglage est celui de ColibrinanoLink sur le PC.", "Fully left = squelch off. This is the ColibrinanoLink setting on the PC.")));
        final Dialog d = Ui.window(this, "Squelch", Ui.scroll(this, col), false);
        for (Runnable r : upd) r.run();
        final Runnable prev = setRefresh; setRefresh = () -> { for (Runnable r : upd) r.run(); };
        d.setOnDismissListener(x -> setRefresh = prev);
        d.show();
    }

    // ---------- égaliseur (appui long sur le pas), celui de ColibrinanoLink : préréglages de PhoneSDRLink ----------
    static final String[] EQ_PRESET_NAMES = { "Plat", "Voix claire", "Moins de graves", "Plus chaud", "Moins d'aigus", "Radio (médium)" };
    static final String[] EQ_PRESET_EN = { "Flat", "Clear voice", "Less bass", "Warmer", "Less treble", "Radio (midrange)" };
    static final double[][] EQ_PRESETS = {
        { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 },
        { -6, -5, -3, -1, 0, 1, 3, 4, 2, 0 },
        { -12, -10, -6, -2, 0, 0, 0, 0, 0, 0 },
        { 0, 2, 4, 3, 1, 0, -1, -2, -3, -4 },
        { 0, 0, 0, 0, 0, 0, -1, -3, -6, -9 },
        { -12, -9, -5, -1, 2, 4, 4, 2, -2, -8 } };

    void eqDialog() {
        if (!net.isConnected()) { Ui.toast(this, Lang.T("Pas de liaison avec ColibrinanoLink", "No link with ColibrinanoLink")); return; }
        LinearLayout col = Ui.column(this); final List<Runnable> upd = new ArrayList<>();
        LinearLayout r = Ui.row(this); col.addView(r);
        toggle(r, upd, Lang.T("Égaliseur actif", "Equalizer on"), "eq");
        head(col, Lang.T("Préréglages", "Presets"));
        LinearLayout pr = null;
        for (int i = 0; i < EQ_PRESETS.length; i++) {
            if (i % 3 == 0) { pr = Ui.row(this); col.addView(pr); }
            final int k = i; Button b = Ui.button(this, Lang.T(EQ_PRESET_NAMES[i], EQ_PRESET_EN[i]), v -> { net.set("eq", 1); for (int j = 0; j < 10; j++) net.set("eq" + j, EQ_PRESETS[k][j]); });
            b.setTextSize(12); b.setPadding(0, 0, 0, 0); b.setAllCaps(false);
            pr.addView(b, Ui.lp(0, Ui.dp(this, 46), 1, this, 2));
        }
        for (int k = 0; k < 10; k++) slider(col, upd, EQ_NAMES[k], -20, 20, 1, g("eq" + k, 0), s("eq" + k), v -> (v > 0 ? "+" : "") + dec(v, 0) + " dB");
        col.addView(Ui.small(this, Lang.T("C'est l'égaliseur de ColibrinanoLink sur le PC (10 bandes) : le réglage s'entend aussi sur le PC.", "This is the ColibrinanoLink equalizer on the PC (10 bands): the setting is heard on the PC too.")));
        final Dialog d = Ui.window(this, Lang.T("Égaliseur", "Equalizer"), Ui.scroll(this, col), true);
        LinearLayout rc = Ui.row(this); rc.setGravity(Gravity.END); rc.addView(Ui.button(this, Lang.T("Fermer", "Close"), v -> d.dismiss())); col.addView(rc);
        for (Runnable x : upd) x.run();
        final Runnable prev = setRefresh; setRefresh = () -> { for (Runnable x : upd) x.run(); };
        d.setOnDismissListener(x -> setRefresh = prev);
        d.show();
    }

    // ---------- minuterie d'arrêt (appui long sur Muet) ----------
    long sleepAt, recStopAt; boolean sleepFired;
    final Runnable sleepRun = this::sleepFire;
    final Runnable recStopRun = this::recStopTimer;
    final Runnable sleepTick = new Runnable() { @Override public void run() { if (sleepAt == 0 || sleepFired) return; updateButtons(); ui.postDelayed(this, 1000); } };

    String sleepText() { long s = Math.max(0, (sleepAt - System.currentTimeMillis() + 999) / 1000); return s >= 60 ? ((s + 59) / 60) + " min" : s + " s"; }

    void onMuteLongPress() {
        if (blocked()) return;
        List<String> items = new ArrayList<>();
        final boolean armed = sleepAt != 0 || recStopAt != 0;
        if (armed) items.add(Lang.T("Annuler la minuterie", "Cancel the timer"));
        for (int m : new int[] { 15, 30, 45, 60 }) items.add(m + Lang.T(" minutes", " minutes"));
        items.add(Lang.T("Autre durée (en minutes)…", "Other duration (minutes)…"));
        final int off = armed ? 1 : 0;
        Ui.choose(this, net.recording() ? Lang.T("Couper le son dans :", "Mute the sound in:") : Lang.T("Couper le son et fermer l'application dans :", "Mute the sound and close the app in:"), items.toArray(new String[0]), i -> {
            if (armed && i == 0) { sleepCancel(); return; }
            int k = i - off;
            if (k < 4) sleepAsk(new int[] { 15, 30, 45, 60 }[k]);
            else Ui.input(this, Lang.T("Durée en minutes", "Duration in minutes"), "min", "", t -> { int m = 0; try { m = Integer.parseInt(t.trim()); } catch (NumberFormatException e) { }
                if (m < 1 || m > 1440) { Ui.toast(this, Lang.T("Durée invalide (1 à 1440 minutes).", "Invalid duration (1 to 1440 minutes).")); return; } sleepAsk(m); });
        });
    }

    void sleepAsk(final int m) {   // REC en cours : il peut durer après la coupure du son
        if (!net.recording()) { sleepSet(m, 0); return; }
        final int[] rec = { m, m + 15, m + 30, m + 60 };
        String[] items = new String[5];
        items[0] = Lang.F("En même temps que le son ({0} min)", "At the same time as the sound ({0} min)", rec[0]);
        for (int i = 1; i < 4; i++) items[i] = Lang.F("{0} min (après la coupure du son)", "{0} min (after the sound is muted)", rec[i]);
        items[4] = Lang.T("Autre durée (en minutes)…", "Other duration (minutes)…");
        Ui.choose(this, Lang.T("Le REC en cours s'arrête et l'application se ferme dans :", "The running REC stops and the app closes in:"), items, i -> {
            if (i < 4) { sleepSet(m, rec[i]); return; }
            Ui.input(this, Lang.T("Arrêt du REC dans (minutes)", "REC stop in (minutes)"), "min", "", t -> { int r = 0; try { r = Integer.parseInt(t.trim()); } catch (NumberFormatException e) { }
                if (r < 1 || r > 1440) { Ui.toast(this, Lang.T("Durée invalide (1 à 1440 minutes).", "Invalid duration (1 to 1440 minutes).")); return; } sleepSet(m, r); });
        });
    }

    void sleepSet(int m, int recMin) {
        sleepCancel();
        long now = System.currentTimeMillis();
        sleepAt = now + m * 60000L; ui.postDelayed(sleepRun, m * 60000L); ui.postDelayed(sleepTick, 1000);
        String s = Lang.F("Le son sera coupé et l'application fermée dans {0} min", "The sound will be muted and the app closed in {0} min", m);
        if (recMin > 0) { recStopAt = now + recMin * 60000L; ui.postDelayed(recStopRun, recMin * 60000L); s = Lang.F("Le son sera coupé dans {0} min ; le REC s'arrêtera et l'application se fermera dans {1} min", "The sound will be muted in {0} min; the REC will stop and the app will close in {1} min", m, recMin); }
        status(s); updateButtons();
    }

    void sleepCancel() {
        boolean was = sleepAt != 0 || recStopAt != 0;
        ui.removeCallbacks(sleepRun); ui.removeCallbacks(recStopRun); ui.removeCallbacks(sleepTick);
        sleepAt = 0; recStopAt = 0; sleepFired = false;
        if (was) status(Lang.T("Minuterie annulée", "Timer cancelled"));
        updateButtons();
    }

    void sleepFire() {   // le son est coupé ; l'application se ferme tout de suite, ou à la fin du REC
        sleepFired = true; sleepAt = 0; muted = true; applyVolume(); updateButtons();
        if (!net.recording()) { quit(); return; }
        if (recStopAt > System.currentTimeMillis()) { status(Lang.T("Son coupé ; l'application se fermera à la fin du REC", "Sound muted; the app will close at the end of the REC")); return; }
        recStopTimer();
    }

    void recStopTimer() {
        recStopAt = 0;
        if (net.recording()) onRec();
        if (sleepFired) quit();
    }

    // ---------- REC : durée sur le bouton, fichiers dans Musique/PhoneColibrinanoLink ----------
    long recStart;
    final Runnable recTick = new Runnable() { @Override public void run() { if (!net.recording()) return; updateButtons(); ui.postDelayed(this, 1000); } };

    String recTime() { long s = (System.currentTimeMillis() - recStart) / 1000; return String.format(Locale.US, "%d:%02d", s / 60, s % 60); }

    /** Copie le WAV terminé dans Musique/PhoneColibrinanoLink (visible dans Fichiers et les lecteurs) ; rend le nom ou null. */
    String publishRec(File f) {
        if (f == null || !f.exists() || Build.VERSION.SDK_INT < 29) return null;
        try {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.Audio.Media.DISPLAY_NAME, f.getName());
            v.put(android.provider.MediaStore.Audio.Media.MIME_TYPE, "audio/wav");
            v.put(android.provider.MediaStore.Audio.Media.RELATIVE_PATH, "Music/PhoneColibrinanoLink");
            android.net.Uri u = getContentResolver().insert(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return null;
            try (java.io.InputStream in = new java.io.FileInputStream(f); java.io.OutputStream out = getContentResolver().openOutputStream(u)) {
                byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n);
            }
            f.delete();
            return f.getName();
        } catch (Exception e) { return null; }
    }

    /** Appui long sur REC : le dossier Musique/PhoneColibrinanoLink dans l'application Fichiers ; à défaut, les sons du téléphone. */
    void openRecordings() {
        try {
            android.net.Uri dir = android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Music/PhoneColibrinanoLink");
            Intent i = new Intent(Intent.ACTION_VIEW); i.setDataAndType(dir, android.provider.DocumentsContract.Document.MIME_TYPE_DIR); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i); return;
        } catch (Exception e) { }
        try { Intent i = new Intent(Intent.ACTION_VIEW); i.setDataAndType(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "vnd.android.cursor.dir/audio"); startActivity(i); }
        catch (Exception e) { Ui.message(this, Lang.T("Enregistrements", "Recordings"), Lang.T("Les enregistrements sont dans Musique/PhoneColibrinanoLink.", "The recordings are in Music/PhoneColibrinanoLink.")); }
    }

    // ---------- traduction de la parole (appui long sur SET), comme PhoneSDRLink ----------
    Translator tr;
    LinearLayout trBox; TextView trState, trText;
    boolean trSpeaking, trBusy, trQuota; String trProblem;
    final android.text.SpannableStringBuilder trLog = new android.text.SpannableStringBuilder();
    double trPos; short trLast;   // rééchantillonnage vers 16 kHz

    void trBuild() {
        trBox = new LinearLayout(this); trBox.setOrientation(LinearLayout.VERTICAL); trBox.setBackgroundColor(0xC8000000); trBox.setVisibility(View.GONE);
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        trState = new TextView(this); trState.setTextSize(11); trState.setTextColor(0xFFB0BEC5); trState.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), 0, Ui.dp(this, 2));
        TextView set = new TextView(this); set.setText("⚙"); TextView close = new TextView(this); close.setText("✕");
        for (TextView t : new TextView[] { set, close }) { t.setTextSize(18); t.setTextColor(0xFFFFFFFF); t.setPadding(Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 12), Ui.dp(this, 2)); }
        set.setOnClickListener(v -> { if (!blocked()) DlgTranslate.show(this); });
        close.setOnClickListener(v -> trStop(true));
        top.addView(trState, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); top.addView(set); top.addView(close);
        trText = new TextView(this); trText.setTextSize(14); trText.setTextColor(0xFFFFFFFF); trText.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 4));
        trText.setMaxHeight(getResources().getDisplayMetrics().heightPixels / 4); trText.setMovementMethod(new android.text.method.ScrollingMovementMethod()); trText.setVisibility(View.GONE);
        trBox.addView(top); trBox.addView(trText);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        p.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), 0);
        frame.addView(trBox, p);
    }

    String trTarget() { return st.trTarget.length() > 0 ? st.trTarget : Lang.code(); }

    void trToggle() { if (tr != null) { trStop(true); return; } trApply(true); }

    void trApply(boolean on) {
        if (!on) { if (tr != null) trStop(true); return; }
        String key = Translator.loadKey(this);
        if (key.isEmpty()) { Ui.toast(this, Lang.T("Collez d'abord la clé Google gratuite.", "First paste the free Google key.")); DlgTranslate.show(this); return; }
        if (tr != null) trStop(false);
        trStart(key);
    }

    void trStart(String key) {
        if (trBox == null) trBuild();
        trProblem = null; trBusy = false; trQuota = false; trSpeaking = false;
        final Translator t = new Translator(this, key, st.trModel, trTarget(), st.trSpeak, st.trVoice, st.trRate, new Translator.Listener() {
            public void onResult(long when, String lang, String orig, String x) { trAdd(when, lang, orig, x); }
            public void onProblem(String msg) { trProblem = msg; if (msg != null) status(msg); trShowState(); }
            public void onBusy(boolean b) { trBusy = b; trShowState(); }
            public void onDayQuota(boolean on) { trQuota = on; trShowState(); updateButtons(); }
            public void onSpeaking(boolean on) { trSpeaking = on; applyVolume(); }
        });
        tr = t; trPos = 0;
        net.tap = (rate, pcm, n) -> {   // son reçu ramené à 16 kHz (interpolation linéaire), en 16 bits petit-boutiste
            double stp = rate / (double) Translator.RATE; int cnt = 0; byte[] b = new byte[(int) (n / stp + 4) * 2];
            double pos = trPos; short last = trLast;
            while (pos < n) { int i = (int) pos; double fr = pos - i; double a = i == 0 ? last : pcm[i - 1], c = pcm[i]; short v = (short) Math.round(a + (c - a) * fr);
                b[2 * cnt] = (byte) v; b[2 * cnt + 1] = (byte) (v >> 8); cnt++; pos += stp; }
            trPos = pos - n; trLast = n > 0 ? pcm[n - 1] : last;
            t.feed(b, cnt * 2);
        };
        DiagLog.add("Traduction : en marche (vers " + Translator.englishName(trTarget()) + ")");
        trBox.setVisibility(View.VISIBLE); trShowState();
        status(Lang.T("Traduction en marche (vers : ", "Translation on (into: ") + Lang.NAMES[Math.max(0, Translator.indexOf(trTarget()))] + ")");
        updateButtons();
    }

    void trStop(boolean message) {
        Translator t = tr; if (t == null) return;
        tr = null; net.tap = null; t.stop(); trSpeaking = false;
        if (trBox != null) trBox.setVisibility(View.GONE);
        applyVolume();
        if (message) status(Lang.T("Traduction arrêtée", "Translation stopped"));
        updateButtons();
    }

    void trClear() { trLog.clear(); if (trText != null) { trText.setText(""); trText.setVisibility(View.GONE); } }

    void trShowState() {
        if (trState == null) return;
        String s = trProblem != null ? trProblem : trBusy ? Lang.T("traduction…", "translating…") : Lang.T("à l'écoute…", "listening…");
        trState.setText("🌐 " + s); trState.setTextColor(trProblem != null || trQuota ? 0xFFFFB74D : 0xFFB0BEC5);
    }

    void trAdd(long when, String lang, String orig, String t) {
        android.text.SpannableStringBuilder sb = trLog;
        int a = sb.length();
        sb.append(new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(when))).append(lang.isEmpty() ? "  " : "  [" + lang.toUpperCase(Locale.US) + "]  ");
        sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF90A4AE), a, sb.length(), 0);
        int b = sb.length();
        sb.append(orig).append('\n');
        if (t.length() > 0) {
            sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF90A4AE), b, sb.length(), 0);
            sb.setSpan(new android.text.style.StyleSpan(Typeface.ITALIC), b, sb.length(), 0);
            int c = sb.length(); sb.append(t).append('\n');
            sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), c, sb.length(), 0);
        } else sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), b, sb.length(), 0);
        if (sb.length() > 6000) { sb.delete(0, sb.length() - 4000); int nl = sb.toString().indexOf('\n'); if (nl >= 0) sb.delete(0, nl + 1); }
        trText.setVisibility(View.VISIBLE); trText.setText(sb);
        trText.post(() -> { android.text.Layout l = trText.getLayout(); if (l != null) trText.scrollTo(0, Math.max(0, l.getHeight() - (trText.getHeight() - trText.getCompoundPaddingTop() - trText.getCompoundPaddingBottom()))); });
    }

    // ================================================================== 1.02 : fonctions de SET (reprises de PhoneSDRLink)

    static final String[] MODES = { "USB", "LSB", "AM", "FM", "DATAU", "CW" };   // noms de modes des réglages de PhoneSDRLink (mémoires, fréquences numériques)
    boolean muted, callMute, focusMute;   // Muet (bouton) ; les deux autres restent faux ici (gardés pour les fenêtres reprises)

    String versionName() { return version(); }

    /** Muet, voix de la traduction, parole FreeDV décodée : le son reçu est coupé ou baissé. */
    void applyVolume() {
        net.mute = muted || callMute || focusMute || (isRade(decMode) && radeVoice);
        net.duck = trSpeaking && st.trDuck ? 0.2f : 1f;
        if (rade != null) rade.setMuted(muted || callMute || focusMute);
    }

    void applyBuffer() { net.bufMs = st.bufMs; net.reopenAudio(); }

    /** Zoom du spectre (SET) : 1 kHz par millimètre de largeur d'écran. */
    void applySpectrumZoom() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        double mm = m.widthPixels / Math.max(100f, m.xdpi) * 25.4;
        span = Math.max(2000, Math.min(4000000, mm * 1000)); prefs.edit().putFloat("span", (float) span).apply();
    }

    void setAudioMode(int k) { net.audioMode = k; prefs.edit().putInt("audio", k).apply(); net.sendOpts(); }
    void setFps(int v) { net.fps = v; prefs.edit().putInt("fps", v).apply(); net.sendOpts(); }

    // ---------- notch automatique et réducteur de bruit de ColibrinanoLink (SET ; déplacés de COLIBRI) ----------
    static final String[] NR_TYPES = { "Adaptatif 0 ms", "IA 20 ms", "Wiener 21 ms", "MMSE 21 ms" };
    static String[] nrTypes() { return new String[] { Lang.T("Adaptatif 0 ms", "Adaptive 0 ms"), Lang.T("IA 20 ms", "AI 20 ms"), "Wiener 21 ms", "MMSE 21 ms" }; }
    static final String[] DNF_TYPES = { "Auto", "SDRLink", "NLMS", "Spectral 43 ms" };

    String serverFilterLabel(boolean dnf) {
        if (!net.isConnected()) return (dnf ? Lang.T("Notch automatique (ANotch)", "Automatic notch (ANotch)") : Lang.T("Réducteur de bruit (NR)", "Noise reduction (NR)")) + " : —";
        if (dnf) return Lang.T("Notch automatique (ANotch) : ", "Automatic notch (ANotch): ") + (net.on("anotch") ? DNF_TYPES[Math.max(0, Math.min(3, (int) net.get("dnfType", 0)))] + " " + (int) net.get("dnfLvl", 5) : "OFF");
        int t = (int) net.get("nrType", 0); int lv = t == 0 ? 1 + (int) Math.round(net.get("nrAmt", 0.5) * 9) : (int) net.get("nrLvl", 5);
        return Lang.T("Réducteur de bruit (NR) : ", "Noise reduction (NR): ") + (net.on("nr") ? nrTypes()[Math.max(0, Math.min(3, t))] + " " + lv : "OFF");
    }

    void serverFilterDialog(final boolean dnf) {
        if (!net.isConnected()) { Ui.toast(this, Lang.T("Pas de liaison avec ColibrinanoLink", "No link with ColibrinanoLink")); return; }
        LinearLayout col = Ui.column(this); final List<Runnable> upd = new ArrayList<>();
        LinearLayout r = Ui.row(this); col.addView(r);
        toggle(r, upd, dnf ? Lang.T("Notch automatique", "Automatic notch") : Lang.T("Réducteur de bruit", "Noise reduction"), dnf ? "anotch" : "nr");
        if (dnf) {
            head(col, Lang.T("Type", "Type"));
            choices(col, upd, DNF_TYPES, new double[] { 0, 1, 2, 3 }, g("dnfType", 0), s("dnfType"));
            slider(col, upd, Lang.T("Niveau", "Level"), 1, 10, 1, g("dnfLvl", 5), s("dnfLvl"), v -> dec(v, 0) + " / 10");
            col.addView(Ui.small(this, Lang.T("Repère les sifflements fixes (porteuses) et les atténue automatiquement. C'est le notch automatique de ColibrinanoLink sur le PC : le réglage s'entend aussi sur le PC.", "Finds steady whistles (carriers) and attenuates them automatically. This is the ColibrinanoLink automatic notch on the PC: the setting is heard on the PC too.")));
        } else {
            head(col, Lang.T("Type (délai ajouté)", "Type (added delay)"));
            choices(col, upd, nrTypes(), new double[] { 0, 1, 2, 3 }, g("nrType", 0), s("nrType"));
            slider(col, upd, Lang.T("Niveau", "Level"), 1, 10, 1,
                () -> net.get("nrType", 0) == 0 ? 1 + Math.round(net.get("nrAmt", 0.5) * 9) : net.get("nrLvl", 5),
                v -> { if (net.get("nrType", 0) == 0) net.set("nrAmt", (v - 1) / 9.0); else net.set("nrLvl", v); }, v -> dec(v, 0) + " / 10");
            col.addView(Ui.small(this, Lang.T("Atténue le souffle de fond. C'est le réducteur de bruit de ColibrinanoLink sur le PC : le réglage s'entend aussi sur le PC.", "Reduces the background hiss. This is the ColibrinanoLink noise reduction on the PC: the setting is heard on the PC too.")));
        }
        final Dialog d = Ui.window(this, dnf ? Lang.T("Notch automatique", "Automatic notch") : Lang.T("Réducteur de bruit", "Noise reduction"), Ui.scroll(this, col), false);
        for (Runnable x : upd) x.run();
        final Runnable prev = setRefresh; setRefresh = () -> { for (Runnable x : upd) x.run(); if (prev != null) prev.run(); };
        d.setOnDismissListener(x -> setRefresh = prev);
        d.show();
    }

    // ---------- fichiers (export / import des réglages) ----------
    interface FileCb { void done(android.net.Uri uri); }
    FileCb fileCb;

    void pickFile(boolean create, String name, FileCb cb) {
        fileCb = cb;
        Intent i = new Intent(create ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(create ? "text/plain" : "*/*");
        if (name != null) i.putExtra(Intent.EXTRA_TITLE, name);
        try { startActivityForResult(i, 77); } catch (Exception e) { Ui.toast(this, Lang.T("Aucune application pour choisir un fichier", "No app to choose a file")); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 77 && res == RESULT_OK && data != null && data.getData() != null && fileCb != null) { FileCb c = fileCb; fileCb = null; c.done(data.getData()); }
    }

    // ---------- bague JX-11 : balayages = pas de la réglette, touches volume = listes des modes et des largeurs ----------
    float ringY0; int ringDir; long ringT;

    static boolean isRing(android.view.InputEvent e) { android.view.InputDevice d = e.getDevice(); return d != null && d.getName() != null && d.getName().startsWith("JX-11"); }

    static boolean ringPresent() {
        for (int id : android.view.InputDevice.getDeviceIds()) { android.view.InputDevice d = android.view.InputDevice.getDevice(id); if (d != null && d.getName() != null && d.getName().startsWith("JX-11")) return true; }
        return false;
    }

    boolean isRingTouch(android.view.MotionEvent ev) {   // gestes de la bague : touchers « virtuels » (identité -1) toujours à la même abscisse
        if (isRing(ev)) return true;
        if (ev.getDeviceId() != -1) return false;
        float cx = 500f * getResources().getDisplayMetrics().widthPixels / 1001f;
        return Math.abs(ev.getX() - cx) < 0.05f;
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (isRingTouch(ev)) {
            int a = ev.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) ringY0 = ev.getY();
            else if (a == android.view.MotionEvent.ACTION_UP && !locked) {
                float dy = ev.getY() - ringY0;
                if (bar != null && Math.abs(dy) >= Ui.dp(this, 30)) {
                    int dir = dy < 0 ? 1 : -1; long now = android.os.SystemClock.uptimeMillis();
                    if (bar.flinging() && bar.flingDir() != dir) { bar.stopFling(); ringT = 0; ringDir = 0; return true; }
                    if (bar.flinging() || (dir == ringDir && now - ringT < st.ringMs)) bar.kick(dir, st.ringSpeed); else tuneSteps(dir, 1000);
                    ringDir = dir; ringT = now;
                }
            }
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent ev) {
        if ((isRing(ev) && ev.getKeyCode() != android.view.KeyEvent.KEYCODE_HOME) || (ev.getDeviceId() == -1 && ringPresent() && (ev.getKeyCode() == android.view.KeyEvent.KEYCODE_VOLUME_UP || ev.getKeyCode() == android.view.KeyEvent.KEYCODE_VOLUME_DOWN))) {
            if (ev.getAction() == android.view.KeyEvent.ACTION_DOWN && ev.getRepeatCount() == 0 && !locked && net.isConnected()) {
                if (ev.getKeyCode() == android.view.KeyEvent.KEYCODE_VOLUME_UP) chooseMode();
                else if (ev.getKeyCode() == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) chooseBandwidth();
            }
            return true;
        }
        return super.dispatchKeyEvent(ev);
    }

    // ---------- mises à jour (GitHub) ----------
    void checkUpdate(final boolean manual) {
        if (manual) status(Lang.T("Recherche d'une mise à jour…", "Checking for an update…"));
        new Thread(() -> {
            String tag = null;
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://api.github.com/repos/F5pbgLudovic/PhoneColibrinanoLink/releases/latest").openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000); c.setRequestProperty("Accept", "application/vnd.github+json");
                try (java.io.InputStream in = c.getInputStream()) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n);
                    tag = new org.json.JSONObject(o.toString("UTF-8")).optString("tag_name", null); }
            } catch (Exception e) { }
            final String t = tag;
            ui.post(() -> {
                if (isFinishing()) return;
                if (t == null) { if (manual) status(Lang.T("Mise à jour : GitHub injoignable", "Update: GitHub unreachable")); return; }
                String last = t.startsWith("v") ? t.substring(1) : t;
                if (verVal(last) <= verVal(version())) { if (manual) { status(Lang.F("PhoneColibrinanoLink est à jour ({0})", "PhoneColibrinanoLink is up to date ({0})", version())); Ui.toast(this, Lang.F("À jour (version {0})", "Up to date (version {0})", version())); } return; }
                Ui.confirm(this, Lang.T("Mise à jour", "Update"), Lang.F("La version {0} est disponible (installée : {1}). Ouvrir la page de téléchargement ?", "Version {0} is available (installed: {1}). Open the download page?", last, version()), Lang.T("Ouvrir", "Open"), Lang.T("Plus tard", "Later"),
                    () -> { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/F5pbgLudovic/PhoneColibrinanoLink/releases/latest"))); } catch (Exception e) { } });
            });
        }).start();
    }

    static double verVal(String v) { try { String[] p = v.replaceAll("[^0-9.]", "").split("\\."); return Integer.parseInt(p[0]) * 1000.0 + (p.length > 1 ? Integer.parseInt(p[1]) : 0); } catch (Exception e) { return 0; } }

    // ------------------------------------------------------------------ décodeurs numériques (repris de PhoneSDRLink)
    // Le son reçu de ColibrinanoLink (après le niveau automatique) est ramené à la cadence du décodeur (12 kHz pour FT8 / FT4 / WSPR / JT9 / JS8,
    // 8 kHz pour les autres) puis donné au moteur, comme le son de la page WebSDR dans PhoneSDRLink.

    static final int DEC_FT8 = 1, DEC_RADE = 2, DEC_FT4 = 3, DEC_CW = 4, DEC_RTTY = 5, DEC_PSK = 6, DEC_SSTV = 7, DEC_WSPR = 8, DEC_JT9 = 9, DEC_RADE2 = 10, DEC_JS8 = 11, DEC_FT2 = 12, DEC_OLIVIA = 13, DEC_CONTESTIA = 14, DEC_HELL = 15, DEC_WEFAX = 16;
    static boolean isRade(int m) { return m == DEC_RADE || m == DEC_RADE2; }
    int decMode;
    boolean radeVoice;
    Ft8Engine ft8; WsprEngine wspr; Jt9Engine jt9; Js8Engine js8; RadeEngine rade; TextEngine txt;
    static final class DecLine { String text, slot; int col; DecLine(String t, int c) { text = t; col = c; int k = t.indexOf(" "); slot = c != 0 && k > 0 ? t.substring(0, k) : null; } }
    final java.util.ArrayList<DecLine> decLines = new java.util.ArrayList<DecLine>();
    boolean decNewLine = true;
    String decStatus = "";
    TextView decView, decState, decOverlayView;
    android.widget.ScrollView decScroll;
    boolean decTest;   // essai avec fichier son : le son reçu n'est pas donné au décodeur

    static String decName(int m) { return m == DEC_FT8 ? "FT8" : m == DEC_FT4 ? "FT4" : m == DEC_FT2 ? "FT2" : m == DEC_CW ? "CW" : m == DEC_RTTY ? "RTTY" : m == DEC_PSK ? "PSK31" : m == DEC_SSTV ? "SSTV" : m == DEC_WSPR ? "WSPR" : m == DEC_JT9 ? "JT9" : m == DEC_JS8 ? "JS8" : m == DEC_RADE ? "RADE V1" : m == DEC_RADE2 ? "RADE V2" : m == DEC_OLIVIA ? "Olivia" : m == DEC_CONTESTIA ? "Contestia" : m == DEC_HELL ? "Hell" : m == DEC_WEFAX ? "WEFAX" : ""; }
    static boolean isImageDec(int m) { return m == DEC_SSTV || m == DEC_HELL || m == DEC_WEFAX; }
    static int decRate(int m) { return (m == DEC_FT8 || m == DEC_FT4 || m == DEC_FT2 || m == DEC_WSPR || m == DEC_JT9 || m == DEC_JS8) ? Ft8Engine.RATE : 8000; }

    String hiSrc = null;
    String[] hiPats = new String[0];
    void hiParse() {
        String src = st.decHi == null ? "" : st.decHi;
        if (src.equals(hiSrc)) return;
        hiSrc = src;
        java.util.ArrayList<String> l = new java.util.ArrayList<String>();
        for (String p : src.split("[,;\\n]")) { p = p.trim().toLowerCase(java.util.Locale.ROOT); if (p.length() > 0) l.add(p); }
        hiPats = l.toArray(new String[0]);
    }
    void hilite(android.text.SpannableStringBuilder sb, int start, String text) {
        hiParse();
        if (hiPats.length == 0) return;
        String low = text.toLowerCase(java.util.Locale.ROOT);
        if (low.length() != text.length()) return;
        for (String p : hiPats) {
            for (int k = low.indexOf(p); k >= 0; k = low.indexOf(p, k + p.length())) {
                sb.setSpan(new android.text.style.BackgroundColorSpan(0xFF00E676), start + k, start + k + p.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF000000), start + k, start + k + p.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), start + k, start + k + p.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    android.text.SpannableStringBuilder decSpan(int last) {
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        for (int i = Math.max(0, decLines.size() - last); i < decLines.size(); i++) {
            DecLine l = decLines.get(i);
            int s = sb.length();
            sb.append(l.text);
            sb.setSpan(new android.text.style.ForegroundColorSpan(l.col == 1 ? Ui.ft8A() : l.col == 2 ? Ui.ft8B() : Ui.fg()), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            hilite(sb, s, l.text);
            if (i < decLines.size() - 1) sb.append('\n');
        }
        return sb;
    }

    android.text.SpannableStringBuilder decOverlaySpan() {
        int end = decLines.size(), start = Math.max(0, end - 6);
        String slot = end > 0 ? decLines.get(end - 1).slot : null;
        if (slot != null) {
            start = end;
            while (start > 0 && slot.equals(decLines.get(start - 1).slot)) start--;
            int lh = Math.max(1, decOverlayView.getLineHeight());
            int room = frame != null && frame.getHeight() > 0 ? (frame.getHeight() / 2) / lh : 6;
            if (end - start > room) start = end - Math.max(1, room);
        }
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        for (int i = start; i < end; i++) {
            DecLine l = decLines.get(i);
            int s = sb.length();
            sb.append(l.text);
            sb.setSpan(new android.text.style.ForegroundColorSpan(l.col == 1 ? Ui.ft8A() : l.col == 2 ? Ui.ft8B() : Ui.fg()), s, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            hilite(sb, s, l.text);
            if (i < end - 1) sb.append('\n');
        }
        return sb;
    }

    boolean decRefreshPending;
    final Runnable decRefreshRun = () -> { decRefreshPending = false; decRefreshNow(); };
    void decRefresh() { if (decRefreshPending) return; decRefreshPending = true; ui.postDelayed(decRefreshRun, 150); }

    void decRefreshNow() {
        if (decView != null) {
            decView.setText(decSpan(200));
            if (decScroll != null) decScroll.post(() -> { if (decScroll != null) decScroll.fullScroll(View.FOCUS_DOWN); });
        }
        if (decOverlayView != null) {
            boolean show = decMode != 0 && !isRade(decMode) && !isImageDec(decMode) && st.decOverlay && !decLines.isEmpty();
            decOverlayView.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) decOverlayView.setText(decOverlaySpan());
        }
        if (isImageDec(decMode) || (sstvOverlay != null && sstvOverlay.getVisibility() == View.VISIBLE)) sstvShow();
    }

    void decAddLine(String text, int col) {
        decLines.add(new DecLine(text, col));
        while (decLines.size() > 200) decLines.remove(0);
        decNewLine = true;
    }

    void decAppendText(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n') { decNewLine = true; continue; }
            if (decNewLine || decLines.isEmpty() || decLines.get(decLines.size() - 1).text.length() >= 70) {
                if (ch == ' ') { decNewLine = true; continue; }
                decAddLine(RadeEngine.clock(System.currentTimeMillis()) + "  ", 0);
                decNewLine = false;
            }
            decLines.get(decLines.size() - 1).text += ch;
        }
        decRefresh();
    }

    void applyCwSettings() {
        if (!(txt instanceof CwEngine)) return;
        final CwEngine c = (CwEngine) txt;
        c.autoTone = st.cwAutoTone; c.manualTone = st.cwTone; c.bandwidth = st.cwBw; c.autoSpeed = st.cwAutoSpeed; c.manualWpm = st.cwWpm; c.threshold = st.cwThr;
        c.charGap = st.cwChar / 10.0; c.wordGap = st.cwWord / 10.0; c.squelch = st.cwSq; c.autoBw = st.cwAutoBw; c.afc = st.cwAfc; c.agc = st.cwAgc;
        if (!c.autoSpeed) c.post(c::setManualSpeed);
    }

    void applyRttySettings() {
        if (!(txt instanceof RttyEngine)) return;
        final RttyEngine r = (RttyEngine) txt;
        double baud = st.rttyBaud / 100.0;
        boolean redo = r.baudSetting != baud || r.shiftSetting != st.rttyShift || r.polSetting != st.rttyPol || r.freqSetting != st.rttyFreq || r.afc != st.rttyAfc;
        r.baudSetting = baud; r.shiftSetting = st.rttyShift; r.polSetting = st.rttyPol; r.freqSetting = st.rttyFreq; r.afc = st.rttyAfc; r.uos = st.rttyUos; r.squelch = st.rttySq;
        if (redo) r.post(r::settingsChanged);
    }

    void applyDecSettings() { applyCwSettings(); applyRttySettings(); applyPskSettings(); applySstvSettings(); applyOliviaSettings(); applyHellSettings(); applyFaxSettings(); }

    void applyFaxSettings() {
        if (!(txt instanceof WefaxEngine)) return;
        WefaxEngine e = (WefaxEngine) txt;
        e.lpmIdx = st.faxLpm; e.invert = st.faxInv; e.tol = st.faxTol; e.tone = st.faxTone; e.align = st.faxAlign;
    }

    void faxCmd(int c) { if (txt instanceof WefaxEngine) ((WefaxEngine) txt).cmd = c; }

    boolean sstvQuiet;
    final WefaxEngine.Out faxOut = new WefaxEngine.Out() {
        public void begin(final int w, final int hh, final int[] px, final boolean fresh) { ui.post(() -> { if (txt instanceof WefaxEngine) { sstvQuiet = !fresh; sstvBegin("WEFAX", w, hh, px); sstvQuiet = false; } }); }
        public void rows(int done) { sstvRows = done; if (sstvPending) return; sstvPending = true; ui.postDelayed(() -> { sstvPending = false; sstvUpdate(); }, 300); }
        public void end(final boolean complete, final int rows) { ui.post(() -> sstvEnd(complete, rows)); }
    };

    void applyJs8Settings() { if (decMode == DEC_JS8) decoderStart(DEC_JS8); }
    void applySstvSettings() { if (txt instanceof SstvEngine) ((SstvEngine) txt).setLevels(st.sstvSens, st.sstvLoss); }

    void applyOliviaSettings() {
        if (!(txt instanceof OliviaEngine)) return;
        final OliviaEngine o = (OliviaEngine) txt;
        int t = o.contestia ? st.conTones : st.oliTones, b = o.contestia ? st.conBw : st.oliBw, f = st.oliAuto ? 0 : st.oliFreq;
        boolean redo = o.tones != t || o.bw != b || o.margin != st.oliMargin || o.integ != st.oliInteg || o.thr10 != st.oliThr || o.reverse != st.oliRev || (o.centerSetting != f && f == 0 && o.centerSetting > 0);
        o.tones = t; o.bw = b; o.margin = st.oliMargin; o.integ = st.oliInteg; o.thr10 = st.oliThr; o.reverse = st.oliRev; o.centerSetting = f;
        if (redo) o.post(o::settingsChanged);
    }

    void applyHellSettings() {
        if (!(txt instanceof HellEngine)) return;
        final HellEngine e = (HellEngine) txt;
        boolean redo = e.variant != st.hellVar;
        e.variant = st.hellVar; e.centerSetting = st.hellAuto ? 0 : st.hellFreq; e.sq = st.hellSq; e.invert = st.hellInv;
        if (redo) e.post(e::settingsChanged);
    }

    void hellClear() { if (txt instanceof HellEngine) ((HellEngine) txt).clearReq++; }

    void hellSave() {
        if (sstvBmp == null || !(txt instanceof HellEngine)) { Ui.toast(this, Lang.T("Rien à enregistrer", "Nothing to save")); return; }
        final android.graphics.Bitmap b = sstvBmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
        new Thread(() -> { final String res = saveSstv(b, "Hell", true); ui.post(() -> Ui.toast(this, res == null ? Lang.T("Enregistrement impossible", "Could not save") : Lang.T("Image enregistrée : ", "Picture saved: ") + res)); }).start();
    }

    final HellEngine.Display hellDisplay = new HellEngine.Display() {
        public void begin(final int w, final int hh, final int[] px) { ui.post(() -> { if (txt instanceof HellEngine) sstvBegin("Hell", w, hh, px); }); }
        public void changed() { if (sstvPending) return; sstvPending = true; ui.postDelayed(() -> { sstvPending = false; sstvUpdate(); }, 120); }
    };

    void applyPskSettings() {
        if (!(txt instanceof PskEngine)) return;
        final PskEngine p = (PskEngine) txt;
        p.autoFreq = st.pskAuto; p.manualFreq = st.pskFreq; p.afc = st.pskAfc; p.baud = st.pskBaud; p.squelch = st.pskSq;
        p.post(p::settingsChanged);
    }

    android.widget.ImageView sstvOverlay, sstvDlgImg;
    boolean sstvBig;
    android.graphics.Bitmap sstvBmp;
    int[] sstvPx;
    int sstvW, sstvH, sstvShown;
    volatile int sstvRows;
    String sstvName = "", sstvSaved = "";
    boolean sstvPending;

    final SstvEngine.Images sstvImages = new SstvEngine.Images() {
        public void begin(final String name, final int w, final int hh, final int[] px) { ui.post(() -> { if (txt instanceof SstvEngine) sstvBegin(name, w, hh, px); }); }
        public void rows(int done) { sstvRows = done; if (sstvPending) return; sstvPending = true; ui.postDelayed(() -> { sstvPending = false; sstvUpdate(); }, 200); }
        public void end(final boolean complete, final int rows) { ui.post(() -> sstvEnd(complete, rows)); }
    };

    void sstvBegin(String name, int w, int hh, int[] px) {
        sstvName = name; sstvPx = px; sstvW = w; sstvH = hh; sstvShown = 0;
        if (!sstvQuiet) sstvRows = 0;
        sstvBmp = android.graphics.Bitmap.createBitmap(w, hh, android.graphics.Bitmap.Config.ARGB_8888);
        sstvBmp.eraseColor(0xFF202020);
        if (!(txt instanceof HellEngine) && !sstvQuiet) { decAddLine(RadeEngine.clock(System.currentTimeMillis()) + "  " + name + " (" + w + "×" + hh + ")", 0); decRefresh(); }
        sstvShow();
    }

    void sstvUpdate() {
        if (sstvBmp == null || sstvPx == null) return;
        if (txt instanceof HellEngine) { sstvBmp.setPixels(sstvPx, 0, sstvW, 0, 0, sstvW, sstvH); sstvShow(); return; }
        int done = Math.min(sstvRows, sstvH);
        if (done > sstvShown) { sstvBmp.setPixels(sstvPx, sstvShown * sstvW, sstvW, 0, sstvShown, sstvW, done - sstvShown); sstvShown = done; }
        sstvShow();
    }

    void sstvShow() {
        if (sstvDlgImg != null && sstvBmp != null) sstvDlgImg.setImageBitmap(sstvBmp);
        if (sstvOverlay == null) return;
        boolean show = isImageDec(decMode) && st.decOverlay && sstvBmp != null;
        sstvOverlay.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        int fw = frame != null ? frame.getWidth() : 0, fh = frame != null ? frame.getHeight() : 0;
        if (fw <= 0 || fh <= 0) { fw = getResources().getDisplayMetrics().widthPixels; fh = getResources().getDisplayMetrics().heightPixels / 2; }
        float k = decMode == DEC_HELL ? Math.min((fw * 0.92f) / sstvW, (fh * 0.40f) / sstvH) : Math.min((fw * 0.42f) / sstvW, (fh * 0.42f) / sstvH);
        if (sstvBig) k = Math.min(k * 2, Math.min((fw * 0.98f) / sstvW, (fh * 0.98f) / sstvH));
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) sstvOverlay.getLayoutParams();
        if (p != null) { int nw = Math.max(1, (int) (sstvW * k)), nh = Math.max(1, (int) (sstvH * k)); if (p.width != nw || p.height != nh) { p.width = nw; p.height = nh; sstvOverlay.setLayoutParams(p); } }
        sstvOverlay.setImageBitmap(sstvBmp);
    }

    void sstvEnd(boolean complete, int rows) {
        sstvRows = rows;
        sstvUpdate();
        if (sstvBmp == null) return;
        if (sstvName.equals("WEFAX") && rows >= 16 && rows < sstvH) { sstvBmp = android.graphics.Bitmap.createBitmap(sstvBmp, 0, 0, sstvW, rows); sstvH = rows; sstvShow(); }
        if (!st.sstvSave || rows < 16) {
            decAddLine(RadeEngine.clock(System.currentTimeMillis()) + "  " + (complete ? Lang.T("image terminée", "image complete") : Lang.T("signal perdu", "signal lost")) + (rows < 16 ? " — " + Lang.T("trop courte, non enregistrée", "too short, not saved") : ""), 0);
            decRefresh();
            return;
        }
        final android.graphics.Bitmap b = rows < sstvH ? android.graphics.Bitmap.createBitmap(sstvBmp, 0, 0, sstvW, rows) : sstvBmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
        final String nm = sstvName; final boolean comp = complete;
        new Thread(() -> {
            final String res = saveSstv(b, nm, comp);
            ui.post(() -> {
                sstvSaved = res == null ? "" : res;
                decAddLine(RadeEngine.clock(System.currentTimeMillis()) + "  " + (res == null ? Lang.T("enregistrement impossible", "could not save") : Lang.T("image enregistrée : ", "image saved: ") + res), 0);
                decRefresh();
                if (res != null) Ui.toast(this, Lang.T("Image SSTV enregistrée : ", "SSTV image saved: ") + res);
            });
        }).start();
    }

    /** Image en PNG dans Images/PhoneColibrinanoLink (galerie) ; rend le nom du fichier, ou null. */
    String saveSstv(android.graphics.Bitmap b, String mode, boolean complete) {
        String fn = (mode.startsWith("Hell") || mode.startsWith("WEFAX") ? "" : "SSTV_") + mode.replace(" ", "") + "_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + (complete ? "" : "_partiel") + ".png";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fn);
                cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PhoneColibrinanoLink");
                android.net.Uri u = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                if (u == null) return null;
                try (java.io.OutputStream os = getContentResolver().openOutputStream(u)) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os); }
            } else {
                File d = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "SSTV"); d.mkdirs();
                try (java.io.FileOutputStream os = new java.io.FileOutputStream(new File(d, fn))) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, os); }
            }
            return fn;
        } catch (Exception e) { return null; }
    }

    void openSstvFolder() {
        try {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3APictures%2FPhoneColibrinanoLink"), "vnd.android.document/directory");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); return;
            } catch (Exception e) { }
            Intent g = new Intent(Intent.ACTION_VIEW, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI); g.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(g);
        } catch (Exception e) { Ui.toast(this, Lang.T("Aucune application pour ouvrir le dossier : cherchez Images › PhoneColibrinanoLink", "No application can open the folder: look in Pictures › PhoneColibrinanoLink")); }
    }

    /** Essai par adb : am start … --es decwav ft8:/sdcard/x.wav (WAV mono 16 bits à la cadence du décodeur), joué en temps réel. */
    void decWavTest(final String spec) {
        final int mode = spec.startsWith("ft8:") ? DEC_FT8 : spec.startsWith("ft4:") ? DEC_FT4 : spec.startsWith("cw:") ? DEC_CW : spec.startsWith("rtty:") ? DEC_RTTY : spec.startsWith("sstv:") ? DEC_SSTV
            : spec.startsWith("wspr:") ? DEC_WSPR : spec.startsWith("jt9:") ? DEC_JT9 : spec.startsWith("js8:") ? DEC_JS8 : spec.startsWith("oli:") ? DEC_OLIVIA : spec.startsWith("con:") ? DEC_CONTESTIA : spec.startsWith("hell:") ? DEC_HELL : spec.startsWith("fax:") ? DEC_WEFAX : DEC_PSK;
        final String path = spec.substring(spec.indexOf(':') + 1);
        ui.postDelayed(() -> {
            decoderStart(mode);
            decTest = true;
            new Thread(() -> {
                try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(path, "r")) {
                    f.seek(44);
                    int rate = decRate(mode), chunk = rate / 10 * 2; byte[] buf = new byte[chunk]; int r; long t0 = System.currentTimeMillis(), k = 0;
                    if (mode == DEC_FT8 || mode == DEC_FT4 || mode == DEC_WSPR || mode == DEC_JT9 || mode == DEC_JS8) {   // départ au début d'une tranche UTC
                        long per = mode == DEC_FT4 ? 7500 : mode == DEC_WSPR ? 120000 : mode == DEC_JT9 ? 60000 : 15000;
                        long now = System.currentTimeMillis(); Thread.sleep(((now / per + 1) * per - now)); t0 = System.currentTimeMillis();
                    }
                    while ((r = f.read(buf)) > 0 && decMode == mode) {
                        feedDecoder(buf.clone(), r);
                        k++; long w = t0 + k * 100 - System.currentTimeMillis(); if (w > 0) Thread.sleep(w);
                    }
                    android.util.Log.i("PhoneColibrinanoLink", "DECWAV fin");
                } catch (Throwable t) { android.util.Log.i("PhoneColibrinanoLink", "DECWAV erreur " + t); }
            }).start();
        }, 3000);
    }

    void decSetStatus(String s) { decStatus = s; if (decState != null) decState.setText(s); if (DlgDecoder.onState != null) DlgDecoder.onState.run(); }

    void placeDecOverlay() {
        if (decOverlayView == null || frame == null) return;
        if (decOverlayView.getParent() != null) ((ViewGroup) decOverlayView.getParent()).removeView(decOverlayView);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        int side = Ui.dp(this, 68), m = Ui.dp(this, 4);   // place laissée aux ronds + et −
        int zc = st.zoomPos & 3; boolean zb = zc < 2 && (st.zoomPos & 4) == 0, zh = zc < 2 && (st.zoomPos & 4) != 0;   // ronds en bas : colonne = place sur le côté, ligne = place au-dessus
        p.setMargins(zb && zc == 1 ? side : m, 0, zb && zc == 0 ? side : m, m + (zh ? Ui.dp(this, 66) : 0));
        frame.addView(decOverlayView, p);
        if (sstvOverlay != null) {
            if (sstvOverlay.getParent() != null) ((ViewGroup) sstvOverlay.getParent()).removeView(sstvOverlay);
            FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            q.setMargins(p.leftMargin, 0, p.rightMargin, p.bottomMargin);
            frame.addView(sstvOverlay, q);
            sstvShow();
        }
    }

    boolean radeAuto;

    void maybeStartAuto() {
        if (!st.freedvAuto || decMode != 0 || !Decoders.loaded) return;
        decoderStart(DEC_RADE);
        if (isRade(decMode)) radeAuto = true;
    }

    void applyFreedvAuto() {
        if (st.freedvAuto) maybeStartAuto();
        else if (radeAuto) { radeAuto = false; decoderStop(false); }
    }

    void decoderStopUser() { decoderStop(true); maybeStartAuto(); }

    /** « Changement auto fréquence Modes numériques » : mémoire de la liste du décodeur la plus proche de la fréquence, avec son mode. */
    void digAutoTune(int dec) {
        if (!st.digAuto || !net.isConnected()) return;
        double freq = net.get("rx", 0);
        Memory best = null;
        for (Memory m : DigitalFreqs.list(dec, st.iaruRegion)) if (best == null || Math.abs(m.hz - freq) < Math.abs(best.hz - freq)) best = m;
        if (best == null) return;
        String md = best.mode == null ? "" : best.mode;
        int cm = md.equals("LSB") ? 0 : md.equals("CW") ? 2 : md.startsWith("DATA") ? 3 : md.equals("AM") ? 4 : md.equals("FM") ? 6 : 1;
        net.set("mode", cm); net.set("rx", best.hz);
    }

    /** Son reçu (cadence du PC) → cadence du décodeur : filtre passe-bas puis interpolation linéaire, en 16 bits petit-boutiste. */
    final class DecResampler implements Net.Tap {
        final int out; double pos; float last, z1, z2; int inRate;
        double b0, b1, b2, a1, a2; double x1, x2, y1, y2, y1b, y2b, x1b, x2b;
        DecResampler(int out) { this.out = out; }
        public void onPcm(int rate, short[] pcm, int n) {
            if (decTest || n <= 0) return;
            if (rate != inRate) {   // passe-bas Butterworth ordre 4 (deux cellules) à 0,45 × la cadence de sortie
                inRate = rate; double fc = Math.min(0.45 * out, 0.45 * rate), w = Math.tan(Math.PI * fc / rate), q = Math.sqrt(2), nrm = 1 / (1 + w * q + w * w);
                b0 = w * w * nrm; b1 = 2 * b0; b2 = b0; a1 = 2 * (w * w - 1) * nrm; a2 = (1 - w * q + w * w) * nrm; x1 = x2 = y1 = y2 = x1b = x2b = y1b = y2b = 0; pos = 0;
            }
            float[] f = new float[n];
            for (int i = 0; i < n; i++) {
                double x = pcm[i], y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2; x2 = x1; x1 = x; y2 = y1; y1 = y;
                double z = b0 * y + b1 * x1b + b2 * x2b - a1 * y1b - a2 * y2b; x2b = x1b; x1b = y; y2b = y1b; y1b = z;
                f[i] = (float) z;
            }
            double stp = rate / (double) out; byte[] b = new byte[(int) (n / stp + 4) * 2]; int cnt = 0;
            while (pos < n) { int i = (int) pos; double fr = pos - i; double a = i == 0 ? last : f[i - 1], c = f[i]; int v = (int) Math.max(-32768, Math.min(32767, Math.round(a + (c - a) * fr)));
                b[2 * cnt] = (byte) v; b[2 * cnt + 1] = (byte) (v >> 8); cnt++; pos += stp; }
            pos -= n; last = f[n - 1];
            feedDecoder(b, cnt * 2);
        }
    }

    void feedDecoder(byte[] b, int len) {
        Ft8Engine a = ft8; WsprEngine w = wspr; Jt9Engine j = jt9; Js8Engine s8 = js8; RadeEngine r = rade; TextEngine t = txt;
        if (a != null) a.feed(b, len); else if (w != null) w.feed(b, len); else if (j != null) j.feed(b, len); else if (s8 != null) s8.feed(b, len); else if (r != null) r.feed(b, len); else if (t != null) t.feedBytes(b, len);
    }

    void decoderStart(int mode) {
        if (!Decoders.loaded) { Ui.toast(this, Lang.T("Décodeur indisponible sur ce téléphone", "Decoder not available on this phone")); return; }
        decoderStop(false);
        radeAuto = false; decTest = false;
        decLines.clear(); decNewLine = true; decRefresh();
        decSetStatus(Lang.T("Démarrage…", "Starting…"));
        if (isRade(mode)) {
            rade = new RadeEngine(mode == DEC_RADE2, new RadeEngine.Listener() {
                public void onStatus(String s) { decSetStatus(s); }
                public void onEvent(String line) { decAddLine(line, 0); decRefresh(); }
                public void onVoice(boolean on) { radeVoice = on; ui.post(MainActivity.this::applyVolume); }
                public void onPcm(short[] pcm, int n) {   // parole FreeDV décodée (16 kHz) : traduction
                    Translator tt = tr;
                    if (tt != null) { byte[] tb = new byte[n * 2]; for (int i = 0; i < n; i++) { tb[2 * i] = (byte) pcm[i]; tb[2 * i + 1] = (byte) (pcm[i] >> 8); } tt.feed(tb, tb.length); }
                }
            });
            if (!rade.start()) { rade = null; decSetStatus(Lang.T("FreeDV RADE demande un téléphone 64 bits", "FreeDV RADE needs a 64-bit phone")); return; }
            rade.setMuted(muted || callMute || focusMute);
        } else if (mode == DEC_WSPR || mode == DEC_JT9 || mode == DEC_JS8) {
            Ft8Engine.Listener sl = new Ft8Engine.Listener() {
                public void onLines(java.util.ArrayList<String> lines, int parity) { ui.post(() -> { for (String s : lines) decAddLine(s, parity == 0 ? 1 : 2); decRefresh(); }); }
                public void onStatus(String s) { ui.post(() -> decSetStatus(s)); }
            };
            SlotDecoder.dumpDir = getExternalFilesDir(null);
            if (mode == DEC_WSPR) { wspr = new WsprEngine(sl); wspr.start(); }
            else if (mode == DEC_JS8) {
                if (!Js8Text.jscLoaded()) { try (java.io.InputStream in = getAssets().open("js8jsc.bin")) { Js8Text.loadJsc(in); } catch (Exception e) { DiagLog.add("JS8 dictionnaire : " + e); } }
                js8 = new Js8Engine(st.js8Speed, sl); js8.start();
            } else { jt9 = new Jt9Engine(sl); jt9.start(); }
        } else if (mode == DEC_FT8 || mode == DEC_FT4 || mode == DEC_FT2) {
            ft8 = new Ft8Engine(mode == DEC_FT2 ? 2 : mode == DEC_FT4 ? 1 : 0, new Ft8Engine.Listener() {
                public void onLines(java.util.ArrayList<String> lines, int parity) { ui.post(() -> { for (String s : lines) decAddLine(s, parity == 0 ? 1 : 2); decRefresh(); }); }
                public void onStatus(String s) { ui.post(() -> decSetStatus(s)); }
            });
            ft8.start();
        } else {
            TextEngine.Listener l = new TextEngine.Listener() {
                public void onText(final String s) { ui.post(() -> { if (txt != null) decAppendText(s); }); }
                public void onStatus(final String s) { ui.post(() -> { if (txt != null) decSetStatus(s); }); }
            };
            txt = mode == DEC_CW ? new CwEngine(l) : mode == DEC_PSK ? new PskEngine(l) : mode == DEC_SSTV ? new SstvEngine(l, sstvImages) : mode == DEC_OLIVIA || mode == DEC_CONTESTIA ? new OliviaEngine(l, mode == DEC_CONTESTIA) : mode == DEC_HELL ? new HellEngine(l, hellDisplay) : mode == DEC_WEFAX ? new WefaxEngine(l, faxOut) : new RttyEngine(l);
            applyDecSettings();
        }
        decMode = mode;
        net.decTap = new DecResampler(decRate(mode));
        decSetStatus(isRade(mode) ? "RADE : " + Lang.T("recherche du signal…", "searching for the signal…") : decName(mode) + " : " + Lang.T("en écoute", "listening"));
        if (DlgDecoder.onState != null) DlgDecoder.onState.run();
        if (tvFreq != null) tvFreq.postInvalidate();
        sstvShow();
        applyVolume();
    }

    void decoderStop(boolean message) {
        boolean was = decMode != 0;
        decMode = 0;
        net.decTap = null;
        if (ft8 != null) { ft8.stop(); ft8 = null; }
        if (wspr != null) { wspr.stop(); wspr = null; }
        if (jt9 != null) { jt9.stop(); jt9 = null; }
        if (js8 != null) { js8.stop(); js8 = null; }
        if (rade != null) { rade.stop(); rade = null; }
        radeVoice = false; radeAuto = false; decTest = false;
        if (txt instanceof SstvEngine && ((SstvEngine) txt).img != null) sstvEnd(false, sstvRows);
        if (txt != null) { txt.shutdown(); txt = null; }
        applyVolume();
        if (was && message) decSetStatus(Lang.T("Décodeur arrêté", "Decoder stopped"));
        if (decOverlayView != null) decOverlayView.setVisibility(View.GONE);
        sstvShow();
        if (DlgDecoder.onState != null) DlgDecoder.onState.run();
        if (tvFreq != null) tvFreq.postInvalidate();
    }

    void buildDecViews() {
        decOverlayView = new TextView(this);
        decOverlayView.setTypeface(Typeface.MONOSPACE); decOverlayView.setTextSize(10); decOverlayView.setBackgroundColor(0xB0000000);
        decOverlayView.setPadding(Ui.dp(this, 4), Ui.dp(this, 2), Ui.dp(this, 4), Ui.dp(this, 2)); decOverlayView.setVisibility(View.GONE);
        decOverlayView.setOnClickListener(v -> { if (!blocked()) DlgDecoder.show(this); });
        sstvOverlay = new android.widget.ImageView(this);
        sstvOverlay.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER); sstvOverlay.setBackgroundColor(0xB0000000); sstvOverlay.setVisibility(View.GONE);
        sstvOverlay.setOnClickListener(v -> { if (!blocked()) DlgDecoder.show(this); });
        sstvOverlay.setOnLongClickListener(v -> { sstvBig = !sstvBig; sstvShow(); return true; });
        placeDecOverlay();
    }

    // ------------------------------------------------------------------ événements de la liaison (autres fils)
    @Override public void onState(String text, boolean connected) { ui.post(() -> { tvStatus.setText(text); tvStatus.setTextColor(connected ? Ui.sub() : 0xFFFF8A70); spec.invalidate(); updateButtons(); }); }
    @Override public void onVals() { }
    @Override public void onLine() { }
    @Override public void onMsg(String m) { ui.post(() -> Ui.toast(this, m)); }
}
