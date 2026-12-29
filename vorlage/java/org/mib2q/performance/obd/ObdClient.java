// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.StringTokenizer;

/**
 * One text conversation with the ELM327 behind the plug (TCP, port 35000): send a line, read until the prompt ">".
 * READ ONLY: every command passes ObdWhitelist.isAllowed(), otherwise nothing is sent.
 * Never blocks for good: reading polls available() until a deadline (no read with an unlimited wait), and close()
 * from another thread ends everything. Java 1.2 style.
 */
public final class ObdClient {
    private static final int MAX_ANSWER = 2000;

    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;

    ObdClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = socket.getInputStream();
        this.out = socket.getOutputStream();
    }

    /**
     * Sends one command and returns the cleaned answer ("" if the plug only said the prompt), or null if no complete
     * answer (prompt ">") came within timeoutMs. Throws IllegalArgumentException for a command that is not on the list.
     */
    String send(String cmd, int timeoutMs) throws IOException {
        return exchange(cmd, timeoutMs, ' ');
    }

    /** Like send(), but the lines of the answer stay separate (joined with '\n'): needed for multi-frame answers. */
    String sendLines(String cmd, int timeoutMs) throws IOException {
        return exchange(cmd, timeoutMs, '\n');
    }

    private String exchange(String cmd, int timeoutMs, char joiner) throws IOException {
        if (!ObdWhitelist.isAllowed(cmd)) {
            throw new IllegalArgumentException("command not allowed: " + cmd);
        }
        int stale = in.available();                         // throw away late bytes of an earlier answer
        while (stale > 0) {
            if (in.read() < 0) {
                return null;
            }
            stale--;
        }
        out.write((cmd + "\r").getBytes());
        out.flush();
        StringBuffer sb = new StringBuffer();
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            int n = in.available();
            if (n <= 0) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    return null;
                }
                continue;
            }
            while (n > 0) {
                int b = in.read();
                if (b < 0) {
                    return null;
                }
                if (b == '>') {
                    return clean(sb.toString(), cmd, joiner);
                }
                if (sb.length() < MAX_ANSWER) {
                    sb.append((char) b);
                }
                n--;
            }
        }
        return null;
    }

    void close() {
        try {
            socket.close();
        } catch (Throwable t) {
            // nothing more to do
        }
    }

    /** Text of an answer without the echo of the command and without noise lines; lines joined with one space. */
    static String clean(String raw, String cmd) {
        return clean(raw, cmd, ' ');
    }

    static String clean(String raw, String cmd, char joiner) {
        String want = squeeze(cmd);
        StringBuffer sb = new StringBuffer();
        StringTokenizer st = new StringTokenizer(raw.replace('\r', '\n'), "\n");
        while (st.hasMoreTokens()) {
            String line = st.nextToken().trim();
            if (line.length() == 0) {
                continue;
            }
            String sq = squeeze(line);
            if (sq.equals(want) || sq.equals("SEARCHING...")) {
                continue;                                    // echo of our command, the search message
            }
            if (sb.length() > 0) {
                sb.append(joiner);
            }
            sb.append(line);
        }
        return sb.toString();
    }

    private static String squeeze(String s) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c > ' ') {
                sb.append(Character.toUpperCase(c));
            }
        }
        return sb.toString();
    }
}
