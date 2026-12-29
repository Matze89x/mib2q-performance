// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

/**
 * The READ-ONLY promise of the OBD code, enforced in code: every text that goes to the adapter passes isAllowed().
 * Allowed: local settings of the ELM327 (echo, protocol, headers, timing), reading the battery voltage, and the
 * reading diagnostic services OBD 01, 02, 03, 07, 09, 0A and UDS 0x19 (read DTCs) and 0x22 (read data by identifier).
 * Everything else is refused: every service that changes, resets or switches something, and the programmable parameters of the ELM327 (ATPP...).
 * Java 1.2 style: no regex, no generics, no String.split.
 */
public final class ObdWhitelist {
    private ObdWhitelist() {
    }

    /** ELM327 commands (after "AT") that take no argument and only change local settings or ask the interpreter. */
    private static final String[] AT_EXACT = {
        "Z", "WS", "E0", "E1", "L0", "L1", "S0", "S1", "H0", "H1", "DP", "DPN", "RV", "I", "@1", "@2", "IGN",
        "CAF0", "CAF1", "AT0", "AT1", "AT2", "AL", "NL", "CFC0", "CFC1", "AR",
        "CTM1", "CTM5"                                        // CAN time-out multiplier (local, only how long the interpreter waits)
    };

    public static boolean isAllowed(String cmd) {
        if (cmd == null) {
            return false;
        }
        int end = cmd.length();
        while (end > 0 && (cmd.charAt(end - 1) == '\r' || cmd.charAt(end - 1) == '\n')) {
            end--;                                              // one trailing end of line is the normal way to send
        }
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < end; i++) {
            char ch = cmd.charAt(i);
            if (ch == ' ') {
                continue;                                       // the ELM327 ignores spaces
            }
            if (ch < 0x20 || ch > 0x7e) {
                return false;                                   // no second command smuggled behind a line break, no odd characters
            }
            sb.append(Character.toUpperCase(ch));
        }
        String c = sb.toString();
        if (c.length() == 0 || c.length() > 40) {
            return false;
        }
        if (c.startsWith("AT")) {
            return atAllowed(c.substring(2));
        }
        return obdAllowed(c);
    }

    private static boolean atAllowed(String r) {
        for (int i = 0; i < AT_EXACT.length; i++) {
            if (AT_EXACT[i].equals(r)) {
                return true;
            }
        }
        if (r.startsWith("SPA")) {                              // protocol, automatic with a preferred one
            return r.length() == 4 && "123456789ABC".indexOf(r.charAt(3)) >= 0;
        }
        if (r.startsWith("SP")) {                               // protocol
            return r.length() == 3 && "0123456789ABC".indexOf(r.charAt(2)) >= 0;
        }
        if (r.startsWith("ST")) {                               // time-out
            return r.length() == 4 && isHex(r, 2, 4);
        }
        if (r.startsWith("SH")) {                               // header of the next messages
            int n = r.length() - 2;
            return (n == 3 || n == 6 || n == 8) && isHex(r, 2, r.length());
        }
        if (r.startsWith("CF") || r.startsWith("CM")) {         // receive filter / mask (local, only decides which answers are shown)
            int n = r.length() - 2;
            return (n == 3 || n == 8) && isHex(r, 2, r.length());
        }
        if (r.startsWith("CRA")) {                              // receive address filter
            int n = r.length() - 3;
            return (n == 3 || n == 8) && isHex(r, 3, r.length());
        }
        if (r.startsWith("FCSH")) {                             // flow control header
            int n = r.length() - 4;
            return (n == 3 || n == 8) && isHex(r, 4, r.length());
        }
        if (r.startsWith("FCSD")) {                             // flow control data
            int n = r.length() - 4;
            return n >= 2 && n <= 10 && (n % 2) == 0 && isHex(r, 4, r.length());
        }
        if (r.startsWith("FCSM")) {                             // flow control mode
            return r.length() == 5 && "012".indexOf(r.charAt(4)) >= 0;
        }
        return false;                                           // PP, PPS, D, BRD, BRT, PC, MA ... and everything unknown
    }

    private static boolean obdAllowed(String c) {
        int n = c.length();
        if (n < 2 || n > 16 || (n % 2) != 0 || !isHex(c, 0, n)) {
            return false;
        }
        String svc = c.substring(0, 2);
        if (svc.equals("03") || svc.equals("07") || svc.equals("0A")) {
            return n == 2;                                      // stored, pending, permanent codes: no argument
        }
        if (svc.equals("01")) {
            return n >= 4;                                      // current data: service + PID
        }
        if (svc.equals("09")) {
            return n == 4;                                      // vehicle information: service + PID
        }
        if (svc.equals("02")) {
            return n >= 6;                                      // freeze frame: service + PID + frame number
        }
        if (svc.equals("19")) {                                 // UDS read DTC information: service + sub-function (reading ones only)
            String sub = n >= 4 ? c.substring(2, 4) : "";
            return (sub.equals("01") || sub.equals("02") || sub.equals("03") || sub.equals("04")
                || sub.equals("06") || sub.equals("0A"));
        }
        if (svc.equals("22")) {
            return n >= 6;                                      // UDS read data by identifier: service + 2 byte identifier
        }
        return false;
    }

    private static boolean isHex(String s, int from, int to) {
        if (from >= to) {
            return false;
        }
        for (int i = from; i < to; i++) {
            if ("0123456789ABCDEF".indexOf(s.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }
}
