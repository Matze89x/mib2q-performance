// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.Socket;
import java.util.Vector;

/**
 * Finds an ELM327 WiFi adapter (tested: Vgate iCar Pro) in the WLAN of the MMI and reads it (READ ONLY). The caller creates ONE object when
 * the adapter is to be used, calls poll() from its own thread in its own rhythm, and calls stop() when it is switched off: while it is off NO object
 * exists, so no thread, no socket, no search.
 * <p>
 * Reads the battery voltage, the queries of a catalog (ObdCatalog) and, on request, the control units and their fault memories.
 * <p>
 * Rules: Java 1.2 API only, everything in try/catch (Throwable), never blocks the caller for more than about 20 seconds,
 * no open connection between two rounds (a phone app may use the adapter then), only whitelisted commands (ObdWhitelist),
 * never a write, never a reset of the car. The caller must NOT call poll() while the MMI reports "ignition off".
 */
public class ObdProbe {

    /** Kennungen (",id1,id2,") der Abfragen, die auf einer Seite stehen: sie werden hoechstens 10 s alt. */
    public static volatile String fast = "";
    public static volatile String onScreen = "";         /* die gerade sichtbaren Abfragen */

    private static int every(ObdCatalog.Line ln) {
        return ln.every > 10 && (fast.indexOf("," + ln.id + ",") >= 0 || onScreen.indexOf("," + ln.id + ",") >= 0) ? 10 : ln.every;
    }
    static final int ROUND_MS = 18000;                  // one round returns after this at the latest
    static final int CONNECT_MS = 2500;                 // waiting for the TCP connection to a known/fixed address
    static final int MAX_PARALLEL = 128;                // default: knocking threads at the same time while searching
    static final int KNOCK_LIMIT_MS = 2000;             // real time limit of one knock (if the JVM has Socket.connect(addr, ms))
    static final int REQ_MS = 5000;                     // waiting for the answer of one catalog request
    static final int MAX_REQ_PER_ROUND = 12;
    static final int PAUSE_MS = 200;                    // between two requests
    static final int BATCH_MS = 3000;                   // how long one batch of knocks is awaited
    static final int CMD_MS = 3000;                     // waiting for one answer
    static final int SLOW_REQ_MS = 11000;               // waiting for the answer of a unit that said "response pending" (see slowOn)
    static final int SESSION_RESERVE_MS = 4000;         // do not start a new connection attempt with less time left

    private final ObdSink sink;
    private String host = "";                           // "" = search the hotspot network
    private int port = 35000;
    private String scanPrefix = "10.173.189.";          // network of the MMI hotspot (uap0 10.173.189.1/24)
    private int scanFrom = 2;
    private int scanTo = 254;
    private int maxParallel = MAX_PARALLEL;
    private volatile ObdCatalog catalog = null;
    private volatile boolean engineRunning = false;
    private volatile String leaseFile = "/ramdisk/dnsmasq.leases";
    private boolean leasesDone = false;
    private boolean scanWanted = false;                 // the control unit search was requested and is not finished
    private boolean scanDone = false;
    private int scanId = 0x700;
    private int scanFromId = 0x700;                     // the range of request ids of a control unit search (normally all: 700-7FF)
    private int scanToId = 0x7FF;
    private long scanWork = 0;
    private final Vector scanRetry = new Vector();      // ids whose request met a bus error: int[] {id, tries}, asked again after the last id
    private int scanLost = 0;                           // ids given up after bus errors: the search is partial then
    private int scanBusyRow = 0;                        // bus errors in a row: pause (next round) after BUSY_ROW
    private static final int BUSY_ROW = 3;
    private static final int RETRY_TRIES = 5;           // one try per round, so a short bus outage (cranking) has passed
    private static final int RETRY_IDS = 16;            // more than this: the bus is not usable, the rest counts as lost
    private final Vector ecus = new Vector();           // of "request id:answer id"
    int scanTotalMs = 90000;
    int scanChunkMs = 10000;
    // ---- full scan (control units -> fault memory -> identification)
    private boolean fullWanted = false;                 // requestFullScan() was called and is not finished
    private boolean fullDone = false;
    private boolean fullPartial = false;
    private boolean identWanted = false;
    private int fullPhase = 0;                          // 0 = control unit search (runScan), 1 = fault memory, 2 = identification
    private int fullIdx = 0;                            // unit (index of the found list) of the current phase
    private int fullSub = 0;                            // request of that unit
    private boolean fullSlow = false;                   // that request got only "response pending": ask it once more and wait long
    private long fullWork = 0;
    private final java.util.Hashtable fullFails = new java.util.Hashtable();   // request id -> failed requests (no answer) in this run
    int fullTotalMs = 180000;                           // working time of the fault memory + identification phases
    int fullChunkMs = 10000;
    private boolean fullAgain = false;                  // the current question of the full scan is being asked a second time
    private String catalogNote = "";
    private int scanNext = 2;
    private int scanned = 0;
    private volatile String knownHost = "";                      // the address that answered last
    private boolean ignitionOn = true;
    private boolean readIgnition = false;
    private String state = "";
    private String fw = "";
    private String protocol = "";
    private String lastError = "";

    private final Object lock = new Object();
    private Socket current;                             // guarded by lock
    private final java.util.Vector hanging = new java.util.Vector();   // knocking attempts not yet ended (guarded by lock for adding)
    private final Vector pending = new Vector();        // attempts to a known address that have not ended yet (guarded by lock)
    static final int MAX_PENDING = 3;                   // that many may hang at once per address (three addresses at most)
    int pendingRetryMs = 5000;
    int hangMs = 150000;                                // a knock older than this no longer takes a search slot (at most half as many again stay alive)
    private volatile String hint = "";                  // an address typed or remembered by the caller: kept, tried in every round while not connected
    private volatile String lastHost = "";              // the last address this unit saw the plug at (kept over restarts by the caller)
    private volatile long sweepGapMs = 0L;              // shortest time between two sweeps of the whole range; in between only known addresses and leases
    private volatile long lastSweepEnd = 0L;
    private String lastTried = "";                      // "address: why" of the last failed attempt to a known address
    private volatile boolean stopped = false;
    String lastFail = "";                               // why the last connect() returned null (package, for tests)

    public ObdProbe(ObdSink sink) {
        this.sink = sink;
    }

    /** host "" = search in the hotspot network (TCP knock, no UDP); otherwise a fixed address. Standard port 35000. */
    public void configure(String host, int port) {
        this.host = host == null ? "" : host.trim();
        this.port = port > 0 && port < 65536 ? port : 35000;
        this.scanned = 0;
    }

