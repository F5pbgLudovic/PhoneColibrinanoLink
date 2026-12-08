package fr.f5pbg.phonecolibrinanolink;

/**
 * IMA ADPCM 4 bits, identique à celui de ColibrinanoLink (remote.inc) : chaque paquet se décode seul.
 * Paquet : u32 cadence, u16 nombre d'échantillons, i16 prédicteur, u8 index, u8 0, puis 4 bits par échantillon (le premier dans les bits bas).
 */
final class Adpcm {
    private static final int[] IDX = { -1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8 };
    private static final int[] STEP = { 7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767 };

    static final class State { int pred, idx; }

    static byte[] encode(State st, int rate, short[] x, int n) {
        n = Math.min(n, 65535);
        byte[] o = new byte[10 + (n + 1) / 2];
        o[0] = (byte) rate; o[1] = (byte) (rate >> 8); o[2] = (byte) (rate >> 16); o[3] = (byte) (rate >> 24);
        o[4] = (byte) n; o[5] = (byte) (n >> 8); o[6] = (byte) st.pred; o[7] = (byte) (st.pred >> 8); o[8] = (byte) st.idx; o[9] = 0;
        for (int i = 0; i < n; i++) {
            int step = STEP[st.idx], diff = x[i] - st.pred, code = 0; if (diff < 0) { code = 8; diff = -diff; }
            int dq = step >> 3;
            if (diff >= step) { code |= 4; diff -= step; dq += step; }
            if (diff >= step >> 1) { code |= 2; diff -= step >> 1; dq += step >> 1; }
            if (diff >= step >> 2) { code |= 1; dq += step >> 2; }
            st.pred += (code & 8) != 0 ? -dq : dq; st.pred = Math.max(-32768, Math.min(32767, st.pred));
            st.idx = Math.max(0, Math.min(88, st.idx + IDX[code]));
            if ((i & 1) != 0) o[10 + i / 2] |= (byte) (code << 4); else o[10 + i / 2] = (byte) code;
        }
        return o;
    }

    static short[] decode(byte[] d) {
        if (d.length < 10) return null;
        int n = (d[4] & 255) | ((d[5] & 255) << 8);
        int pred = (short) ((d[6] & 255) | ((d[7] & 255) << 8)), idx = Math.min(88, d[8] & 255);
        if (d.length < 10 + (n + 1) / 2) return null;
        short[] y = new short[n];
        for (int i = 0; i < n; i++) {
            int b = d[10 + i / 2] & 255, code = (i & 1) != 0 ? b >> 4 : b & 15, step = STEP[idx], dq = step >> 3;
            if ((code & 4) != 0) dq += step; if ((code & 2) != 0) dq += step >> 1; if ((code & 1) != 0) dq += step >> 2;
            pred += (code & 8) != 0 ? -dq : dq; pred = Math.max(-32768, Math.min(32767, pred));
            idx = Math.max(0, Math.min(88, idx + IDX[code])); y[i] = (short) pred;
        }
        return y;
    }
}
