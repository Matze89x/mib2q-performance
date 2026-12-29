// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Das Rundinstrument der Audi-Sportanzeigen (Vorlage "sportgauge_large" im Fahrzeug, nichts davon liegt hier bei). Die Zahl in der Mitte zeigt den Wert
 * selbst statt der Prozent des Zeigers.
 * Das Prozentzeichen der Vorlage ist ausgeblendet (bei Werten ueber 999 auch die Ziffern), und die Anzeige ist etwas groesser.
 */
package org.mib2q.performance;

import de.esolutions.graphics.eal.api.INode3D;
import de.esolutions.hmi.widgets.audi.evo.high.RedrawContextHigh;
import de.esolutions.hmi.widgets.audi.evo.high.widgets.sport.CircularGaugeRendererHigh;
import de.esolutions.hmi.widgets.audi.evo.widgets.sport.CircularGaugeController;

final class FsGauge extends CircularGaugeRendererHigh {

    float digit = 0f;                            /* unter 0: keine Ziffern */
    float scale = FsLayout.RING_SCALE;           /* je Ring */
    boolean percent = false;
    boolean bare = false;                        /* ohne Zifferblatt und Schatten (Bild des Kombiinstruments dahinter) */

    FsGauge(CircularGaugeController c) {
        super(c);
    }

    protected void applyProperties(RedrawContextHigh ctx) {
        super.applyProperties(ctx);
        this.setProperty("sg_value_digit", digit < 0f ? 0f : digit);
        try {
            this.node.setScale(scale, scale, 1f);
            INode3D root = this.node.getNode();
            show(root, "Instrument_large", !bare, 0);
            show(root, "Instrument_shadow", !bare, 0);
            show(root, "Percent_large", percent, 0);
            show(root, "digits_sportgauge", digit >= 0f, 0);
        } catch (Throwable t) {
            FsError.report("Rundanzeige", t);        /* dann wie die Vorlage */
        }
    }

    private static void show(INode3D node, String name, boolean on, int depth) {
        if (node == null || depth > 5) {
            return;
        }
        if (name.equals(node.getName())) {
            node.setVisible(on);
            return;
        }
        long n = node.getChildCount();
        for (long i = 0; i < n && i < 40; i++) {
            show(node.getChildAtIndex(i), name, on, depth + 1);
        }
    }
}
