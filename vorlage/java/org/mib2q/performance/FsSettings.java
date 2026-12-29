// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Einstellungen von "Performance" und die gemerkten Hoechstwerte.
 *
 * Zwei kleine Dateien im Ordner von FsFiles (/mnt/persist/mib2q-performance): kaputt, fehlend oder voller Speicher = Standardwerte
 * bzw. nur bis zum Neustart gemerkt. Geschrieben wird nur bei Aenderung (flush aus Hintergrund-Faeden, nie im Faden des MMI),
 * Hoechstwerte hoechstens alle 2 Minuten sowie beim Verlassen des Bildschirms und bei Zuendung aus.
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

import java.util.Hashtable;
import java.util.StringTokenizer;

final class FsSettings {

    static final String FILE = "performance.cfg";
    static final String PEAKS_FILE = "performance.peaks";
    static final long PEAKS_EVERY_MS = 120000L;
    private static final int MAX_BYTES = 4000;

    static final int HEADING = 0, SWITCH = 1, SELECT = 2, ACTION = 3, INFO = 4, NUMBER = 5, IP = 6;
    static final String[] KINDS = { "heading", "switch", "select", "action", "info", "number", "ip" };

    static final class Def {
        String key, fallback, unit = "";
        int kind, min, max, step;
        String[] values = new String[0], texts = new String[0];
        boolean confirm;

        /** Gueltiger Wert oder null. */
        String clean(String v) {
            if (v == null) {
                return null;
            }
            if (kind == SWITCH) {
                return "0".equals(v) || "1".equals(v) ? v : null;
            }
            if (kind == SELECT) {
                return index(v) >= 0 ? v : null;
            }
            if (kind == NUMBER) {
                try {
                    int n = Integer.parseInt(v);
                    return n >= min && n <= max ? String.valueOf(n) : null;
                } catch (NumberFormatException e) {
                    return null;
                }
            }
            if (kind == IP) {
                int[] p = octets(v);
                return p == null ? null : p[0] + "." + p[1] + "." + p[2] + "." + p[3];
            }
            return null;                             /* Knoepfe und Anzeigen haben keinen Wert */
        }

        int index(String v) {
            for (int i = 0; i < values.length; i++) {
                if (values[i].equals(v)) {
                    return i;
                }
            }
            return -1;
        }
    }

    static final class Row {
        int type;
        String label = "";
        Def def;                                     /* null = Ueberschrift */
    }

    private static final Def[] DEFS = {
        flag("obd.show", "1"),
        select("plug.addr_mode", new String[] { "auto", "manual" }, new String[] { "Automatisch", "Von Hand" }),
        value("plug.ip", IP, "192.168.0.10"),
        select("plug.search", new String[] { "ign", "start", "manual" },
                new String[] { "Bei Z\u00fcndung an", "Nur nach dem Start", "Nur von Hand" }),
        number("plug.delay", 10, 0, 120, 5, "s"),
        number("plug.interval", 30, 10, 600, 10, "s"),
        number("plug.duration", 5, 1, 60, 1, "min"),
        value("plug.status", INFO, ""), value("plug.detail", INFO, ""), value("plug.address", INFO, ""), value("plug.last", INFO, ""),
        value("plug.reconnect", ACTION, ""), value("plug.disconnect", ACTION, ""),
        value("diag.read", ACTION, ""), value("diag.state", INFO, ""),
        value("peak.g_up", INFO, ""), value("peak.g_down", INFO, ""), value("peak.g_left", INFO, ""), value("peak.g_right", INFO, ""),
        value("peak.boost", INFO, ""), value("peak.gearoil", INFO, ""),
        confirm("peak.reset"), confirm("settings.reset")
    };

    private static Hashtable values;                 /* nur abweichend gesetzte Werte */
    private static boolean dirty;

    private static float boost = Float.NaN, gearoil = Float.NaN;
    private static boolean peaksLoaded, peaksNow;
    private static String peaksWritten = "";
    private static long peaksAt;

    private FsSettings() {}

    private static Def value(String key, int kind, String fallback) {
        Def d = new Def();
        d.key = key;
        d.kind = kind;
        d.fallback = fallback;
        return d;
    }

