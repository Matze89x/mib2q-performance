// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

import java.util.StringTokenizer;
import java.util.Vector;

/**
 * The query catalog: one line per query,
 * <pre>
 * obd-cat 1
 * id|hdr|rsp|req|every|when
 * bat_ecu|7E0|7E8|0142|60|ign
 * </pre>
 * Parsing is strict. A bad line is skipped with a reason, a wrong header or a text over 4096 characters drops the whole
 * catalog. Only read-only services get through (ObdWhitelist), and no line can carry an AT command. Java 1.2 style.
 */
final class ObdCatalog {
    static final int MAX_LINES = 40;
    static final int MAX_TEXT = 4096;
    static final int MAX_REQ_BYTES = 7;

    /** One valid catalog line plus its run time state. */
    static final class Line {
        final String id;
        final String hdr;
        final String rsp;
        final String req;
        final int every;
        final boolean whenRun;
        long lastRun = 0;               // 0 = never: due at once
        int fails = 0;                  // NONE/BUSY in a row
        long pausedUntil = 0;
        boolean off = false;            // switched off for good (until another catalog text)

        Line(String id, String hdr, String rsp, String req, int every, boolean whenRun) {
            this.id = id;
            this.hdr = hdr;
            this.rsp = rsp;
            this.req = req;
            this.every = every;
            this.whenRun = whenRun;
        }
    }

    final Vector lines = new Vector();          // of Line
    final Vector problems = new Vector();       // of String: why a line (or everything) was refused
    final String text;
    boolean valid = false;                      // the header was right and the text not too long

    private ObdCatalog(String text) {
        this.text = text;
    }

    static ObdCatalog parse(String text) {
        ObdCatalog c = new ObdCatalog(text == null ? "" : text);
        if (text == null || text.trim().length() == 0) {
            return c;                                           // empty = no catalog, not an error
        }
        if (text.length() > MAX_TEXT) {
            c.problems.addElement("cat too long");
            return c;
        }
        boolean header = false;
        int no = 0;
        StringTokenizer st = new StringTokenizer(text.replace('\r', '\n'), "\n");
        while (st.hasMoreTokens()) {
            String ln = st.nextToken().trim();
            no++;
            if (ln.length() == 0 || ln.charAt(0) == '#') {
                continue;
            }
            if (!header) {
                if (!ln.equals("obd-cat 1")) {
                    c.problems.addElement("cat header unknown");
                    return c;
                }
                header = true;
                c.valid = true;
                continue;
            }
            if (ln.startsWith("id|")) {
                continue;                                       // the column names
            }
            if (c.lines.size() >= MAX_LINES) {
                c.problems.addElement("cat line " + no + ": more than " + MAX_LINES);
                break;
            }
            String why = c.addLine(ln);
            if (why != null) {
                c.problems.addElement("cat line " + no + ": " + why);
            }
        }
        if (!header) {
            c.problems.addElement("cat header missing");
        }
        return c;
    }

    /** Returns null if the line was taken, else the short reason. */
    private String addLine(String ln) {
        String[] f = split(ln);
        if (f.length < 6) {
            return "too few columns";
        }
        String id = f[0].trim();
        if (id.length() < 1 || id.length() > 24) {
            return "bad id";
        }
        for (int i = 0; i < id.length(); i++) {
            char ch = id.charAt(i);
            if (!((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_')) {
                return "bad id";
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            if (((Line) lines.elementAt(i)).id.equals(id)) {
                return "id twice";
            }
        }
        String hdr = f[1].trim().toUpperCase();
        if (!canId(hdr)) {
            return "bad hdr";
        }
        String rsp = f[2].trim().toUpperCase();
        if (rsp.length() == 0) {
            int v = Integer.parseInt(hdr, 16) + 8;
            if (v > 0x7FF) {
                return "bad rsp";
            }
            rsp = hex3(v);
        } else if (!canId(rsp)) {
            return "bad rsp";
        }
        String req = squeezeUpper(f[3]);
        if (req.length() < 2 || (req.length() % 2) != 0 || req.length() > MAX_REQ_BYTES * 2) {
            return "bad req";
        }
        if (!ObdWhitelist.isAllowed(req) || req.startsWith("AT")) {
            return "req not allowed";
        }
        int every;
        try {
            every = Integer.parseInt(f[4].trim());
        } catch (NumberFormatException e) {
            return "bad every";
        }
        if (every < 10 || every > 86400) {
            return "bad every";
        }
        String when = f[5].trim();
        if (!when.equals("ign") && !when.equals("run")) {
            return "bad when";
        }
        lines.addElement(new Line(id, hdr, rsp, req, every, when.equals("run")));
        return null;
    }

    private static boolean canId(String s) {
        if (s.length() != 3) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if ("0123456789ABCDEF".indexOf(s.charAt(i)) < 0) {
                return false;
            }
        }
        int v = Integer.parseInt(s, 16);
        return v >= 0x700 && v <= 0x7FF;
    }

    private static String hex3(int v) {
        String h = "0123456789ABCDEF";
        return "" + h.charAt((v >> 8) & 15) + h.charAt((v >> 4) & 15) + h.charAt(v & 15);
    }

    private static String squeezeUpper(String s) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c > ' ') {
                sb.append(Character.toUpperCase(c));
            }
        }
        return sb.toString();
    }

    /** Splits at '|' and keeps empty columns (String.split does not exist before 1.4). */
    static String[] split(String ln) {
        Vector v = new Vector();
        int from = 0;
        while (true) {
            int i = ln.indexOf('|', from);
            if (i < 0) {
                v.addElement(ln.substring(from));
                break;
            }
            v.addElement(ln.substring(from, i));
            from = i + 1;
        }
        String[] r = new String[v.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = (String) v.elementAt(i);
        }
        return r;
    }
}
