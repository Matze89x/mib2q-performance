// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance.obd;

import java.util.HashMap;
import java.util.Map;

/** Short check on the computer against FakeElm: whitelist, one round with a catalog, one full scan (reading only). No car, no adapter. */
public class ObdSmokeTest {
    private static int checks = 0;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    public static void main(String[] args) throws Exception {
        for (String ok : new String[] {"ATE0", "ATRV", "0100", "03", "07", "0A", "1902AF", "22F187"}) {
            check(ObdWhitelist.isAllowed(ok), "must be allowed: " + ok);
        }
        for (String no : new String[] {"04", "14", "1000", "1100", "2700", "2E0000", "2F0000", "3100", "0800", "8500", "ATPP", "03\r04"}) {
            check(!ObdWhitelist.isAllowed(no), "must be refused: " + no);
        }

        final Map<String, String> got = new HashMap<String, String>();
        FakeElm elm = new FakeElm();
        elm.table.put("0105", "41057B");
        elm.table.put("1902AF", "5902FF01234508");
        elm.scanTable.put("7E0", "7E8 06 59 01 FF 00 00 01");
        ObdProbe probe = new ObdProbe(new ObdSink() {
            public void put(String name, String value) {
                synchronized (got) {
                    got.put(name, value);
                }
            }

            public void log(String line) {
            }
        });
        probe.configure("127.0.0.1", elm.port());
        check(probe.setCatalog("obd-cat 1\ncoolant|7E0|7E8|0105|10|ign\nbad|7E0|7E8|04|10|ign\n") == 1, "one valid catalog line");
        probe.poll();
        check("connected".equals(got.get("obd.plug")), "connected: " + got);
        check("12.4".equals(got.get("obd.battery_v")), "voltage: " + got);
        check("41057B".equals(got.get("obd.raw.coolant")), "catalog value: " + got);

        probe.setScanIdRange(0x7E0, 0x7E0);
        probe.requestFullScan();
        for (int i = 0; i < 5 && !probe.isFullScanDone(); i++) {
            probe.poll();
        }
        check(probe.isFullScanDone(), "full scan done: " + got);
        check("5902FF01234508".equals(got.get("obd.ecu.7e0.dtc")), "fault memory read: " + got);
        synchronized (elm.received) {
            for (String cmd : elm.received) {
                check(ObdWhitelist.isAllowed(cmd), "something not on the list went out: " + cmd);
            }
        }
        probe.stop();
        elm.close();
        System.out.println("ObdSmokeTest ok, " + checks + " checks");
    }
}
