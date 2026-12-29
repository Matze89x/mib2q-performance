// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

import java.util.StringTokenizer;
import java.util.Vector;

/**
 * Turns the text the ELM327 returned for one diagnostic request (ATH0, ATL0, ATS0, formatting on) into the raw signal value:
 * HEX of the whole answer from the service byte on (positive answer, at most 64 bytes), or NEG:<service>:<nrc>, or NONE, or BUSY.
 * Pure text work, no I/O. Java 1.2 style.
 */
final class ObdResponse {
    static final int MAX_BYTES = 64;
    static final int MAX_BYTES_DTC = 400;               // service 19: up to 99 fault codes whole; a longer list is cut in the middle of a record (check the length)

    private ObdResponse() {
    }

    /**
     * @param lines the lines of the answer separated by '\n' (see ObdClient.sendLines), null = no answer at all
     * @param req   the request as hex text without spaces, e.g. "222609"
     */
    static String parse(String lines, String req) {
        if (lines == null) {
            return "NONE";
        }
        String svc = req.substring(0, 2);
        String positive = hex2(Integer.parseInt(svc, 16) + 0x40);
        String echo = positive;                         // what a positive answer must start with: service + the echoed PID/identifier
        if ((svc.equals("01") || svc.equals("02") || svc.equals("09") || svc.equals("19")) && req.length() >= 4) {
            echo = positive + req.substring(2, 4);
        } else if (svc.equals("22") && req.length() >= 6) {
            echo = positive + req.substring(2, 6);
        }
        Vector rows = new Vector();
        String waiting = "7F" + svc + "78";             // "response pending": the unit is still working, the answer follows
        boolean waited = false;
        StringTokenizer st = new StringTokenizer(lines, "\n");
        while (st.hasMoreTokens()) {
            String raw = st.nextToken();
            String up = upper(raw);
            if (isBusy(up)) {
                return "BUSY";
            }
            String sq = squeeze(up);
            if (sq.startsWith(waiting) && isHex(sq)) {
                waited = true;                          // never an answer and never the length line: skipped
            } else if (sq.length() > 0) {
                rows.addElement(sq);
            }
        }
        String nothing = waited ? "NEG:" + svc + ":78" : "NONE";
        if (rows.size() == 0) {
            return nothing;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (((String) rows.elementAt(i)).startsWith("NODATA")) {
                return nothing;
            }
        }
        // multi-frame: a length line (three hex digits) and lines "0:...", "1:..."
        int length = -1;
        StringBuffer joined = new StringBuffer();
        boolean multi = false;
        for (int i = 0; i < rows.size(); i++) {
            String r = (String) rows.elementAt(i);
            int colon = r.indexOf(':');
            if (colon > 0 && colon <= 2 && isHex(r.substring(0, colon))) {
                multi = true;
                joined.append(r.substring(colon + 1));
            } else if (i == 0 && r.length() == 3 && isHex(r) && rows.size() > 1) {
                length = Integer.parseInt(r, 16);
            }
        }
        String answer = null;
        if (multi) {
            answer = joined.toString();
            if (length >= 0 && length * 2 < answer.length()) {
                answer = answer.substring(0, length * 2);
            }
        } else {
            for (int i = 0; i < rows.size() && answer == null; i++) {
                String r = (String) rows.elementAt(i);
                if (isHex(r) && (r.startsWith(echo) || r.startsWith("7F" + svc))) {
                    answer = r;
                }
            }
        }
        if (answer == null || !isHex(answer) || answer.length() < 4) {
            return "NONE";
        }
        if (answer.startsWith("7F" + svc)) {
            return "NEG:" + svc + ":" + answer.substring(4, 6);
        }
        if (!answer.startsWith(echo)) {
            return "NONE";
        }
        if ((answer.length() % 2) != 0) {
            answer = answer.substring(0, answer.length() - 1);
        }
        int max = (svc.equals("19") ? MAX_BYTES_DTC : MAX_BYTES) * 2;     // a fault list may be longer than other answers
        if (answer.length() > max) {
            answer = answer.substring(0, max);
        }
        return answer;
    }

    /** Number of fault codes in a parsed answer to 1902xx ("5902" + availability mask + 4 bytes per code, a record with the code 000000 is filler and not counted);
     *  -1 if it is not that kind of answer or may be cut off. */
    static int dtcCount(String hex) {
        if (hex == null || !hex.startsWith("5902") || hex.length() < 6 || hex.length() >= MAX_BYTES_DTC * 2) {
            return -1;
        }
        if (((hex.length() - 6) % 8) != 0) {
            return -1;
        }
        int count = 0;
        for (int i = 6; i < hex.length(); i += 8) {
            if (!hex.substring(i, i + 6).equals("000000")) {
                count++;
            }
        }
        return count;
    }

    /** The NRC of a "NEG:<service>:<nrc>" value, or "" for anything else. */
    static String nrc(String value) {
        if (value.startsWith("NEG:") && value.length() >= 9) {
            return value.substring(7, 9);
        }
        return "";
    }

    static boolean isBusy(String text) {
        String sq = squeeze(upper(text));
        return sq.indexOf("BUSBUSY") >= 0 || sq.indexOf("CANERROR") >= 0 || sq.indexOf("BUSERROR") >= 0
            || sq.indexOf("FBERROR") >= 0 || sq.indexOf("UNABLETOCONNECT") >= 0 || sq.indexOf("STOPPED") >= 0
            || sq.indexOf("BUFFERFULL") >= 0 || sq.indexOf("DATAERROR") >= 0 || sq.indexOf("RXERROR") >= 0
            || sq.indexOf("LVRESET") >= 0;
    }

    private static String upper(String s) {
        return s.toUpperCase();
    }

    private static String squeeze(String s) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c > ' ') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isHex(String s) {
        if (s.length() == 0) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if ("0123456789ABCDEF".indexOf(s.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    private static String hex2(int v) {
        String h = "0123456789ABCDEF";
        return "" + h.charAt((v >> 4) & 15) + h.charAt(v & 15);
    }
}