    /** Network to search when no fixed address is set: prefix like "10.173.189." and the last numbers from..to. */
    public void setSearchRange(String prefix, int from, int to) {
        if (prefix != null && prefix.length() > 0 && from >= 1 && to <= 254 && from <= to) {
            this.scanPrefix = prefix;
            this.scanFrom = from;
            this.scanTo = to;
            this.scanNext = from;
            this.scanned = 0;
        }
    }

    /**
     * How many knocking threads may exist at the same time while searching (1..254, standard 128). An address without a device
     * does not answer at all and the old socket API has no timeout: such a thread hangs for a minute or more, but a device that
     * exists answers within milliseconds. More threads = shorter search (128: about 2 waves for the whole range).
     */
    public void setMaxParallel(int n) {
        if (n >= 1 && n <= 254) {
            this.maxParallel = n;
        }
    }

    /**
     * The query catalog (text, format see ObdCatalog). Returns the number of valid lines. Bad lines are skipped
     * (reason in the log and, while the rounds are fine, in obd.error); a wrong header or a text over 4096 characters drops
     * the catalog (only the battery voltage is read then). The same text again changes nothing; another text resets the
     * failure counters and "off for good" marks. Never throws.
     */
    public int setCatalog(String text) {
        try {
            String t = text == null ? "" : text;
            ObdCatalog old = catalog;
            if (old != null && old.text.equals(t)) {
                return old.lines.size();
            }
            ObdCatalog c = ObdCatalog.parse(t);
            catalog = c;
            catalogNote = c.problems.size() > 0 ? (String) c.problems.elementAt(0) : "";
            for (int i = 0; i < c.problems.size(); i++) {
                log((String) c.problems.elementAt(i));
            }
            return c.lines.size();
        } catch (Throwable t) {
            return 0;
        }
    }

    /**
     * Control unit search (read only, once per ignition cycle): asks every CAN id 700-7FF with a short DTC-count request (1901FF)
     * and collects who answers. Spread over the rounds (about 10 s of work each), at most 90 s of work in all. Result:
     * obd.ecus = "7E0:7E8,710:77A,..." (request id:answer id), obd.scan = running|done|partial. Calling it again starts over.
     */
    public void requestScan() {
        synchronized (ecus) {
            ecus.removeAllElements();
            scanId = scanFromId;
            fullAgain = false;
            scanWork = 0;
            scanRetry.removeAllElements();
            scanLost = 0;
            scanBusyRow = 0;
            scanDone = false;
            scanWanted = true;
            fullWanted = false;                         // a plain search ends a full scan that may have been running
        }
    }

    /** The request ids a control unit search asks (default 700-7FF, all of them). Out of range or from > to: ignored. Takes effect with the next requestScan() / requestFullScan(). */
    public void setScanIdRange(int from, int to) {
        if (from >= 0x700 && to <= 0x7FF && from <= to) {
            synchronized (ecus) {
                scanFromId = from;
                scanToId = to;
            }
        }
    }

    /** true when a requested search has ended (done or partial). */
    public boolean isScanDone() {
        return scanWanted && scanDone;
    }

    /** Full scan: also read the system name (22 F197) of every unit. Standard off. */
    public void setScanIdent(boolean on) {
        this.identWanted = on;
    }

    /**
     * Full scan (read only, ignition on): 1. control unit search like requestScan(), 2. fault memory (UDS 1902AF; the engine also OBD 03, 07, 0A) of every unit
     * found, 3. optionally the system name (setScanIdent). Spread over the rounds, the catalog waits meanwhile. Values: obd.scan = running | done | partial,
     * obd.scan_phase = ids | dtc | ident | done, obd.scan_n = "<done>/<total>", obd.ecus and per unit and request obd.ecu.<hdr, lower case>.dtc | obd03 | obd07 |
     * obd0a | f197 (raw answer like obd.raw.*). A unit without an answer to three requests is skipped for this run. Calling it again starts over.
     * A search only asks, so it has no condition on the road speed.
     */
    public void requestFullScan() {
        synchronized (ecus) {
            ecus.removeAllElements();
            scanId = scanFromId;
            fullAgain = false;
            scanWork = 0;
            scanRetry.removeAllElements();
            scanLost = 0;
            scanBusyRow = 0;
            scanDone = false;
            scanWanted = true;
            fullWanted = true;
            fullDone = false;
            fullPartial = false;
            fullPhase = 0;
            fullIdx = 0;
            fullSub = 0;
            fullSlow = false;
            fullWork = 0;
            fullFails.clear();
        }
    }

    /** true when a requested full scan has ended (done or partial). */
    public boolean isFullScanDone() {
        return fullWanted && fullDone;
    }

    /** Ends a running search / full scan for good (the catalog goes on). The caller uses it when a search is abandoned. Value obd.scan = cancelled. Never throws. */
    public void cancelScan() {
        try {
            if (scanWanted || fullWanted) {
                scanWanted = false;
                fullWanted = false;
                fullDone = false;
                put("obd.scan", "cancelled");
            }
        } catch (Throwable t) {
            // never throws
        }
    }

    /** true while the engine runs (the caller knows rpm > 0): only then the catalog lines with when=run are asked. */
    public void setEngineRunning(boolean on) {
        this.engineRunning = on;
    }

