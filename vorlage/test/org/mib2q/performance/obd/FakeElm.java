// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/** A stand-in for the adapter on the computer (local only): answers like an ELM327 on TCP. Java 8 (test only). */
public class FakeElm extends Thread {
    public final ServerSocket server;
    public final List<String> received = new ArrayList<String>();
    public final java.util.Map<String, String> table = new java.util.HashMap<String, String>();       // request -> answer
    public final java.util.Map<String, String> scanTable = new java.util.HashMap<String, String>();   // request id -> answer to 1901FF
    public volatile boolean quit = false;

    public FakeElm() throws IOException {
        this.server = new ServerSocket(0);
        setDaemon(true);
        start();
    }

    public int port() { return server.getLocalPort(); }

    public void run() {
        while (!quit) {
            try {
                final Socket s = server.accept();
                Thread t = new Thread() {
                    public void run() { serve(s); }
                };
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                return;
            }
        }
    }

    void serve(Socket s) {
        try {
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            StringBuilder line = new StringBuilder();
            String curHdr = "";
            int b;
            while ((b = in.read()) >= 0) {
                if (b != '\r') {
                    line.append((char) b);
                    continue;
                }
                String cmd = line.toString();
                line.setLength(0);
                synchronized (received) { received.add(cmd); }
                String ans;
                if (cmd.startsWith("ATAT") || cmd.startsWith("ATCTM")) ans = "OK\r\r>";
                else if (cmd.equals("ATE0")) ans = "ATE0\rOK\r\r>";
                else if (cmd.equals("ATRV")) ans = "12.4V\r\r>";
                else if (cmd.equals("ATI")) ans = "ELM327 v2.3\r\r>";
                else if (cmd.equals("ATDPN")) ans = "A6\r\r>";
                else if (cmd.startsWith("ATSH")) { curHdr = cmd.substring(4); ans = "OK\r\r>"; }
                else if (cmd.equals("1901FF")) ans = (scanTable.containsKey(curHdr) ? scanTable.get(curHdr) : "NO DATA") + "\r\r>";
                else if (cmd.startsWith("ATCM") || cmd.startsWith("ATCF")) ans = "OK\r\r>";
                else if (table.containsKey(cmd)) ans = table.get(cmd) + "\r\r>";
                else if (cmd.startsWith("ATL") || cmd.startsWith("ATS") || cmd.startsWith("ATH") || cmd.startsWith("ATCAF")
                    || cmd.startsWith("ATCRA") || cmd.equals("ATAR")) ans = "OK\r\r>";
                else ans = "?\r\r>";
                out.write(ans.getBytes());
                out.flush();
            }
        } catch (IOException e) {
            // peer closed
        }
    }

    public void close() {
        quit = true;
        try { server.close(); } catch (IOException e) { }
    }
}
