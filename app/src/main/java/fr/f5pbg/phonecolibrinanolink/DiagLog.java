package fr.f5pbg.phonecolibrinanolink;

/** Journal de diagnostic (repris de PhoneSDRLink) : ici, simple journal Android (adb logcat -s PhoneColibrinanoLink). */
final class DiagLog {
    static void add(String s) { android.util.Log.i("PhoneColibrinanoLink", s == null ? "" : s); }
}