    /** A remembered or typed address: with host "" it is tried first, before the search. Empty/odd values are ignored. */
    public void setHint(String h) {
        try {
            String x = h == null ? "" : h.trim();
            if (x.length() == 0 || x.length() > 64) {
                return;
            }
            hint = x;
            if (host.length() == 0 && !"connected".equals(state)) {
                knownHost = x;
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    /** The last address the plug was seen at on this unit (kept by the caller over restarts): tried like the hint. */
    public void setLastHost(String h) {
        String x = h == null ? "" : h.trim();
        if (x.length() > 0 && x.length() <= 64) {
            lastHost = x;
        }
    }

    /** At most one sweep of the whole range in this time; 0 = sweep in every round. */
    public void setSweepGap(long ms) {
        sweepGapMs = ms < 0L ? 0L : ms;
    }

    /** The DHCP lease list of the hotspot (default /ramdisk/dnsmasq.leases): its addresses are knocked first. null/"" = do not read. */
    public void setLeaseFile(String path) {
        this.leaseFile = path == null ? "" : path.trim();
    }

    /** Defence in depth: false = poll() does nothing at all (the caller should not even call it then). Standard true. */
    public void setIgnitionOn(boolean on) {
        this.ignitionOn = on;
    }

    /** true = also ask the interpreter for its ignition pin (ATIGN); not proven on the plug, therefore off by default. */
    public void setReadIgnition(boolean on) {
        this.readIgnition = on;
    }

    /** The newest text of obd.error ("none" or "" when fine). */
    public String getLastError() {
        return lastError;
    }

    public String getState() {
        return state;
    }

    /** One round. Returns after at most about 20 seconds, never throws, puts every value it learned into the sink. */
    public void poll() {
        if (stopped || !ignitionOn) {
            return;
        }
        try {
            round(System.currentTimeMillis() + ROUND_MS);
        } catch (Throwable t) {
            error("round: " + shortErr(t));
        }
    }

    /** Closes everything. After stop() the object does nothing any more: create a new one when the setting goes on again. */
    public void stop() {
        stopped = true;
        try {
            synchronized (lock) {
                if (current != null) {
                    try {
                        current.close();
                    } catch (Throwable t) {
                        // ignore
                    }
                    current = null;
                }
                for (int i = 0; i < pending.size(); i++) {
                    ((Connector) pending.elementAt(i)).abandon();
                }
                for (int i = 0; i < hanging.size(); i++) {
                    ((Connector) hanging.elementAt(i)).abandon();
                }
            }
        } catch (Throwable t) {
            // ignore
        }
    }

    // ------------------------------------------------------------------ one round

    private void round(long deadline) {
        if (host.length() > 0) {
            tryHost(host, deadline, true);
            return;
        }
        boolean had = knownHost.length() > 0;
        String[] known = {knownHost, hint, lastHost};       // the addresses we know, again in every round: the plug may only now be on the hotspot
        lastTried = "";
        for (int i = 0; i < known.length && !stopped; i++) {
            String h = known[i];
            if (h.length() == 0 || (i > 0 && h.equals(known[0])) || (i > 1 && h.equals(known[1]))) {
                continue;
            }
            if (tryHost(h, deadline, false)) {
                knownHost = h;
                return;
            }
            lastTried = h + ": " + lastFail;
        }
        if (had) {
            log("plug at " + knownHost + " lost, searching again");
            knownHost = "";
            leasesDone = false;
        }
        long since = System.currentTimeMillis() - lastSweepEnd;
        boolean sweep = scanned > 0 || lastSweepEnd == 0L || since < 0L || since >= sweepGapMs;
        if (sweep) {
            plug("searching");
        }
        if (!leasesDone || !sweep) {
            leasesDone = true;
            String[] ls = leaseAddresses();
            if (ls.length > 0 && knock(ls, deadline)) {
                scanned = 0;
                return;
            }
        }
        if (!sweep) {
            plug("missing");
            if (lastTried.length() > 0) {
                error("no connection to " + lastTried);
            }
            return;
        }
        int count = scanTo - scanFrom + 1;
        while (!stopped && scanned < count && System.currentTimeMillis() < deadline - SESSION_RESERVE_MS) {
            if (scanBatch(deadline, count)) {
                return;
            }
        }
        if (scanned >= count) {
            scanned = 0;
            leasesDone = false;
            lastSweepEnd = System.currentTimeMillis();
            plug("missing");
            error("no plug on port " + port + " in " + scanPrefix + scanFrom + "-" + scanTo + (lastTried.length() > 0 ? "; " + lastTried.substring(lastTried.lastIndexOf('.', lastTried.indexOf(':'))) : ""));
        }
    }

    /** A fresh connection attempt. */
    Connector newConnector(String h, int p) {
        return new Connector(h, p);
    }

    /**
     * Knocks on up to MAX_PARALLEL addresses at the same time (daemon threads, at most BATCH_MS wait). Every address started
     * counts as tried; an attempt that is still hanging afterwards keeps its slot until it ends, so no more than MAX_PARALLEL
     * threads exist. Returns true if one address accepted the connection and was talked to.
     */
    private boolean scanBatch(long deadline, int count) {
        int room = pruneHanging();
        if (room <= 0) {
            sleep(200);
            return false;
        }
        int n = Math.min(room, count - scanned);
        String[] names = new String[n];
        for (int i = 0; i < n; i++) {
            names[i] = scanPrefix + scanNext;
            scanNext++;
            if (scanNext > scanTo) {
                scanNext = scanFrom;
            }
            scanned++;
        }
        return knock(names, deadline);
    }

    /** Removes ended attempts (closing a socket that came too late) and returns how many more may start. */
    private int pruneHanging() {
        for (int i = hanging.size() - 1; i >= 0; i--) {
            Connector old = (Connector) hanging.elementAt(i);
            if (old.isDone()) {
                Socket late = old.takeResult();         // connected too late: not needed, close it
                if (late != null) {
                    try {
                        late.close();
                    } catch (Throwable t) {
                        // ignore
                    }
                }
                hanging.removeElementAt(i);
            }
        }
        long now = System.currentTimeMillis();
        int young = 0;                                  // an attempt that never ends must not take its slot for ever
        for (int i = 0; i < hanging.size(); i++) {
            long age = now - ((Connector) hanging.elementAt(i)).startedAt;
            if (age >= 0L && age < hangMs) {
                young++;
            }
        }
        return Math.min(maxParallel - young, maxParallel + maxParallel / 2 - hanging.size());
    }

    /** Knocks on the given addresses at once (at most as many as there is room for); true if one answered and was talked to. */
    private boolean knock(String[] cand, long deadline) {
        int room = pruneHanging();
        if (room <= 0) {
            sleep(200);
            return false;
        }
        int n = Math.min(room, cand.length);
        String[] names = new String[n];
        System.arraycopy(cand, 0, names, 0, n);
        Connector[] cs = new Connector[n];
        for (int i = 0; i < n; i++) {
            Connector c = newConnector(names[i], port);
            c.limitMs = KNOCK_LIMIT_MS;
            cs[i] = c;
            synchronized (lock) {
                if (stopped) {
                    return false;
                }
                hanging.addElement(c);
            }
            try {
                c.setDaemon(true);
                c.start();
            } catch (Throwable t) {                     // no more threads: it must not stay in the list as "hanging" for ever
                synchronized (lock) {
                    hanging.removeElement(c);
                }
                n = i;
                error("thread: " + shortErr(t));
            }
        }
        long end = System.currentTimeMillis() + BATCH_MS;
        long limit = deadline - SESSION_RESERVE_MS;
        if (limit < end) {
            end = limit;
        }
        boolean allDone = false;
        while (!allDone && !stopped && System.currentTimeMillis() < end) {
            allDone = true;
            for (int i = 0; i < n; i++) {
                if (!cs[i].isDone()) {
                    allDone = false;
                }
            }
            if (!allDone) {
                sleep(20);
            }
        }
        Socket hit = null;
        String hitHost = null;
        for (int i = 0; i < n; i++) {
            Socket got = cs[i].takeResult();            // null while it still hangs; then it closes itself when it ends
            if (got == null) {
                cs[i].abandon();
                continue;
            }
            if (hit == null) {
                hit = got;
                hitHost = names[i];
            } else {
                try {
                    got.close();
                } catch (Throwable t) {
                    // ignore
                }
            }
        }
        if (hit == null || stopped) {
            if (hit != null) {
                try {
                    hit.close();
                } catch (Throwable t) {
                    // ignore
                }
            }
            return false;
        }
        knownHost = hitHost;
        scanned = 0;
        talk(hitHost, hit, deadline);
        return true;
    }

    private static void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            // ignore
        }
    }

    /**
     * Talks to one address. Returns true if something there accepted the connection (the plug: connected, or busy if it stays
     * silent), false if nothing is listening. report = this is the fixed address, so a failure is "missing".
     */
    private boolean tryHost(String h, long deadline, boolean report) {
        Socket s = connect(h, CONNECT_MS);
        if (s == null) {
            if (report) {
                plug("missing");
                error("no connection to " + h + ": " + lastFail);
            }
            return false;
        }
        return talk(h, s, deadline);
    }

    /** The conversation with an address that accepted the connection (socket s). Same result meaning as tryHost. */
    private boolean talk(String h, Socket s, long deadline) {
        ObdClient c = null;
        try {
            synchronized (lock) {
                if (stopped) {
                    try {
                        s.close();
                    } catch (Throwable t) {
                        // ignore
                    }
                    return false;
                }
                current = s;
            }
            c = new ObdClient(s);
            String r = c.send("ATE0", cmdMs(deadline));
            if (r == null) {                                // the first command after a half-open old session may be lost
                r = c.send("ATE0", Math.min(1500, cmdMs(deadline)));
            }
            if (r == null) {
                plug("busy");
                put("obd.plug_ip", h);
                error("the plug does not answer (another app connected?)");
                return true;
            }
            plug("connected");
            put("obd.plug_ip", h);
            c.send("ATAT1", cmdMs(deadline));               // standard waiting again, should a long wait have been cut off (slowOn)
            c.send("ATCTM1", cmdMs(deadline));
            c.send("ATFCSM0", cmdMs(deadline));             // the plug keeps its settings over connections: never start with a foreign flow control
            fcOwn = false;
            String v = c.send("ATRV", cmdMs(deadline));
            String volt = parseVoltage(v);
            if (volt != null) {
                put("obd.battery_v", volt);
                error(catalogNote.length() > 0 ? catalogNote : "none");
            } else {
                error("no voltage in the answer: " + cut(v == null ? "(no answer)" : v, 30));
            }
            if (fw.length() == 0) {
                String i = c.send("ATI", cmdMs(deadline));
                if (i != null && i.length() > 0) {
                    fw = cut(i, 60);
                }
            }
            if (fw.length() > 0) {
                put("obd.plug_fw", fw);
            }
            if (protocol.length() == 0) {
                String p = c.send("ATDPN", cmdMs(deadline));
                if (p != null && p.length() > 0) {
                    protocol = protocolName(p);
                }
            }
            if (protocol.length() > 0) {
                put("obd.protocol", protocol);
            }
            if (readIgnition) {
                String g = c.send("ATIGN", cmdMs(deadline));
                if (g != null && (g.equals("ON") || g.equals("OFF"))) {
                    put("obd.ignition", g.equals("ON") ? "on" : "off");
                }
            }
            runScan(c, deadline);
            if (fullWanted && !fullDone) {
                runFull(c, deadline);                       // the catalog waits while a full scan runs
            } else {
                runCatalog(c, deadline);
            }
            return true;
        } catch (Throwable t) {
            if (!stopped) {
                plug("busy");
                error("session: " + shortErr(t));
            }
            return true;
        } finally {
            if (c != null) {
                c.close();
            } else {
                try {
                    s.close();
                } catch (Throwable t) {
                    // ignore
                }
            }
            synchronized (lock) {
                current = null;
            }
        }
    }

    private int cmdMs(long deadline) {
        long left = deadline - System.currentTimeMillis();
        if (left > CMD_MS) {
            return CMD_MS;
        }
        return left < 500 ? 500 : (int) left;
    }

    // ------------------------------------------------------------------ leases of the hotspot

    /** Addresses from the DHCP lease list that belong to the searched network (at most 64). Never throws; no file = none. */
    private String[] leaseAddresses() {
        Vector v = new Vector();
        try {
            String path = leaseFile;
            if (path == null || path.length() == 0) {
                return new String[0];
            }
            File f = new File(path);
            if (!f.exists() || f.length() > 16384) {
                return new String[0];
            }
            byte[] b = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            try {
                int off = 0;
                while (off < b.length) {
                    int r = in.read(b, off, b.length - off);
                    if (r < 0) {
                        break;
                    }
                    off += r;
                }
            } finally {
                in.close();
            }
            java.util.StringTokenizer lines = new java.util.StringTokenizer(new String(b), "\r\n");
            while (lines.hasMoreTokens() && v.size() < 64) {
                java.util.StringTokenizer col = new java.util.StringTokenizer(lines.nextToken(), " \t");
                String ip = null;
                for (int i = 0; i < 3 && col.hasMoreTokens(); i++) {
                    ip = col.nextToken();             // dnsmasq: expiry mac ip hostname id
                }
                if (ip != null && ip.startsWith(scanPrefix) && validLast(ip.substring(scanPrefix.length())) && !v.contains(ip)) {
                    v.addElement(ip);
                }
            }
        } catch (Throwable t) {
            // no list: then only the range
        }
        String[] r = new String[v.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = (String) v.elementAt(i);
        }
        return r;
    }

    private static boolean validLast(String s) {
        if (s.length() == 0 || s.length() > 3) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < '0' || s.charAt(i) > '9') {
                return false;
            }
        }
        int n = Integer.parseInt(s);
        return n >= 2 && n <= 254;
    }

    // ------------------------------------------------------------------ VAG addressing: flow control

    private boolean fcOwn = false;                      // the interpreter has our own flow control set
    /**
     * ATSH plus the flow control that belongs to it. The interpreter's own flow control goes to "answer id - 8", which is right for 7E0-7E7 only; a VAG unit on
     * 7xx answers on "request id + 6A", so without this only the FIRST frame of a long answer arrives. False = no prompt (the caller stops this round).
     */
    private boolean header(ObdClient c, String hdr, long deadline) throws IOException {
        if (c.send("ATSH" + hdr, cmdMs(deadline)) == null) {
            return false;
        }
        if (!hdr.startsWith("7E")) {
            fcOwn = true;
            return c.send("ATFCSH" + hdr, cmdMs(deadline)) != null && c.send("ATFCSD300000", cmdMs(deadline)) != null && c.send("ATFCSM1", cmdMs(deadline)) != null;
        }
        if (fcOwn) {
            if (c.send("ATFCSM0", cmdMs(deadline)) == null) {
                return false;
            }
            fcOwn = false;
        }
        return true;
    }

    /** Back to the interpreter's own flow control (before the functional header is set again). */
    private void flowOff(ObdClient c) throws IOException {
        if (fcOwn) {
            if (c.send("ATFCSM0", 1500) != null) {      // no prompt: still set as far as we know, the next header sends it again
                fcOwn = false;
            }
        }
    }

    // ------------------------------------------------------------------ control unit search

    /** One chunk of the search in the open session; never more than scanChunkMs, never over the round budget. */
    private void runScan(ObdClient c, long deadline) throws IOException {
        if (!scanWanted || scanDone || stopped) {
            return;
        }
        long start = System.currentTimeMillis();
        long end = Math.min(start + scanChunkMs, deadline - SESSION_RESERVE_MS);
        String[] setup = {"ATH1", "ATCM700", "ATCF700", "ATST25"};
        boolean changed = false;
        try {
            for (int i = 0; i < setup.length; i++) {
                changed = true;
                if (c.send(setup[i], cmdMs(deadline)) == null) {
                    error("no answer to " + setup[i]);
                    return;
                }
            }
            put("obd.scan", "running");
            if (fullWanted) {
                put("obd.scan_phase", "ids");
            }
            while (!stopped && (scanId <= scanToId || scanRetry.size() > 0) && scanWork < scanTotalMs && System.currentTimeMillis() < end) {
                long t0 = System.currentTimeMillis();
                boolean again = scanId > scanToId;
                int[] r = again ? (int[]) scanRetry.firstElement() : null;
                String id = hex3(again ? r[0] : scanId);
                if (id.equals("7DF")) {                     // functional broadcast: every emission unit answers, it is no unit
                    scanId++;
                    continue;
                }
                if (c.send("ATSH" + id, cmdMs(deadline)) == null) {
                    break;
                }
                String ans = c.sendLines("1901FF", 1500);
                if (ans == null) {
                    break;                                  // no prompt: the interpreter is busy, go on next round
                }
                String rsp = responder(ans);
                if (rsp != null) {
                    synchronized (ecus) {
                        ecus.addElement(id + ":" + rsp);
                    }
                }
                boolean failed = rsp == null && ObdResponse.isBusy(ans);   // bus error / busy: not the same as "nobody there"
                if (again) {
                    scanRetry.removeElementAt(0);
                    if (failed && ++r[1] < RETRY_TRIES) {
                        scanRetry.addElement(r);
                    } else if (failed) {
                        scanLost++;
                    }
                } else {
                    if (failed && scanRetry.size() < RETRY_IDS) {
                        scanRetry.addElement(new int[] {scanId, 0});
                    } else if (failed) {
                        scanLost++;
                    }
                    scanId++;
                }
                scanWork += System.currentTimeMillis() - t0;
                scanBusyRow = failed ? scanBusyRow + 1 : 0;
                if (failed && (again || scanBusyRow >= BUSY_ROW)) {
                    scanBusyRow = 0;
                    break;                                  // give the bus a moment: go on next round
                }
            }
        } finally {
            if (changed) {
                try {
                    c.send("ATH0", 1500);
                    c.send("ATCF7E8", 1500);
                    c.send("ATCM7F8", 1500);
                    c.send("ATSH7DF", 1500);
                    c.send("ATAR", 1500);
                    c.send("ATST64", 1500);
                } catch (Throwable t) {
                    // the connection is closed right after anyway
                }
            }
        }
        StringBuffer sb = new StringBuffer();
        synchronized (ecus) {
            for (int i = 0; i < ecus.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append((String) ecus.elementAt(i));
            }
        }
        if (fullWanted) {
            put("obd.scan_n", (scanId - scanFromId) + "/" + (scanToId - scanFromId + 1));
        }
        if ((scanId > scanToId && scanRetry.size() == 0) || scanWork >= scanTotalMs) {
            scanDone = true;
            int lost = scanLost + scanRetry.size();
            boolean partial = scanId <= scanToId || lost > 0;
            if (scanId <= scanToId) {
                log("control unit search stopped at " + hex3(scanId) + " (time limit)");
            }
            if (lost > 0) {
                log("control unit search: " + lost + " ids without an answer because of bus errors");
                put("obd.scan_lost", String.valueOf(lost));
            }
            if (fullWanted) {
                fullPartial = partial;                      // the full scan goes on with the fault memory; it ends the scan signal itself
                fullPhase = 1;
                fullIdx = 0;
                fullSub = 0;
                put("obd.scan_phase", "dtc");
            } else {
                put("obd.scan", partial ? "partial" : "done");
            }
        }
        put("obd.ecus", sb.length() == 0 ? "none" : sb.toString());
    }

    /** The answering CAN id (3 hex digits, 700-7FF) of the first answer line with headers on, or null if nobody answered. */
    static String responder(String lines) {
        java.util.StringTokenizer st = new java.util.StringTokenizer(lines, "\n");
        while (st.hasMoreTokens()) {
            String r = squeezeUpper(st.nextToken());
            if (r.length() < 7 || !isHexText(r)) {
                continue;
            }
            int v = Integer.parseInt(r.substring(0, 3), 16);
            if (v >= 0x700 && v <= 0x7FF) {
                return r.substring(0, 3);
            }
        }
        return null;
    }

    private static boolean isHexText(String s) {
        for (int i = 0; i < s.length(); i++) {
            if ("0123456789ABCDEF".indexOf(s.charAt(i)) < 0) {
                return false;
            }
        }
        return s.length() > 0;
    }

    private static String squeezeUpper(String s) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch > ' ') {
                sb.append(Character.toUpperCase(ch));
            }
        }
        return sb.toString();
    }

    private static String hex3(int v) {
        String h = "0123456789ABCDEF";
        return "" + h.charAt((v >> 8) & 15) + h.charAt((v >> 4) & 15) + h.charAt(v & 15);
    }

    // ------------------------------------------------------------------ full scan: fault memory and system name of every unit found

    private static final String[] DTC_REQ = {"1902AF"};
    private static final String[] ENGINE_REQ = {"1902AF", "03", "07", "0A"};     // the engine (7E0) also answers the emission-related OBD services
    private static final String[] IDENT_REQ = {"22F197"};                        // system name of the unit

    private String[] fullRequests(String hdr) {
        if (fullPhase == 2) {
            return IDENT_REQ;
        }
        return hdr.equals("7E0") ? ENGINE_REQ : DTC_REQ;
    }

    /** 1902AF -> dtc, 03 -> obd03, 22F197 -> f197 (the last part of obd.ecu.<hdr>.). */
    private static String keyOf(String req) {
        if (req.equals("1902AF")) {
            return "dtc";
        }
        if (req.length() == 2) {
            return "obd" + req.toLowerCase();
        }
        return req.substring(2).toLowerCase();
    }

    private Vector unitsNow() {
        Vector v = new Vector();
        synchronized (ecus) {
            for (int i = 0; i < ecus.size(); i++) {
                v.addElement(ecus.elementAt(i));
            }
        }
        return v;
    }

    private int failsOf(String hdr) {
        Object o = fullFails.get(hdr);
        return o == null ? 0 : ((Integer) o).intValue();
    }

    private void finishFull(int done, int total) {
        fullDone = true;
        put("obd.scan_n", done + "/" + total);
        put("obd.scan_phase", "done");
        put("obd.scan", fullPartial ? "partial" : "done");
        if (fullPartial) {
            log("full scan stopped (time limit)");
        }
    }

    /** One chunk of the full scan in the open session (the phases after the search): never more than fullChunkMs, never over the round budget. */
    private void runFull(ObdClient c, long deadline) throws IOException {
        if (stopped || fullPhase == 0 || fullDone) {
            return;
        }
        long end = Math.min(System.currentTimeMillis() + fullChunkMs, deadline - SESSION_RESERVE_MS);
        String[] setup = {"ATL0", "ATS0", "ATH0", "ATCAF1", "ATST64"};
        for (int i = 0; i < setup.length; i++) {
            if (c.send(setup[i], cmdMs(deadline)) == null) {
                error("no answer to " + setup[i]);
                return;
            }
        }
        String curHdr = "";
        String curRsp = "";
        boolean asked = false;
        try {
            while (!stopped && System.currentTimeMillis() < end) {
                Vector units = unitsNow();
                int phases = identWanted ? 2 : 1;
                int total = units.size() * phases;
                if (fullIdx >= units.size()) {
                    if (fullPhase < phases) {
                        fullPhase++;
                        fullIdx = 0;
                        fullSub = 0;
                        put("obd.scan_phase", "ident");
                        continue;
                    }
                    finishFull(total, total);
                    return;
                }
                if (fullWork >= fullTotalMs) {
                    fullPartial = true;
                    finishFull((fullPhase - 1) * units.size() + fullIdx, total);
                    return;
                }
                String pair = (String) units.elementAt(fullIdx);
                String hdr = pair.substring(0, 3);
                String rsp = pair.substring(4);
                String[] reqs = fullRequests(hdr);
                if (fullSub >= reqs.length || failsOf(hdr) >= 3) {
                    fullIdx++;
                    fullSub = 0;
                    put("obd.scan_n", ((fullPhase - 1) * units.size() + fullIdx) + "/" + total);
                    continue;
                }
                String req = reqs[fullSub];
                int wait = fullSlow ? SLOW_REQ_MS : REQ_MS;
                if (deadline - System.currentTimeMillis() < wait + 1000) {
                    break;                                  // would not fit in this round: next round
                }
                if (asked) {
                    sleep(PAUSE_MS);
                }
                if (!hdr.equals(curHdr)) {
                    if (!header(c, hdr, deadline)) {
                        break;
                    }
                    curHdr = hdr;
                }
                if (!rsp.equals(curRsp)) {
                    if (c.send("ATCRA" + rsp, cmdMs(deadline)) == null) {
                        break;
                    }
                    curRsp = rsp;
                }
                long t0 = System.currentTimeMillis();
                String value;
                boolean prompt = true;
                boolean slow = fullSlow;
                try {
                    if (slow) {
                        slowOn(c, deadline);
                    }
                    try {
                        String answer = c.sendLines(req, wait);
                        prompt = answer != null;
                        value = answer == null ? "NONE" : ObdResponse.parse(answer, req);
                    } finally {
                        if (slow) {
                            slowOff(c);
                        }
                    }
                } catch (IllegalArgumentException e) {
                    log("request refused: " + req);         // cannot happen (the list is fixed and allowed), but never send it
                    fullSlow = false;
                    fullSub++;
                    continue;
                }
                asked = true;
                String pendingOnly = "NEG:" + req.substring(0, 2) + ":78";
                fullSlow = !slow && value.equals(pendingOnly);       // once more, with a long wait; never a third time
                boolean silent = value.equals("NONE") || value.equals("BUSY");
                if (silent && req.startsWith("19") && !slow && prompt && !fullAgain) {   // a fault memory without answer is asked exactly once more
                    fullAgain = true;
                    fullWork += System.currentTimeMillis() - t0;
                    continue;
                }
                fullAgain = false;
                if (slow && (value.equals("NONE") || value.equals("BUSY"))) {
                    value = pendingOnly;                    // keep what the unit did say
                }
                put("obd.ecu." + hdr.toLowerCase() + "." + keyOf(req), value);
                if (value.equals("NONE") || value.equals("BUSY")) {
                    fullFails.put(hdr, new Integer(failsOf(hdr) + 1));
                }
                if (!fullSlow) {
                    fullSub++;
                }
                fullWork += System.currentTimeMillis() - t0;
                if (!prompt) {
                    break;                                  // the interpreter is still busy: do not talk over it
                }
            }
        } finally {
            if (curHdr.length() > 0 || curRsp.length() > 0) {
                try {
                    flowOff(c);
                    c.send("ATSH7DF", 1500);
                    c.send("ATAR", 1500);
                } catch (Throwable t) {
                    // the connection is closed right after anyway
                }
            }
        }
    }

    // ------------------------------------------------------------------ waiting long for a unit that said "response pending"

    /**
     * The interpreter gives up after ATST (400 ms here, shortened by its adaptive timing). A unit that answers 7F xx 78 needs up to 5 s: fixed timing, ATST FF
     * (1 s) and, where the interpreter knows it (ELM327 2.2 and later; else it answers "?", which changes nothing), five times that. Always followed by slowOff().
     */
    private void slowOn(ObdClient c, long deadline) throws IOException {
        c.send("ATAT0", cmdMs(deadline));
        c.send("ATCTM5", cmdMs(deadline));
        c.send("ATSTFF", cmdMs(deadline));
    }

    /** Standard waiting again. ATST64 first: if the interpreter is still busy it swallows the first command, and every setup sends ATST64 anyway. */
    private void slowOff(ObdClient c) {
        try {
            c.send("ATST64", 1500);
            c.send("ATAT1", 1500);
            c.send("ATCTM1", 1500);
        } catch (Throwable t) {
            // the next connection sets it again
        }
    }

    // ------------------------------------------------------------------ the catalog runner

    /**
     * Asks the catalog lines that are due, one at a time, in the open session. The result of each goes out as obd.raw.<id>
     * (hex / NEG:svc:nrc / NONE / BUSY). Limits: at most MAX_REQ_PER_ROUND requests, PAUSE_MS between them, nothing that does
     * not fit in the round budget. Header and filter are put back (ATSH 7DF, ATAR) at the end.
     */
    private int runCatalog(ObdClient c, long deadline) throws IOException {       // 0 = nothing due, 1 = asked, -1 = the adapter gave no prompt
        ObdCatalog cat = catalog;
        if (cat == null || cat.lines.size() == 0 || stopped) {
            return 0;
        }
        long now = System.currentTimeMillis();
        Vector due = new Vector();
        for (int i = 0; i < cat.lines.size(); i++) {
            ObdCatalog.Line ln = (ObdCatalog.Line) cat.lines.elementAt(i);
            if (ln.off || now < ln.pausedUntil || (ln.whenRun && !engineRunning)) {
                continue;
            }
            if (ln.lastRun == 0 || now - ln.lastRun >= every(ln) * 1000L) {
                int at = due.size();
                while (at > 0 && overdue((ObdCatalog.Line) due.elementAt(at - 1), now) < overdue(ln, now)) {
                    at--;
                }
                due.insertElementAt(ln, at);
            }
        }
        if (due.size() == 0) {
            return 0;
        }
        String[] setup = {"ATL0", "ATS0", "ATH0", "ATCAF1", "ATST64"};
        for (int i = 0; i < setup.length; i++) {
            if (c.send(setup[i], cmdMs(deadline)) == null) {
                error("no answer to " + setup[i]);
                return -1;
            }
        }
        String curHdr = "";
        String curRsp = "";
        int done = 0;
        boolean busy = false;
        try {
            for (int i = 0; i < due.size() && done < MAX_REQ_PER_ROUND && !stopped; i++) {
                ObdCatalog.Line ln = (ObdCatalog.Line) due.elementAt(i);
                if (deadline - System.currentTimeMillis() < REQ_MS + 1000) {
                    break;                                  // would not fit in this round: next round
                }
                if (done > 0) {
                    sleep(PAUSE_MS);
                }
                if (!ln.hdr.equals(curHdr)) {
                    if (!header(c, ln.hdr, deadline)) {
                        busy = true;                        // no prompt (also before the first request): do not stay on a half set header
                        break;
                    }
                    curHdr = ln.hdr;
                }
                if (!ln.rsp.equals(curRsp)) {
                    if (c.send("ATCRA" + ln.rsp, cmdMs(deadline)) == null) {
                        busy = true;
                        break;
                    }
                    curRsp = ln.rsp;
                }
                String value;
                boolean prompt = true;
                try {
                    String answer = c.sendLines(ln.req, REQ_MS);
                    prompt = answer != null;
                    value = answer == null ? "NONE" : ObdResponse.parse(answer, ln.req);
                } catch (IllegalArgumentException e) {
                    ln.off = true;                          // cannot happen (the catalog was checked), but never send it
                    log("request refused: " + ln.id);
                    continue;
                }
                done++;
                record(ln, value);
                if (!prompt) {
                    busy = true;
                    break;                                  // the interpreter is still busy: do not talk over it
                }
            }
        } finally {
            if (curHdr.length() > 0 || curRsp.length() > 0) {
                try {
                    flowOff(c);
                    c.send("ATSH7DF", 1500);
                    c.send("ATAR", 1500);
                } catch (Throwable t) {
                    // the connection is closed right after anyway
                }
            }
        }
        return busy ? -1 : done > 0 ? 1 : 0;
    }

    private static long overdue(ObdCatalog.Line ln, long now) {
        return ln.lastRun == 0 ? Long.MAX_VALUE : now - ln.lastRun - every(ln) * 1000L;
    }

    /** Output of one result and the failure policy: 3 x NONE/BUSY = 1 hour pause, NRC 11/12/31/33 = off until another catalog. */
    private void record(ObdCatalog.Line ln, String value) {
        ln.lastRun = System.currentTimeMillis();
        put("obd.raw." + ln.id, value);
        if (value.equals("NONE") || value.equals("BUSY")) {
            ln.fails++;
            if (ln.fails >= 3) {
                ln.fails = 0;
                ln.pausedUntil = ln.lastRun + 3600000L;
                log("no answer to " + ln.id + " three times, pause 1 h");
            }
            return;
        }
        ln.fails = 0;
        String nrc = ObdResponse.nrc(value);
        if (nrc.equals("11") || nrc.equals("12") || nrc.equals("31") || nrc.equals("33")) {
            ln.off = true;
            log(ln.id + " refused with " + value + ", off");
        }
    }

    // ------------------------------------------------------------------ connecting without timeouts of the API

    /**
     * Opens the TCP connection with a time limit although the old API has none: the attempt runs in a helper thread, we wait
     * for it at most timeoutMs, and an attempt that comes too late closes itself. Only one attempt may hang at a time.
     * Returns null (and sets lastFail) if there is no connection.
     */
    Socket connect(String h, int timeoutMs) {
        lastFail = "";
        synchronized (lock) {
            for (int i = pending.size() - 1; i >= 0; i--) {
                Connector old = (Connector) pending.elementAt(i);
                if (old.isDone()) {
                    old.abandon();                      // closes a socket that came too late
                    pending.removeElementAt(i);
                }
            }
            int same = 0;                               // per address: a dead one must not block the other known addresses
            long age = -1L;
            for (int i = 0; i < pending.size(); i++) {
                Connector old = (Connector) pending.elementAt(i);
                if (old.h.equals(h)) {
                    same++;
                    age = System.currentTimeMillis() - old.startedAt;
                }
            }
            if (same >= MAX_PENDING || pending.size() >= 3 * MAX_PENDING || (same > 0 && age >= 0L && age < pendingRetryMs)) {
                lastFail = "an earlier attempt is still running";
                return null;
            }
        }
        Connector c = newConnector(h, port);
        c.limitMs = timeoutMs + 500;
        synchronized (lock) {
            if (stopped) {
                lastFail = "stopped";
                return null;
            }
            pending.addElement(c);
        }
        try {
            c.setDaemon(true);
            c.start();
        } catch (Throwable t) {
            synchronized (lock) {
                pending.removeElement(c);
            }
            lastFail = "thread: " + shortErr(t);
            return null;
        }
        Socket s = c.await(timeoutMs);
        if (s == null) {
            lastFail = c.failure();
        }
        return s;
    }

    /** The helper thread of one connection attempt. */
    static class Connector extends Thread {
        private final String h;
        private final int p;
        private Socket socket;
        private boolean done = false;
        private boolean abandoned = false;
        private String fail = "timeout";
        final long startedAt = System.currentTimeMillis();
        volatile int limitMs = 0;                       // > 0: ask the JVM for a real time limit (Socket.connect(addr, ms)) if it can

        Connector(String h, int p) {
            super("obd-connect");
            this.h = h;
            this.p = p;
        }

        /** The real connection. */
        Socket open() throws IOException {
            if (limitMs > 0) {
                Socket t = timedOpen(h, p, limitMs);
                if (t != null) {
                    return t;
                }
            }
            return new Socket(h, p);
        }

        private static boolean reflectionTried = false;
        private static Method connectMethod = null;
        private static Constructor addrConstructor = null;

        /** "timed" if the JVM offers Socket.connect(SocketAddress, int) (Java 1.4), else "plain". Looked up by reflection. */
        static synchronized String timedState() {
            if (!reflectionTried) {
                reflectionTried = true;
                try {
                    Class sa = Class.forName("java.net.SocketAddress");
                    Class isa = Class.forName("java.net.InetSocketAddress");
                    connectMethod = Socket.class.getMethod("connect", new Class[] {sa, Integer.TYPE});
                    addrConstructor = isa.getConstructor(new Class[] {String.class, Integer.TYPE});
                } catch (Throwable t) {
                    connectMethod = null;
                    addrConstructor = null;
                }
            }
            return connectMethod != null && addrConstructor != null ? "timed" : "plain";
        }

        /** Connects with a real time limit; null if the JVM cannot do that (the caller then uses the plain way). */
        private static Socket timedOpen(String h, int p, int ms) throws IOException {
            if (!timedState().equals("timed")) {
                return null;
            }
            Socket s = new Socket();
            try {
                Object addr = addrConstructor.newInstance(new Object[] {h, new Integer(p)});
                connectMethod.invoke(s, new Object[] {addr, new Integer(ms)});
                return s;
            } catch (InvocationTargetException e) {
                closeQuietly(s);
                Throwable t = e.getTargetException();
                if (t instanceof IOException) {
                    throw (IOException) t;
                }
                throw new IOException(String.valueOf(t));
            } catch (Throwable t) {
                closeQuietly(s);
                throw new IOException("connect: " + t);
            }
        }

        private static void closeQuietly(Socket s) {
            try {
                s.close();
            } catch (Throwable t) {
                // ignore
            }
        }

        public void run() {
            Socket s = null;
            String err = "";
            try {
                s = open();
            } catch (Throwable t) {
                err = shortErr(t);
            }
            synchronized (this) {
                done = true;
                if (abandoned && s != null) {
                    try {
                        s.close();
                    } catch (Throwable t) {
                        // ignore
                    }
                    s = null;
                }
                socket = s;
                if (err.length() > 0) {
                    fail = err;
                }
                notifyAll();
            }
        }

        synchronized Socket await(int ms) {
            long end = System.currentTimeMillis() + ms;
            while (!done) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) {
                    abandoned = true;                   // it closes itself if it still connects
                    fail = "timeout";
                    return null;
                }
                try {
                    wait(left);
                } catch (InterruptedException e) {
                    abandoned = true;
                    return null;
                }
            }
            return socket;
        }

        /** The connected socket if the attempt ended successfully (handed out once), else null. */
        synchronized Socket takeResult() {
            Socket r = done ? socket : null;
            if (r != null) {
                socket = null;
            }
            return r;
        }

        synchronized boolean isDone() {
            return done;
        }

        synchronized void abandon() {
            abandoned = true;
            if (done && socket != null) {
                try {
                    socket.close();
                } catch (Throwable t) {
                    // ignore
                }
            }
        }

        synchronized String failure() {
            return fail;
        }
    }

    // ------------------------------------------------------------------ results and helpers

    private void plug(String st) {
        put("obd.plug", st);
        if (!st.equals(state)) {
            state = st;
            log("plug: " + st);
        }
    }

    private void error(String text) {
        text = cut(text, 64);
        put("obd.error", text);
        if (!text.equals(lastError)) {
            lastError = text;
            if (!text.equals("none")) {
                log("error: " + text);
            }
        }
    }

    private void put(String name, String value) {
        try {
            sink.put(name, value);
        } catch (Throwable t) {
            // the sink is the caller's: never let it stop us
        }
    }

    private void log(String line) {
        try {
            sink.log("obd " + line);
        } catch (Throwable t) {
            // ignore
        }
    }

    /** "12.4V" -> "12.4"; null if there is no plausible voltage (the ELM327 measures 0 to 30 V, a car battery 5 to 20). */
    static String parseVoltage(String s) {
        if (s == null) {
            return null;
        }
        int v = s.indexOf('V');
        if (v < 0) {
            v = s.indexOf('v');
        }
        if (v < 0) {
            return null;
        }
        int end = v;
        while (end > 0 && s.charAt(end - 1) == ' ') {
            end--;
        }
        int start = end;
        while (start > 0 && (Character.isDigit(s.charAt(start - 1)) || s.charAt(start - 1) == '.')) {
            start--;
        }
        if (start == end) {
            return null;
        }
        String num = s.substring(start, end);
        try {
            double d = Double.valueOf(num).doubleValue();
            if (d < 5.0 || d > 20.0) {
                return null;
            }
        } catch (Throwable t) {
            return null;
        }
        return num;
    }

    /** ELM327 protocol number ("6" or "A6") to a short name. */
    static String protocolName(String dpn) {
        String d = dpn.trim();
        if (d.length() == 2 && (d.charAt(0) == 'A' || d.charAt(0) == 'a')) {
            d = d.substring(1);
        }
        if (d.length() != 1) {
            return cut(dpn, 40);
        }
        switch (Character.toUpperCase(d.charAt(0))) {
            case '1': return "SAE J1850 PWM";
            case '2': return "SAE J1850 VPW";
            case '3': return "ISO 9141-2";
            case '4': return "ISO 14230-4 KWP (5 baud)";
            case '5': return "ISO 14230-4 KWP (fast)";
            case '6': return "ISO 15765-4 CAN 11/500";
            case '7': return "ISO 15765-4 CAN 29/500";
            case '8': return "ISO 15765-4 CAN 11/250";
            case '9': return "ISO 15765-4 CAN 29/250";
            case 'A': return "SAE J1939 CAN";
            case 'B': return "USER1 CAN";
            case 'C': return "USER2 CAN";
            default: return cut(dpn, 40);
        }
    }

    static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    static String shortErr(Throwable t) {
        String m = t.getMessage();
        if (m != null && m.length() > 0) {
            return cut(m, 60);
        }
        String n = t.getClass().getName();
        return cut(n.substring(n.lastIndexOf('.') + 1), 60);
    }
}
