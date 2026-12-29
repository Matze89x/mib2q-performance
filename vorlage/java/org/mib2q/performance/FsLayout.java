// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Wo auf dem Bildschirm was steht - reine Rechnung ohne MMI-Klassen, damit ein Test Ueberlappungen und abgeschnittene Texte findet.
 * Jedes Feld ist {x, y, breite, hoehe}. Rundinstrument und Balkenanzeigen (Oel, Ladedruck) sind Vorlagen des Fahrzeugs: ihre Groesse ist hier
 * geschaetzt (aus den Abstaenden der Sportanzeige), nicht gemessen.
 */
package org.mib2q.performance;

final class FsLayout {

    static final int CHAR = 14;                  /* vorsichtige Breite je Zeichen der Menueschrift */
    static final float RING_SCALE = 1.15f;
    static final int RING = 230;                 /* Flaeche eines Rundinstruments samt Vergroesserung */
    static final int BAR_W = 300, BAR_H = 108;   /* Flaeche einer Balkenanzeige */

    int[] title = { 70, 26, 930, 34 };
    int[] hint = { 70, 405, 930, 28 };
    final int[][] menu = new int[FsModel.MENU_SLOTS][];
    final int[][] name = new int[FsModel.CELLS][];
    final int[][] value = new int[FsModel.CELLS][];
    final int[][] bar = new int[FsModel.CELLS][];
    final int[][] art = new int[FsModel.GAUGES][];
    final int[][] caption = new int[FsModel.GAUGES][];
    final int[][] number = new int[FsModel.GAUGES][];     /* Ring: eigene Zeile; Balkenanzeige: null (Name und Wert in caption) */

    final int[][] button = new int[FsModel.CELLS][];      /* gerahmter Knopf hinter name[i] */
    int[] dot;                                            /* Anzeigepunkt des Steckers */
    int[] detail;                                         /* Adresse und Protokoll */
    int[] thumb;                                          /* Fehlerliste: Laufleiste */

    /* Liste wie die originalen Einstellungsseiten. null = nicht zu sehen */
    int[] crumb;                                          /* Titel: uebergeordnete Seite vor dem Pfeil */
    int[] arrow;
    int[] dial;                                           /* das Zierrad rechts */
    int[] frame;                                          /* heller Rahmen der gewaehlten Zeile */
    final int[][] drop = new int[FsModel.CELLS][];        /* dunkles Feld (Auswahl, Zahl, Knopf) */
    final int[][] check = new int[FsModel.CELLS][];
    final int[][] triangle = new int[FsModel.CELLS][];

    static final int ARROW_X = 472;
    static final int DOT = 20;
    static final int FAULT_TOP = 160, FAULT_STEP = 38;

    /* "Performance <Pfeil> Einstellungen": getrennt am letzten " - " */
    static String[] crumbs(String title) {
        int cut = title == null ? -1 : title.lastIndexOf(" - ");
        if (cut < 0) {
            return new String[] { "", title };
        }
        String parent = title.substring(0, cut);             /* in der Auswahl nur eine Stufe: "Einstellungen <Pfeil> Zeile" */
        int up = parent.lastIndexOf(" - ");
        return new String[] { up < 0 ? parent : parent.substring(up + 3), title.substring(cut + 3) };
    }

    private void head(FsModel.View v) {
        if (crumbs(v.title)[0].length() == 0) {
            return;
        }
        crumb = box(70, 26, ARROW_X - 14 - 70, 34);
        arrow = box(ARROW_X, 35, 32, 15);
        title = box(ARROW_X + 46, 26, RIGHT - ARROW_X - 46, 34);
    }

    /* Knopf mit mittigem Text */
    private void key(int i, int x, int y, int w, int h) {
        button[i] = box(x, y, w, h);
        drop[i] = button[i];
        name[i] = box(x + 8, y + (h - Math.min(h, 32)) / 2, w - 16, Math.min(h, 32));
    }

