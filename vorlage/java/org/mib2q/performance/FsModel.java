// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance;

/*
 * Das Datenmodell zwischen Bedienung (FsList), Aufteilung (FsLayout) und Bildschirm: ein fertiges "Bild" (View) und die Quelle (Source)
 * fuer alles, was nicht reine Werte sind. Die Seitenlogik ist nicht enthalten (siehe vorlage/README.md).
 *
 * Java 1.2 kompatibel.
 */
final class FsModel {

    static final int MENU_SLOTS = 12;            /* Seiten in der Liste links */
    static final int CELLS = 8;                  /* Werte: zwei Spalten zu 4 (ohne Schublade eine) */
    static final int SIDE = 5;                   /* Werte neben den Anzeigen */
    static final int LINES = 8;                  /* Zeilen einer Liste */
    static final int GAUGES = 2;
    static final int NONE = 0, RING = 1, OIL = 2, BOOST = 3;       /* Art der Anzeige */
    static final int ACTIONS = 4;
    static final long CONFIRM_MS = 10000L;       /* so lange gilt die Rueckfrage "Wirklich?" */
    static final long CONFIRM_MIN_MS = 700L;     /* ein Doppelklick ist keine Bestaetigung */
    static final int VALUES = 0, ROUND = 1, LINES_VIEW = 2, GMETER = 3, FREE = 4, MENU_VIEW = 5, PLUG_VIEW = 6, FAULT_VIEW = 7;
    static final int FAULT_LINES = 6;             /* Zeilen unter dem Knopf "Fehlerspeicher lesen" */
    static final int PLAIN = 1, CHOSEN = 2, ARMED = 3;      /* Knopf: normal, gewaehlt, wartet auf den zweiten Druck */
    static final int DOT_GREEN = 1, DOT_AMBER = 2, DOT_RED = 3;

    /** Ein fertiges Bild. Felder ohne Inhalt sind null / -1. */
    static final class View {
        String title;
        String hint;
        String[] menu = new String[MENU_SLOTS];
        int selected;
        boolean content;                         /* Fokus rechts */
        boolean drawer;                          /* Seiten stehen in der Schublade: keine Liste links */
        int mode;
        GForce.Shot g;                           /* nur GMETER; gehoert nicht in key(): wird getrennt neu gezeichnet */
        String[] name = new String[CELLS];       /* VALUES/ROUND: je Zelle, LINES_VIEW: je Zeile */
        String[] value = new String[CELLS];
        int[] bar = new int[CELLS];              /* 0..100, -1 = kein Balken */
        boolean[] hot = new boolean[CELLS];      /* Zeile hervorheben (ausgewaehlte Aktion) */
        int[] gaugeType = new int[GAUGES];
        String[] gaugeName = new String[GAUGES];
        String[] gaugeText = new String[GAUGES];  /* der Wert mit Einheit */
        float[] gaugeValue = new float[GAUGES];   /* Temperatur fuer die Oelanzeige */
        float[] gaugePercent = new float[GAUGES];
        float[] gaugeDigit = new float[GAUGES];
        int[] box = new int[CELLS];              /* MENU_VIEW: Kaestchen -1 keines, 0 leer, 1 angehakt */
        boolean[] head = new boolean[CELLS];     /* MENU_VIEW: Ueberschrift */
        boolean[] drop = new boolean[CELLS];     /* MENU_VIEW: Wert im dunklen Auswahlfeld */
        boolean edit;                            /* MENU_VIEW: die gewaehlte Zeile wird gerade verstellt */
        int selectedRow = -1;
        int thumbY = -1;                         /* erste sichtbare Zeile, -1 = keine Laufleiste */
        int total;
        int window;                              /* FAULT_VIEW: so viele Zeilen sind zu sehen */
        int[] button = new int[CELLS];           /* 0 = kein Knopf, sonst PLAIN, CHOSEN, ARMED; der Text steht in name */
        int dot;                                 /* PLUG_VIEW: Anzeigepunkt */
        String detail;                           /* PLUG_VIEW: Adresse und Protokoll, klein */

        View() {
            for (int i = 0; i < CELLS; i++) {
                bar[i] = -1;
                box[i] = -1;
            }
        }

