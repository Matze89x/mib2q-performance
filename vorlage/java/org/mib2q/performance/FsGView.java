// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * "G-Kraefte": die Seite aus Textfeldern des MMI (Ringe und Fadenkreuz aus Punkten, der bewegliche Punkt ist ein groesseres
 * Zeichen). Diese Fassung kommt ohne eigene Bilder aus.
 * Alles entsteht beim Bauen; beim Zeigen werden nur geaenderte Felder angefasst. Nur im Faden des MMI.
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

import de.audi.tghu.system.hmi.evohigh.FontFactory;
import de.esolutions.hmi.widgets.audi.base.AbstractWidget;
import de.esolutions.hmi.widgets.audi.evo.high.widgets.LabelRendererHigh;
import de.esolutions.hmi.widgets.audi.evo.widgets.ContainerController;
import de.esolutions.hmi.widgets.audi.evo.widgets.LabelController;

final class FsGView {

    static final String SMALL = "\u00b7", BIG = "\u2022";      /* beide in den Schriften des Autos vorhanden */

    private final LabelController[] fixed;           /* Punkte und Ringbeschriftung */
    private final LabelController[] text = new LabelController[8];
    private final LabelController dot;
    private boolean visible = false;
    private boolean drawer = false;
    private final String[] shown = new String[8];
    private int x = -1, y = -1;

    FsGView(ContainerController body, int terminal, int[] normal, int[] dim, int[] red) {
        int[][] dots = GForce.dots();
        int[][] rings = GForce.ringTexts();
        fixed = new LabelController[dots.length + rings.length];
        for (int i = 0; i < dots.length; i++) {
            fixed[i] = label(body, dots[i][0] - 10, dots[i][1] - 15, 20, 30, 2, dim, 0, terminal);
            fixed[i].setText(SMALL);
        }
        String[] values = { "0,2", "0,4", "0,6 g" };
        for (int r = 0; r < rings.length; r++) {
            LabelController l = label(body, rings[r][0], rings[r][1], rings[r][2], rings[r][3], 1, dim, 5, terminal);      /* 18 px */
            l.setText(values[r]);
            fixed[dots.length + r] = l;
        }
        int[][] at = GForce.texts(true);
        for (int i = 0; i < text.length; i++) {
            int kind = i % 4;
            text[i] = label(body, at[i][0], at[i][1], at[i][2], at[i][3], 2, kind == 1 || kind == 3 ? normal : dim,
                    kind == 1 ? 3 : 0, terminal);    /* der aktuelle Wert gross (46 px) */
        }
        dot = label(body, GForce.CX - GForce.DOT / 2, GForce.CY - GForce.DOT / 2, GForce.DOT, GForce.DOT, 2, red, 3, terminal);
        dot.setText(BIG);
    }

    private static LabelController label(ContainerController body, int x, int y, int w, int h, int align, int[] color, int font, int terminal) {
        LabelController l = new LabelController();
        LabelRendererHigh r = new LabelRendererHigh(l);
        l.setRenderer(r);
        r.setAlignment(align, 5);
        if (font != 0) {
            try {
                r.setFonts(FontFactory.getFonts(font, terminal, AbstractWidget.framework));
            } catch (Throwable t) {
                Log.e("Fs", "Schrift " + font, t);   /* dann die Schrift des Bildschirms */
            }
        }
        l.setColorIndices(color);
        l.setBounds(x, y, w, h);
        l.setText("");
        l.setVisible(false);
        body.add(l);
        return l;
    }

    private static void put(LabelController l, String s) {
        l.setText(s);
        l.setCompositesDirty(true);
    }

    private static void visible(LabelController l, boolean on) {
        l.setVisible(on);
        l.setCompositesDirty(true);
    }

    /** Nach einem Fehler: jedes Feld einzeln unsichtbar, ein kaputtes haelt die anderen nicht auf. */
    void hide() {
        visible = false;
        for (int i = 0; i < fixed.length + text.length + 1; i++) {
            try {
                visible(i < fixed.length ? fixed[i] : i < fixed.length + text.length ? text[i - fixed.length] : dot, false);
            } catch (Throwable t) {
                Log.e("Fs", "G-Seite ausblenden", t);
            }
        }
    }

    /** s = null: Seite ausblenden. true = etwas geaendert. */
    boolean show(GForce.Shot s, boolean withDrawer) {
        boolean changed = false;
        boolean on = s != null;
        if (on != visible) {
            visible = on;
            changed = true;
            for (int i = 0; i < fixed.length; i++) {
                visible(fixed[i], on);
            }
            for (int i = 0; i < text.length; i++) {
                visible(text[i], on);
                shown[i] = null;
            }
            x = -1;
            if (!on) {
                visible(dot, false);
            }
        }
        if (!on) {
            return changed;
        }
        if (withDrawer != drawer || changed) {
            drawer = withDrawer;
            int[][] at = GForce.texts(withDrawer);
            for (int i = 0; i < text.length; i++) {
                text[i].setBounds(at[i][0], at[i][1], at[i][2], at[i][3]);
                shown[i] = null;
            }
        }
        String[] now = { "L\u00e4ngs", s.lon, "H\u00f6chstwert", s.maxLon, "Quer", s.lat, "H\u00f6chstwert", s.maxLat };
        for (int i = 0; i < text.length; i++) {
            if (!now[i].equals(shown[i])) {
                shown[i] = now[i];
                put(text[i], now[i]);
                changed = true;
            }
        }
        if (s.dot != dot.isVisible()) {
            visible(dot, s.dot);
            changed = true;
        }
        if (s.x != x || s.y != y) {
            x = s.x;
            y = s.y;
            dot.setBounds(x - GForce.DOT / 2, y - GForce.DOT / 2, GForce.DOT, GForce.DOT);
            put(dot, BIG);
            changed = true;
        }
        return changed;
    }
}
