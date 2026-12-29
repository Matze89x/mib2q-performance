// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * "G-Kraefte": Laengs-/Querbeschleunigung aus LiveValues (DSICarVehicleStates, Attribut 14), Hoechstwerte
 * und die Masse der Seite. Ohne MMI-Klassen.
 *
 * Einheit: das Datenobjekt nennt keine, die Serie liest die beiden Felder nirgends. m/s^2 ist eine Annahme.
 * VORZEICHEN UNGEPRUEFT: laengs + = beschleunigen, quer + = Punkt nach rechts. Zeigt das Auto es andersherum, LON_SIGN bzw.
 * LAT_SIGN auf -1.
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

final class GForce {

    static final float G = 9.81f;
    static final float LON_SIGN = 1f, LAT_SIGN = 1f;
    static long tickMs = 150L;                       /* Bildtakt, nur solange die Seite zu sehen ist */

    static final float FULL_G = 0.6f;                /* aeusserer Ring */
    static final int CX = 512, CY = 239, RADIUS = 140;
    static final int DOT = 60;                       /* Feld des beweglichen Punkts */

    private static float maxLon = Float.NaN, maxLat = Float.NaN;

    private static float up, down, left, right;      /* m/s^2, je Richtung (Aussehen wie im Kombiinstrument) */

    /** Ein Bild der Seite, auf 0,01 g gerundet (NaN = noch nichts gemeldet). */
    static final class Shot {
        String lon, lat, maxLon, maxLat;
        int x = CX, y = CY;                          /* Mitte des Punkts */
        boolean dot;
        float lonG, latG;                            /* auf 0,01 g, nicht begrenzt (NaN = 0) */
        String up, down, left, right;                /* Hoechstwerte je Richtung, "0.8" */

        String key() {
            return lon + '|' + lat + '|' + maxLon + '|' + maxLat + '|' + x + ',' + y + dot + ',' + lonG + ',' + latG + up + down + left + right;
        }
    }

    private GForce() {}

    /** Aus dem DSI-Rueckruf (viele Male je Sekunde): nur zwei Vergleiche. Werte in m/s^2, NaN zaehlt nicht. */
    static synchronized void sample(float lon, float lat) {
        float a = Math.abs(lon);
        float b = Math.abs(lat);
        if (a == a && (maxLon != maxLon || a > maxLon)) {
            maxLon = a;
        }
        if (b == b && (maxLat != maxLat || b > maxLat)) {
            maxLat = b;
        }
        float y = lon * LON_SIGN;                    /* NaN faellt durch jeden Vergleich */
        float x = lat * LAT_SIGN;
        if (y > up) {
            up = y;
        }
        if (-y > down) {
            down = -y;
        }
        if (x > right) {
            right = x;
        }
        if (-x > left) {
            left = -x;
        }
    }

    /** Gemerkte Hoechstwerte (oben, unten, links, rechts) in m/s^2, z. B. aus der Datei. */
    static synchronized void restore(float u, float d, float l, float r) {
        up = Math.max(up, u);
        down = Math.max(down, d);
        left = Math.max(left, l);
        right = Math.max(right, r);
        float a = Math.max(up, down);
        float b = Math.max(left, right);
        if (a > 0f && !(maxLon >= a)) {
            maxLon = a;
        }
        if (b > 0f && !(maxLat >= b)) {
            maxLat = b;
        }
    }

    static synchronized float[] peaks() {
        return new float[] { up, down, left, right };
    }

    static synchronized void reset() {
        maxLon = Float.NaN;
        maxLat = Float.NaN;
        up = down = left = right = 0f;
    }

