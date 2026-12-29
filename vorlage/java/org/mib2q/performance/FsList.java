// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Bedienung und Inhalt einer Einstellungsseite (wie die Liste "Fahrzeugeinstellungen"), ohne MMI-Klassen.
 * Drehen = Zeile waehlen bzw. Wert aendern, Druecken = schalten / oeffnen / uebernehmen, Zurueck = Aenderung verwerfen.
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

final class FsList {

    static final int ROWS = 6;                       /* sichtbare Zeilen; darunter bleibt Platz fuer Rueckfrage und Antwort */
    static final int STEP = 46, TOP = 88;
    static final int HINT_Y = TOP + ROWS * STEP + 4;   /* noch auf der Glasplatte */
    static final long CONFIRM_MS = FsModel.CONFIRM_MS, CONFIRM_MIN_MS = FsModel.CONFIRM_MIN_MS;

    private static final int LIST = 0, PICK = 1, NUMBER = 2, IP = 3;

    private FsSettings.Row[] rows = new FsSettings.Row[0];
    private int cursor;                              /* Zeilennummer, nie eine Ueberschrift */
    private int first;
    private int mode;
    private int choice;                              /* PICK: Eintrag, NUMBER: Wert */
    private final int[] digits = new int[12];
    private int at;                                  /* IP: Stelle 0..11 */
    private long armedAt;
    private String said = "";

    private FsSettings.Row[] all = new FsSettings.Row[0];

    /** ohne Zwischenueberschriften (die Listen von Audi haben keine); bei "OBD anzeigen" aus ohne alles zum Stecker. */
    private static FsSettings.Row[] shown(FsSettings.Row[] r) {
        boolean obd = FsSettings.on("obd.show");
        boolean way = false;                             /* ohne den Schalter auf der Seite wird nichts versteckt */
        for (int i = 0; i < r.length; i++) {
            way |= r[i].def != null && "obd.show".equals(r[i].def.key);
        }
        java.util.Vector kept = new java.util.Vector();
        for (int i = 0; i < r.length; i++) {
            if (r[i].def != null && (obd || !way || !(r[i].def.key.startsWith("plug.") || r[i].def.key.startsWith("diag.")))) {
                kept.addElement(r[i]);
            }
        }
        FsSettings.Row[] out = new FsSettings.Row[kept.size()];
        kept.copyInto(out);
        return out;
    }

    /** Der Schalter "OBD anzeigen" wurde umgelegt: Liste neu, der Rahmen bleibt auf derselben Zeile. */
    void refresh() {
        FsSettings.Row at = cursor >= 0 && cursor < rows.length ? rows[cursor] : null;
        rows = shown(all);
        cursor = next(-1, 1);
        for (int i = 0; i < rows.length; i++) {
            if (rows[i] == at) {
                cursor = i;
            }
        }
        first = 0;
    }

    /** Neue Seite (oder Seitenwechsel): von vorn. */
    void open(FsSettings.Row[] r) {
        all = r == null ? new FsSettings.Row[0] : r;
        rows = shown(all);
        cursor = next(-1, 1);
        first = 0;
        cancel();
        said = "";
    }

    boolean editing() {
        return mode != LIST;
    }

    void cancel() {
        mode = LIST;
        armedAt = 0L;
    }

    private int next(int from, int step) {
        for (int i = from + step; i >= 0 && i < rows.length; i += step) {
            if (rows[i].def != null) {
                return i;
            }
        }
        return from < 0 ? 0 : from;
    }

    void turn(int n) {
        if (rows.length == 0) {
            return;
        }
        int step = n < 0 ? -1 : 1;
        for (int k = 0; k < Math.abs(n) && k < 100; k++) {
            if (mode == LIST) {
                cursor = next(cursor, step);
                armedAt = 0L;
                said = "";
            } else if (mode == PICK) {
                choice = Math.max(0, Math.min(rows[cursor].def.values.length - 1, choice + step));
            } else if (mode == NUMBER) {
                FsSettings.Def d = rows[cursor].def;
                choice = Math.max(d.min, Math.min(d.max, choice + step * d.step));
            } else {
                digit(step);
            }
        }
    }

