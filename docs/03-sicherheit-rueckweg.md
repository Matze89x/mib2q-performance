**English** · [Deutsche Fassung weiter unten](#deutsch)

# Safety and the way back

## Warning

**A faulty jar can make the infotainment unusable.** There may then be no picture, no sound and no card menu any more, and the workshop has to step in.

- Everything is **at your own risk**. No warranty, no support.
- Tested only on **MHI2Q_ER_AUG22_P5092, MU1329** (Audi A4 B9 2.0 TDI), on one car.
- Modifications may affect the warranty and the type approval of the vehicle.
- Do not install or operate anything distracting while driving.

Markers: **[car]** = tested in the car, **[desktop-tested only]** = desktop-tested only, **[assumption]** = not proven.

## What can go wrong

| Cause | Consequence | Protection |
|---|---|---|
| A replacement class cannot be loaded (wrong firmware, missing method, decompilation error) | all menus of this type or the car app fail, possibly including the SD menu **[assumption]** | **none in the jar**; only a bytecode comparison beforehand and the cable as a way back |
| Wrong or new firmware (also after an update) | replacement classes do not fit the system | check in the installation script; remove the jar **before** an update |
| Error or waiting in the MMI thread | operation hangs | `catch Throwable`, networking only in own threads |
| State tables extended incorrectly | black or frozen screen until restart **[assumption]** | fingerprint, verification, rollback |
| Error while drawing or opening that makes the MMI restart | restart on every opening | self-lock |
| Error while building the main menu | boot loop | start counter (limited) |
| A second jar replaces the same class | unpredictable | script aborts; only one jar |
| Filling up the flash (`/mnt/persist` is small, a few MB free) | disruption of other functions too **[assumption]** | only tiny files, only on change |

**Important:** The platform check **in the jar** only switches off the jar's own functions. The replacement classes are loaded nevertheless. If `version_info.txt` is not readable, the jar does not block. The real barrier must be the installation script: it compares the version and changes nothing if it differs.

## Protection in the jar

1. **`catch Throwable` at every seam** to the original. When in doubt, nothing happens.
2. **Table check (`FsSmm`)**: touch the state machine only if sizes and contents match; verify afterwards; if the MMI does not see the new state, the originals are put back. **[desktop-tested only]** (the success case **[car]**)
3. **Start counter (`FsGuard`)**: before the menu line is hooked in, a counter in a file is incremented. If the MMI then runs for 90 seconds, it goes back to 0. After 3 starts without that, **this one** start stays without the line; on the next one it is tried again. If the file cannot be written, the line stays away. **[desktop-tested only]**
4. **Self-lock (`FsLock`)**: on opening, a file says "open". If the MMI carries the screen for 6 seconds, or it is left properly, the file says "free". If the next start still finds "open", or there is a caught error while opening, Performance is **permanently off** until a new jar or layout arrives or the installation from the card deletes the lock file. **[desktop-tested only]** (is active in the car, but was never triggered there)
5. **Layout protection (`FwLayout`)**: if an own layout is opened 3 times without ending healthily, it stays off for this MMI start. **[desktop-tested only]**
6. **Fallbacks**: no drawer -> fixed list; drawing of the original building blocks fails -> text. **[desktop-tested only]**

**Limit:** Protections 3 and 4 sit *behind* the loading of the classes. They do not help against a replacement class that cannot be loaded. Short drives with less than 90 seconds of runtime count as not healthy for the start counter.

## Known open problem

With the jar loaded, radio/MMI only switched off about 6 seconds later after opening the door, without the jar immediately, even when Performance had not been opened at all. Observed **[car]**, **cause not found**, an effective remedy is not proven. Anyone who notices electronics running longer in the parked car: remove the jar.

## Before the first installation

1. **Check the second way back while everything still works:** Telnet over cable. According to the M.I.B. instructions you need a USB Ethernet adapter for this (e.g. D-Link DUB-E100); address, ports and login are given there. Actually log in once and try the commands below without the deletion. Do not install without a working cable. (Cable access on the running MMI: **[car]**)
2. Create an M.I.B. backup and keep it safe.
3. Check what is already in `/mnt/app/eso/hmi/lsd/jars/`.
4. Do not install other MMI mods on the same day, otherwise you will not know what is to blame.
5. Stable on-board voltage, do not switch off while writing.
6. Test in steps: first the startup hook, then the menu line, then an empty screen, then values.

## Rules for the installation script (SD card)

- Check the version; if it differs, abort and change nothing.
- Compare the checksum (`cksum`) of the jar before and after copying.
- Before every change, back up the existing jar **to the SD card** (never as a `.jar` into the jar folder).
- Abort if a third-party jar replaces the same class.
- Entries "Status", "Install", "Previous version", "Uninstall".
- Mount the partition writable only as long as necessary.

Installing via such a card menu: **[car]**. "Previous version" and "Uninstall": only checked on the computer against a mock car. **[desktop-tested only]**

## The way back

Always keep ready the last jar that has been proven to run for you (the **fallback jar**). The first time, the way back is simple: without a jar.

### A) MMI and menu are running

Green Engineering Menu -> M.I.B. -> your entry: "Previous version" or "Uninstall", then restart the MMI.

### B) MMI menu does not work, cable access works

On the MMX (Telnet port for MMX according to the M.I.B. instructions):

```sh
mount -uw /mnt/app
ls -l /mnt/app/eso/hmi/lsd/jars/
rm /mnt/app/eso/hmi/lsd/jars/performance.jar
sync
mount -ur /mnt/app
```

From the RCC, **all** paths begin with `/net/mmx/mnt/app`, including for `mount` (`mount -uw /net/mmx/mnt/app`, at the end `mount -ur /net/mmx/mnt/app`), otherwise you hit the partition of the RCC. Restart the MMI afterwards. **Delete only your own jar.** The other files in the folder belong to the MMI or to other mods.

Nobody has yet tried this way with an MMI that is really defective. **[assumption]** that Telnet still answers then, because it does not run inside the Java program.

### C) Neither menu nor cable

There is **no tested way** for this here. Other mods use rescue cards via the software update mode (SWDL), e.g. described at https://github.com/wrngwrld/mmi-car-customizer. Whether a jar can also be removed this way has not been checked. **[assumption]** Otherwise: specialist workshop.

## Do not

- "Just give it a try" on other firmware.
- Install a jar whose tests do not pass or whose replacement classes have not been compared.
- Build in functions that write or adjust anything on the car. Performance only reads (exception: the "car menu open" signal, see [01-aufbau.md](01-aufbau.md)). Some DSI methods with `set...` change settings in the instrument cluster.
- Pass on jars containing third-party or Audi material, or sell any of it.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# Sicherheit und Rückweg

## Warnung

**Ein fehlerhaftes Jar kann das Infotainment unbrauchbar machen.** Dann gibt es womöglich kein Bild, keinen Ton und kein Kartenmenü mehr, und die Werkstatt muss ran.

- Alles auf **eigene Gefahr**. Keine Gewährleistung, kein Support.
- Erprobt nur auf **MHI2Q_ER_AUG22_P5092, MU1329** (Audi A4 B9 2.0 TDI), an einem Auto.
- Eingriffe können Garantie und Betriebserlaubnis berühren.
- Nicht während der Fahrt installieren oder bedienen, was ablenkt.

Kennzeichen: **[Auto]** = im Auto erprobt, **[Rechner]** = nur am Rechner geprüft, **[Vermutung]** = nicht belegt.

## Was schiefgehen kann

| Ursache | Folge | Schutz |
|---|---|---|
| Ersatzklasse lässt sich nicht laden (falsche Firmware, fehlende Methode, Fehler beim Dekompilieren) | alle Menüs dieser Bauart oder die Car-App fallen aus, evtl. samt SD-Menü **[Vermutung]** | **keiner im Jar**; nur Bytecode-Vergleich vorher und Kabel als Rückweg |
| Falsche oder neue Firmware (auch nach einem Update) | Ersatzklassen passen nicht zum System | Prüfung im Installationsskript; Jar **vor** einem Update entfernen |
| Fehler oder Warten im Faden des MMI | Bedienung hängt | `catch Throwable`, Netz nur in eigenen Fäden |
| Zustandstabellen falsch verlängert | schwarzes oder hängendes Bild bis zum Neustart **[Vermutung]** | Fingerabdruck, Kontrolle, Zurücknehmen |
| Fehler beim Zeichnen oder Öffnen, der das MMI neu starten lässt | Neustart bei jedem Öffnen | Selbstsperre |
| Fehler beim Bau des Hauptmenüs | Startschleife | Startzähler (begrenzt) |
| Zweites Jar ersetzt dieselbe Klasse | unvorhersehbar | Skript bricht ab; nur ein Jar |
| Flash vollschreiben (`/mnt/persist` ist klein, wenige MB frei) | Störungen auch anderer Funktionen **[Vermutung]** | nur winzige Dateien, nur bei Änderung |

**Wichtig:** Die Plattformprüfung **im Jar** schaltet nur die eigenen Funktionen ab. Die Ersatzklassen sind dann trotzdem geladen. Ist `version_info.txt` nicht lesbar, blockiert das Jar nicht. Die eigentliche Sperre muss das Installationsskript sein: Es vergleicht die Version und ändert bei Abweichung nichts.

## Schutz im Jar

1. **`catch Throwable` an jeder Nahtstelle** zum Original. Im Zweifel passiert nichts.
2. **Tabellenprüfung (`FsSmm`)**: Zustandsmaschine nur anfassen, wenn Größen und Inhalte passen; danach kontrollieren; sieht das MMI den neuen Zustand nicht, stehen wieder die Originale. **[Rechner]** (der Gutfall **[Auto]**)
3. **Startzähler (`FsGuard`)**: Vor dem Einhängen der Menüzeile zählt eine Datei hoch. Läuft das MMI danach 90 Sekunden, geht sie auf 0. Nach 3 Starts ohne das bleibt **dieser eine** Start ohne Zeile, beim nächsten wird es wieder versucht. Ist die Datei nicht schreibbar, bleibt die Zeile weg. **[Rechner]**
4. **Selbstsperre (`FsLock`)**: Beim Öffnen steht "offen" in einer Datei. Trägt das MMI den Bildschirm 6 Sekunden oder wird er ordentlich verlassen, steht "frei" darin. Findet der nächste Start noch "offen", oder gibt es beim Öffnen einen abgefangenen Fehler, ist Performance **dauerhaft aus**, bis ein neues Jar oder Layout kommt oder die Installation von der Karte die Sperrdatei löscht. **[Rechner]** (läuft im Auto mit, ausgelöst wurde sie dort nie)
5. **Layout-Schutz (`FwLayout`)**: Wird ein eigenes Layout 3-mal geöffnet, ohne gesund zu enden, bleibt es für diesen MMI-Start aus. **[Rechner]**
6. **Rückfälle**: keine Schublade -> feste Liste; Zeichnen der Original-Bausteine scheitert -> Text. **[Rechner]**

**Grenze:** Schutz 3 und 4 liegen *hinter* dem Laden der Klassen. Gegen eine nicht ladbare Ersatzklasse helfen sie nicht. Kurze Fahrten unter 90 Sekunden Laufzeit zählen beim Startzähler als nicht gesund.

## Bekanntes offenes Problem

Mit geladenem Jar ging Radio/MMI nach dem Öffnen der Tür erst rund 6 Sekunden später aus, ohne Jar sofort, auch wenn Performance gar nicht geöffnet war. **[Auto]** beobachtet, **Ursache nicht gefunden**, eine wirksame Abhilfe ist nicht belegt. Wer länger laufende Elektronik im stehenden Auto bemerkt: Jar entfernen.

## Vor der ersten Installation

1. **Zweiten Rückweg prüfen, solange alles geht:** Telnet über Kabel. Laut M.I.B.-Anleitung braucht man dafür einen USB-Ethernet-Adapter (z. B. D-Link DUB-E100); Adresse, Ports und Anmeldung stehen dort. Einmal wirklich einloggen und die Befehle unten ohne das Löschen ausprobieren. Ohne funktionierendes Kabel nicht installieren. (Kabel-Zugang am laufenden MMI: **[Auto]**)
2. M.I.B.-Backup erstellen und sicher aufbewahren.
3. Nachsehen, was schon in `/mnt/app/eso/hmi/lsd/jars/` liegt.
4. Nicht am selben Tag andere MMI-Mods einbauen, sonst weiß man nicht, was schuld ist.
5. Stabile Bordspannung, während des Schreibens nicht ausschalten.
6. In Schritten testen: erst Start-Haken, dann Menüzeile, dann leerer Bildschirm, dann Werte.

## Regeln für das Installationsskript (SD-Karte)

- Version prüfen; bei Abweichung abbrechen und nichts ändern.
- Prüfsumme (`cksum`) des Jars vor und nach dem Kopieren vergleichen.
- Vor jeder Änderung das bisherige Jar **auf die SD-Karte** sichern (nie als `.jar` in den Jar-Ordner).
- Abbrechen, wenn ein fremdes Jar dieselbe Klasse ersetzt.
- Einträge "Status", "Installieren", "Vorherige Version", "Deinstallieren".
- Partition nur so lange beschreibbar einhängen wie nötig.

Installieren über ein solches Kartenmenü: **[Auto]**. "Vorherige Version" und "Deinstallieren": nur am Rechner gegen ein Schein-Auto geprüft. **[Rechner]**

## Rückweg

Halte immer das letzte Jar bereit, das bei dir nachweislich lief (das **Rückfall-Jar**). Das erste Mal ist der Rückweg schlicht: ohne Jar.

### A) MMI und Menü laufen

Green Engineering Menu -> M.I.B. -> dein Eintrag: "Vorherige Version" oder "Deinstallieren", dann MMI neu starten.

### B) MMI-Menü geht nicht, Kabel-Zugang geht

Auf dem MMX (Telnet-Port für MMX laut M.I.B.-Anleitung):

```sh
mount -uw /mnt/app
ls -l /mnt/app/eso/hmi/lsd/jars/
rm /mnt/app/eso/hmi/lsd/jars/performance.jar
sync
mount -ur /mnt/app
```

Vom RCC aus beginnen **alle** Pfade mit `/net/mmx/mnt/app`, auch bei `mount` (`mount -uw /net/mmx/mnt/app`, am Ende `mount -ur /net/mmx/mnt/app`), sonst triffst du die Partition des RCC. Danach MMI neu starten. **Nur das eigene Jar löschen.** Die anderen Dateien im Ordner gehören zum MMI oder zu anderen Mods.

Diesen Weg mit einem wirklich defekten MMI hat noch niemand erprobt. **[Vermutung]**, dass Telnet dann noch antwortet, weil es nicht im Java-Programm läuft.

### C) Weder Menü noch Kabel

Dafür gibt es hier **keinen erprobten Weg**. Andere Mods nutzen Rettungskarten über den Software-Update-Modus (SWDL), z. B. beschrieben in https://github.com/wrngwrld/mmi-car-customizer. Ob sich damit auch ein Jar entfernen lässt, wurde nicht geprüft. **[Vermutung]** Sonst: Fachwerkstatt.

## Nicht tun

- Auf anderer Firmware "einfach mal probieren".
- Ein Jar installieren, dessen Tests nicht grün sind oder dessen Ersatzklassen nicht verglichen wurden.
- Funktionen einbauen, die am Auto etwas schreiben oder verstellen. Performance liest nur (Ausnahme: das "Car-Menü offen"-Signal, siehe [01-aufbau.md](01-aufbau.md)). Manche DSI-Methoden mit `set...` verändern Einstellungen im Kombiinstrument.
- Jars mit fremdem oder Audi-Material weitergeben oder irgendetwas davon verkaufen.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
