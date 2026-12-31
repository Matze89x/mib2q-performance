**English** · [Deutsche Fassung weiter unten](#deutsch)

# Structure: how the Performance jar works

Applies only to Audi MIB2 High (MHI2Q EU), firmware **MHI2Q_ER_AUG22_P5092, MU1329**; test car A4 B9 2.0 TDI. Read [03-sicherheit-rueckweg.md](03-sicherheit-rueckweg.md) before your first attempt.

Markers:

- **[car]** = tested in the car
- **[desktop-tested only]** = desktop-tested only (tests, or read in the firmware)
- **[assumption]** = a supposition, not proven

"The reference" means the jar this guide was derived from; it is not included. At the time of writing (29 December 2026) its latest version as a whole had not run in the car; later it did, see [document 10](10-neuer-stand.md). **[car]** refers to the technique as it ran in earlier versions. Class names such as `FsScreen` are those of the reference; [`../vorlage/`](../vorlage/) contains only part of them. The package is called `org.mib2q.performance`.

## 1. In short

The MMI is a Java program (IBM J9). An additional jar is loaded at startup ahead of the original classes. This lets you:

1. replace two original classes with your own versions (a startup hook, a menu line),
2. read along vehicle values via the MMI's Java interfaces (DSI),
3. hook your own screen into the state machine at runtime and draw it with the MMI's building blocks.

```
MMI startup
  Bootclasspath: performance.jar (before lsd.jxe)
    replaced CarEvoApplication  -> Bootstrap -> DSI readers -> value store (RAM)
    replaced menu wrapper       -> "Performance" line in the main menu
  Press on the line
    FsOpen -> build screen -> hook in new state -> fire event
    FsScreen (draws)  <-  FsModel (what is shown)  <-  value store
```

## 2. How the jar is loaded

The MMI's startup script (`/mnt/app/eso/hmi/lsd/lsd.sh`) takes **every** `*.jar` and `*.zip` file from `/mnt/app/eso/hmi/lsd/jars/` into the bootclasspath, ahead of the actual MMI (`lsd.jxe`). There is no list of names. A class with the same name replaces the original one ("shadowing"). **[car]**

Consequences:

- Install = copy the jar into the folder, restart the MMI. Remove = delete the jar, restart.
- Two jars that replace the same class must never be there at the same time. Not even a backup copy ending in `.jar` or `.zip`.
- Other mods use the same route. Check beforehand what is already in the folder.
- Classes in the bootclasspath have no CodeSource. Whether your own class is really active can be seen from the resource of the `.class` file (`getResource`). **[car]**
- The bootclasspath code does not see all of the MMI's classes. The RemoteHMI classes (Audi connect pages) are **not** visible in the car (`NoClassDefFoundError`), even though the desktop test against `lsd.jar` passed. **[car]** That is why Performance builds on its own screen.

## 3. Which firmware classes are replaced, and why

For Performance there are exactly two. The template does **not** contain them (derived Audi code). You generate them from your own firmware, see [02-eigene-firmware.md](02-eigene-firmware.md).

### 3.1 `de.audi.app.car.evo.app.CarEvoApplication` (startup hook) [car]

**Why:** The MMI constructs this class itself at startup. Only here do you have a real `ICarApplication`, and every DSI reader needs one.

**What to change:** The class stays as it is. At the very end of the constructor, one call is added:

```java
try {
    Bootstrap.onCarEvoApplicationConstructed(this, carFuncAdap);
} catch (Throwable t) {
    // never disturb the startup of the car app
}
```

`carFuncAdap` is the vehicle coding, which the constructor already holds as a variable (read only).

### 3.2 `de.esolutions.hmi.widgets.audi.evo.widgets.AbstractPlaceholderMenuController$1` (menu line) [car]

**Why:** This is the anonymous wrapper that the MMI puts around **every** entry of every placeholder menu. Here you can add a line to the main menu without changing graphics or menu files.

**What to change:**

1. Constructor: if the menu is a `MainWizardController`, call `FsMenu.built(menu, menuItem)` (inside `catch Throwable`).
2. `getLabelText`: return your own text for your own line (inside `catch Throwable`).
3. `getIconData`: for your own line, return your own icon from the built-in atlas, specified only as a number (inside `catch Throwable`).

All other methods must behave instruction for instruction like the original.

**Caution:** If this class cannot be loaded, all menus of this type are affected. That is the biggest risk of the whole jar.

## 4. Startup and vehicle values

The bootstrap runs once per MMI startup:

1. Check the platform (`Platform`: reads `/mnt/app/version_info.txt`). If it does not match, nothing of our own starts. The replaced classes are loaded nevertheless!
2. Start the DSI readers.
3. Load settings and stored maximum values.

A **DSI reader** is your own subclass of `de.audi.app.car.common.comp.AbstractCarComponent` that at the same time implements the matching listener interface (e.g. `org.dsi.ifc.carvehiclestates.DSICarVehicleStatesListener`). **[car]**

- It names the listener class, the DSI class, `isUsingDSI() = true` and the desired attribute numbers (`getDSIAttributesSets`).
- It needs its own component number (`getID`) that nobody else uses yet.
- It is started with `init()`.
- It must have all methods of the interface, most of them empty.
- Callbacks do only one thing: check the value (validity) and put it into the value store. Never block, never throw an exception out.

Not every attribute is delivered by every car. A missing value is shown as `--`, not as 0.

Nothing is written to the car, with one exception: as long as the screen is open and the ignition is on, `FsCarMenu` reports the same "car menu open" as the stock menus (`setCarMenuState`). This was active in the car; its effect was not specifically checked.

## 5. Own "Performance" entry in the main menu [car]

`FsMenu.built(...)` only acts when the "Settings" entry is just being wrapped (recognised by selection number and text number). Before it, it inserts its own `MenuItemController` (`FsItem`), provided neither the lock nor the start counter objects.

- `FsItem` is an ordinary menu entry that handles its key press itself: no original event, no model.
- Pressing (key code 17, remote control 42) calls `FsOpen.open(menu)`.

## 6. Own screen [car]

**No** further class is replaced for this.

`FsOpen.open`:

1. Find the state machine: OSGi service `de.audi.atip.statemachine.SMModule`, instance of `de.audi.tghu.system.sm.SystemSMM` with module 0, terminal 0, sub-terminal 0.
2. Check the tables (`FsSmm.check`).
3. Build the screen (`FsScreen.build`) and put it into the `ScreenCache` (own number 250). The cache does **not** replace a stored screen; after changes, reconfigure the same screen.
4. Hook in the state (`FsSmm.install`): set longer copies of the tables via reflection. The originals are kept so it can be undone.
5. Show the running MMI the new state (`reinitActiveStateStack` via reflection) and verify.
6. Fire your own event: `hmiService.fireSMEvent(0, EV_ENTER)`.

Values of this firmware (determine them again on other firmware):

| What | Value |
|---|---|
| States before | 631 (new state = 631) |
| Transitions before | 890; up to 8 more are accepted |
| Main menu state | 89 (screen 46, parent state 94) |
| Own events | 9991001 in, 9991002 back |
| Own screen number | 250 |

"Up to 8 more": a CarPlay mod, if installed, appends a transition of its own (891 instead of 890). A rigid check rejects that, and the screen does not open; with the tolerance it works. **[car]**

**Keys in the screen** (`FsScreen`): turning = page or scroll (code 16 is the volume knob, do not touch it), press 17/42, back 15/41, MENU 30. Pass everything else on to the original.

**Left selection drawer** (`FsDrawer`, `FsPageItem`): assembled the way Audi does it. The state machine knows of no drawer for the new state, so it is attached by the code itself after the screen change (`DrawerManagerEvoHigh.connectDrawer`, `IDrawerFocusManagerEvo.setSelectionDrawer`). If that does not work, a fixed list appears. **[car]** (fallback: **[desktop-tested only]**)

## 7. Classes: screen, model, layout

| Class | Task |
|---|---|
| `FsScreen` | the screen (`ScreenWidgetEVO`): building blocks, keys, refreshing |
| `FsModel` | state (page, focus, confirmation prompts) and the finished view as plain texts and numbers, without MMI classes |
| `FsSource` | the model's access to values, OBD plug and fault memory (read only) |
| `FsConfig` | page list and small files in the storage folder |
| `FsSettings` | settings and maximum values |
| `FsLayout` | position and size of the fixed pages |
| `FwLayout` | reads the built-in layout `layout.dat` (from the editor) |
| `FwPlan` | computes from it a list of simple building blocks (text, bar, ring, dot, image) |
| `FwView` | puts this list onto widgets of the MMI |
| `FsStock` | rows in the look of the original settings |
| `FsGauge`, `FsGView`, `GForce` | dial gauge, G-meter |

Rules that have proven themselves:

- Create all widgets when building (invisible). Afterwards change only text, position, value and visibility.
- Drawing is done with the controllers and `...RendererHigh` classes of the MMI. Dial gauges and icons use templates and numbers that live in the firmware; none of it is copied into the jar. **[car]**
- A transparent glass plate needs its own container with `GlassplateContainerRendererHigh` (`FsGlass`). **[assumption]** that it looks right in the car in every position.
- Free pages from `layout.dat` ran in the car. **[car]** Own images in them are only partly tested. **[assumption]** that every image size works.

## 8. Threads

| Thread | Task |
|---|---|
| MMI thread (event dispatcher) | keys, **all** widget changes |
| DSI callbacks | only store the value |
| Refresh (`FsScreen`) | runs only while the screen is connected; every 500 ms, G page 150 ms |
| Helper threads | plug (OBD), table check, start and lock timers |

- From your own thread into the MMI only with `AbstractWidget.hmiService.getEventDispatcher().postEvent(new RunnableEvent(...))`.
- Post only when the view has really changed.
- Never do networking or `sleep` in the MMI thread. Limit file access there to a few tiny flag files.
- All your own threads are daemon threads and catch `Throwable`.
- Do not retry after an error while drawing: better a frozen picture than an error loop.

## 9. Limits: Java 1.2

- Compile with JDK 8, `-source 1.2 -target 1.2`; all classes version 46. **[car]**
- No generics, no `for`-each, no autoboxing, no varargs, no `StringBuilder` (only `StringBuffer`), no `String.format`, no `split`/`contains`/`isEmpty`, no regex, no `java.util.concurrent`.
- Collections: `Vector`, `Hashtable`.
- **Trap:** `javac` does not notice when a method is missing on the device, because JDK 8 also uses its own libraries. Check new calls one by one against your own `lsd.jar` (`javap`). Otherwise you only get a `NoSuchMethodError` in the car.
- Some network methods (e.g. timeouts on connections) are unproven and should not be relied upon. **[assumption]** that they are missing.
- `java.nio.ByteBuffer` exists (the MMI uses it itself). **[desktop-tested only]**

## 10. What does not work

- Audi connect pages or the Audi sport menu from within the jar: classes not visible in the car. **[car]**
- Fault memory: the template only reads. Do not build in anything that changes something on the car.
- Other firmware: not tried. All numbers and classes above depend on the firmware.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# Aufbau: wie das Performance-Jar funktioniert

Gilt nur für Audi MIB2 High (MHI2Q EU), Firmware **MHI2Q_ER_AUG22_P5092, MU1329**; Testauto A4 B9 2.0 TDI. Vor dem ersten Versuch [03-sicherheit-rueckweg.md](03-sicherheit-rueckweg.md) lesen.

Kennzeichen:

- **[Auto]** = im Auto erprobt
- **[Rechner]** = nur am Rechner geprüft (Tests oder in der Firmware gelesen)
- **[Vermutung]** = Annahme, nicht belegt

"Vorbild" heißt die Jar, aus der diese Anleitung entstanden ist; sie liegt nicht bei. Beim Schreiben (29.12.2026) war ihr letzter Stand als Ganzes noch nicht im Auto gelaufen; später schon, siehe [Dokument 10](10-neuer-stand.md). **[Auto]** bezieht sich auf die Technik, wie sie in früheren Ständen lief. Klassennamen wie `FsScreen` sind die des Vorbilds; in [`../vorlage/`](../vorlage/) liegt nur ein Teil davon. Das Paket heißt `org.mib2q.performance`.

## 1. Kurz gesagt

Das MMI ist ein Java-Programm (IBM J9). Ein zusätzliches Jar wird beim Start vor die Original-Klassen geladen. Damit kann man:

1. zwei Original-Klassen durch eigene Fassungen ersetzen (ein Start-Haken, eine Menüzeile),
2. Fahrzeugwerte über die Java-Schnittstellen des MMI (DSI) mitlesen,
3. zur Laufzeit einen eigenen Bildschirm in die Zustandsmaschine einhängen und mit den Bausteinen des MMI zeichnen.

```
MMI-Start
  Bootclasspath: performance.jar (vor lsd.jxe)
    ersetzte CarEvoApplication  -> Bootstrap -> DSI-Leser -> Wertespeicher (RAM)
    ersetzte Menü-Hülle         -> Zeile "Performance" im Hauptmenü
  Druck auf die Zeile
    FsOpen -> Bildschirm bauen -> neuen Zustand einhängen -> Ereignis feuern
    FsScreen (zeichnet)  <-  FsModel (was steht da)  <-  Wertespeicher
```

## 2. Wie das Jar geladen wird

Das Startskript des MMI (`/mnt/app/eso/hmi/lsd/lsd.sh`) nimmt **jede** Datei `*.jar` und `*.zip` aus `/mnt/app/eso/hmi/lsd/jars/` in den Bootclasspath, vor dem eigentlichen MMI (`lsd.jxe`). Es gibt keine Namensliste. Eine Klasse mit gleichem Namen ersetzt die originale ("Shadowing"). **[Auto]**

Folgen:

- Installieren = Jar in den Ordner kopieren, MMI neu starten. Entfernen = Jar löschen, neu starten.
- Zwei Jars, die dieselbe Klasse ersetzen, dürfen nie gleichzeitig dort liegen. Auch keine Sicherungskopie mit Endung `.jar` oder `.zip`.
- Andere Mods nutzen denselben Weg. Vorher nachsehen, was schon im Ordner liegt.
- Klassen im Bootclasspath haben keine CodeSource. Ob die eigene Klasse wirklich aktiv ist, sieht man an der Ressource der `.class`-Datei (`getResource`). **[Auto]**
- Der Bootclasspath-Code sieht nicht alle Klassen des MMI. Die RemoteHMI-Klassen (Audi-connect-Seiten) sind im Auto **nicht** sichtbar (`NoClassDefFoundError`), obwohl der Test am Rechner gegen `lsd.jar` grün war. **[Auto]** Deshalb baut Performance auf einen eigenen Bildschirm.

## 3. Welche Firmware-Klassen ersetzt werden und warum

Für Performance sind es genau zwei. Die Vorlage enthält sie **nicht** (abgeleiteter Audi-Code). Du erzeugst sie aus deiner eigenen Firmware, siehe [02-eigene-firmware.md](02-eigene-firmware.md).

### 3.1 `de.audi.app.car.evo.app.CarEvoApplication` (Start-Haken) [Auto]

**Warum:** Das MMI baut diese Klasse beim Start selbst. Nur hier hat man eine echte `ICarApplication`, und die braucht jeder DSI-Leser.

**Was ändern:** Die Klasse bleibt, wie sie ist. Ganz am Ende des Konstruktors kommt ein Aufruf dazu:

```java
try {
    Bootstrap.onCarEvoApplicationConstructed(this, carFuncAdap);
} catch (Throwable t) {
    // nie den Start der Car-App stören
}
```

`carFuncAdap` ist die Fahrzeug-Codierung, die der Konstruktor bereits als Variable hat (nur lesen).

### 3.2 `de.esolutions.hmi.widgets.audi.evo.widgets.AbstractPlaceholderMenuController$1` (Menüzeile) [Auto]

**Warum:** Das ist die anonyme Hülle, die das MMI um **jeden** Eintrag jedes Platzhalter-Menüs legt. Hier kann man im Hauptmenü eine Zeile ergänzen, ohne Grafik- oder Menüdateien zu ändern.

**Was ändern:**

1. Konstruktor: Ist das Menü ein `MainWizardController`, dann `FsMenu.built(menu, menuItem)` aufrufen (in `catch Throwable`).
2. `getLabelText`: für die eigene Zeile den eigenen Text liefern (in `catch Throwable`).
3. `getIconData`: für die eigene Zeile ein eigenes Symbol aus dem eingebauten Atlas, angegeben nur als Nummer (in `catch Throwable`).

Alle anderen Methoden müssen sich Befehl für Befehl wie das Original verhalten.

**Achtung:** Lässt sich diese Klasse nicht laden, sind alle Menüs dieser Bauart betroffen. Das ist das größte Risiko des ganzen Jars.

## 4. Start und Fahrzeugwerte

Der Bootstrap läuft einmal je MMI-Start:

1. Plattform prüfen (`Platform`: liest `/mnt/app/version_info.txt`). Passt sie nicht, startet nichts Eigenes. Die ersetzten Klassen sind trotzdem geladen!
2. DSI-Leser starten.
3. Einstellungen und gemerkte Höchstwerte laden.

Ein **DSI-Leser** ist eine eigene Unterklasse von `de.audi.app.car.common.comp.AbstractCarComponent`, die zugleich das passende Listener-Interface implementiert (z. B. `org.dsi.ifc.carvehiclestates.DSICarVehicleStatesListener`). **[Auto]**

- Er nennt Listener-Klasse, DSI-Klasse, `isUsingDSI() = true` und die gewünschten Attributnummern (`getDSIAttributesSets`).
- Er braucht eine eigene Komponentennummer (`getID`), die noch niemand benutzt.
- Gestartet wird er mit `init()`.
- Er muss alle Methoden des Interfaces haben, die meisten leer.
- Rückrufe tun nur eines: Wert prüfen (Gültigkeit), in den Wertespeicher legen. Nie blockieren, nie eine Exception hinauswerfen.

Nicht jedes Attribut wird von jedem Auto geliefert. Ein fehlender Wert wird als `--` gezeigt, nicht als 0.

Geschrieben wird ans Auto nichts, mit einer Ausnahme: Solange der Bildschirm offen und die Zündung an ist, meldet `FsCarMenu` dasselbe "Car-Menü offen" wie die Serien-Menüs (`setCarMenuState`). Das lief im Auto mit; seine Wirkung wurde nicht eigens geprüft.

## 5. Eigener Eintrag "Performance" im Hauptmenü [Auto]

`FsMenu.built(...)` handelt nur, wenn gerade der Eintrag "Einstellungen" eingepackt wird (erkannt an Auswahl- und Textnummer). Davor hängt es einen eigenen `MenuItemController` (`FsItem`) ein, sofern weder Sperre noch Startzähler etwas dagegen haben.

- `FsItem` ist ein gewöhnlicher Menüeintrag, der seine Taste selbst annimmt: kein Original-Ereignis, kein Modell.
- Drücken (Tastencode 17, Fernbedienung 42) ruft `FsOpen.open(menu)`.

## 6. Eigener Bildschirm [Auto]

Dafür wird **keine** weitere Klasse ersetzt.

`FsOpen.open`:

1. Zustandsmaschine finden: OSGi-Dienst `de.audi.atip.statemachine.SMModule`, Instanz von `de.audi.tghu.system.sm.SystemSMM` mit Modul 0, Terminal 0, Unterterminal 0.
2. Tabellen prüfen (`FsSmm.check`).
3. Bildschirm bauen (`FsScreen.build`) und im `ScreenCache` ablegen (eigene Nummer 250). Der Cache **ersetzt** einen abgelegten Bildschirm nicht; bei Änderungen denselben Bildschirm neu einstellen.
4. Zustand einhängen (`FsSmm.install`): per Reflection längere Kopien der Tabellen setzen. Die Originale bleiben für das Zurücknehmen erhalten.
5. Dem laufenden MMI den neuen Stand zeigen (`reinitActiveStateStack` per Reflection) und nachprüfen.
6. Eigenes Ereignis feuern: `hmiService.fireSMEvent(0, EV_ENTER)`.

Werte dieser Firmware (auf anderer Firmware neu bestimmen):

| Was | Wert |
|---|---|
| Zustände vorher | 631 (neuer Zustand = 631) |
| Übergänge vorher | 890; bis 8 mehr werden akzeptiert |
| Hauptmenü-Zustand | 89 (Bildschirm 46, Oberzustand 94) |
| Eigene Ereignisse | 9991001 hinein, 9991002 zurück |
| Eigene Bildschirmnummer | 250 |

"Bis 8 mehr": Ein CarPlay-Mod hängt, falls installiert, selbst einen Übergang an (891 statt 890). Eine starre Prüfung lehnt das ab, und der Bildschirm öffnet sich nicht; mit der Toleranz läuft es. **[Auto]**

**Tasten im Bildschirm** (`FsScreen`): Drehen = Seite oder blättern (Code 16 ist der Lautstärkeknopf, nicht anfassen), Drücken 17/42, Zurück 15/41, MENU 30. Alles andere an das Original weitergeben.

**Linke Auswahlschublade** (`FsDrawer`, `FsPageItem`): zusammengesetzt wie bei Audi. Die Zustandsmaschine kennt für den neuen Zustand keine Schublade, darum wird sie nach dem Bildschirmwechsel selbst angehängt (`DrawerManagerEvoHigh.connectDrawer`, `IDrawerFocusManagerEvo.setSelectionDrawer`). Geht das nicht, erscheint eine feste Liste. **[Auto]** (Rückfall: **[Rechner]**)

## 7. Klassen: Bildschirm, Modell, Layout

| Klasse | Aufgabe |
|---|---|
| `FsScreen` | der Bildschirm (`ScreenWidgetEVO`): Bausteine, Tasten, Auffrischen |
| `FsModel` | Zustand (Seite, Fokus, Rückfragen) und fertige Ansicht als reine Texte und Zahlen, ohne MMI-Klassen |
| `FsSource` | Zugang des Modells zu Werten, Stecker und Fehlerspeicher (nur lesen) |
| `FsConfig` | Seitenliste und kleine Dateien im Speicherordner |
| `FsSettings` | Einstellungen und Höchstwerte |
| `FsLayout` | Lage und Größe der festen Seiten |
| `FwLayout` | liest das eingebaute Layout `layout.dat` (aus dem Editor) |
| `FwPlan` | rechnet daraus eine Liste einfacher Bausteine (Text, Balken, Ring, Punkt, Bild) |
| `FwView` | setzt diese Liste auf Widgets des MMI |
| `FsStock` | Zeilen im Aussehen der Original-Einstellungen |
| `FsGauge`, `FsGView`, `GForce` | Rundinstrument, G-Meter |

Regeln, die sich bewährt haben:

- Alle Widgets beim Bauen anlegen (unsichtbar). Danach nur noch Text, Ort, Wert und Sichtbarkeit ändern.
- Gezeichnet wird mit den Controllern und `...RendererHigh`-Klassen des MMI. Rundinstrumente und Symbole nutzen Vorlagen und Nummern, die in der Firmware liegen; es wird nichts davon ins Jar kopiert. **[Auto]**
- Eine durchsichtige Glasplatte braucht einen eigenen Behälter mit `GlassplateContainerRendererHigh` (`FsGlass`). **[Vermutung]**, dass es im Auto in jeder Lage richtig aussieht.
- Freie Seiten aus `layout.dat` liefen im Auto. **[Auto]** Eigene Bilder darin sind nur teilweise geprüft. **[Vermutung]**, dass jede Bildgröße funktioniert.

## 8. Fäden (Threads)

| Faden | Aufgabe |
|---|---|
| Faden des MMI (Event-Dispatcher) | Tasten, **alle** Widget-Änderungen |
| DSI-Rückrufe | nur Wert ablegen |
| Auffrischen (`FsScreen`) | läuft nur, solange der Bildschirm verbunden ist; alle 500 ms, G-Seite 150 ms |
| Hilfsfäden | Stecker (OBD), Tabellenprüfung, Start- und Sperr-Uhr |

- Vom eigenen Faden ins MMI nur mit `AbstractWidget.hmiService.getEventDispatcher().postEvent(new RunnableEvent(...))`.
- Nur senden, wenn sich die Ansicht wirklich geändert hat.
- Netzwerk und `sleep` nie im Faden des MMI. Dateizugriffe dort auf wenige winzige Merker beschränken.
- Alle eigenen Fäden sind Daemon-Fäden und fangen `Throwable`.
- Einen Fehler beim Zeichnen nicht wiederholen: lieber stehendes Bild als Fehlerschleife.

## 9. Grenzen: Java 1.2

- Übersetzen mit JDK 8, `-source 1.2 -target 1.2`; alle Klassen Version 46. **[Auto]**
- Keine Generics, kein `for`-each, kein Autoboxing, keine Varargs, kein `StringBuilder` (nur `StringBuffer`), kein `String.format`, kein `split`/`contains`/`isEmpty`, keine Regex, kein `java.util.concurrent`.
- Sammlungen: `Vector`, `Hashtable`.
- **Falle:** `javac` merkt nicht, wenn eine Methode auf dem Gerät fehlt, weil das JDK 8 die eigenen Bibliotheken mitbenutzt. Neue Aufrufe einzeln gegen die eigene `lsd.jar` prüfen (`javap`). Sonst `NoSuchMethodError` erst im Auto.
- Manche Netzwerk-Methoden (z. B. Zeitlimits an Verbindungen) sind unbewiesen und sollten nicht vorausgesetzt werden. **[Vermutung]**, dass sie fehlen.
- `java.nio.ByteBuffer` gibt es (das MMI nutzt es selbst). **[Rechner]**

## 10. Was nicht geht

- Audi-connect-Seiten oder das Audi-Sportmenü aus dem Jar heraus: Klassen im Auto nicht sichtbar. **[Auto]**
- Fehlerspeicher: Die Vorlage liest nur. Nichts einbauen, was am Auto etwas ändert.
- Andere Firmware: nicht versucht. Alle Nummern und Klassen oben sind firmwareabhängig.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
