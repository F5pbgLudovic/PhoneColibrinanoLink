package fr.f5pbg.phonecolibrinanolink;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Liaison avec le serveur de ColibrinanoLink (Options > Serveur distant), protocole « COLIBRINANOLINK 2 » :
 * trames [type 1 o][longueur 4 o petit-boutiste][données]. Voir docs/protocole-distant.md du dépôt ColibrinanoLink.
 * Après l'acceptation (O), toutes les trames sont chiffrées en AES-256-GCM (trames X) ; son et micro compressés (IMA ADPCM, trames B et J) au choix.
 */
public class Net {
    public interface Listener {
        void onState(String text, boolean connected);   // état lisible de la liaison
        void onVals();                                    // nouvelles valeurs (trame S)
        void onLine();                                    // nouvelle ligne de spectre (trame L)
        void onMsg(String m);                             // message du serveur (trame T ou E)
    }

    volatile Listener listener;
    final ConcurrentHashMap<String, String> vals = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, Long> hold = new ConcurrentHashMap<>();   // clé envoyée : l'état du serveur est ignoré 0,9 s (pas de retour en arrière pendant un glisser)

    // spectre
    volatile byte[] line = new byte[0];
    volatile float sMeter = -140, peak = -140, pep = -140;
    volatile int lineSeq;
    volatile double viewC, viewSpan; volatile int viewW; volatile boolean viewPeak;
    private String lastView = "";

    // son
    volatile float volume = 0.8f; volatile boolean mute;   // volume : touches du téléphone (le gain d'ici reste fixe)
    private AudioTrack track; private int trackRate; private long written;
    volatile long audioBytes;

    // émission
    volatile boolean ptt; private long pttT0; private Thread micTh;

    private volatile boolean run, connected, fatal;
    private Thread th, pinger;
    private Socket sock; private OutputStream out;
    private String host, pw; private int port;
    volatile String serverVer = "";
    // réglages de débit : son 0 normal / 1 économe / 2 très économe ; images par seconde 0 = toutes
    volatile int audioMode = 1, fps = 15;
    // chiffrement de la session (clé = SHA-256("CLK2" + mot de passe + nonce serveur + nonce client))
    private volatile javax.crypto.spec.SecretKeySpec key; private long ctrTx, ctrRx; private String nonceS = "", nonceC = "";
    volatile long rxBytes;

    boolean isConnected() { return connected; }
    boolean isRunning() { return run; }

    synchronized void start(String host, int port, String pw) {
        stop();
        this.host = host; this.port = port; this.pw = pw; run = true; fatal = false;
        th = new Thread(this::loop, "pcl-net"); th.start();
    }

    synchronized void stop() {
        run = false; pttOff();
        try { if (sock != null) sock.close(); } catch (IOException e) { }
        if (th != null) { try { th.join(1500); } catch (InterruptedException e) { } th = null; }
        if (pinger != null) { pinger.interrupt(); pinger = null; }
        closeAudio(); connected = false;
    }

    private void state(String s, boolean c) { Listener l = listener; if (l != null) l.onState(s, c); }
    private void msg(String s) { Listener l = listener; if (l != null) l.onMsg(s); }

    private void loop() {
        int fails = 0;
        while (run) {
            try { session(); fails = 0; }
            catch (Exception e) { if (run) state(Lang.T("Pas de liaison avec ", "No link with ") + host + ":" + port + " (" + e.getClass().getSimpleName() + (e.getMessage() != null ? " : " + e.getMessage() : "") + ")", false); }
            connected = false; pttOff(); closeAudio();
            if (fatal || !run) break;
            fails++;
            try { Thread.sleep(fails < 3 ? 1500 : 4000); } catch (InterruptedException e) { break; }
            if (run) state(Lang.T("Nouvel essai de connexion à ", "New connection attempt to ") + host + ":" + port + "…", false);
        }
        if (!run) state(Lang.T("Déconnecté", "Disconnected"), false);
    }

