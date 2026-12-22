package fr.f5pbg.phonecolibrinanolink;

import android.app.Dialog;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.graphics.Color;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.OutputStream;

// Bouton SET (1.02, repris de PhoneSDRLink) : décodeurs, FreeDV auto, économie, affichage, notch automatique et réducteur de bruit
// (ceux de ColibrinanoLink), son du téléphone, casque, traduction, couleurs, langue, mises à jour, import / export, réinitialisation.
final class DlgSettings {
    static Dialog setDlg;   // fenêtre SET ouverte : elle reste dessous pendant import, export et réinitialisation, pour y revenir
    static void closeSet() { try { if (setDlg != null) setDlg.dismiss(); } catch (Exception e) { } setDlg = null; }

    static void show(final MainActivity a) {
        final Store st = a.st;
        LinearLayout col = Ui.column(a);
        final Dialog d = Ui.window(a, "SET", Ui.scroll(a, col), false);
        setDlg = d;

        TextView ver = Ui.label(a, "PhoneColibrinanoLink V" + a.versionName() + " @F5PBG 2026");
        ver.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        ver.setTextColor(0xFFFFEF00);   // jaune canari
        ver.setBackground(Ui.round(0xFF1B2128, 10, a));
        ver.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        col.addView(ver, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 0));
        Button decB = add(col, a, Lang.T("Décodeur FT8 / FT4 / WSPR / JT9 / CW / RTTY / PSK31 / SSTV / FreeDV…", "FT8 / FT4 / WSPR / JT9 / CW / RTTY / PSK31 / SSTV / FreeDV decoder…"), new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); DlgDecoder.show(a); }
        });
        decB.setBackground(Ui.roundOutline(Ui.decBtn(), 10, a));
        decB.setTextColor(Ui.onColor(Ui.decBtn()));
        decB.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        final Button fdvB = add(col, a, "FreeDV auto", new View.OnClickListener() { public void onClick(View v) { showFreedv(a, (Button) v); } });
        Ui.paint(fdvB, st.freedvAuto, Ui.on());
        final Button ecoB = add(col, a, ecoLabel(a), new View.OnClickListener() { public void onClick(View v) { showEco(a, (Button) v); } });
        Ui.paint(ecoB, a.net.audioMode != 0 || a.net.fps != 0, Ui.on());
        final Button darkB = add(col, a, Lang.T("Mode sombre", "Dark mode"), null);
        Ui.paint(darkB, st.dark, Ui.on());
        darkB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { st.dark = !st.dark; st.save(); d.dismiss(); Ui.reopenSet = true; a.recreate(); }
        });
        final Button keepB = add(col, a, Lang.T("Interdire l'extinction de l'écran", "Keep the screen on"), null);
        Ui.paint(keepB, st.keepScreen, Ui.on());
        keepB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { st.keepScreen = !st.keepScreen; st.save(); a.applyKeepScreen(); Ui.paint(keepB, st.keepScreen, Ui.on()); }
        });
        final Button zoomB = add(col, a, Lang.T("Zoom du spectre (1 kHz par mm)", "Spectrum zoom (1 kHz per mm)"), null);
        Ui.paint(zoomB, st.spectrumZoom, Ui.on());
        zoomB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { st.spectrumZoom = !st.spectrumZoom; st.save(); if (st.spectrumZoom) a.applySpectrumZoom(); Ui.paint(zoomB, st.spectrumZoom, Ui.on()); }
        });
        // Notch automatique et réducteur de bruit : ceux de ColibrinanoLink (déplacés de COLIBRI), réglés sur le PC.
        final Button dnfB = add(col, a, "", new View.OnClickListener() { public void onClick(View v) { a.serverFilterDialog(true); } });
        final Button dnrB = add(col, a, "", new View.OnClickListener() { public void onClick(View v) { a.serverFilterDialog(false); } });
        final Runnable paintF = new Runnable() { public void run() {
            dnfB.setText(a.serverFilterLabel(true)); Ui.paint(dnfB, a.net.on("anotch"), Ui.on());
            dnrB.setText(a.serverFilterLabel(false)); Ui.paint(dnrB, a.net.on("nr"), Ui.on()); } };
        paintF.run();
        final Button vaB = add(col, a, Lang.T("Volume auto du son", "Automatic sound level"), null);
        Ui.paint(vaB, st.volAuto, Ui.on());
        vaB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { st.volAuto = !st.volAuto; st.save(); a.net.volAuto = st.volAuto; Ui.paint(vaB, st.volAuto, Ui.on()); }
        });
        final Button bufB = add(col, a, bufLabel(st), new View.OnClickListener() { public void onClick(View v) { showBuffer(a, (Button) v); } });
        Ui.paint(bufB, st.bufMs > 0, Ui.on());
        final Button limB = add(col, a, limLabel(st), new View.OnClickListener() { public void onClick(View v) { showLimiter(a, (Button) v); } });
        Ui.paint(limB, st.limOn, Ui.on());
        final Button monB = add(col, a, monLabel(st), new View.OnClickListener() {
            public void onClick(View v) { st.monOn = !st.monOn; st.save(); a.applyAudio(); Ui.paint((Button) v, st.monOn, Ui.on()); ((Button) v).setText(monLabel(st)); }
        });
        Ui.paint(monB, st.monOn, Ui.on());
        add(col, a, Lang.T("Casque Sony WH-1000", "Sony WH-1000 headset"), new View.OnClickListener() { public void onClick(View v) { showSony(a); } });
        add(col, a, Lang.T("Molette (bague JX-11)", "Wheel (JX-11 ring)"), new View.OnClickListener() { public void onClick(View v) { showRing(a); } });
        final Button trB = add(col, a, Lang.T("Traduction", "Translation"), new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); DlgTranslate.show(a); }   // appui long sur SET : marche / arrêt
        });
        Ui.paint(trB, a.tr != null, Ui.on());
        add(col, a, Lang.T("Applications récentes (arrêt)", "Recent apps (stop)"), new View.OnClickListener() { public void onClick(View v) { DlgApps.show(a); } });
        add(col, a, Lang.T("Couleurs…", "Colours…"), new View.OnClickListener() { public void onClick(View v) { showColors(a); } });
        add(col, a, Lang.T("Langue :", "Language:") + " " + name(st.language), new View.OnClickListener() {
            public void onClick(View v) {
                Ui.choose(a, Lang.T("Langue :", "Language:"), Lang.NAMES, new Ui.Index() {
                    public void chose(int i) { st.language = Lang.CODES[i]; st.save(); d.dismiss(); Ui.reopenSet = true; a.recreate(); }
                });
            }
        });
        // Mise à jour : un seul bouton pleine largeur ; la coche « Auto » (à droite) vérifie au démarrage.
        FrameLayout upd = new FrameLayout(a);
        final Button updB = Ui.button(a, Lang.T("Vérifier les mises à jour", "Check for updates"), null);
        updB.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        updB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                updB.setBackground(Ui.round(Ui.accent(), 10, a));
                updB.setTextColor(Ui.onColor(Ui.accent()));
                updB.postDelayed(new Runnable() { public void run() { Ui.paint(updB, false, 0); } }, 350);
                a.checkUpdate(true);
            }
        });
        upd.addView(updB, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        CheckBox autoBox = toggle(a, "Auto", st.checkUpdates, new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { st.checkUpdates = on; st.save(); }
        });
        autoBox.setTextColor(Ui.btnTx());
        autoBox.setPadding(autoBox.getPaddingLeft(), 0, Ui.dp(a, 12), 0);
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END | Gravity.CENTER_VERTICAL);
        autoBox.setElevation(Ui.dp(a, 12));
        upd.addView(autoBox, alp);
        col.addView(upd, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 3));
        add(col, a, Lang.T("Ressources Processeur / RAM", "CPU / RAM resources"), new View.OnClickListener() { public void onClick(View v) { DlgPerf.show(a); } });
        add(col, a, Lang.T("Exporter tous les réglages…", "Export all settings…"), new View.OnClickListener() { public void onClick(View v) { export(a); } });
        add(col, a, Lang.T("Importer des réglages…", "Import settings…"), new View.OnClickListener() { public void onClick(View v) { importSettings(a); } });
        Button reset = add(col, a, Lang.T("Réinitialiser le programme…", "Reset the program…"), new View.OnClickListener() { public void onClick(View v) { reset(a); } });
        Ui.paint(reset, false, 0);
        final Runnable prev = a.setRefresh;
        a.setRefresh = paintF;
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() { public void onDismiss(android.content.DialogInterface x) { a.setRefresh = prev; if (setDlg == d) setDlg = null; } });
        d.show();
    }

    // Mode économie : débit du son et images par seconde du spectre (déplacés de la fenêtre de connexion).
    static String ecoLabel(MainActivity a) {
        String[] sn = { "OFF", Lang.T("son économe", "economy sound"), Lang.T("son très économe", "very economical sound") };
        return Lang.T("Mode économie", "Power saving mode") + " : " + sn[Math.max(0, Math.min(2, a.net.audioMode))] + (a.net.fps != 0 ? ", " + a.net.fps + " " + Lang.T("images/s", "frames/s") : "");
    }

    static void showEco(final MainActivity a, final Button owner) {
        LinearLayout col = Ui.column(a);
        Dialog ed = Ui.window(a, Lang.T("Mode économie", "Power saving mode"), Ui.scroll(a, col), false);
        col.addView(Ui.label(a, Lang.T("Son (débit de la liaison)", "Sound (link data rate)")));
        String[] sn = { Lang.T("Normal", "Normal"), Lang.T("Économe", "Economy"), Lang.T("Très économe", "Very economical") };
        final int[] fv = { 0, 15, 8 };
        String[] fn = { Lang.T("Toutes", "All"), "15", "8" };
        final Button[] bs = new Button[3], bf = new Button[3];
        final Runnable paint = new Runnable() { public void run() {
            for (int i = 0; i < 3; i++) { Ui.paint(bs[i], a.net.audioMode == i, Ui.on()); Ui.paint(bf[i], a.net.fps == fv[i], Ui.on()); }
            owner.setText(ecoLabel(a)); Ui.paint(owner, a.net.audioMode != 0 || a.net.fps != 0, Ui.on()); } };
        LinearLayout rs = Ui.row(a), rf = Ui.row(a);
        for (int i = 0; i < 3; i++) {
            final int k = i;
            bs[i] = Ui.button(a, sn[i], new View.OnClickListener() { public void onClick(View v) { a.setAudioMode(k); paint.run(); } });
            bf[i] = Ui.button(a, fn[i], new View.OnClickListener() { public void onClick(View v) { a.setFps(fv[k]); paint.run(); } });
            for (Button b : new Button[] { bs[i], bf[i] }) { b.setTextSize(12); b.setPadding(0, 0, 0, 0); b.setAllCaps(false); }
            rs.addView(bs[i], Ui.lp(0, Ui.dp(a, 46), 1, a, 2));
            rf.addView(bf[i], Ui.lp(0, Ui.dp(a, 46), 1, a, 2));
        }
        col.addView(rs);
        col.addView(Ui.small(a, Lang.T("Normal ≈ 400 kbit/s (Wi-Fi de la maison) ; Économe ≈ 100 kbit/s (Internet) ; Très économe ≈ 50 kbit/s, bande 5 kHz (4G faible).", "Normal ≈ 400 kbit/s (home Wi-Fi); Economy ≈ 100 kbit/s (Internet); Very economical ≈ 50 kbit/s, 5 kHz band (weak 4G).")));
        col.addView(Ui.label(a, Lang.T("Spectre et cascade : images par seconde", "Spectrum and waterfall: frames per second")));
        col.addView(rf);
        col.addView(Ui.small(a, Lang.T("Moins d'images par seconde : moins de données, le téléphone chauffe moins et la batterie dure plus longtemps. Le son et les décodeurs ne sont pas touchés.", "Fewer frames per second: less data, the phone runs cooler and the battery lasts longer. Sound and decoders are not affected.")));
        paint.run();
        Ui.closeOnTap(ed, col);
        ed.show();
    }

    // Molette : bague JX-11 (balayages = pas de la réglette, rapprochés = défilement rapide).
    static void showRing(final MainActivity a) {
        final Store st = a.st;
        LinearLayout col = Ui.column(a);
        Dialog hd = Ui.window(a, Lang.T("Molette (bague JX-11)", "Wheel (JX-11 ring)"), Ui.scroll(a, col), false);
        col.addView(Ui.small(a, Lang.T("Bague JX-11 : un balayage = un pas de la réglette ; touche volume + de la bague = liste des modes, volume − = liste des largeurs.", "JX-11 ring: one swipe = one step of the tuning bar; ring volume + key = list of modes, volume − = list of bandwidths.")));
        final int[] ringMs = new int[17];
        String[] ringNames = new String[17];
        int ri = 7;
        for (int i = 0; i < 17; i++) { ringMs[i] = 100 + 50 * i; ringNames[i] = ringMs[i] + " ms"; if (ringMs[i] == st.ringMs) ri = i; }
        DlgDecoder.choice(a, col, Lang.T("Bague : délai entre deux coups de molette pour accélérer", "Finger ring: delay between two wheel strokes to accelerate"), ringNames, ri,
            new DlgDecoder.Pick() { public void chose(int i) { st.ringMs = ringMs[i]; st.save(); } });
        col.addView(Ui.small(a, Lang.T("Deux coups de molette dans le même sens séparés de moins que ce délai lancent le défilement rapide ; sinon, chaque coup fait un seul pas.", "Two wheel strokes in the same direction closer together than this delay start the fast scroll; otherwise each stroke is a single step.")));
        final int[] ringPct = new int[15];
        String[] ringPctNames = new String[15];
        int pi = 9;
        for (int i = 0; i < 15; i++) { ringPct[i] = 10 * (i + 1); ringPctNames[i] = ringPct[i] + " %"; if (ringPct[i] == st.ringSpeed) pi = i; }
        DlgDecoder.choice(a, col, Lang.T("Bague : vitesse du défilement rapide (100 % = vitesse d'origine)", "Finger ring: speed of the fast scroll (100 % = original speed)"), ringPctNames, pi,
            new DlgDecoder.Pick() { public void chose(int i) { st.ringSpeed = ringPct[i]; st.save(); } });
        Ui.closeOnTap(hd, col);
        hd.show();
    }

    // Bouton « FreeDV auto » : fenêtre avec les coches et l'explication ; le bouton de SET devient vert quand FreeDV auto est actif.
    static void showFreedv(final MainActivity a, final Button owner) {
        final Store st = a.st;
        LinearLayout col = Ui.column(a);
        Dialog fd = Ui.window(a, "FreeDV auto", Ui.scroll(a, col), false);
        col.addView(toggle(a, "FreeDV auto", st.freedvAuto, new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { st.freedvAuto = on; st.save(); a.applyFreedvAuto(); Ui.paint(owner, on, Ui.on()); }
        }));
        col.addView(Ui.small(a, Lang.T("Écoute classique en permanence ; dès que des trames FreeDV RADE sont décodées, le son bascule sur la parole décodée. Coupé pendant qu'un autre décodeur est actif, remis en route dès qu'il s'arrête.", "Normal listening all the time; as soon as FreeDV RADE frames are decoded, the sound switches to the decoded speech. Suspended while another decoder is active, resumed as soon as it stops.")));
        TextView warn = Ui.small(a, Lang.T("⚠ Attention : le décodage FreeDV permanent augmente nettement la charge du processeur (de l'ordre de 10 à 25 % d'un cœur sur un smartphone OnePlus Nord) et peut faire chauffer le téléphone et vider la batterie.", "⚠ Warning: permanent FreeDV decoding noticeably raises the processor load (about 10 to 25 % of one core on a OnePlus Nord smartphone) and can make the phone hot and drain the battery."));
        warn.setTextColor(Ui.danger());
        col.addView(warn);
        TextView warn2 = Ui.small(a, Lang.T("Pour vérifier la charge : SET › Ressources Processeur / RAM.", "To check the load: SET › CPU / RAM resources."));
        warn2.setTextColor(Ui.danger());
        col.addView(warn2);
        Ui.closeOnTap(fd, col);
        Ui.flashButtons(col);
        fd.show();
    }

    // Casque Sony WH-1000 : les réglages du casque (qualité de connexion, DSEE, multipoint) ne sont modifiables que par l'appli de Sony ;
    // cette fenêtre l'ouvre d'un geste, avec les réglages du Bluetooth et des effets sonores du téléphone, et rappelle quoi désactiver.
    static void showSony(final MainActivity a) {
        LinearLayout col = Ui.column(a);
        Dialog sd = Ui.window(a, Lang.T("Casque Sony WH-1000", "Sony WH-1000 headset"), Ui.scroll(a, col), false);
        add(col, a, Lang.T("Ouvrir Sony Headphones Connect", "Open Sony Headphones Connect"), new View.OnClickListener() {
            public void onClick(View v) {
                android.content.Intent i = a.getPackageManager().getLaunchIntentForPackage("com.sony.songpal.mdr");
                if (i == null) { android.widget.Toast.makeText(a, Lang.T("Sony Headphones Connect n'est pas installée", "Sony Headphones Connect is not installed"), android.widget.Toast.LENGTH_LONG).show(); return; }
                try { a.startActivity(i); } catch (Exception e) { }
            }
        });
        add(col, a, Lang.T("Réglages Bluetooth du téléphone", "Phone Bluetooth settings"), new View.OnClickListener() {
            public void onClick(View v) { try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Exception e) { } }
        });
        add(col, a, Lang.T("Effets sonores du téléphone", "Phone sound effects"), new View.OnClickListener() {
            public void onClick(View v) { try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)); } catch (Exception e) { } }
        });
        col.addView(Ui.small(a, Lang.T("Ces réglages ne peuvent pas être changés depuis PhoneSDRLink (le casque n'accepte que l'appli de Sony) : les boutons ci-dessus les ouvrent directement. Si le son se coupe sur les signaux forts, essayez dans Headphones Connect : Système › Qualité de connexion = « Connexion stable » ; Son › DSEE Extreme = Désactivé ; Connexion multipoint = Désactivée si un PC ou un autre appareil est associé ; Contrôle du son adaptatif et Speak-to-Chat = Désactivés. Sur le téléphone : Effets sonores (Dolby / Dirac) = Désactivés. Le limiteur de niveau de SET peut aussi aider.",
            "These settings cannot be changed from PhoneSDRLink (the headset only accepts Sony's app): the buttons above open them directly. If the sound cuts on strong signals, try in Headphones Connect: System › Connection quality = \"Prioritize stable connection\"; Sound › DSEE Extreme = Off; Multipoint connection = Off if a PC or another device is paired; Adaptive Sound Control and Speak-to-Chat = Off. On the phone: Sound effects (Dolby / Dirac) = Off. The level limiter in SET can also help.")));
        Ui.closeOnTap(sd, col);
        sd.show();
    }

    // Limiteur de niveau : coche, seuil (-30 à -2 dB) et vitesse de retour ; le bouton de SET est vert quand il est actif.
    static void showLimiter(final MainActivity a, final Button owner) {
        final Store st = a.st;
        LinearLayout col = Ui.column(a);
        Dialog ld = Ui.window(a, Lang.T("Limiteur de niveau", "Level limiter"), Ui.scroll(a, col), false);
        col.addView(toggle(a, Lang.T("Limiteur de niveau", "Level limiter"), st.limOn, new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { st.limOn = on; st.save(); a.applyAudio(); Ui.paint(owner, on, Ui.on()); owner.setText(limLabel(st)); }
        }));
        col.addView(toggle(a, Lang.T("Couper en dessous de 50 Hz (filtre passe-haut)", "Cut below 50 Hz (high-pass filter)"), st.hpOn, new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { st.hpOn = on; st.save(); a.applyAudio(); }
        }));
        final TextView lv = Ui.label(a, "");
        final SeekBar sb = new SeekBar(a);
        sb.setMax(28);   // 0 = -30 dB, 28 = -2 dB
        sb.setProgress(st.limThr + 30);
        lv.setText(Lang.F("Seuil : {0} dB", "Threshold: {0} dB", st.limThr));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                lv.setText(Lang.F("Seuil : {0} dB", "Threshold: {0} dB", p - 30));
                if (u) { st.limThr = p - 30; a.applyAudio(); owner.setText(limLabel(st)); }
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { st.save(); }
        });
        col.addView(lv, Ui.lp(-1, -2, 0, a, 6));
        col.addView(sb);
        final int[] rel = { 50, 100, 200, 400, 800 };
        String[] names = new String[rel.length];
        int ri = 2;
        for (int i = 0; i < rel.length; i++) { names[i] = rel[i] + " ms"; if (rel[i] == st.limRel) ri = i; }
        DlgDecoder.choice(a, col, Lang.T("Retour au niveau normal", "Release time"), names, ri,
            new DlgDecoder.Pick() { public void chose(int i) { st.limRel = rel[i]; st.save(); a.applyAudio(); } });
        col.addView(Ui.small(a, Lang.T("Ramène les pointes de son au-dessous du seuil, sans changer le niveau des signaux faibles. Utile quand un signal fort coupe ou hache le son sur un casque Bluetooth. Plus le seuil est bas (-20 dB), plus la limitation est forte ; -10 dB est un bon départ. Un retour long donne un son plus doux, un retour court suit mieux la parole.",
            "Brings sound peaks below the threshold without changing the level of weak signals. Useful when a strong signal cuts or chops the sound on a Bluetooth headset. The lower the threshold (-20 dB), the stronger the limiting; -10 dB is a good start. A long release sounds smoother, a short one follows speech better.")));
        Ui.closeOnTap(ld, col);
        ld.show();
    }

    static String limLabel(Store st) {
        return Lang.T("Limiteur de niveau", "Level limiter") + " : " + (st.limOn ? st.limThr + " dB" : "OFF");
    }

    static String monLabel(Store st) {
        return Lang.T("Écoute de contrôle (diagnostic)", "Control listening (diagnostic)") + " : " + (st.monOn ? "ON" : "OFF");
    }

    static String name(String code) {
        for (int i = 0; i < Lang.CODES.length; i++) if (Lang.CODES[i].equals(code)) return Lang.NAMES[i];
        return code;
    }

    // Bouton « Mémoire tampon réception » : mémoire tampon audio supplémentaire demandée au WebSDR (essai).
    static String bufLabel(Store st) {
        return Lang.T("Mémoire tampon réception", "Reception buffer") + " : " + (st.bufMs > 0 ? st.bufMs + " ms" : "OFF");
    }

    static void showBuffer(final MainActivity a, final Button owner) {
        final Store st = a.st;
        LinearLayout col = Ui.column(a);
        Dialog bd = Ui.window(a, Lang.T("Mémoire tampon réception", "Reception buffer"), Ui.scroll(a, col), false);
        final int[] bufMs = { 0, 100, 200, 300, 400, 500, 600, 700, 800, 900 };   // 0 = réglage d'origine, puis de 100 à 900 ms
        int bi = 0;
        for (int i = 0; i < bufMs.length; i++) if (Math.abs(bufMs[i] - st.bufMs) < Math.abs(bufMs[bi] - st.bufMs)) bi = i;   // valeur la plus proche (d'anciennes versions proposaient 250, 1000 ms…)
        DlgDecoder.choice(a, col, Lang.T("Mémoire tampon audio supplémentaire (essai)", "Extra audio buffer (test)"),
            new String[] { Lang.T("Aucune (réglage d'origine)", "None (original setting)"), "100 ms", "200 ms", "300 ms", "400 ms", "500 ms", "600 ms", "700 ms", "800 ms", "900 ms" }, bi,
            new DlgDecoder.Pick() { public void chose(int i) { st.bufMs = bufMs[i]; st.save(); owner.setText(bufLabel(st)); Ui.paint(owner, st.bufMs > 0, Ui.on()); a.applyBuffer(); } });
        col.addView(Ui.small(a, Lang.T("Ajoute une mémoire tampon au son reçu du PC : plus de latence, dans l'espoir de supprimer de petites coupures (Wi-Fi faible, 4G).", "Adds a buffer to the sound received from the PC: more latency, in the hope of removing small dropouts (weak Wi-Fi, 4G).")));
        Ui.closeOnTap(bd, col);
        bd.show();
    }

    static void showColors(MainActivity a) {
        LinearLayout col = Ui.column(a);
        Dialog cd = Ui.window(a, Lang.T("Couleurs", "Colours"), Ui.scroll(a, col), false);
        colors(col, a, cd);
        cd.show();
    }

    static void colors(LinearLayout col, final MainActivity a, final Dialog d) {
        final Store st = a.st;
        col.addView(Ui.small(a, Lang.T("Couleurs de l'écran principal :", "Main screen colours:")));
        String[] fr = { "Arrière plan général", "Arrière plan boutons", "Texte boutons", "Texte fréquence", "Arrière plan fréquence", "Avant plan réglette", "Arrière plan réglette" };
        String[] en = { "General background", "Button background", "Button text", "Frequency text", "Frequency background", "Tuning bar foreground", "Tuning bar background" };
        for (int i = 0; i < 7; i++) {
            final int id = i == 0 ? 6 : i - 1;   // « Arrière plan général » en premier
            Button b = Ui.button(a, Lang.T(fr[i], en[i]), new View.OnClickListener() {
                public void onClick(View v) { pick(a, d, id); }
            });
            if (id == 6) {
                android.graphics.drawable.GradientDrawable g = Ui.round(Ui.bg(), 10, a);
                g.setStroke(Ui.dp(a, 1), 0x88888888);
                b.setBackground(g);
                int bgc = Ui.bg(), lum = (Color.red(bgc) * 30 + Color.green(bgc) * 59 + Color.blue(bgc) * 11) / 100;
                b.setTextColor(lum > 128 ? Color.BLACK : Color.WHITE);
            }
            if (id == 2 || id == 3) { b.setTextColor(Ui.freqTx()); b.setBackground(Ui.round(Ui.freqBg(), 10, a)); }
            if (id == 4 || id == 5) { b.setTextColor(Ui.barFgText()); b.setBackground(Ui.round(Ui.barBg(), 10, a)); }
            col.addView(b, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
        }
        col.addView(Ui.small(a, Lang.T("Couleurs du décodeur (deux périodes FT8 / FT4) :", "Decoder colours (the two FT8 / FT4 periods):")));
        for (int i = 0; i < 2; i++) {
            final int id = 7 + i;
            Button b = Ui.button(a, i == 0 ? Lang.T("Décodeur : période 1", "Decoder: period 1") : Lang.T("Décodeur : période 2", "Decoder: period 2"), new View.OnClickListener() {
                public void onClick(View v) { pick(a, d, id); }
            });
            b.setTextColor(id == 7 ? Ui.ft8A() : Ui.ft8B());
            b.setBackground(Ui.round(Ui.panel(), 10, a));
            col.addView(b, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
        }
        Button bd = Ui.button(a, Lang.T("Mode numérique actif (case de la fréquence)", "Active digital mode (frequency box)"), new View.OnClickListener() {
            public void onClick(View v) { pick(a, d, 9); }
        });
        bd.setTextColor(Ui.decCol());
        bd.setBackground(Ui.round(Ui.freqBg(), 10, a));
        col.addView(bd, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
        Button bb = Ui.button(a, Lang.T("Bouton Décodeur (SET)", "Decoder button (SET)"), new View.OnClickListener() {
            public void onClick(View v) { pick(a, d, 10); }
        });
        bb.setTextColor(Ui.onColor(Ui.decBtn()));
        bb.setBackground(Ui.roundOutline(Ui.decBtn(), 10, a));
        col.addView(bb, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
        col.addView(Ui.small(a, Lang.T("Couleurs des boutons de réglage :", "Setting button colours:")));
        Button bon = Ui.button(a, Lang.T("Bouton actif (fonction en marche)", "Active button (function on)"), new View.OnClickListener() {
            public void onClick(View v) { pick(a, d, 11); }
        });
        Ui.paint(bon, true, Ui.on());
        col.addView(bon, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
        Button bdg = Ui.button(a, Lang.T("Bouton en cours (scan, REC, recherche…)", "Busy button (scan, REC, search…)"), new View.OnClickListener() {
            public void onClick(View v) { pick(a, d, 12); }
        });
        Ui.paint(bdg, true, Ui.danger());
        col.addView(bdg, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
        col.addView(Ui.button(a, Lang.T("Couleurs par défaut", "Default colours"), new View.OnClickListener() {
            public void onClick(View v) {
                st.colBtnBg = st.colBtnTx = st.colFreqTx = st.colFreqBg = st.colBarFg = st.colBarBg = st.colBg = st.colFt8A = st.colFt8B = st.colDec = st.colDecBtn = st.colOn = st.colDanger = 0;
                applyColors(a, d, null);
            }
        }), Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 2));
    }

    static void applyColors(MainActivity a, Dialog settings, Dialog palette) {
        a.st.save();
        Ui.loadColors(a.st);
        if (palette != null) palette.dismiss();
        settings.dismiss();
        Ui.reopenColors = true;
        a.recreate();
    }

    // Palette de couleurs : la couleur de son vis-à-vis (texte/fond) est grisée et refusée, sinon le texte ne se verrait plus.
    static void pick(final MainActivity a, final Dialog settings, final int id) {
        LinearLayout col = Ui.column(a);
        final Dialog p = Ui.window(a, Lang.T("Choisir une couleur", "Choose a colour"), Ui.scroll(a, col), false);
        for (int r = 0; r < PALETTE.length / 6; r++) {
            LinearLayout row = Ui.row(a);
            for (int k = 0; k < 6; k++) {
                final int c = PALETTE[r * 6 + k];
                View sw = new View(a);
                android.graphics.drawable.GradientDrawable g = Ui.round(c, 8, a);
                g.setStroke(Ui.dp(a, 1), 0x88888888);
                sw.setBackground(g);
                boolean same = forb(id, c);
                sw.setAlpha(same ? 0.2f : 1f);
                sw.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (forb(id, c)) { Ui.toast(a, Lang.T("Même couleur que son vis-à-vis (texte invisible) : choisissez-en une autre", "Same colour as its counterpart (text would vanish): pick another one")); return; }
                        setColor(a.st, id, c);
                        applyColors(a, settings, p);
                    }
                });
                row.addView(sw, Ui.lp(0, Ui.dp(a, 48), 1, a, 3));
            }
            col.addView(row);
        }
        // Couleur personnalisée : trois valeurs de 0 à 255 (rouge, vert, bleu).
        int cur;
        switch (id) { case 0: cur = Ui.btn(); break; case 1: cur = Ui.btnTx(); break; case 2: cur = Ui.freqTx(); break; case 3: cur = Ui.freqBg(); break; case 4: cur = Ui.barFgText(); break; case 5: cur = Ui.barBg(); break; case 7: cur = Ui.ft8A(); break; case 8: cur = Ui.ft8B(); break; case 9: cur = Ui.decCol(); break; case 10: cur = Ui.decBtn(); break; default: cur = Ui.bg(); }
        final android.widget.EditText[] rgb = new android.widget.EditText[3];
        final LinearLayout custom = Ui.row(a);
        String[] hints = { "R", Lang.T("V", "G"), "B" };
        int[] init = { Color.red(cur), Color.green(cur), Color.blue(cur) };
        for (int i = 0; i < 3; i++) {
            rgb[i] = Ui.edit(a, String.valueOf(init[i]), hints[i] + " (0-255)", android.text.InputType.TYPE_CLASS_NUMBER);
            rgb[i].setGravity(Gravity.CENTER);
            custom.addView(rgb[i], Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1, a, 3));
        }
        custom.addView(Ui.button(a, "OK", new View.OnClickListener() {
            public void onClick(View v) {
                int[] n = new int[3];
                for (int i = 0; i < 3; i++) {
                    try { n[i] = Math.max(0, Math.min(255, Integer.parseInt(rgb[i].getText().toString().trim()))); } catch (Exception e) { n[i] = 0; }
                }
                int c = Color.rgb(n[0], n[1], n[2]);
                if (forb(id, c)) { Ui.toast(a, Lang.T("Même couleur que son vis-à-vis (texte invisible) : choisissez-en une autre", "Same colour as its counterpart (text would vanish): pick another one")); return; }
                setColor(a.st, id, c);
                applyColors(a, settings, p);
            }
        }), Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 3));
        custom.setVisibility(View.GONE);
        CheckBox use = Ui.check(a, Lang.T("Couleur personnalisée (RVB)", "Custom colour (RGB)"), false);
        use.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { custom.setVisibility(on ? View.VISIBLE : View.GONE); }
        });
        col.addView(use);
        col.addView(custom);
        p.show();
    }

    // Couleurs interdites : un texte ne peut pas prendre la couleur de son fond ; le fond général ne peut pas prendre celle du fond des boutons.
    static boolean forb(int id, int c) {
        switch (id) {
            case 0: return c == Ui.btnTx() || c == Ui.bg();
            case 1: return c == Ui.btn();
            case 2: return c == Ui.freqBg();
            case 3: return c == Ui.freqTx();
            case 4: return c == Ui.barBg();
            case 5: return c == Ui.barFgText();
            case 7: return c == Ui.ft8B() || c == Ui.panel();
            case 8: return c == Ui.ft8A() || c == Ui.panel();
            case 9: return c == Ui.freqBg();
            case 10: return false;
            case 11: return c == 0xFFFFFFFF || c == Ui.btn() || c == Ui.danger();   // le texte des boutons actifs est blanc
            case 12: return c == 0xFFFFFFFF || c == Ui.btn() || c == Ui.on();
            default: return c == Ui.btn();
        }
    }

    static void setColor(Store st, int id, int c) {
        switch (id) { case 0: st.colBtnBg = c; break; case 1: st.colBtnTx = c; break; case 2: st.colFreqTx = c; break; case 3: st.colFreqBg = c; break; case 4: st.colBarFg = c; break; case 5: st.colBarBg = c; break; case 7: st.colFt8A = c; break; case 8: st.colFt8B = c; break; case 9: st.colDec = c; break; case 10: st.colDecBtn = c; break; case 11: st.colOn = c; break; case 12: st.colDanger = c; break; default: st.colBg = c; }
    }

    static LinearLayout levelRow(MainActivity a, CheckBox box, int level, final Ui.Index onChoose) {
        LinearLayout r = Ui.row(a);
        r.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        java.util.ArrayList<String> n = new java.util.ArrayList<String>();
        for (int i = 1; i <= 10; i++) n.add(String.valueOf(i));
        final Spinner s = Ui.spinner(a, n);
        s.setSelection(Math.max(0, Math.min(9, level - 1)));
        final int[] cur = { level - 1 };
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { if (pos != cur[0]) { cur[0] = pos; onChoose.chose(pos); } }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        r.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    static CheckBox toggle(MainActivity a, String text, boolean on, CompoundButton.OnCheckedChangeListener l) {
        CheckBox c = Ui.check(a, text, on);
        c.setPadding(c.getPaddingLeft(), Ui.dp(a, 10), 0, Ui.dp(a, 10));
        c.setOnCheckedChangeListener(l);
        return c;
    }

    static Button add(LinearLayout col, MainActivity a, String text, View.OnClickListener l) {
        Button b = Ui.button(a, text, l);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        col.addView(b, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, a, 3));
        return b;
    }

    static void export(final MainActivity a) {
        a.pickFile(true, "PhoneColibrinanoLink-settings.ini", new MainActivity.FileCb() {
            public void done(Uri uri) {
                try {
                    OutputStream o = a.getContentResolver().openOutputStream(uri, "wt");
                    o.write(a.st.exportText().getBytes("UTF-8"));
                    o.close();
                    Ui.message(a, Lang.T("Exporter tous les réglages…", "Export all settings…"), Lang.F("Réglages exportés vers « {0} »", "Settings exported to \"{0}\"", uri.getLastPathSegment()));
                } catch (Exception e) {
                    Ui.message(a, Lang.T("Exporter tous les réglages…", "Export all settings…"), Lang.T("Export impossible des réglages : ", "Cannot export the settings: ") + e.getMessage());
                }
            }
        });
    }

    static void importSettings(final MainActivity a) {
        a.pickFile(false, null, new MainActivity.FileCb() {
            public void done(Uri uri) {
                String text;
                try { text = Store.readAll(a.getContentResolver().openInputStream(uri)); }
                catch (Exception e) { Ui.message(a, Lang.T("Importer des réglages…", "Import settings…"), Lang.T("Import impossible des réglages : ", "Cannot import the settings: ") + e.getMessage()); return; }
                if (!text.contains("Language=") && !text.contains("DarkMode=")) {
                    Ui.message(a, Lang.T("Importer des réglages…", "Import settings…"), Lang.T("Import : ce fichier ne contient pas de réglages PhoneColibrinanoLink ou PhoneSDRLink", "Import: this file does not contain PhoneColibrinanoLink or PhoneSDRLink settings"));
                    return;
                }
                askImport(a, text);
            }
        });
    }

    static void askImport(final MainActivity a, final String text) {
        LinearLayout col = Ui.column(a);
        final Dialog d = Ui.window(a, Lang.T("Importer des réglages…", "Import settings…"), Ui.scroll(a, col), false);
        col.addView(Ui.label(a, Lang.T("Que faut-il importer de ce fichier ?", "What should be imported from this file?")));
        final CheckBox cfg = Ui.check(a, Lang.T("Configuration (affichage, langue, nom…)", "Configuration (display, language, name…)"), true);
        final CheckBox web = Ui.check(a, Lang.T("WebSDR (favoris et listes de favoris)", "WebSDR (favorites and favorite lists)"), false);
        final CheckBox mem = Ui.check(a, Lang.T("Mémoires de fréquences", "Frequency memories"), false);
        final CheckBox scn = Ui.check(a, Lang.T("Scan (réglage, zones non scannées et profils de scan)", "Scan (setting, skipped ranges and scan profiles)"), false);
        cfg.setChecked(has(text, "Language=") || has(text, "DarkMode="));
        col.addView(cfg);
        LinearLayout r = Ui.row(a);
        r.setGravity(Gravity.END);
        r.addView(Ui.button(a, Lang.T("Annuler", "Cancel"), new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }));
        r.addView(Ui.button(a, Lang.T("Importer", "Import"), new View.OnClickListener() {
            public void onClick(View v) {
                int cats = (cfg.isChecked() ? Store.IMP_CONFIG : 0) | 0;
                if (cats == 0) return;
                d.dismiss();
                a.st.merge(text, cats);
                a.st.save();
                closeSet();
                Ui.reopenSet = true;
                a.recreate();
            }
        }));
        col.addView(r);
        d.show();
    }

    static boolean has(String text, String key) { return text.contains(key); }

    static void reset(final MainActivity a) {
        LinearLayout col = Ui.column(a);
        final Dialog d = Ui.window(a, Lang.T("Réinitialiser le programme", "Reset the program"), Ui.scroll(a, col), false);
        final CheckBox full = Ui.check(a, Lang.T("Réinitialisation totale (tous les réglages du téléphone sont perdus)", "Full reset (all phone settings are lost)"), false);
        col.addView(full);
        col.addView(Ui.label(a, Lang.T("Réinitialisation partielle :", "Partial reset:")));
        final CheckBox cfg = Ui.check(a, Lang.T("Configuration (affichage, langue, nom…)", "Configuration (display, language, name…)"), false);
        col.addView(cfg);
        LinearLayout r = Ui.row(a);
        r.setGravity(Gravity.END);
        r.addView(Ui.button(a, Lang.T("Annuler", "Cancel"), new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } }));
        r.addView(Ui.button(a, Lang.T("Réinitialiser", "Reset"), new View.OnClickListener() {
            public void onClick(View v) {
                final boolean f = full.isChecked();
                final boolean c1 = cfg.isChecked();
                if (!f && !c1) return;
                d.dismiss();
                String msg = f ? Lang.T("Réinitialisation totale : tous les réglages du téléphone seront perdus (la connexion à ColibrinanoLink est gardée).", "Full reset: all phone settings will be lost (the ColibrinanoLink connection is kept).")
                    : Lang.T("Les éléments cochés seront remis comme à la première installation.", "The checked items will be set back as at first installation.");
                Ui.confirm(a, Lang.T("⚠ Attention", "⚠ Warning"), msg + "\n\n" + Lang.T("Continuer ?", "Continue?"), new Ui.Yes() {
                    public void yes() { doReset(a, f, c1); }
                });
            }
        }));
        col.addView(r);
        d.show();
    }

    static void doReset(MainActivity a, boolean full, boolean cfg) {
        Store st = a.st;
        if (full) {
            File f = Store.file;
            if (f.exists()) f.delete();
            Store n = new Store();
            n.language = Lang.systemDefault();
            Store.I = n;
        } else if (cfg) { st.defaultsConfig(); st.language = Lang.systemDefault(); }
        Store.I.save();
        closeSet();
        Ui.reopenSet = !full;   // réinitialisation totale : écran principal ; partielle : retour dans SET
        a.recreate();
    }

    static final int[] PALETTE = {
        0xFF000000, 0xFF333333, 0xFF666666, 0xFF999999, 0xFFCCCCCC, 0xFFFFFFFF,
        0xFF7F0000, 0xFFC62828, 0xFFF44336, 0xFFFF7043, 0xFFFF9800, 0xFFFFC107,
        0xFFFFEB3B, 0xFFCDDC39, 0xFF8BC34A, 0xFF4CAF50, 0xFF2E7D32, 0xFF004D40,
        0xFF009688, 0xFF00BCD4, 0xFF4FC3F7, 0xFF2196F3, 0xFF0B5FA5, 0xFF1A237E,
        0xFF3F51B5, 0xFF673AB7, 0xFF9C27B0, 0xFFE91E63, 0xFF880E4F, 0xFF795548 };

}
