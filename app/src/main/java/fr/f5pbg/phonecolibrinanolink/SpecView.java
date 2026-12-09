package fr.f5pbg.phonecolibrinanolink;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * Spectre (en haut) et cascade (en bas), centrés sur la fréquence de réception.
 * Appui bref = accord sur la fréquence touchée (arrondie au pas, comme ColibrinanoLink) ; glisser = accord continu ; pincer = zoom.
 */
public class SpecView extends View {
    interface Host { void tuneTo(double hz, boolean snap); double span(); void setSpan(double s); }
    Host host;
    final Net net; final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final int[] pal = new int[256];
    Bitmap wfBmp; int[] wf; int wfW, wfH; double wfC, wfSpan; int lastSeq = -1;
    float noise = -120; boolean noiseInit;
    final ScaleGestureDetector scale;
    float downX, lastX; boolean dragged, scaling; double dragHz;

    public SpecView(Context c, Net net) {
        super(c); this.net = net; dp = c.getResources().getDisplayMetrics().density;
        int[][] st = { { 0, 0, 0, 0 }, { 60, 0, 0, 120 }, { 110, 0, 140, 220 }, { 160, 240, 230, 0 }, { 210, 255, 60, 0 }, { 255, 255, 255, 255 } };
        for (int i = 0; i < 256; i++) { int k = 0; while (k < st.length - 2 && i > st[k + 1][0]) k++; float t = (i - st[k][0]) / (float) Math.max(1, st[k + 1][0] - st[k][0]); t = Math.max(0, Math.min(1, t));
            pal[i] = Color.rgb((int) (st[k][1] + t * (st[k + 1][1] - st[k][1])), (int) (st[k][2] + t * (st[k + 1][2] - st[k][2])), (int) (st[k][3] + t * (st[k + 1][3] - st[k][3]))); }
        scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) { if (host != null) host.setSpan(host.span() / d.getScaleFactor()); return true; }
        });
    }

    static float dbOf(byte b) { int o = b & 255; return o == 0 ? -180f : o * 0.75f - 180f; }

    /** Largeur (en points) demandée au serveur : une valeur tous les 2 pixels. */
    int lineW() { return Math.max(64, Math.min(1024, getWidth() / 2)); }

    private void pushWaterfall(byte[] l, double c, double span) {
        int w = l.length, h = Math.max(8, (int) ((getHeight() - 26 * dp) * 0.58f / 2));
        if (wf == null || w != wfW || h != wfH || Math.abs(span - wfSpan) > 1e-6) { wfW = w; wfH = h; wf = new int[w * h]; wfBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); wfC = c; wfSpan = span; }
        int dx = (int) Math.round((c - wfC) / span * w);   // la fréquence a bougé : l'image suit
        if (dx != 0) { wfC += dx * span / w; int[] n = new int[w * h]; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int sx = x + dx; n[y * w + x] = sx >= 0 && sx < w ? wf[y * w + sx] : Color.BLACK; } wf = n; }
        System.arraycopy(wf, 0, wf, w, w * (h - 1));
        float lo = noise - 6, range = 60;
        for (int x = 0; x < w; x++) { float t = (dbOf(l[x]) - lo) / range; wf[x] = pal[(int) Math.max(0, Math.min(255, t * 255))]; }
        wfBmp.setPixels(wf, 0, w, 0, 0, w, h);
    }

    float sShown = -140; long tLast;
    static final double[] S_DBM = { -100, -97, -94, -91, -87, -84, -81, -78, -75, -73 };
    static double sOfDbm(double d) { if (d >= -73) return 9.0 + (d + 73.0) / 6.0; if (d <= S_DBM[0]) return 0; for (int i = 0; i < 9; i++) if (d <= S_DBM[i + 1]) return i + (d - S_DBM[i]) / (S_DBM[i + 1] - S_DBM[i]); return 9; }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), mH = (int) (26 * dp);
        c.drawColor(Color.rgb(0, 0, 14));
        drawMeter(c, w, mH);
        c.save(); c.translate(0, mH); drawBody(c, w, getHeight() - mH); c.restore();
        if (net.isConnected()) postInvalidateDelayed(40);
    }

    /** Bandeau du haut : S-mètre (même formule que ColibrinanoLink : niveau + étalonnage du serveur), émission, largeur affichée. */
    private void drawMeter(Canvas c, int w, int mH) {
        boolean on = net.isConnected();
        p.setStyle(Paint.Style.FILL); p.setColor(Color.rgb(16, 20, 28)); c.drawRect(0, 0, w, mH, p);
        long now = System.currentTimeMillis(); float dt = tLast == 0 ? 1 : (now - tLast) / 1000f; tLast = now;
        float raw = net.sMeter; if (raw > sShown || sShown < -139) sShown = raw; else sShown = Math.max(raw, sShown - 18f * dt);
        double dbm = sShown + net.get("sOff", 0) - net.get("s9", -60) - 73.0, sv = on ? sOfDbm(dbm) : 0;
        float bx = 6 * dp, by = 5 * dp, bw = w * 0.46f, bh = 9 * dp;
        double frac = Math.min(1.0, sv <= 9 ? sv / 9.0 * 0.6 : 0.6 + (sv - 9) * 6.0 / 60.0 * 0.4);
        p.setColor(Color.rgb(40, 46, 58)); c.drawRect(bx, by, bx + bw, by + bh, p);
        int seg = 30; for (int i = 0; i < seg; i++) { if ((i + 0.5) / seg > frac) break; p.setColor((i + 0.5) / seg <= 0.6 ? Color.rgb(60, 220, 90) : Color.rgb(240, 60, 50)); c.drawRect(bx + bw * i / seg, by, bx + bw * (i + 1) / seg - 1.5f * dp, by + bh, p); }
        p.setTextSize(8.5f * dp); p.setTextAlign(Paint.Align.CENTER); p.setColor(Color.rgb(150, 160, 175));
        String[] lab = { "1", "3", "5", "7", "9", "+20", "+40", "+60" }; double[] pos = { 0.0667, 0.2, 0.333, 0.467, 0.6, 0.733, 0.867, 0.97 };
        for (int i = 0; i < lab.length; i++) c.drawText(lab[i], (float) (bx + bw * pos[i]), by + bh + 9 * dp, p);
        p.setTextAlign(Paint.Align.LEFT); p.setTextSize(13 * dp); p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); p.setColor(Color.rgb(255, 170, 0));
        String st = !on ? "" : sv <= 9 ? String.format("S%.0f", Math.max(0, Math.floor(sv))) : String.format("S9 +%.0f dB", (sv - 9) * 6.0);
        c.drawText(st, bx + bw + 8 * dp, 17 * dp, p);
        p.setTextAlign(Paint.Align.RIGHT);
        if (net.on("tx")) { p.setColor(Color.rgb(255, 60, 60)); c.drawText("TX", w - 6 * dp, 17 * dp, p); }
        else { p.setTypeface(android.graphics.Typeface.DEFAULT); p.setTextSize(11 * dp); p.setColor(Color.rgb(150, 200, 255)); c.drawText(net.viewSpan >= 1000 ? String.format("%.0f kHz", net.viewSpan / 1000) : "", w - 6 * dp, 17 * dp, p); }
        p.setTypeface(android.graphics.Typeface.DEFAULT);
    }

    private void drawBody(Canvas c, int w, int h) {
        int specH = (int) (h * 0.42f), scaleH = (int) (16 * dp), wfTop = specH + scaleH;
        double span = net.viewSpan, c0 = net.viewC - span / 2; byte[] l = net.line;
        if (net.isConnected() && l.length > 8 && span > 0) {
            // niveau de bruit estimé (20 % des points les plus bas) : réglage automatique des couleurs et de l'échelle
            float[] v = new float[l.length]; for (int i = 0; i < l.length; i++) v[i] = dbOf(l[i]);
            float[] s = v.clone(); java.util.Arrays.sort(s); float nz = s[s.length / 5]; if (nz > -179) { if (!noiseInit) { noise = nz; noiseInit = true; } else noise = noise * 0.95f + nz * 0.05f; }
            if (net.lineSeq != lastSeq) { lastSeq = net.lineSeq; pushWaterfall(l, net.viewC, span); }
            float bottom = noise - 10, top = bottom + 75;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1); p.setColor(Color.rgb(60, 28, 40));
            for (int d = 0; d <= 70; d += 10) { float y = specH - (d + 5) / 75f * specH; c.drawLine(0, y, w, y, p); }
            // bande passante
            double[] pb = passband(); float xa = (float) ((pb[0] - c0) / span * w), xb = (float) ((pb[1] - c0) / span * w);
            p.setStyle(Paint.Style.FILL); p.setColor(Color.argb(70, 90, 160, 255)); c.drawRect(Math.max(0, xa), 0, Math.min(w, Math.max(xb, xa + 1)), specH, p); c.drawRect(Math.max(0, xa), wfTop, Math.min(w, Math.max(xb, xa + 1)), h, p);
            Path path = new Path(); path.moveTo(0, specH);
            for (int i = 0; i < v.length; i++) { float x = (i + 0.5f) * w / v.length, y = specH - Math.max(0, Math.min(1, (v[i] - bottom) / (top - bottom))) * specH; path.lineTo(x, y); }
            path.lineTo(w, specH); path.close();
            p.setColor(Color.rgb(20, 120, 60)); c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f * dp); p.setColor(Color.rgb(250, 220, 60)); c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            if (wfBmp != null) c.drawBitmap(wfBmp, null, new Rect(0, wfTop, w, h), null);
        } else {
            p.setColor(Color.GRAY); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(15 * dp);
            c.drawText(net.isConnected() ? Lang.T("Attente du spectre…", "Waiting for the spectrum…") : Lang.T("Pas de liaison", "No link"), w / 2f, specH / 2f, p);
        }
        // échelle de fréquence
        p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK); c.drawRect(0, specH, w, wfTop, p);
        if (span > 0) {
            double[] steps = { 100, 200, 500, 1000, 2000, 5000, 10000, 20000, 50000, 100000, 200000, 500000, 1000000 };
            double st = steps[steps.length - 1]; for (double s0 : steps) if (span / s0 < 6) { st = s0; break; }
            p.setColor(Color.WHITE); p.setTextSize(10.5f * dp); p.setTextAlign(Paint.Align.CENTER); p.setStrokeWidth(dp);
            for (double f = Math.ceil(c0 / st) * st; f < c0 + span; f += st) { float x = (float) ((f - c0) / span * w); c.drawLine(x, specH, x, specH + 4 * dp, p); c.drawText(st >= 1000 ? String.format("%.0f", f / 1000) : String.format("%.1f", f / 1000), x, specH + 14 * dp, p); }
        }
        // fréquence de réception
        p.setColor(Color.rgb(255, 60, 60)); p.setStrokeWidth(1.5f * dp); float xc = w / 2f; c.drawLine(xc, 0, xc, specH, p); c.drawLine(xc, wfTop, xc, h, p);
    }

    double[] passband() {
        int md = (int) net.get("mode", 1) % 100; double rx = net.get("rx", 0), lo = net.get("bwlo", 0), hi = net.get("bwhi", 2700), cw = net.get("cwPitch", 600);
        if (md == 1 || md == 2 || md == 3) { double c = md == 2 ? cw : 0; return new double[] { rx + lo - c, rx + hi - c }; }
        if (md == 0) return new double[] { rx - hi, rx - lo };
        return new double[] { rx - hi, rx + hi };
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scale.onTouchEvent(e);
        if (e.getPointerCount() > 1) { scaling = true; return true; }
        double span = net.viewSpan; int w = getWidth(); if (host == null || span <= 0 || w <= 0) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: downX = lastX = e.getX(); dragged = false; scaling = false; dragHz = net.get("rx", 0); return true;
            case MotionEvent.ACTION_MOVE:
                if (scaling) return true;
                if (Math.abs(e.getX() - downX) > 8 * dp) dragged = true;
                if (dragged) { dragHz -= (e.getX() - lastX) / w * span; lastX = e.getX(); host.tuneTo(dragHz, false); }
                return true;
            case MotionEvent.ACTION_UP:
                if (scaling) return true;
                if (!dragged) host.tuneTo(net.viewC - span / 2 + e.getX() / w * span, true);
                else host.tuneTo(dragHz, true);
                return true;
        }
        return true;
    }
}
