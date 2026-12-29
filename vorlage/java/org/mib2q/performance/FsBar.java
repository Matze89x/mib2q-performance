// In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
/*
 * Der Balken des MMI ohne Modell. Das Original zeigt sich nur, wenn ein Modell Inhalt gemeldet hat.
 */
package org.mib2q.performance;

import de.esolutions.hmi.widgets.audi.evo.widgets.ProgressBarController;

final class FsBar extends ProgressBarController {

    public boolean shouldRender() {
        return isVisible();
    }

    public boolean hasContent() {
        return true;
    }
}