    /* eine Stelle der IP drehen; ein Block ist hoechstens 255, dahinter liegende Stellen werden notfalls gesenkt */
    private void digit(int step) {
        int o = at / 3 * 3;
        int max = at == o ? 2 : digits[o] == 2 && (at == o + 1 || digits[o + 1] == 5) ? 5 : 9;
        digits[at] = (digits[at] + step + max + 1) % (max + 1);
        if (digits[o] == 2) {
            digits[o + 1] = Math.min(digits[o + 1], 5);
            if (digits[o + 1] == 5) {
                digits[o + 2] = Math.min(digits[o + 2], 5);
            }
        }
    }

    /** Druecken. Rueckgabe: Schluessel einer auszufuehrenden Aktion oder null. */
    String press(long now) {
        if (cursor < 0 || cursor >= rows.length || rows[cursor].def == null) {
            return null;
        }
        FsSettings.Def d = rows[cursor].def;
        said = "";
        if (mode == PICK) {
            FsSettings.set(d.key, d.values[choice]);
            mode = LIST;
        } else if (mode == NUMBER) {
            FsSettings.set(d.key, String.valueOf(choice));
            mode = LIST;
        } else if (mode == IP) {
            if (++at >= digits.length) {
                FsSettings.set(d.key, ip(-1).replace('[', ' ').replace(']', ' ').trim());
                mode = LIST;
            }
        } else if (d.kind == FsSettings.SWITCH) {
            FsSettings.set(d.key, FsSettings.on(d.key) ? "0" : "1");
            if ("obd.show".equals(d.key)) {
                return d.key;
            }
        } else if (d.kind == FsSettings.SELECT) {
            mode = PICK;
            choice = Math.max(0, d.index(FsSettings.get(d.key)));
        } else if (d.kind == FsSettings.NUMBER) {
            mode = NUMBER;
            choice = FsSettings.number(d.key);
        } else if (d.kind == FsSettings.IP) {
            int[] p = FsSettings.octets(FsSettings.get(d.key));
            for (int i = 0; i < 4; i++) {
                digits[i * 3] = p[i] / 100;
                digits[i * 3 + 1] = p[i] / 10 % 10;
                digits[i * 3 + 2] = p[i] % 10;
            }
            mode = IP;
            at = 0;
        } else if (d.kind == FsSettings.ACTION) {
            if (d.confirm) {
                long age = now - armedAt;
                if (armedAt == 0L || age < 0 || age > CONFIRM_MS) {
                    armedAt = now;
                    return null;
                }
                if (age < CONFIRM_MIN_MS) {
                    return null;                     /* ein Doppelklick ist keine Bestaetigung */
                }
                armedAt = 0L;
            }
            return d.key;
        }
        return null;
    }

    /** Zurueck: true = hier verbraucht. */
    boolean back() {
        if (mode == LIST) {
            armedAt = 0L;
            return false;
        }
        if (mode == IP && at > 0) {
            at--;
        } else {
            mode = LIST;
        }
        return true;
    }

    void done(String what) {
        said = what;
    }

    /* "192.168.000.010" mit der Stelle mark in Klammern (-1 = ohne) */
    private String ip(int mark) {
        StringBuffer b = new StringBuffer(20);
        for (int i = 0; i < digits.length; i++) {
            if (i > 0 && i % 3 == 0) {
                b.append('.');
            }
            if (i == mark) {
                b.append('[').append(digits[i]).append(']');
            } else {
                b.append(digits[i]);
            }
        }
        return b.toString();
    }

