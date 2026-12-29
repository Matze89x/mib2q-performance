// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance;

import java.io.File;
import java.io.FileWriter;

/*
 * Datei-Protokoll, standardmaessig AUS. Nur wenn die Marker-Datei da ist, wird geschrieben (liegt neben der Jar, ueberlebt Neustarts):
 *   einschalten:  touch /mnt/app/eso/hmi/lsd/jars/mib2q-performance.debug
 *   ausschalten:  rm    /mnt/app/eso/hmi/lsd/jars/mib2q-performance.debug
 *   ansehen:      cat   /mnt/app/eso/hmi/lsd/jars/mib2q-performance.log   (waechst, bis man sie loescht)
 * Achtung: /mnt/app ist auf der Einheit normalerweise nur lesbar eingehaengt.
 *
 * Java 1.2 kompatibel (J9 / MHI2Q).
 */
public final class Log {

    private static final String MARKER_PATH = "/mnt/app/eso/hmi/lsd/jars/mib2q-performance.debug";
    private static final String PATH = "/mnt/app/eso/hmi/lsd/jars/mib2q-performance.log";
    private static final Object LOCK = new Object();

    private Log() {}

    public static void i(String tag, String msg) {
        write("I", tag, msg);
    }

    public static void e(String tag, String msg, Throwable t) {
        FsError.queue(tag, t);                           /* nur merken, ruft nichts auf */
        write("E", tag, msg + (t != null ? " :: " + t.toString() : ""));
    }

    /* Marker-Datei nur alle 10 s neu pruefen statt bei JEDER Log-Zeile (spart bei "aus" den Dateizugriff komplett). */
    private static long markerCheckedMs = 0L;
    private static boolean markerPresent = false;

    private static boolean markerPresent() {
        long now = System.currentTimeMillis();
        if (now - markerCheckedMs > 10000L || now < markerCheckedMs) { /* now < ...: Uhr wurde gestellt */
            markerPresent = new File(MARKER_PATH).exists();
            markerCheckedMs = now;
        }
        return markerPresent;
    }

    public static boolean enabled() {
        return markerPresent();
    }

    private static void write(String lvl, String tag, String msg) {
        if (!markerPresent()) {
            return;
        }
        synchronized (LOCK) {
            FileWriter fw = null;
            try {
                fw = new FileWriter(PATH, true);
                StringBuffer sb = new StringBuffer(160);
                sb.append(System.currentTimeMillis());
                sb.append(' ').append(lvl).append(' ');
                sb.append(tag).append(": ").append(msg).append('\n');
                fw.write(sb.toString());
            } catch (Throwable ignored) {
                /* nie eskalieren */
            } finally {
                if (fw != null) {
                    try {
                        fw.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }
}
