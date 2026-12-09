package fr.f5pbg.phonecolibrinanolink;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;

/**
 * Réglette d'accord (reprise de PhoneSDRLink) : glisser vers la droite = monter la fréquence, vers la gauche = la baisser.
 * Un pas tous les 14 dp ; plus on glisse vite, plus le pas est multiplié. Après un geste rapide, la réglette continue
 * sur sa lancée en ralentissant (effet de roue) ; un nouvel appui l'arrête.
 */
final class FreqBar extends View {
    interface Listener { void onSteps(int steps, double msPerStep); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp, pxPerStep;
    Listener listener;
    String hint = Lang.T("◀ glisser : − fréquence | + fréquence ▶", "◀ drag: − frequency | + frequency ▶");
    private float lastX, carry, shift;
    private long lastMove;
    private boolean down;
    Runnable onLong;            // appui de 2 secondes sans bouger (1.02 : place de la reglette, squelch)
    private boolean longDone;
    private float downX, downY;
    private final Runnable longRun = new Runnable() { public void run() { longDone = true; down = false; carry = 0; invalidate(); if (onLong != null) onLong.run(); } };

    private VelocityTracker vt;
    private float flingV; private long flingT;
    private final float flingMin, flingStop;
    private static final float FRICTION = 1.6f;

    FreqBar(Context c) {
        super(c); dp = c.getResources().getDisplayMetrics().density;
        pxPerStep = 14 * dp; flingMin = 900 * dp; flingStop = 40 * dp;
    }

    private final Runnable flingStep = new Runnable() {
        public void run() {
            if (flingV == 0) return;
            long now = SystemClock.uptimeMillis(); float dt = Math.min(0.05f, (now - flingT) / 1000f); flingT = now;
            float dx = flingV * dt; flingV *= (float) Math.exp(-FRICTION * dt);
            if (Math.abs(flingV) < flingStop) flingV = 0;
            move(dx, Math.abs(flingV) > 0 ? flingV : dx / Math.max(dt, 0.001f));
            invalidate();
            if (flingV != 0) postOnAnimation(this);
        }
    };

    void stopFling() { flingV = 0; removeCallbacks(flingStep); }
    boolean flinging() { return flingV != 0; }
    int flingDir() { return flingV > 0 ? 1 : flingV < 0 ? -1 : 0; }

    /** Bague JX-11 : chaque balayage rapproché lance ou accélère la roue (pct = vitesse en % de celle d'origine). */
    void kick(int dir, int pct) {
        boolean idle = flingV == 0; float f = pct / 100f;
        flingV = Math.max(-4500f * f * dp, Math.min(4500f * f * dp, flingV + dir * 500 * f * dp));
        if (Math.abs(flingV) < flingStop) flingV = 0;
        flingT = SystemClock.uptimeMillis();
        if (flingV != 0 && idle) postOnAnimation(flingStep);
    }

    @Override protected void onDetachedFromWindow() { stopFling(); super.onDetachedFromWindow(); }

    private void move(float dx, float v) {
        shift = (shift + dx) % (pxPerStep * 4); carry += dx;
        int n = (int) (carry / pxPerStep);
        if (n != 0) { carry -= n * pxPerStep; double ms = Math.abs(v) > 1 ? 1000.0 * pxPerStep / Math.abs(v) : 1000; if (listener != null) listener.onSteps(n, ms); }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                stopFling(); vt.clear(); vt.addMovement(e); getParent().requestDisallowInterceptTouchEvent(true);
                longDone = false; downX = e.getX(); downY = e.getY(); removeCallbacks(longRun); postDelayed(longRun, 2000);
                down = true; lastX = e.getX(); lastMove = e.getEventTime(); carry = 0; invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (longDone) return true;
                if (Math.abs(e.getX() - downX) > 12 * dp || Math.abs(e.getY() - downY) > 12 * dp) removeCallbacks(longRun);
                float dx = e.getX() - lastX; lastX = e.getX();
                shift = (shift + dx) % (pxPerStep * 4); carry += dx;
                int n = (int) (carry / pxPerStep);
                if (n != 0) {
                    carry -= n * pxPerStep; long now = e.getEventTime(); double ms = (now - lastMove) / (double) Math.abs(n); lastMove = now;
                    if (listener != null) listener.onSteps(n, ms);
                }
                invalidate();
                return true; }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                removeCallbacks(longRun);
                if (longDone) { longDone = false; if (vt != null) { vt.recycle(); vt = null; } return true; }
                down = false; float v = 0;
                if (e.getActionMasked() == MotionEvent.ACTION_UP) { vt.computeCurrentVelocity(1000); v = vt.getXVelocity(); if (e.getEventTime() - lastMove > 120) v = 0; }   // doigt immobile avant de lâcher : pas de lancée
                vt.recycle(); vt = null;
                if (Math.abs(v) >= flingMin) { flingV = Math.max(-9000f, Math.min(9000f, v)); flingT = SystemClock.uptimeMillis(); postOnAnimation(flingStep); }
                invalidate();
                return true; }
        }
        return super.onTouchEvent(e);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = 10 * dp;
        p.setStyle(Paint.Style.FILL); p.setColor(down ? Ui.accent() : Ui.barBg());
        r.set(0, 0, w, h); c.drawRoundRect(r, rad, rad, p);
        p.setColor(down ? 0xFF0B2A3A : Ui.barFgTicks()); p.setStrokeWidth(1.5f * dp);
        float step = pxPerStep * 4, top = h * 0.2f, bottom = h * 0.45f;
        for (float x = (shift % step) - step; x < w + step; x += step) {
            c.drawLine(x, top, x, bottom, p);
            for (int k = 1; k < 4; k++) c.drawLine(x + k * pxPerStep, top, x + k * pxPerStep, top + (bottom - top) * 0.5f, p);
        }
        p.setColor(down ? 0xFF05202D : Ui.barFgText()); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(13 * dp);
        c.drawText(hint, w / 2, h * 0.82f, p);
    }
}