        /** Gleiches Bild = nichts neu zeichnen. */
        String key() {
            StringBuffer b = new StringBuffer(256);
            b.append(title).append('|').append(hint).append('|').append(selected).append(content).append(mode).append(drawer);
            for (int i = 0; i < MENU_SLOTS; i++) {
                b.append('|').append(menu[i]);
            }
            for (int i = 0; i < CELLS; i++) {
                b.append('|').append(name[i]).append('=').append(value[i]).append(bar[i]).append(hot[i]);
            }
            for (int i = 0; i < GAUGES; i++) {
                b.append('|').append(gaugeType[i]).append(gaugeName[i]).append(gaugeValue[i]).append(gaugeText[i]).append(gaugePercent[i]).append('/').append(gaugeDigit[i]);
            }
            b.append('|').append(dot).append(detail).append(thumbY).append(',').append(total).append(',').append(window);
            for (int i = 0; i < CELLS; i++) {
                b.append(button[i]);
            }
            if (mode == MENU_VIEW) {
                b.append('|').append(edit).append(selectedRow).append(',').append(thumbY).append(',').append(total);
                for (int i = 0; i < CELLS; i++) {
                    b.append(',').append(box[i]).append(head[i]).append(drop[i]);
                }
            }
            return b.toString();
        }
    }

    /** Was die Einstellungsliste von aussen braucht (im Test ersetzbar). */
    interface Source {
        /** Zeilen "key=value" zum Fehlerspeicher ("note", "search") oder null. */
        String[] faults();

        /** Fehlerspeicher lesen (nur lesen). */
        void readFaults();

        String plugState();

        String plugDetail();

        /** Adresse des OBD-Adapters oder "". */
        String plugAddress();

        /** Zeit des letzten Werts vom Adapter in ms, 0 = noch keiner. */
        long plugLastValueAt();

        void connect();

        void disconnect();

        /** Antwort auf Verbinden/Trennen, sonst "". */
        String plugMessage();
    }

    private FsModel() {}

    /** Fuehrt die von FsList.press() gemeldete Aktion aus und setzt die Antwortzeile. */
    static void run(String key, Source source, FsList list) {
        String said = "";
        if ("plug.reconnect".equals(key)) {
            source.connect();
            said = source.plugMessage();
        } else if ("plug.disconnect".equals(key)) {
            source.disconnect();
            said = source.plugMessage();
        } else if ("diag.read".equals(key)) {
            source.readFaults();
            said = "Suche angefordert.";
        } else if ("peak.reset".equals(key)) {
            FsSettings.resetPeaks();
            said = "H\u00f6chstwerte gel\u00f6scht.";
        } else if ("settings.reset".equals(key)) {
            FsSettings.resetAll();
            list.refresh();
            said = "Einstellungen zur\u00fcckgesetzt.";
        } else if ("obd.show".equals(key)) {
            list.refresh();
            said = "Seiten links: beim n\u00e4chsten \u00d6ffnen.";
        }
        list.done(said);
    }

    static String field(String[] raw, String key) {
        for (int i = 0; raw != null && i < raw.length; i++) {
            if (raw[i].startsWith(key + "=")) {
                return raw[i].substring(key.length() + 1);
            }
        }
        return "";
    }

    static String shortened(String s, int max) {
        if (s == null || s.length() == 0) {
            return "--";
        }
        if (looksLikeVin(s)) {
            return "(ausgeblendet)";
        }
        return s.length() > max ? s.substring(0, max - 2) + ".." : s;
    }

    /* Keine Fahrgestellnummer auf dem Bild. */
    private static boolean looksLikeVin(String s) {
        int run = 0;
        boolean digit = false;
        boolean letter = false;
        for (int i = 0; i <= s.length(); i++) {
            char c = i < s.length() ? s.charAt(i) : ' ';
            boolean d = c >= '0' && c <= '9';
            boolean l = c >= 'A' && c <= 'Z';
            if (d || l) {
                run++;
                digit |= d;
                letter |= l;
            } else {
                if (run == 17 && digit && letter) {
                    return true;
                }
                run = 0;
                digit = false;
                letter = false;
            }
        }
        return false;
    }
}