    private void session() throws Exception {
        state(Lang.T("Connexion à ", "Connecting to ") + host + ":" + port + "…", false);
        Socket s = new Socket(); s.setTcpNoDelay(true); s.setReceiveBufferSize(256 * 1024);
        s.connect(new InetSocketAddress(host, port), 5000); s.setSoTimeout(20000);
        synchronized (this) { sock = s; out = s.getOutputStream(); }
        DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream(), 65536));
        vals.clear(); hold.clear(); lastView = "";
        try {
            while (run) {
                int t = in.readUnsignedByte(); byte[] lb = new byte[4]; in.readFully(lb);
                int n = ByteBuffer.wrap(lb).order(ByteOrder.LITTLE_ENDIAN).getInt();
                if (n < 0 || n > 4000000) throw new IOException("trame invalide");
                byte[] d = new byte[n]; in.readFully(d); rxBytes += 5 + n;
                if (key != null) {   // trame chiffrée : en clair, modifiée ou rejouée = liaison coupée
                    if (t != 'X') throw new IOException("trame non chiffrée");
                    byte[] p = crypt(false, d, ctrRx++); if (p == null || p.length < 1) throw new IOException("trame chiffrée invalide");
                    t = p[0] & 255; d = java.util.Arrays.copyOfRange(p, 1, p.length);
                }
                switch (t) {
                    case 'H': {   // COLIBRINANOLINK 2 <nonce> <version>
                        String[] p = new String(d, StandardCharsets.UTF_8).split(" ");
                        if (p.length < 3 || !p[0].equals("COLIBRINANOLINK")) { fatal = true; throw new IOException(Lang.T("ce n'est pas un serveur ColibrinanoLink", "this is not a ColibrinanoLink server")); }
                        if (!p[1].equals("2")) { fatal = true; throw new IOException(Lang.T("ColibrinanoLink du PC trop ancien : installer la version 1.42 ou suivante", "ColibrinanoLink on the PC is too old: install version 1.42 or later")); }
                        nonceS = p[2]; nonceC = randomHex(16);
                        send('U', (sha256Hex(p[2] + pw) + " " + nonceC).getBytes(StandardCharsets.UTF_8));
                        break; }
                    case 'O': {
                        byte[] k = MessageDigest.getInstance("SHA-256").digest(("CLK2" + pw + nonceS + nonceC).getBytes(StandardCharsets.UTF_8));
                        ctrTx = 0; ctrRx = 0; key = new javax.crypto.spec.SecretKeySpec(k, "AES");
                        serverVer = new String(d, StandardCharsets.UTF_8); connected = true;
                        state(Lang.F("Connecté à {0} (ColibrinanoLink {1}, chiffré)", "Connected to {0} (ColibrinanoLink {1}, encrypted)", host, serverVer), true);
                        sendOpts(); startPinger(); sendView(true);
                        break; }
                    case 'E': {
                        String e = new String(d, StandardCharsets.UTF_8);
                        if (!connected) { fatal = e.contains("Mot de passe"); state(e, false); throw new IOException(e); }
                        msg(e); break; }
                    case 'T': msg(new String(d, StandardCharsets.UTF_8)); break;
                    case 'S': onState(new String(d, StandardCharsets.UTF_8)); break;
                    case 'L': onLine(d); break;
                    case 'A': onAudio(d); break;
                    case 'B': onAdpcm(d); break;
                }
            }
        } finally {
            synchronized (this) { try { s.close(); } catch (IOException e) { } sock = null; out = null; key = null; }
        }
    }

    private void startPinger() {
        if (pinger != null) pinger.interrupt();
        pinger = new Thread(() -> {
            long tPing = 0;
            while (run && connected && !Thread.currentThread().isInterrupted()) {
                long now = System.currentTimeMillis();
                if (now - tPing >= (ptt ? 200 : 2000)) { tPing = now; cmd("ping"); }
                sendView(false);
                if (ptt && now - pttT0 > 3000 && !"1".equals(vals.get("tx"))) { pttOff(); msg(Lang.T("Le poste n'est pas passé en émission : PTT relâché", "The radio did not switch to transmit: PTT released")); }
                try { Thread.sleep(50); } catch (InterruptedException e) { break; }
            }
        }, "pcl-ping");
        pinger.start();
    }

    // ---------- envoi ----------
    private void send(char t, byte[] d) {
        OutputStream o; synchronized (this) { o = out; }
        if (o == null) return;
        txq.execute(() -> {   // jamais d'écriture réseau dans le fil de l'interface (interdit par Android) ; le chiffrement se fait ici, dans l'ordre d'envoi
            try {
                char ft = t; byte[] fd = d;
                if (key != null) { byte[] p = new byte[1 + d.length]; p[0] = (byte) t; System.arraycopy(d, 0, p, 1, d.length); fd = crypt(true, p, ctrTx++); ft = 'X'; if (fd == null) throw new IOException("chiffrement"); }
                byte[] f = new byte[5 + fd.length]; f[0] = (byte) ft;
                ByteBuffer.wrap(f, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(fd.length);
                System.arraycopy(fd, 0, f, 5, fd.length);
                o.write(f); o.flush();
            } catch (IOException e) { try { Socket s = sock; if (s != null) s.close(); } catch (IOException e2) { } }
        });
    }

    /** AES-256-GCM ; nonce = sens ('C' client, 'S' serveur) + 3 zéros + compteur 8 octets petit-boutiste, jamais transmis. */
    private byte[] crypt(boolean enc, byte[] in, long ctr) {
        try {
            byte[] iv = new byte[12]; iv[0] = (byte) (enc ? 'C' : 'S'); for (int i = 0; i < 8; i++) iv[4 + i] = (byte) (ctr >>> (8 * i));
            javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            c.init(enc ? javax.crypto.Cipher.ENCRYPT_MODE : javax.crypto.Cipher.DECRYPT_MODE, key, new javax.crypto.spec.GCMParameterSpec(128, iv));
            return c.doFinal(in);
        } catch (Exception e) { return null; }
    }

    static String randomHex(int n) { byte[] b = new byte[n]; new java.security.SecureRandom().nextBytes(b); StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x & 255)); return s.toString(); }

    /** Envoie les réglages de débit au serveur (à la connexion et à chaque changement). */
    void sendOpts() { if (connected) cmd("opt audio " + audioMode + "\nopt fps " + fps); }
    private final java.util.concurrent.ExecutorService txq = java.util.concurrent.Executors.newSingleThreadExecutor();

    void cmd(String c) { send('C', c.getBytes(StandardCharsets.UTF_8)); }

    /** Change une valeur du serveur (clé « client » du protocole). */
    void set(String key, double v) {
        String s = fmt(v); vals.put(key, s); hold.put(key, System.currentTimeMillis() + 900);
        cmd("set " + key + " " + s);
    }

    static String fmt(double v) { if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v); return String.format(Locale.US, "%.6f", v); }

    double get(String k, double d) { String s = vals.get(k); if (s == null) return d; try { return Double.parseDouble(s); } catch (NumberFormatException e) { return d; } }
    boolean on(String k) { return get(k, 0) != 0; }

    void setView(double c, double span, int w, boolean pk) { viewC = c; viewSpan = span; viewW = w; viewPeak = pk; }

    private void sendView(boolean force) {
        if (!connected || viewW < 16 || viewSpan <= 0) return;
        String v = String.format(Locale.US, "view %.3f %.3f %d %d", viewC, viewSpan, viewW, viewPeak ? 1 : 0);
        if (force || !v.equals(lastView)) { lastView = v; cmd(v); }
    }

    // ---------- réception ----------
    private void onState(String s) {
        long now = System.currentTimeMillis();
        for (String ln : s.split("\n")) {
            int e = ln.indexOf('='); if (e <= 0) continue;
            String k = ln.substring(0, e), v = ln.substring(e + 1);
            Long h = hold.get(k); if (h != null && now < h) continue;
            vals.put(k, v);
        }
        Listener l = listener; if (l != null) l.onVals();
    }

    private void onLine(byte[] d) {
        if (d.length < 14) return;
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        sMeter = b.getFloat(); peak = b.getFloat(); pep = b.getFloat(); int w = b.getShort() & 0xffff;
        if (d.length < 14 + w) return;
        byte[] l = new byte[w]; System.arraycopy(d, 14, l, 0, w); line = l; lineSeq++;
        Listener li = listener; if (li != null) li.onLine();
    }

    private void onAudio(byte[] d) {
        if (d.length < 6) return;
        int rate = ByteBuffer.wrap(d, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        int n = (d.length - 4) / 2; short[] pcm = new short[n];
        ByteBuffer.wrap(d, 4, n * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        audioBytes += d.length; play(rate, pcm, n);
    }

    private void onAdpcm(byte[] d) {
        short[] pcm = Adpcm.decode(d); if (pcm == null) return;
        int rate = ByteBuffer.wrap(d, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        audioBytes += d.length; play(rate, pcm, pcm.length);
    }

    private float agcEnv = 0.01f, agcGain = 1f;

    // ---------- 1.02 : réglages du son du téléphone (SET > Téléphone), comme PhoneSDRLink ----------
    interface Tap { void onPcm(int rate, short[] pcm, int n); }   // son reçu (après niveau auto et limiteur, avant volume)
    volatile Tap tap;      // traduction
    volatile Tap decTap;   // décodeurs (FT8, CW, RTTY, FreeDV…)
    volatile boolean volAuto = true;   // 1.05 : niveau automatique du son (SET), actif par défaut comme avant
    volatile int bufMs;    // SET › Mémoire tampon réception : avance ajoutée au son (ms)
    volatile boolean monOn;   // SET › Écoute de contrôle : journal des niveaux toutes les 2 s (adb logcat -s PhoneColibrinanoLink)
    private long monT; private float monIn, monOut; private int monN;
    void reopenAudio() { trackRate = -1; }
    volatile boolean hpOn = true, limOn; volatile int limThr = -10, limRel = 200;
    volatile float duck = 1f;   // < 1 pendant que la voix de la traduction parle
    private double hpX1, hpX2, hpY1, hpY2; private int hpRate; private double hb0, hb1, hb2, ha1, ha2;
    private float limEnv;

    /** Passe-haut 50 Hz (Butterworth ordre 2) puis limiteur de crêtes (attaque immédiate, retour réglable). */
    private void fx(int rate, short[] pcm, int n) {
        if (hpOn) {
            if (hpRate != rate) {
                hpRate = rate; double w = Math.tan(Math.PI * 50.0 / rate), q = Math.sqrt(2), nrm = 1 / (1 + w * q + w * w);
                hb0 = nrm; hb1 = -2 * nrm; hb2 = nrm; ha1 = 2 * (w * w - 1) * nrm; ha2 = (1 - w * q + w * w) * nrm; hpX1 = hpX2 = hpY1 = hpY2 = 0;
            }
            for (int i = 0; i < n; i++) {
                double x = pcm[i], y = hb0 * x + hb1 * hpX1 + hb2 * hpX2 - ha1 * hpY1 - ha2 * hpY2;
                hpX2 = hpX1; hpX1 = x; hpY2 = hpY1; hpY1 = y;
                pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(y)));
            }
        }
        if (limOn) {
            float thr = (float) (32767 * Math.pow(10, limThr / 20.0)), rel = (float) Math.exp(-1.0 / (rate * Math.max(10, limRel) / 1000.0));
            for (int i = 0; i < n; i++) {
                float a = Math.abs(pcm[i]);
                limEnv = a > limEnv ? a : limEnv * rel + a * (1 - rel);
                if (limEnv > thr) pcm[i] = (short) Math.round(pcm[i] * thr / limEnv);
            }
        }
    }

    private void play(int rate, short[] pcm, int n) {
        if (rate < 4000 || rate > 96000) return;
        if (track == null || trackRate != rate) openAudio(rate);
        if (track == null) return;
        // niveau automatique (1.01) : le PC envoie le son avant son volume, souvent très bas (-50 dBFS) ; on le ramène vers -14 dBFS
        // (gain 1 à 60 dB, montée lente ~3 s, baisse immédiate sur les crêtes), comme le volume x4 du PC mais sans réglage
        float up = 1f / (rate * 3f), dn = 1f / (rate * 0.6f);
        if (monOn) for (int i = 0; i < n; i++) monIn = Math.max(monIn, Math.abs(pcm[i]));
        for (int i = 0; i < n; i++) {
            float a = Math.abs(pcm[i]) / 32768f;
            agcEnv = a > agcEnv ? a : agcEnv + dn * (a - agcEnv);
            float tg = Math.max(1f, Math.min(1000f, 0.2f / Math.max(agcEnv, 1e-5f)));
            agcGain += (tg > agcGain ? up : 0.05f) * (tg - agcGain);
            if (!volAuto) { agcGain = 1f; continue; }
            float y = pcm[i] * agcGain;
            if (Math.abs(y) > 29000f) { agcGain = 29000f / Math.max(1f, Math.abs(pcm[i])); y = Math.signum(y) * 29000f; }
            pcm[i] = (short) Math.round(y);
        }
        fx(rate, pcm, n);
        if (wav != null) { ByteBuffer rb = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN); rb.asShortBuffer().put(pcm, 0, n); recWrite(rb.array(), 0, n * 2, rate); }
        Tap t = tap; if (t != null) { try { t.onPcm(rate, pcm, n); } catch (Exception e) { } }
        Tap dt = decTap; if (dt != null) { try { dt.onPcm(rate, pcm, n); } catch (Exception e) { } }
        float g = mute ? 0f : volume * volume * 1.6f * duck;
        for (int i = 0; i < n; i++) { int x = Math.round(pcm[i] * g); pcm[i] = (short) Math.max(-32768, Math.min(32767, x)); }
        // 1.01 : écriture sans attente dans une mémoire de 0,4 s ; si elle est pleine (rafale réseau), le surplus est jeté.
        // (la 1.00 comptait le retard sur la position de lecture : quand la piste se mettait en veille, plus rien n'était écrit = aucun son)
        int w = track.write(pcm, 0, n, AudioTrack.WRITE_NON_BLOCKING); if (w > 0) written += w;
        if (monOn) {
            for (int i = 0; i < n; i++) monOut = Math.max(monOut, Math.abs(pcm[i]));
            if (w < n) monN += n - Math.max(0, w);
            long now = System.currentTimeMillis();
            if (now - monT >= 2000) {
                if (monT != 0) DiagLog.add(String.format(java.util.Locale.ROOT, "Ecoute de controle : entree %.1f dBFS, gain auto %.1f dB, sortie %.1f dBFS, %d Hz, echantillons jetes %d, mute %b",
                    20 * Math.log10(Math.max(1, monIn) / 32768.0), 20 * Math.log10(Math.max(1e-6, agcGain)), 20 * Math.log10(Math.max(1, monOut) / 32768.0), rate, monN, mute));
                monT = now; monIn = monOut = 0; monN = 0;
            }
        }
        if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) { try { track.play(); } catch (Exception e) { } }
    }

    private void openAudio(int rate) {
        closeAudio();
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try {
            track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(min * 2, (int) (rate * (0.4 + bufMs / 1000.0)) * 2)).setTransferMode(AudioTrack.MODE_STREAM).build();
            short[] pre = new short[rate / 10 + rate * bufMs / 1000]; track.write(pre, 0, pre.length, AudioTrack.WRITE_NON_BLOCKING); written = pre.length;   // 100 ms d'avance contre les à-coups du Wi-Fi
            track.play(); trackRate = rate;
        } catch (Exception e) { track = null; msg("Son impossible : " + e.getMessage()); }
    }

    private void closeAudio() { if (track != null) { try { track.stop(); track.release(); } catch (Exception e) { } track = null; trackRate = 0; } }

    // ---------- REC : son reçu (avant le volume) en WAV ----------
    private java.io.RandomAccessFile wav; private long wavData; private int wavRate;
    volatile java.io.File recFile;
    boolean recording() { return wav != null; }

    synchronized void recStart(java.io.File f) throws IOException {
        recStop(); wav = new java.io.RandomAccessFile(f, "rw"); wav.setLength(0); wav.write(new byte[44]); wavData = 0; wavRate = 0; recFile = f;
    }

    private synchronized void recWrite(byte[] d, int off, int len, int rate) {
        if (wav == null) return;
        if (wavRate == 0) wavRate = rate; else if (rate != wavRate) return;
        try { wav.write(d, off, len); wavData += len; } catch (IOException e) { recStop(); msg(Lang.T("REC arrêté : ", "REC stopped: ") + e.getMessage()); }
    }

    /** Arrête l'enregistrement et écrit l'en-tête WAV ; rend la durée en secondes. */
    synchronized double recStop() {
        if (wav == null) return 0;
        double sec = wavRate > 0 ? wavData / 2.0 / wavRate : 0;
        try {
            int rate = wavRate > 0 ? wavRate : 24000;
            ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
            h.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt((int) (36 + wavData)).put("WAVE".getBytes(StandardCharsets.US_ASCII));
            h.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
            h.put("data".getBytes(StandardCharsets.US_ASCII)).putInt((int) wavData);
            wav.seek(0); wav.write(h.array()); wav.close();
        } catch (IOException e) { }
        wav = null; return sec;
    }

    // ---------- PTT et micro ----------
    void pttOn() {
        if (!connected || ptt) return;
        ptt = true; pttT0 = System.currentTimeMillis(); cmd("ptt 1"); cmd("ping");
        micTh = new Thread(this::micLoop, "pcl-mic"); micTh.start();
    }

    void pttOff() {
        if (!ptt) return;
        ptt = false; cmd("ptt 0");
        Thread m = micTh; micTh = null; if (m != null) try { m.join(500); } catch (InterruptedException e) { }
    }

    @SuppressWarnings("MissingPermission")
    private void micLoop() {
        final int mode = audioMode, rate = mode == 2 ? 8000 : 16000, chunk = rate / 50;   // paquets de 20 ms ; 8 kHz en très économe
        Adpcm.State st = new Adpcm.State();
        AudioRecord rec = null;
        try {
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, chunk * 8));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) { msg("Micro indisponible (autorisation ?)"); return; }
            rec.startRecording(); short[] b = new short[chunk];
            while (ptt && run) {
                int n = rec.read(b, 0, chunk); if (n <= 0) continue;
                if (mode >= 1) { send('J', Adpcm.encode(st, rate, b, n)); continue; }
                ByteBuffer o = ByteBuffer.allocate(4 + n * 2).order(ByteOrder.LITTLE_ENDIAN); o.putInt(rate);
                for (int i = 0; i < n; i++) o.putShort(b[i]);
                send('K', o.array());
            }
        } catch (Exception e) { msg("Micro : " + e.getMessage()); }
        finally { if (rec != null) { try { rec.stop(); } catch (Exception e) { } rec.release(); } }
    }

    static String sha256Hex(String s) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder(); for (byte x : h) b.append(String.format("%02x", x & 255)); return b.toString();
        } catch (Exception e) { return ""; }
    }
}
