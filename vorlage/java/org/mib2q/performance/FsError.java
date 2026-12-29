// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Ein Fehler beim Bauen, Zeichnen oder bei einer Aktion wird als kurze Zeile ins Protokoll (Log) geschrieben.
 * Festgehalten werden nur der Ort im Programm und der Name der Fehlerart.
 * Je Zuendung: jeder Fehler einmal, hoechstens MAX verschiedene.
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

final class FsError {

    static final int MAX = 6;                            /* je Zuendung */
    static final int MAX_TOTAL = 20;                      /* je MMI-Start */

    private static int cycle = 1;
    private static int count = 0;
    private static int total = 0;
    private static String line = "";

    private FsError() {}

    /* Fehler aus Log.e. Hier wird nur gemerkt (eigenes Schloss, ruft nichts auf - Log.e kommt auch aus gesperrten Stellen). */
    private static final java.util.Vector QUEUE = new java.util.Vector();

    static void queue(String tag, Throwable t) {
        try {
            if (t == null || t instanceof java.io.IOException) {
                return;                                  /* Verbindung weg ist kein Programmfehler */
            }
            String where = tag == null ? "?" : tag.substring(tag.lastIndexOf('.') + 1);
            String c = t.getClass().getName();
            String what = where + " " + c.substring(c.lastIndexOf('.') + 1);
            synchronized (QUEUE) {
                if (QUEUE.size() < MAX && !QUEUE.contains(what)) {
                    QUEUE.addElement(what);
                }
            }
        } catch (Throwable ignored) {
            /* nie stoeren */
        }
    }

    /** Aus dem Hintergrund-Faden. */
    static void drain() {
        String[] out;
        synchronized (QUEUE) {
            out = new String[QUEUE.size()];
            QUEUE.copyInto(out);
            QUEUE.removeAllElements();
        }
        for (int i = 0; i < out.length; i++) {
            report(out[i], null);
        }
    }

    static synchronized void reset() {                   /* nur Tests */
        cycle = 1;
        count = 0;
        total = 0;
        line = "";
        synchronized (QUEUE) {
            QUEUE.removeAllElements();
        }
    }

    static synchronized void newCycle() {
        cycle++;
        count = 0;
        line = "";
    }

    static synchronized void report(String where, Throwable t) {
        try {
            String what = where;
            if (t != null) {
                String c = t.getClass().getName();
                what = what + " " + c.substring(c.lastIndexOf('.') + 1);
            }
            if (count >= MAX || total >= MAX_TOTAL || (line + ";").indexOf(" " + what + ";") >= 0) {
                return;
            }
            count++;
            total++;
            line = (count == 1 ? "z" + cycle : line + ";") + " " + what;
            Log.i("Fehler", line);
        } catch (Throwable ignored) {
            /* nie stoeren */
        }
    }
}