    static Shot shot() {
        float lon = LiveValues.get(LiveValues.ACC_LON) / G * LON_SIGN;
        float lat = LiveValues.get(LiveValues.ACC_LAT) / G * LAT_SIGN;
        float a;
        float b;
        synchronized (GForce.class) {
            a = maxLon / G;
            b = maxLat / G;
        }
        Shot s = new Shot();
        synchronized (GForce.class) {
            s.up = tenths(down / G);                 /* das Bild zeigt, wohin es einen drueckt: oben = Bremsen, unten = Gasgeben */
            s.down = tenths(up / G);
            s.left = tenths(left / G);
            s.right = tenths(right / G);
        }
        s.lon = text(lon, true);
        s.lat = text(Math.abs(lat), false);          /* ohne Vorzeichen: links/rechts zeigt der Punkt */
        s.maxLon = text(a, false);
        s.maxLat = text(b, false);
        s.dot = lon == lon || lat == lat;
        float x = lat == lat ? hundredths(lat) / 100f : 0f;
        float y = lon == lon ? hundredths(lon) / 100f : 0f;
        s.latG = x;
        s.lonG = -y;                                 /* nur das Bild; Zahl und gemerkte Werte bleiben: + = beschleunigen */
        float len = (float) Math.sqrt(x * x + y * y);
        float k = len > FULL_G ? FULL_G / len : 1f;  /* ueber dem Vollausschlag: Punkt bleibt am Rand */
        s.x = CX + Math.round(x * k / FULL_G * RADIUS);
        s.y = CY + Math.round(y * k / FULL_G * RADIUS);
        return s;
    }

    private static String tenths(float g) {
        int t = Math.round(g * 10f);
        return (t / 10) + "." + (t % 10);
    }

    private static int hundredths(float g) {
        return Math.round(g * 100f);
    }

    /** "+0,28 g", "0,05 g", "--". */
    static String text(float g, boolean signed) {
        if (g != g) {
            return "--";
        }
        int h = hundredths(g);
        int m = Math.abs(h);
        String sign = h < 0 ? "-" : signed && h > 0 ? "+" : "";
        return sign + (m / 100) + "," + (m / 10 % 10) + (m % 10) + " g";
    }

    /** Die festen Punkte: Ringe bei 0,2 / 0,4 / 0,6 g, Fadenkreuz und Mitte. Je {x, y}. */
    static int[][] dots() {
        int[] count = { 16, 24, 36 };
        int[] out = { 23, 70, 117 };                 /* Fadenkreuz: zwischen den Ringen */
        int[][] d = new int[count[0] + count[1] + count[2] + out.length * 4 + 1][];
        int n = 0;
        for (int r = 0; r < count.length; r++) {
            double radius = RADIUS * (r + 1) / 3.0;
            for (int i = 0; i < count[r]; i++) {
                double a = 2 * Math.PI * i / count[r];
                d[n++] = new int[] { CX + (int) Math.round(radius * Math.cos(a)), CY + (int) Math.round(radius * Math.sin(a)) };
            }
        }
        for (int i = 0; i < out.length; i++) {
            d[n++] = new int[] { CX + out[i], CY };
            d[n++] = new int[] { CX - out[i], CY };
            d[n++] = new int[] { CX, CY + out[i] };
            d[n++] = new int[] { CX, CY - out[i] };
        }
        d[n] = new int[] { CX, CY };
        return d;
    }

    /**
     * Die Textfelder {x, y, breite, hoehe}: je Achse Name, Wert, "Hoechstwert", Hoechstwert (erst laengs, dann quer).
     * Mit Schublade links und rechts vom Kreis; ohne (Seitenliste links) beides rechts.
     */
    static int[][] texts(boolean drawer) {
        int[][] t = new int[8][];
        for (int axis = 0; axis < 2; axis++) {
            int x = drawer && axis == 0 ? 80 : 690;
            int y = drawer ? 110 : 86 + axis * 158;
            int step = drawer ? 40 : 32;
            int at = axis * 4;
            t[at] = new int[] { x, y, 255, 30 };
            t[at + 1] = new int[] { x, y + step, 255, drawer ? 56 : 50 };
            t[at + 2] = new int[] { x, y + (drawer ? 150 : 88), 255, 28 };
            t[at + 3] = new int[] { x, y + (drawer ? 185 : 118), 255, 30 };
        }
        return t;
    }

    /** Die Ringbeschriftung "0,2" / "0,4" / "0,6 g", jeweils oben rechts am Ring. */
    static int[][] ringTexts() {
        int[][] t = new int[3][];
        for (int r = 0; r < 3; r++) {
            int off = (int) Math.round(RADIUS * (r + 1) / 3.0 * 0.7071);
            t[r] = new int[] { CX + off + 4, CY - off - 20, 60, 20 };
        }
        return t;
    }
}