    private static String shown(FsSettings.Def d, FsModel.Source source, long now) {
        if (d.kind == FsSettings.SWITCH) {
            return FsSettings.on(d.key) ? "ein" : "aus";
        }
        if (d.kind == FsSettings.SELECT) {
            return d.texts[Math.max(0, d.index(FsSettings.get(d.key)))];
        }
        if (d.kind == FsSettings.NUMBER) {
            return FsSettings.get(d.key) + " " + d.unit;
        }
        if (d.kind == FsSettings.IP) {
            return FsSettings.get(d.key);
        }
        if ("plug.status".equals(d.key)) {
            return FsModel.shortened(source.plugState(), 20);
        }
        if ("plug.detail".equals(d.key)) {
            String t = source.plugDetail();
            return t.length() == 0 ? "--" : FsModel.shortened(t, 19);
        }
        if ("diag.state".equals(d.key)) {
            String[] got = source.faults();
            String t = FsModel.field(got, "note");
            t = t.length() > 0 ? t : FsModel.field(got, "search");
            return t.length() == 0 ? "--" : FsModel.shortened(t, 19);
        }
        if ("plug.address".equals(d.key)) {
            String a = source.plugAddress();
            return a.length() == 0 ? "--" : FsModel.shortened(a, 20);
        }
        if ("plug.last".equals(d.key)) {
            long t = source.plugLastValueAt();
            long s = (now - t) / 1000L;
            return t == 0L || s < 0 ? "--" : s < 120 ? "vor " + s + " s" : "vor " + s / 60 + " min";
        }
        return d.kind == FsSettings.INFO ? FsSettings.peak(d.key) : "";
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max - 2) + ".." : s;
    }

    /** focus = die Seite hat den Drehknopf. */
    void fill(FsModel.View v, FsModel.Source source, boolean focus, long now) {
        v.mode = FsModel.MENU_VIEW;
        boolean wide = v.drawer;
        if (armedAt != 0L && (now - armedAt > CONFIRM_MS || now < armedAt)) {
            armedAt = 0L;
        }
        int count = rows.length;
        int cur = cursor;
        if (mode == PICK) {
            count = rows[cursor].def.texts.length;
            cur = choice;
        }
        int from = mode == PICK ? 0 : first;
        if (cur < from) {
            from = cur;
        }
        if (cur >= from + ROWS) {
            from = cur - ROWS + 1;
        }
        if (mode != PICK && from > 0 && from == cur && rows[from - 1].def == null) {
            from--;                                  /* die Ueberschrift darueber mit zeigen */
        }
        if (mode != PICK && cur == next(-1, 1)) {
            from = 0;
        }
        from = Math.max(0, Math.min(from, count - ROWS));
        if (mode != PICK) {
            first = from;
        }
        for (int i = 0; i < ROWS && from + i < count; i++) {
            int n = from + i;
            boolean sel = focus && n == cur;
            if (sel) {
                v.selectedRow = i;
            }
            if (mode == PICK) {
                v.name[i] = rows[cursor].def.texts[n];
                v.box[i] = n == Math.max(0, rows[cursor].def.index(FsSettings.get(rows[cursor].def.key))) ? 1 : 0;
                v.value[i] = "";
                continue;
            }
            FsSettings.Row r = rows[n];
            FsSettings.Def d = r.def;
            v.head[i] = d == null;
            if (d == null) {
                v.name[i] = cut(r.label, 32);
                continue;
            }
            v.name[i] = cut(r.label, d.kind == FsSettings.ACTION ? 32 : 22);      /* daneben steht die Wertspalte */
            v.drop[i] = d.kind == FsSettings.SELECT || d.kind == FsSettings.NUMBER || d.kind == FsSettings.IP;
            v.value[i] = shown(d, source, now);
            if (d.kind == FsSettings.ACTION) {
                v.button[i] = n == cursor && d.confirm && armedAt != 0L ? FsModel.ARMED : sel ? FsModel.CHOSEN : FsModel.PLAIN;
            }
            if (d.kind == FsSettings.SWITCH) {
                v.box[i] = FsSettings.on(d.key) ? 1 : 0;
            }
            if (sel && mode == NUMBER) {
                v.value[i] = "< " + choice + " " + d.unit + " >";
                v.edit = true;
            } else if (sel && mode == IP) {
                v.value[i] = ip(at);
                v.edit = true;
            } else if (n == cursor && d.confirm && armedAt != 0L) {
                v.value[i] = "Nochmal dr\u00fccken";
            }
        }
        v.thumbY = count > ROWS ? from : -1;
        v.total = count;
        if (mode == PICK) {
            v.title = v.title + " - " + rows[cursor].label;
        }
        v.hint = "";                                     /* keine Bedienhinweise, nur Rueckfrage und Antwort */
        if (mode == LIST && focus) {
            v.hint = armedAt != 0L ? "Wirklich? Nochmal dr\u00fccken (10 s)." : said.length() > 0 ? cut(said, 60) : "";
        }
    }
}