    private static Def flag(String key, String fallback) {
        return value(key, SWITCH, fallback);
    }

    private static Def confirm(String key) {
        Def d = value(key, ACTION, "");
        d.confirm = true;
        return d;
    }

    private static Def select(String key, String[] values, String[] texts) {
        Def d = value(key, SELECT, values[0]);
        d.values = values;
        d.texts = texts;
        return d;
    }

    private static Def number(String key, int fallback, int min, int max, int step, String unit) {
        Def d = value(key, NUMBER, String.valueOf(fallback));
        d.min = min;
        d.max = max;
        d.step = step;
        d.unit = unit;
        return d;
    }

    static Def[] defs() {
        return DEFS;
    }

    static Def def(String key) {
        for (int i = 0; i < DEFS.length; i++) {
            if (DEFS[i].key.equals(key)) {
                return DEFS[i];
            }
        }
        return null;
    }

    static int[] octets(String v) {
        StringTokenizer st = new StringTokenizer(v == null ? "" : v, ".", false);
        if (v == null || v.length() > 15 || st.countTokens() != 4) {
            return null;
        }
        int[] p = new int[4];
        for (int i = 0; i < 4; i++) {
            try {
                p[i] = Integer.parseInt(st.nextToken());
            } catch (NumberFormatException e) {
                return null;
            }
            if (p[i] < 0 || p[i] > 255) {
                return null;
            }
        }
        return p;
    }

    /* ---------------- Einstellungen ---------------- */

    private static void load() {
        if (values != null) {
            return;
        }
        values = new Hashtable();
        StringTokenizer st = new StringTokenizer(text(FILE), "\r\n");
        while (st.hasMoreTokens()) {
            String line = st.nextToken();
            int eq = line.indexOf('=');
            Def d = eq > 0 ? def(line.substring(0, eq)) : null;
            String v = d == null ? null : d.clean(line.substring(eq + 1));
            if (v != null) {
                values.put(d.key, v);
            }
        }
    }

