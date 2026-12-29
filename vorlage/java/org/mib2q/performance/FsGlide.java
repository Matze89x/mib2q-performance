// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Der Rahmen der gewaehlten Zeile gleitet wie in den Listen von Audi - mit derselben Animation der Menues (Art 78, rund 0,2 s),
 * die auch dort den FocusCursorController schiebt. Sie laeuft nur beim Drehen; danach steht alles. Jeder Fehler schaltet das Gleiten ab
 * und der Rahmen springt wie bisher. Nur im Faden des MMI.
 *
 * Java 1.2 kompatibel.
 */
package org.mib2q.performance;

import de.audi.atip.hmi.view.AnimationListener;
import de.audi.atip.hmi.view.IAnimationController;
import de.esolutions.hmi.widgets.audi.base.animation.AbstractAnimation;
import de.esolutions.hmi.widgets.audi.evo.widgets.FocusCursorController;

final class FsGlide implements AnimationListener {

    private static final int MENU = 78;              /* Animationsart der Menues im MMI */
    private static final float SPAN = 1000f;

    private final FocusCursorController cursor;
    private AbstractAnimation animation;
    private int[] at;                                /* Ziel; null = kein Rahmen */
    private String page = "";
    private int y, from;                             /* gezeichnet, Start des Gleitens */
    private float base;
    private boolean off;

    FsGlide(FocusCursorController cursor) {
        this.cursor = cursor;
    }

    /** Stellt den Rahmen; gleitet, wenn sich auf derselben Seite nur die Zeile aendert. */
    void to(int[] r, String p) {
        if (r != null && at != null && p.equals(page) && r[0] == at[0] && r[1] == at[1] && r[2] == at[2] && r[3] == at[3]) {
            return;                                  /* neue Werte unterbrechen das Gleiten nicht */
        }
        boolean glide = !off && r != null && at != null && p.equals(page) && r[0] == at[0] && r[2] == at[2] && r[3] == at[3];
        at = r;
        page = p;
        if (!glide) {
            stop();
            jump();
            return;
        }
        from = y;
        try {
            if (animation != null && animation.isAnimating()) {
                base = animation.getValue();         /* weitergedreht: vom Stand aus weiter */
                animation.setTarget(animation.getTarget() + SPAN);
                return;
            }
            IAnimationController c = cursor.getTerminalImpl().getIAnimationController();
            if (c.isAnimationBlocked(MENU)) {
                jump();
                return;
            }
            if (animation == null) {
                AbstractAnimation a = (AbstractAnimation) c.getIAnimation(MENU);
                a.addListener(this);
                animation = a;
            }
            base = 0f;
            animation.startDynamicAnimation(0f, SPAN, MENU, false, cursor);
        } catch (Throwable t) {
            failed(t);
        }
    }

    void stop() {
        try {
            if (animation != null && animation.isAnimating()) {
                animation.stopAnimation();
            }
        } catch (Throwable t) {
            off = true;
        }
    }

    /** Seite verlassen: anhalten und vergessen, beim naechsten Mal wird gesetzt statt geglitten. */
    void reset() {
        stop();
        at = null;
    }

    private void jump() {
        if (at != null) {
            cursor.setBounds(at[0], at[1], at[2], at[3]);
            y = at[1];
        }
        cursor.setVisible(at != null);
        cursor.setCompositesDirty(true);
    }

    private void failed(Throwable t) {
        off = true;
        jump();
        Log.e("Fs", "Rahmen gleiten", t);
    }

    public void animate(int type, float value, int steps) {
        try {
            if (at == null) {
                return;
            }
            float span = animation.getTarget() - base;
            float p = span <= 0f ? 1f : (value - base) / span;
            p = p < 0f ? 0f : p > 1f ? 1f : p;
            y = from + Math.round((at[1] - from) * p);
            cursor.setBounds(at[0], y, at[2], at[3]);
            cursor.setCompositesDirty(true);
        } catch (Throwable t) {
            failed(t);
        }
    }

    public void animationStarted(int type, int steps) {
    }

    public void animationFinished(int type, int steps) {
        try {
            jump();
        } catch (Throwable t) {
            off = true;
        }
    }
}
