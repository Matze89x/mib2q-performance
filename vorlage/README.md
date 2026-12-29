**English** · [Deutsche Fassung weiter unten](#deutsch)

# Template: Java source code to build on

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

Java building blocks for the Performance menu, package `org.mib2q.performance`. It is **not a finished menu and not a ready-made jar**: the menu row, screen and the hook into the vehicle values are missing (see below).

**Important: none of this has run in a car in exactly this form.** The "tested in the car" statements apply to an earlier version, on the only unit tested (firmware MHI2Q_ER_AUG22_P5092, MU1329, Audi A4 B9 2.0 TDI).

## What gets compiled

All 21 files under `java/` compile with JDK 8 (`-source 1.2 -target 1.2`) against the `lsd.jar` of the tested firmware (desktop-tested only).

The `lsd.jar` is Audi software and is **not** included. You need the one from your own unit.

```sh
# macOS, in the vorlage/ folder
export JAVA_HOME=$(/usr/libexec/java_home -v 1.8)
LSD=/path/to/your/own/lsd.jar
mkdir -p build/main build/test build/data
"$JAVA_HOME/bin/javac" -source 1.2 -target 1.2 -Xlint:-options -encoding UTF-8 -cp "$LSD" -d build/main $(find java -name '*.java')
"$JAVA_HOME/bin/javac" -encoding UTF-8 -cp "build/main:$LSD" -d build/test $(find test -name '*.java')
"$JAVA_HOME/bin/java" -cp "build/test:build/main:$LSD" org.mib2q.performance.obd.ObdSmokeTest
"$JAVA_HOME/bin/java" -cp "build/test:build/main:$LSD" org.mib2q.performance.ListSmokeTest build/data
```

## Files and status

### OBD adapter (`obd/`), read only

| File | Contents |
|---|---|
| `ObdProbe` | find the adapter in the MMI's Wi-Fi, read voltage, queries from a catalog, search for control units, read fault memory |
| `ObdClient` | text dialogue with the ELM327 over TCP (port 35000), without unbounded waiting |
| `ObdWhitelist` | read-only services only; everything else is rejected before sending |
| `ObdCatalog`, `ObdResponse`, `ObdSink` | query list, parsing responses, output to the caller |

Status:

- Voltage and catalog queries: earlier version tested in the car (adapter Vgate iCar Pro Wi-Fi).
- Full fault memory scan: an earlier version ran in the car and truncated long responses. The current version with flow control: desktop-tested only.
- This copy: desktop-tested only (included short test).

This is how it is used:

```java
ObdProbe probe = new ObdProbe(sink);                  // sink: put(name, value), log(line)
probe.setCatalog("obd-cat 1\ncoolant|7E0|7E8|0105|10|ign\n");   // id|hdr|rsp|req|every s|ign or run
probe.poll();                                         // from your own thread, repeatedly, only with ignition on
probe.requestFullScan();                              // optional; runs over the next poll() calls
probe.stop();
```

- Values arrive as raw text: `obd.plug`, `obd.battery_v`, `obd.raw.<id>` (hex), `obd.ecu.<hdr>.dtc` (response `5902...`). Converting values and naming fault codes is not included.
- Without a fixed address, `ObdProbe` searches the network `10.173.189.x` (that is what the MMI hotspot was on the tested unit). Different network: `setSearchRange` or `configure(adresse, port)`.
- The addressing outside 7E0-7E7 is VAG-specific.
- This code cannot clear faults.

### Display and operation

| File | Contents | Status of the earlier version |
|---|---|---|
| `LiveValues` | holds the latest DSI values from `DSICarVehicleStates` | tested in the car; not every value arrived (power, torque, boost pressure remained partly empty) |
| `GForce`, `FsGView` | G-meter: calculation and page made of text fields | page seen in the car; the **signs** (which direction is braking) are an assumption, the mirrored display has not yet run in the car |
| `FsGauge` | round gauge based on the Audi sport display, digits show the value | seen in the car; the node names in it apply to the tested firmware |
| `FsBar` | bar without a model | seen in the car, one bar remained empty |
| `FsGlide` | gliding selection frame | never yet in the car, here only compiled |
| `FsList`, `FsSettings`, `FsLayout` | settings page: turn/press/back, saving, division into rectangles | an earlier version seen in the car (texts were cut off there); this version desktop-tested only |
| `FsModel` | `View`, `Source` and the actions of the list; you build the page logic yourself | desktop-tested only |

`FsLayout` also knows views for values, round gauges, fault list and adapter; the code that fills these `View` objects is not included.

### Protection and small parts

| File | Contents | Status |
|---|---|---|
| `FsGuard` | after 3 starts without "healthy", everything stays off for one start; call `allow()` before hooking in | earlier version ran along in the car; the triggering case desktop-tested only |
| `FsLock` | off permanently after the first problem on opening, until `build` is changed | as above. Change `FsLock.build` with every new jar |
| `FsFiles` | write small files safely, folder `/mnt/persist/mib2q-performance` | desktop-tested only |
| `Log`, `FsError` | log to a file, only with a marker file | only compiled. Check on your own unit whether you can write next to the jar (`/mnt/app`). Call `FsError.drain()` from a background thread |

The protection classes do not help if a **replaced** Audi class itself fails to load. Sort out the way back beforehand.

## What is deliberately missing

- All replacement classes for Audi classes (patches). They do not belong in a public package.
- Menu row in the main menu, new state in the state machine, screen, selection drawer, glass pane: tightly bound to the structure of the firmware.
- The free layout with custom images and the editor for it.
- The hook that connects `LiveValues.high()` / `mid()` with the DSI callbacks.
- Any function for clearing faults.

You have to build these parts yourself for your own firmware. To use them, the classes `FsGView`, `FsGauge`, `FsBar` and `FsGlide` need your own screen that creates and updates them, and only in the MMI's thread.

---

# Deutsch

# Vorlage: Java-Quellcode zum Weiterbauen

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

Java-Bausteine für das Performance-Menü, Paket `org.mib2q.performance`. Es ist **kein fertiges Menü und keine fertige Jar**: Menüzeile, Bildschirm und der Haken an die Fahrzeugwerte fehlen (siehe unten).

**Wichtig: Nichts davon lief in genau dieser Form in einem Auto.** Die Angaben "im Auto erprobt" gelten für eine frühere Fassung, auf der einzigen getesteten Einheit (Firmware MHI2Q_ER_AUG22_P5092, MU1329, Audi A4 B9 2.0 TDI).

## Was übersetzt wird

Alle 21 Dateien unter `java/` übersetzen mit JDK 8 (`-source 1.2 -target 1.2`) gegen die `lsd.jar` der getesteten Firmware (nur am Rechner geprüft).

Die `lsd.jar` ist Audi-Software und liegt **nicht** bei. Du brauchst die aus deiner eigenen Einheit.

```sh
# macOS, im Ordner vorlage/
export JAVA_HOME=$(/usr/libexec/java_home -v 1.8)
LSD=/pfad/zur/eigenen/lsd.jar
mkdir -p build/main build/test build/data
"$JAVA_HOME/bin/javac" -source 1.2 -target 1.2 -Xlint:-options -encoding UTF-8 -cp "$LSD" -d build/main $(find java -name '*.java')
"$JAVA_HOME/bin/javac" -encoding UTF-8 -cp "build/main:$LSD" -d build/test $(find test -name '*.java')
"$JAVA_HOME/bin/java" -cp "build/test:build/main:$LSD" org.mib2q.performance.obd.ObdSmokeTest
"$JAVA_HOME/bin/java" -cp "build/test:build/main:$LSD" org.mib2q.performance.ListSmokeTest build/data
```

## Dateien und Stand

### OBD-Adapter (`obd/`), nur lesend

| Datei | Inhalt |
|---|---|
| `ObdProbe` | Adapter im WLAN des MMI finden, Spannung lesen, Abfragen aus einem Katalog, Steuergeräte suchen, Fehlerspeicher lesen |
| `ObdClient` | Textgespräch mit dem ELM327 über TCP (Port 35000), ohne unbegrenztes Warten |
| `ObdWhitelist` | nur lesende Dienste; alles andere wird vor dem Senden abgelehnt |
| `ObdCatalog`, `ObdResponse`, `ObdSink` | Abfrageliste, Antworten zerlegen, Ausgabe an den Aufrufer |

Stand:

- Spannung und Katalog-Abfragen: frühere Fassung im Auto erprobt (Adapter Vgate iCar Pro WLAN).
- Voller Fehlerspeicher-Scan: eine frühere Fassung lief im Auto und schnitt lange Antworten ab. Die heutige Fassung mit Flow Control: nur am Rechner geprüft.
- Diese Kopie: nur am Rechner geprüft (beiliegender Kurztest).

So wird es benutzt:

```java
ObdProbe probe = new ObdProbe(sink);                  // sink: put(name, wert), log(zeile)
probe.setCatalog("obd-cat 1\ncoolant|7E0|7E8|0105|10|ign\n");   // id|hdr|rsp|req|alle s|ign oder run
probe.poll();                                         // aus eigenem Thread, wiederholt, nur bei Zündung an
probe.requestFullScan();                              // optional; läuft über die nächsten poll()
probe.stop();
```

- Werte kommen als Rohtext: `obd.plug`, `obd.battery_v`, `obd.raw.<id>` (Hex), `obd.ecu.<hdr>.dtc` (Antwort `5902...`). Umrechnen und Fehlercodes benennen ist nicht enthalten.
- Ohne feste Adresse sucht `ObdProbe` im Netz `10.173.189.x` (so war der MMI-Hotspot auf der getesteten Einheit). Anderes Netz: `setSearchRange` oder `configure(adresse, port)`.
- Die Adressierung außerhalb von 7E0-7E7 ist VAG-spezifisch.
- Fehler löschen kann dieser Code nicht.

### Anzeige und Bedienung

| Datei | Inhalt | Stand der früheren Fassung |
|---|---|---|
| `LiveValues` | hält die letzten DSI-Werte aus `DSICarVehicleStates` | im Auto erprobt; nicht jeder Wert kam an (Leistung, Drehmoment, Ladedruck blieben teils leer) |
| `GForce`, `FsGView` | G-Meter: Rechnung und Seite aus Textfeldern | Seite im Auto gesehen; die **Vorzeichen** (welche Richtung ist Bremsen) sind Vermutung, die gespiegelte Darstellung lief noch nicht im Auto |
| `FsGauge` | Rundinstrument auf Basis der Audi-Sportanzeige, Ziffern zeigen den Wert | im Auto gesehen; die Knotennamen darin gelten für die getestete Firmware |
| `FsBar` | Balken ohne Modell | im Auto gesehen, ein Balken blieb dabei leer |
| `FsGlide` | gleitender Auswahlrahmen | noch nie im Auto, hier nur übersetzt |
| `FsList`, `FsSettings`, `FsLayout` | Einstellungsseite: Drehen/Drücken/Zurück, Speichern, Aufteilung in Rechtecke | eine frühere Fassung im Auto gesehen (dort waren Texte abgeschnitten); diese Fassung nur am Rechner geprüft |
| `FsModel` | `View`, `Source` und die Aktionen der Liste; die Seitenlogik baust du selbst | nur am Rechner geprüft |

`FsLayout` kennt auch Ansichten für Werte, Rundinstrumente, Fehlerliste und Stecker; der Code, der diese `View` füllt, ist nicht dabei.

### Schutz und Kleinteile

| Datei | Inhalt | Stand |
|---|---|---|
| `FsGuard` | nach 3 Starts ohne "gesund" bleibt für einen Start alles aus; `allow()` vor dem Einhängen rufen | frühere Fassung lief im Auto mit; der Auslösefall nur am Rechner geprüft |
| `FsLock` | nach dem ersten Problem beim Öffnen dauerhaft aus, bis `build` geändert wird | wie oben. Bei jeder neuen Jar `FsLock.build` ändern |
| `FsFiles` | kleine Dateien sicher schreiben, Ordner `/mnt/persist/mib2q-performance` | nur am Rechner geprüft |
| `Log`, `FsError` | Protokoll in eine Datei, nur mit Marker-Datei | nur übersetzt. Ob neben der Jar (`/mnt/app`) geschrieben werden kann, auf der eigenen Einheit prüfen. `FsError.drain()` aus einem Hintergrund-Thread rufen |

Die Schutzklassen helfen nicht, wenn sich eine **ersetzte** Audi-Klasse selbst nicht laden lässt. Vorher den Rückweg klären.

## Was bewusst fehlt

- Alle Ersatzklassen für Audi-Klassen (Patches). Sie gehören nicht in ein öffentliches Paket.
- Menüzeile im Hauptmenü, neuer Zustand in der Zustandsmaschine, Bildschirm, Auswahlschublade, Glasplatte: eng an den Aufbau der Firmware gebunden.
- Das freie Layout mit eigenen Bildern und der Editor dazu.
- Der Haken, der `LiveValues.high()` / `mid()` mit den DSI-Rückrufen verbindet.
- Jede Funktion zum Löschen von Fehlern.

Diese Teile muss man für die eigene Firmware selbst bauen. Die Klassen `FsGView`, `FsGauge`, `FsBar` und `FsGlide` brauchen dafür einen eigenen Bildschirm, der sie erzeugt und aktualisiert, und zwar nur im Thread des MMI.