    private static int[] box(int x, int y, int w, int h) {
        return new int[] { x, y, w, h };
    }

    static final int LIST_RIGHT = 975;           /* Einstellungsliste: rechte Kante der Zeilen, dahinter die Laufleiste */

    /** Rechte Kante des Inhalts. */
    static final int RIGHT = 995;

    static int left(boolean drawer) {
        return drawer ? 80 : 330;                /* ohne Schublade steht die Seitenliste links */
    }

    /* wie die Einstellungsseiten des MMI: Name links, Wert im dunklen Feld, die gewaehlte Zeile im hellen Rahmen */
    private void menu(FsModel.View v) {
        boolean wide = v.drawer;
        int frameX = wide ? 97 : 332;
        int nameX = frameX + 12;
        int boxX = wide ? 430 : 664;
        int end = wide ? 732 : 954;
        head(v);
        hint = box(70, FsList.HINT_Y, 930, 28);
        if (wide) {
            dial = box(744, 69, 190, 190);
        }
        if (v.thumbY >= 0) {
            thumb = box(992, FsList.TOP + 2, 5, FsList.ROWS * FsList.STEP - 4);
        }
        for (int i = 0; i < FsList.ROWS; i++) {
            if (v.name[i] == null) {
                continue;
            }
            int y = FsList.TOP + i * FsList.STEP;
            int text = y + (FsList.STEP - 32) / 2 - 4;       /* die Schrift sitzt tief, so steht sie auf Hoehe von Haken und Feld */
            boolean plain = v.head[i] || v.value[i] == null || v.value[i].length() == 0 && v.box[i] < 0;
            name[i] = box(nameX, text, (v.box[i] >= 0 ? end - 40 : plain ? end : boxX - 10) - nameX, 32);
            if (v.box[i] >= 0) {
                check[i] = box(end - 30, y + (FsList.STEP - 28) / 2, 28, 28);     /* Kaestchen ganz rechts, wie bei Audi */
                if (v.value[i] != null && v.value[i].length() > 0) {
                    value[i] = box(boxX + 8, text, end - 40 - boxX - 8, 32);    /* nur ohne Kaestchen-Baustein beschriftet */
                }
            } else if (!plain) {
                if (v.drop[i]) {
                    drop[i] = box(boxX, y + 3, end + 4 - boxX, FsList.STEP - 6);     /* rechts buendig mit dem Rahmen */
                    boolean typing = v.edit && v.selectedRow == i;    /* beim Verstellen ganze Breite: die IP mit Stellenklammer ist lang */
                    value[i] = typing ? box(boxX + 8, text, end - boxX - 8, 32) : box(boxX + 12, text, end - boxX - 16, 32);     /* ohne Dreieck, wie bei Audi */
                } else {
                    value[i] = box(boxX + 12, text, end - boxX - 12, 32);
                }
            }
            if (v.selectedRow == i) {
                frame = v.edit && drop[i] != null ? drop[i] : box(frameX, y, end + 4 - frameX, FsList.STEP);
            }
        }
    }

