// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * "Performance" schaltet sich nach dem ERSTEN Problem beim Oeffnen selbst ab und bleibt aus - bis eine neue Jar installiert ist
 * (das Feld "build" aendert sich) oder die Datei geloescht wird.
 *
 * So wird ein Problem erkannt: beim Oeffnen steht "offen" in der Datei; erst wenn das MMI den Bildschirm eine Weile traegt oder er ordentlich
 * verlassen wird, steht wieder "frei" darin. Findet der naechste MMI-Start noch "offen", hat das Oeffnen ihn nicht ueberlebt. Ein
 * abgefangener Fehler beim Oeffnen oder Zeichnen sperrt sofort.
 *
 * Grenze, ehrlich: Laesst sich eine ersetzte Audi-Klasse selbst nicht laden, greift auch das nicht.
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

import de.audi.atip.hmi.event.RunnableEvent;
import de.esolutions.hmi.widgets.audi.base.AbstractWidget;

final class FsLock {

    static final String FILE = "performance.sperre";
    static String build = "v1";                        /* bei jeder neuen Jar aendern: dann ist die Sperre wieder offen */
    static long healthyMs = 6000L;                      /* nur Tests kuerzen das */

    private static boolean decided = false;
    private static boolean shut = false;
    private static boolean pending = false;              /* "offen" steht in der Datei */
    private static int turn = 0;                         /* jede neue Uhr, jedes "gut" macht aeltere ungueltig */

    private FsLock() {}

    static synchronized void forget() {                  /* nur Tests: wie ein neuer MMI-Start */
        decided = false;
        shut = false;
        pending = false;
        turn++;
    }

    private static String key() {
        return build + "\n";
    }

    /** true = "Performance" ist abgeschaltet. Wirft nie. */
    static synchronized boolean locked() {
        if (!decided) {
            decided = true;
            try {
                String s = FsFiles.read(FILE, 200);
                String k = key();
                if (s != null && s.startsWith(k)) {
                    String state = s.substring(k.length());
                    if (state.startsWith("offen")) {
                        lock("Oeffnen abgebrochen");
                    } else if (state.startsWith("zu")) {
                        shut = true;
                    }
                }
            } catch (Throwable t) {
                shut = true;                             /* im Zweifel aus */
            }
        }
        return shut;
    }

    /** Der Bildschirm wird jetzt gebaut oder gezeigt. false = lassen (gesperrt, oder der Schutz ist nicht schreibbar). */
    static synchronized boolean opening() {
        if (locked() || !FsFiles.write(FILE, key() + "offen")) {
            return false;
        }
        pending = true;
        turn++;
        return true;
    }

    /** Gut gegangen (oder gar nicht erst geoeffnet). */
    static synchronized void ok() {
        turn++;
        if (!locked()) {
            FsFiles.write(FILE, "frei");
            pending = false;
        }
    }

    /**
     * Nach "millis" (eigener Faden, unabhaengig von der Uhrzeit) ueber den Faden des MMI "gut": haengt oder fehlt der, bleibt "offen" stehen.
     * Jede neue Uhr ersetzt die aeltere.
     */
    static synchronized void settle(final long millis) {
        final int mine = ++turn;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(millis);
                    AbstractWidget.hmiService.getEventDispatcher().postEvent(new RunnableEvent(new Runnable() {
                        public void run() {
                            due(mine);
                        }
                    }));
                } catch (Throwable e) {
                    /* dann bleibt "offen" stehen */
                }
            }
        }, "performance-lock");
        t.setDaemon(true);
        t.start();
    }

    private static synchronized void due(int mine) {
        if (mine == turn) {
            ok();
        }
    }

    /** Ein abgefangener Fehler: sperrt nur, solange das Oeffnen noch laeuft - ein spaeterer Aussetzer ist kein Oeffnen-Problem. */
    static synchronized void problem(String why) {
        if (pending) {
            lock(why);
        }
    }

    /** Problem: ab sofort und bis zur naechsten Jar aus. */
    static synchronized void lock(String why) {
        decided = true;
        shut = true;
        try {
            FsFiles.write(FILE, key() + "zu " + why);
            Log.i("Fs", "gesperrt: Performance hat sich abgeschaltet (" + why + ")");
        } catch (Throwable ignored) {
            /* nie stoeren */
        }
    }
}
