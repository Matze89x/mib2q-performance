// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Schutz vor einer Startschleife. allow() VOR dem Einhaengen der Menuezeile rufen. Bevor die Menuezeile eingehaengt wird, zaehlt eine Datei um eins hoch; laeuft das MMI danach
 * eine Weile (HEALTHY_MS), geht sie zurueck auf 0. Wurde sie LIMIT-mal hintereinander nicht zurueckgesetzt, bleibt dieser eine Start ohne Zeile;
 * beim naechsten Start wird es wieder versucht.
 *
 * Grenze, ehrlich: Laesst sich die ersetzte Klasse selbst nicht laden, greift dieser Zaehler nicht (er liegt dahinter).
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

final class FsGuard {

    static final String FILE = "performance.guard";
    static final int LIMIT = 3;
    static long healthyMs = 90000L;                      /* nur Tests kuerzen das */

    private static boolean decided = false;
    private static boolean allowed = false;

    private FsGuard() {}

    static synchronized void forget() {                  /* nur Tests */
        decided = false;
        allowed = false;
    }

    static int count() {
        String s = FsFiles.read(FILE, 8);
        if (s == null) {
            return 0;
        }
        try {
            int n = Integer.parseInt(s.trim());
            return n < 0 ? 0 : n;
        } catch (NumberFormatException e) {
            return LIMIT;                                /* unlesbar: lieber aus */
        }
    }

    /** Einmal je MMI-Start entschieden. false = nichts tun. Kann die Datei nicht geschrieben werden, bleibt es aus. */
    static synchronized boolean allow() {
        if (!decided) {
            decided = true;
            int n = count();
            allowed = FsFiles.write(FILE, String.valueOf(n < LIMIT ? n + 1 : 0)) && n < LIMIT;      /* gesperrt = nur dieser Start */
            if (allowed) {
                Thread t = new Thread(new Runnable() {
                    public void run() {
                        try {
                            Thread.sleep(healthyMs);
                            healthy();
                        } catch (Throwable e) {
                            /* dann zaehlt der Start als nicht gesund */
                        }
                    }
                }, "performance-guard");
                t.setDaemon(true);
                t.start();
            }
        }
        return allowed;
    }

    static void healthy() {
        FsFiles.write(FILE, "0");
    }
}