    static FsLayout of(FsModel.View v) {
        FsLayout l = new FsLayout();
        boolean wide = v.drawer;
        int x0 = left(wide);
        int row = v.menu[FsModel.MENU_SLOTS - 1] != null ? 26 : 28;       /* alle 12 Seiten: enger, sonst bis in die Fusszeile */
        for (int i = 0; i < FsModel.MENU_SLOTS; i++) {
            if (!wide && v.menu[i] != null) {
                l.menu[i] = box(66, 86 + i * row, 260, row);
            }
        }
        if (v.mode == FsModel.MENU_VIEW) {
            l.menu(v);
        } else if (v.mode == FsModel.PLUG_VIEW) {
            /* oben der Zustand, darunter 2 x 2 grosse Knoepfe (ohne Schublade untereinander), dann die Antwort */
            l.head(v);
            l.dot = box(x0 + 16, 98, DOT, DOT);
            l.name[0] = box(x0 + 48, 92, 920 - x0, 32);
            l.detail = box(x0 + 48, 124, 920 - x0, 28);
            for (int i = 0; i < FsModel.ACTIONS; i++) {
                if (wide) {
                    l.key(2 + i, i % 2 == 0 ? 81 : 543, 166 + (i / 2) * 90, 440, 78);
                } else {
                    l.key(2 + i, 332, 156 + i * 48, 660, 44);
                }
            }
            for (int i = 0; i < 2; i++) {
                l.name[6 + i] = wide ? box(80, 340 + i * 30, 904, 30) : box(332, 346 + i * 27, 660, 27);
            }
            for (int i = 0; i < FsModel.ACTIONS; i++) {
                if (v.button[2 + i] >= FsModel.CHOSEN) {
                    l.frame = l.button[2 + i];
                }
            }
        } else if (v.mode == FsModel.FAULT_VIEW) {
            l.head(v);
            l.key(0, wide ? 312 : 442, 88, 440, 60);
            for (int i = 0; i < FsModel.FAULT_LINES; i++) {
                l.name[1 + i] = box(x0, FAULT_TOP + i * FAULT_STEP, wide ? 896 : 646, 32);
            }
            if (v.button[0] >= FsModel.CHOSEN) {
                l.frame = l.button[0];
            }
            if (v.thumbY >= 0) {
                l.thumb = box(984, FAULT_TOP, 5, FsModel.FAULT_LINES * FAULT_STEP - 6);
            }
        } else if (v.mode == FsModel.VALUES) {
            int columns = wide ? 2 : 1;
            int w = wide ? 440 : RIGHT - x0;
            for (int i = 0; i < FsModel.CELLS && i < columns * 4; i++) {
                int x = x0 + (i / 4) * 465;
                int y = 86 + (i % 4) * 76;
                l.name[i] = box(x, y, w, 26);
                l.value[i] = box(x, y + 27, w, 30);
                l.bar[i] = box(x, y + 60, w, 6);
            }
        } else if (v.mode == FsModel.ROUND) {
            int rings = 0;
            int bars = 0;
            for (int g = 0; g < FsModel.GAUGES; g++) {
                rings += v.gaugeType[g] == FsModel.RING ? 1 : 0;
                bars += v.gaugeType[g] > FsModel.RING ? 1 : 0;
            }
            int ring = 0;
            int flat = 0;
            for (int g = 0; g < FsModel.GAUGES; g++) {
                if (v.gaugeType[g] == FsModel.RING) {
                    int x = 90 + ring++ * 250;
                    l.art[g] = box(x, 92, RING, RING);
                    l.caption[g] = box(x, 336, 240, 28);
                    l.number[g] = box(x, 368, 240, 30);
                } else if (v.gaugeType[g] != FsModel.NONE) {
                    int x = rings > 0 ? 330 : 80;
                    int y = 90 + flat++ * 148;
                    l.art[g] = box(x, y, BAR_W, BAR_H);
                    l.caption[g] = box(x, y + BAR_H + 4, BAR_W, 28);
                }
            }
            int side = rings == 2 ? 590 : rings == 1 && bars == 1 ? 640 : rings == 1 ? 420 : 420;
            for (int i = 0; i < FsModel.SIDE; i++) {
                int y = 86 + i * 61;
                l.name[i] = box(side, y, RIGHT - side, 26);
                l.value[i] = box(side, y + 27, RIGHT - side, 30);
            }
        } else {
            for (int i = 0; i < FsModel.LINES; i++) {
                int y = 88 + i * 38;
                if (v.value[i] == null) {
                    l.name[i] = box(x0, y, wide ? 910 : RIGHT - x0, 32);
                } else {
                    l.name[i] = box(x0, y, wide ? 460 : 360, 32);
                    l.value[i] = wide ? box(560, y, 435, 32) : box(695, y, RIGHT - 695, 32);
                }
            }
        }
        return l;
    }
}
