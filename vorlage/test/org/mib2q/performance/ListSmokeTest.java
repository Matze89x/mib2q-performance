// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
package org.mib2q.performance;

import java.io.File;

/** Short check on the computer: settings list, settings file, layout, G values, guard classes. No MMI classes are started. */
public class ListSmokeTest {
    private static int checks = 0;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    private static FsSettings.Row row(String key, String label) {
        FsSettings.Row r = new FsSettings.Row();
        r.label = label;
        r.def = FsSettings.def(key);
        return r;
    }

    public static void main(String[] args) {
        FsFiles.dir = new File(args[0]);
        new File(args[0]).mkdirs();
        FsSettings.forget();

        FsList list = new FsList();
        list.open(new FsSettings.Row[] {row("obd.show", "OBD anzeigen"), row("plug.interval", "Takt"), row("settings.reset", "Zuruecksetzen")});
        list.turn(1);
        check(list.press(1000L) == null && list.editing(), "number is being edited");
        list.turn(1);
        list.press(2000L);
        check("40".equals(FsSettings.get("plug.interval")), "value taken: " + FsSettings.get("plug.interval"));
        FsSettings.flush(true);
        FsSettings.forget();
        check("40".equals(FsSettings.get("plug.interval")), "value read back from the file");
        list.turn(1);
        check(list.press(3000L) == null, "first press only asks");
        check("settings.reset".equals(list.press(4000L)), "second press runs");

        FsModel.View v = new FsModel.View();
        v.title = "Performance - Einstellungen";
        v.drawer = true;
        list.fill(v, new FsModel.Source() {
            public String[] faults() { return null; }
            public void readFaults() { }
            public String plugState() { return ""; }
            public String plugDetail() { return ""; }
            public String plugAddress() { return ""; }
            public long plugLastValueAt() { return 0L; }
            public void connect() { }
            public void disconnect() { }
            public String plugMessage() { return ""; }
        }, true, 5000L);
        FsLayout at = FsLayout.of(v);
        check(at.name[0] != null && at.frame != null, "rows and frame placed");

        GForce.reset();
        GForce.sample(GForce.G / 2, 0f);
        check("0.5".equals(GForce.shot().down) || "0,50 g".equals(GForce.shot().maxLon), "peak kept");

        FsGuard.forget();
        FsGuard.healthyMs = 60000L;
        for (int i = 0; i < FsGuard.LIMIT; i++) {
            check(FsGuard.allow(), "start " + i + " allowed");
            FsGuard.forget();
        }
        check(!FsGuard.allow(), "blocked after unhealthy starts");

        FsLock.forget();
        check(FsLock.opening(), "first opening");
        FsLock.forget();                                 /* like a restart while still open */
        check(FsLock.locked(), "locked after an opening that did not end");
        System.out.println("ListSmokeTest ok, " + checks + " checks");
    }
}