    private static String text(String file) {
        try {
            String s = FsFiles.read(file, MAX_BYTES);
            return s == null ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    /** Der Wert einer Einstellung, immer gueltig; unbekannter Schluessel = "". */
    static synchronized String get(String key) {
        load();
        Object v = values.get(key);
        Def d = def(key);
        return v != null ? (String) v : d == null ? "" : d.fallback;
    }

    /** Der selbst eingestellte Wert oder null. */
    static synchronized String chosen(String key) {
        load();
        return (String) values.get(key);
    }

    static boolean on(String key) {
        return "1".equals(get(key));
    }

    static int number(String key) {
        try {
            return Integer.parseInt(get(key));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** false = ungueltig, nichts geaendert. */
    static synchronized boolean set(String key, String v) {
        load();
        Def d = def(key);
        String c = d == null ? null : d.clean(v);
        if (c == null) {
            return false;
        }
        if (!c.equals(values.get(key))) {
            values.put(key, c);
            dirty = true;
        }
        return true;
    }

    static synchronized void resetAll() {
        load();
        values.clear();
        dirty = true;
    }

    /* ---------------- Hoechstwerte ---------------- */

    private static void loadPeaks() {
        if (peaksLoaded) {
            return;
        }
        peaksLoaded = true;
        float[] g = new float[4];
        StringTokenizer st = new StringTokenizer(text(PEAKS_FILE), "\r\n");
        while (st.hasMoreTokens()) {
            String line = st.nextToken();
            int eq = line.indexOf('=');
            float v = Float.NaN;
            try {
                v = eq > 0 ? Float.parseFloat(line.substring(eq + 1)) : Float.NaN;
            } catch (NumberFormatException e) {
                continue;
            }
            if (!(v >= -60f && v <= 250f)) {
                continue;
            }
            String k = eq > 0 ? line.substring(0, eq) : "";
            if ("up".equals(k)) {
                g[0] = v;
            } else if ("down".equals(k)) {
                g[1] = v;
            } else if ("left".equals(k)) {
                g[2] = v;
            } else if ("right".equals(k)) {
                g[3] = v;
            } else if ("boost".equals(k)) {
                boost = max(boost, v);
            } else if ("gearoil".equals(k)) {
                gearoil = max(gearoil, v);
            }
        }
        GForce.restore(g[0], g[1], g[2], g[3]);
        peaksWritten = text(PEAKS_FILE);      /* was auf der Platte steht: nur Neues wird geschrieben */
    }

    private static float max(float a, float b) {
        return b == b && !(a >= b) ? b : a;
    }

    /** Aus dem DSI-Rueckruf: nur Vergleiche, keine Datei. */
    static synchronized void sample(float boostNow, float gearoilNow) {
        boost = max(boost, boostNow);
        gearoil = max(gearoil, gearoilNow);
    }

    private static String peaks() {
        float[] g = GForce.peaks();
        return "up=" + g[0] + "\ndown=" + g[1] + "\nleft=" + g[2] + "\nright=" + g[3]
                + (boost == boost ? "\nboost=" + boost : "") + (gearoil == gearoil ? "\ngearoil=" + gearoil : "") + "\n";
    }

    /** "0,54 g", "1,20 bar", "95 \u00b0C", "--". */
    static synchronized String peak(String key) {
        loadPeaks();
        float[] g = GForce.peaks();
        if ("peak.boost".equals(key)) {
            return boost == boost ? two(boost) + " bar" : "--";
        }
        if ("peak.gearoil".equals(key)) {
            return gearoil == gearoil ? Math.round(gearoil) + " \u00b0C" : "--";
        }
        int i = "peak.g_up".equals(key) ? 0 : "peak.g_down".equals(key) ? 1 : "peak.g_left".equals(key) ? 2 : 3;
        return two(g[i] / GForce.G) + " g";
    }

    private static String two(float v) {
        int h = Math.round(Math.abs(v) * 100f);
        return (v < 0 && h > 0 ? "-" : "") + (h / 100) + "," + (h / 10 % 10) + (h % 10);
    }

    static synchronized void resetPeaks() {
        loadPeaks();
        GForce.reset();
        boost = Float.NaN;
        gearoil = Float.NaN;
        peaksNow = true;
    }

    /** Beim naechsten flush() auch die Hoechstwerte schreiben (Zuendung aus). */
    static synchronized void peaksSoon() {
        peaksNow = true;
    }

    private static final Object WRITING = new Object();  /* geschrieben wird ohne das Klassen-Schloss: DSI und MMI warten nie */

    /** Aus einem Hintergrund-Faden: schreibt nur, was sich geaendert hat. now = Hoechstwerte nicht erst abwarten. Wirft nie. */
    static void flush(boolean now) {
        try {
            synchronized (WRITING) {
                String[] out = pending(now);
                if (out[0] != null) {
                    FsFiles.write(FILE, out[0]);
                }
                if (out[1] != null) {
                    FsFiles.write(PEAKS_FILE, out[1]);
                }
            }
        } catch (Throwable t) {
            Log.e("Fs", "Einstellungen speichern", t);
        }
    }

    /* {Einstellungen, Hoechstwerte} zum Schreiben, je null = nichts */
    private static synchronized String[] pending(boolean now) {
        String[] out = new String[2];
        if (dirty) {
            dirty = false;                           /* auch bei vollem Speicher: kein Dauerschreiben */
            StringBuffer b = new StringBuffer();
            for (int i = 0; i < DEFS.length; i++) {
                Object v = values.get(DEFS[i].key);
                if (v != null) {
                    b.append(DEFS[i].key).append('=').append(v).append('\n');
                }
            }
            out[0] = b.toString();
        }
        loadPeaks();
        String p = peaks();
        long t = System.currentTimeMillis();
        if (!p.equals(peaksWritten) && (now || peaksNow || t - peaksAt >= PEAKS_EVERY_MS || t < peaksAt)) {
            peaksWritten = p;
            peaksAt = t;
            out[1] = p;
        }
        peaksNow = false;
        return out;
    }

    /** Nur Tests: wie nach einem Neustart. */
    static synchronized void forget() {
        values = null;
        dirty = false;
        peaksLoaded = false;
        peaksNow = false;
        peaksWritten = "";
        peaksAt = 0L;
        boost = Float.NaN;
        gearoil = Float.NaN;
        GForce.reset();
    }
}
