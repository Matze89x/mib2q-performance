**English** · [Deutsche Fassung weiter unten](#deutsch)

# 08 - Build, test, install

Markers in this chapter:

- **[car]** tested in the car
- **[desktop-tested only]** checked only on the computer
- **[assumption]** not checked, assumption or general knowledge

"Reference" means the jar from which these instructions were derived. Earlier versions ran in the car, **the latest version never did**. Only one unit was tested: MHI2Q EU, firmware `MHI2Q_ER_AUG22_P5092` (MU1329), Audi A4 B9 2.0 TDI.

## Read first: the risk

Details in [Safety and the way back](03-sicherheit-rueckweg.md).

Your jar replaces classes of the Audi user interface. If one of them is faulty, the user interface can hang at startup or stay black. Then the SD menu (GEM) is gone too, because it is itself part of the user interface.

- **Before** the first installation, set up a second way into the device (Telnet via a suitable USB Ethernet adapter) and try it out. **[car]** with the MMI running. Whether it helps when the user interface does not start: **[assumption]**, never tried.
- Other software versions: do not install. The replaced classes presumably do not match there.
- You do this at your own risk.

## 1. What you need

| What | What for |
|---|---|
| Computer with **JDK 8** and Python 3 | build and test (reference: macOS) |
| `lsd.jar` **of your own unit** | compile against the real classes |
| SD card (FAT32) with the [M.I.B.-Toolbox](https://github.com/Mr-MIBonk/M.I.B._More-Incredible-Bash) | start scripts in the car (reference: V3.7.1). Third-party project, not included |
| second access (see above) | rescue |

### `lsd.jar` from your own unit

The Audi user interface is stored in the device as `lsd.jxe` (IBM J9 format); according to the start script `lsd.sh`, in normal operation under `/ifs/lsd.jxe`. A freely available tool such as `jxe2jar` converts it into a normal `lsd.jar`. **[desktop-tested only]** How to back up and convert `lsd.jxe`: [02-eigene-firmware.md](02-eigene-firmware.md).

`lsd.jar`, decompiled code and everything derived from it stay with you. **Never upload them or put them into the repository.** Add them to `.gitignore`.

## 2. How the jar is loaded

The start script `lsd.sh` of the tested firmware appends every file `*.jar` and `*.zip` from `/mnt/app/eso/hmi/lsd/jars/` to the boot classpath, and it does so **before** `lsd.jxe`. A class in your jar with the same package and class name therefore wins over the original ("shadowing"). **[car]**

It follows that:

- A restart of the MMI loads the new jar, not before.
- Two jars that replace the same class do not get along.
- **Never** put a copy or backup with the extension `.jar` or `.zip` there. It would be loaded too.

For the menu, the reference essentially replaces two classes (you rewrite them yourself from your `lsd.jar`; they must not be passed on):

| Class | Change in words |
|---|---|
| `de.audi.app.car.evo.app.CarEvoApplication` | at the end of the constructor, **one** line in `try/catch` that calls your start code. Everything else unchanged **[car]** |
| `de.esolutions.hmi.widgets.audi.evo.widgets.AbstractPlaceholderMenuController$1` | a wrapper around each entry of a menu: hook your own line into the main menu and deliver its text **[car]** (menu line appeared in the car) |

**Other mods:** Some (for example CarPlay extensions) modify the same state tables of the MMI at runtime. If lengths are assumed to be fixed, your own menu then does not open, even though everything is green on the computer. **[car]** So never assume table lengths are fixed; append at the end instead.

## 3. Building

Java rules for the J9 in the MMI:

- `-source 1.2 -target 1.2`, class version 46. No generics, `StringBuffer` instead of `StringBuilder`.
- `javac` does **not** notice when you use a newer method that does not exist in the MMI. Check the calls in the bytecode (`javap -c -p`). As a precaution, the reference forbids itself `java.util.regex`, `java.nio`, `java.util.concurrent`, `String.split/contains/isEmpty/replaceAll/matches/format`.
- Every entry from the original into your code is wrapped in `try/catch (Throwable)`.

Folders: `java/` (your classes, package `org.mib2q.performance`), `java_patch/` (replaced classes, with original package names, **do not publish**). Own classes and tests as a starting point are in [`../vorlage/`](../vorlage/); this is not a finished jar built here.

A small template for `build.sh` (ran through with a dummy class, **[desktop-tested only]**):

```bash
#!/bin/bash
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
JH="$(/usr/libexec/java_home -v 1.8)"          # macOS; otherwise the path to JDK 8
LSD_JAR="${LSD_JAR:?Path to the lsd.jar of your unit}"
OUT="$HERE/build"; rm -rf "$OUT"; mkdir -p "$OUT/classes"
find "$HERE/java" "$HERE/java_patch" -name '*.java' | sed 's/.*/"&"/' > "$OUT/quellen.txt"
"$JH/bin/javac" -source 1.2 -target 1.2 -encoding UTF-8 -Xlint:-options \
    -cp "$LSD_JAR" -d "$OUT/classes" @"$OUT/quellen.txt"
printf '%s\n' 'Implementation-Title: performance' \
    'Implementation-Vendor: In cooperation with DEB and LuKa_dev' \
    'Notice: Free software for the community - must NEVER be sold' > "$OUT/manifest.txt"
"$JH/bin/jar" cfm "$OUT/performance.jar" "$OUT/manifest.txt" -C "$OUT/classes" .
cksum "$OUT/performance.jar" | awk '{print $1, $2}' > "$OUT/performance.jar.cksum"
```

Your page design then goes into the jar as a pure data file `layout.dat` (`jar uf`), next to the class that reads it. See chapter 09.

A good pattern for the build: build into a working folder first, run all tests, and replace the finished jar **only on success**.

## 4. Testing without the car

Everything in this section is by its nature **[desktop-tested only]**.

| Check | What it catches |
|---|---|
| Compile against `lsd.jar` | wrong names and signatures |
| Compare replaced classes with the original **method by method in the bytecode** (`javap -c -p`, ignore constant numbers) | unintended changes when rewriting. Only the expected methods may differ |
| Test programs with dummy services (small stand-ins for missing libraries, fake OBD adapter) | logic, page construction, adapter protocol |
| Hostile inputs for layout and settings files: empty, broken, huge, deeply nested, `NaN`, random | crashes while reading |
| Formulas: calculate the same cases in the editor and the jar and compare | differences between preview and car |
| Make the storage location redirectable via a Java system property | tests write only into temporary folders |
| Installation scripts against a **fake car** (folder instead of device, via environment variable), in several shells (`sh`, `bash`, `ksh`, `dash`) | wrong paths, half copies, full or write-protected card, abort in the middle of copying |

**What the computer does not find** (all of it happened with the reference, **[car]**):

- Classes that your jar cannot see at all in the car. Everything under `de.audi.remotehmi` was invisible to the jar (`NoClassDefFoundError`). Pages built on it ran on the computer and never in the car. **Build nothing on it** as long as no way to the right class loader is proven.
- Changes made by other mods (see above).
- Real appearance: positions, font, truncated texts.
- Behavior when switching off, timing, flash.

So move into the car in small steps: first only the menu line, then an empty screen, then values.

### Self-protection your jar should bring along

| Protection | Status |
|---|---|
| At startup, check `/mnt/app/version_info.txt` (`Product=mmx2qc`, `OEM=AU`, `Region=ER`, `Variant=G22`, `HMI=HMI_AU_MIB2_HQC_ER_G22_C10_180901`, `DSI=2_69`); if it does not match, do nothing | check **[desktop-tested only]**, the values come from the tested unit **[car]** |
| Before opening the menu, write "open" into a file, and "free" after a few healthy seconds. If it still says "open" at the next start, the menu stays off until a new jar or design arrives | **[desktop-tested only]**, never triggered in the car |
| After 3 failed openings, skip your own layout and show built-in pages | **[desktop-tested only]** |

Limit: if a **replaced Audi class** itself cannot be loaded, none of these protections helps.

## 5. Installing via SD card

No finished script is included here. Have it written for you according to this description and test it against the fake car first. The logic of the reference: install and update via its own GEM page **[car]**.

### Layout on the card

```
mod/performance/
    install.sh  status.sh  uninstall.sh  restore.sh  lib.sh
    performance.jar
    performance.jar.cksum
    backup/      (created by the script)
    log/         (created by the script)
```

Start via the Toolbox: either "Run Custom Script" (runs `mod/custom.sh`; there is only **one** such slot per card, do not overwrite other packages) or your own menu page in the Toolbox's menu file `esd/...` with one line per script. You open the GEM as described in the Toolbox's instructions.

On the computer when writing the card: LF line endings, leave no macOS `._` files behind, write the jar first and then the checksum, read back, `sync`.

### What the scripts must take into account (QNX)

- `/bin/sh` is a pdksh. Not every usual tool is there (do not rely on `awk`/`sed`). Set `PATH` yourself.
- Find your own folder via `$0`; no fixed card paths in the script.
- The clock is often at 1970 after startup: **number backups consecutively**, do not name them by date.
- `/mnt/app` and the SD are often read-only. Switch with `mount -uw` only when needed, and set back with `mount -ur` only what you changed yourself.

### "Install / Update" sequence

1. **Check, change nothing yet:** MMI version as above (abort on any deviation); jar present on the card and checksum (`cksum`) matches; folder `jars/` exists; no other jar there that replaces the same classes (in that case abort and report, **never delete third-party files**).
2. **Show:** version in the car, version on the card, what will happen. If it is the same jar, stop here.
3. **Back up** to the SD: `backup/<number>_<step>_<checksum>/`, with comparison. No backup, no change.
4. **Copy** to `performance.jar.canew` in the target folder, compare the checksum, and only then `mv` it to `performance.jar`. That way a half jar never sits under the real name.
5. **Read back:** jar equals the one on the card, all **other** files in the folder `jars/` unchanged (checksums before and after), no intermediate file left over.
6. **Log** to the card, set the mounts back.
7. **Do not restart on its own.** Message: "please restart" (hold the power button for about 10 seconds, **[assumption]** for every unit). Do not pull the card until then.

"Status" (read only) shows the MMI check, the version in the car and on the card, and the last action. "Previous version" restores the jar from the newest backup. "Status" and "Previous version" have not been tested in the car: **[desktop-tested only]**.

## 6. Checking in the car

Only while stationary, with ignition on.

1. The MMI starts normally and stays up. Restart twice.
2. Radio, navigation, phone, CarPlay and the factory Car menus work as before.
3. The new line appears in the main menu.
4. Only then open it; each page individually. `--` means: the value does not arrive.
5. Ignition off, open the door: does the MMI shut down as usual?
6. Only then drive. Operating it while driving is your responsibility.

Known open points of the reference:

- With the jar loaded, the radio only went off about 6 seconds later after opening the door than without the jar. **[car]** Cause not found, no remedy is proven.
- The boost pressure bar stayed empty and sat higher than in the editor, some settings texts were truncated. **[car]** The corrections are **[desktop-tested only]**.

**Log:** A file log that only writes when a switch file is present is useful. Put it under `/mnt/persist/<your-name>/` and limit its size: on the test unit only a few MB were free there. Settings, peak values and the lock file are also stored there. That `/mnt/persist` is writable is **[car]** (other mods do it).

## 7. Updating

Build a new jar, write it to the card, "Install / Update", restart. **[car]** Settings under `/mnt/persist` are preserved; a new jar or design lifts the self-lock **[desktop-tested only]**. Keep every version that ran well in the car as a rollback jar.

## 8. Uninstalling

Order: look, back up, remove, check.

1. Back up the jar (and `*.canew`, your own log and switch files) from `jars/` to the SD.
2. Remove only files with **your** name, plus your folder under `/mnt/persist`.
3. Check: jar gone, other jars unchanged.
4. Restart. After that the factory software runs.

Uninstalling: **[desktop-tested only]** (against a fake car), not tested in the car.

### Emergency: user interface does not start

Via Telnet, **on the MMX** (from the RCC, `/net/mmx/mnt/app` everywhere, also with `mount`). **[assumption]**, never tried with a dead MMI:

```sh
mount -uw /mnt/app
rm /mnt/app/eso/hmi/lsd/jars/performance.jar
sync
mount -ur /mnt/app
```

Then restart.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# 08 - Bauen, testen, installieren

Kennzeichen in diesem Kapitel:

- **[Auto]** im Auto erprobt
- **[Rechner]** nur am Rechner geprüft
- **[Vermutung]** nicht geprüft, Annahme oder Allgemeinwissen

"Vorbild" heißt die Jar, aus der diese Anleitung entstanden ist. Frühere Stände liefen im Auto, **der letzte Stand nie**. Getestet wurde nur eine Einheit: MHI2Q EU, Firmware `MHI2Q_ER_AUG22_P5092` (MU1329), Audi A4 B9 2.0 TDI.

## Zuerst lesen: das Risiko

Ausführlich in [Sicherheit und Rückweg](03-sicherheit-rueckweg.md).

Dein Jar ersetzt Klassen der Audi-Oberfläche. Ist eine davon fehlerhaft, kann die Oberfläche beim Start hängen oder schwarz bleiben. Dann ist auch das SD-Menü (GEM) weg, weil es selbst Teil der Oberfläche ist.

- Richte **vor** der ersten Installation einen zweiten Weg ins Gerät ein (Telnet über einen passenden USB-Ethernet-Adapter) und probiere ihn aus. **[Auto]** bei laufendem MMI. Ob er bei nicht startender Oberfläche hilft: **[Vermutung]**, nie ausprobiert.
- Andere Software-Stände: nicht installieren. Die ersetzten Klassen passen dort vermutlich nicht.
- Du tust das auf eigene Gefahr.

## 1. Was du brauchst

| Was | Wozu |
|---|---|
| Rechner mit **JDK 8** und Python 3 | bauen und testen (Vorbild: macOS) |
| `lsd.jar` **deiner eigenen Einheit** | Übersetzen gegen die echten Klassen |
| SD-Karte (FAT32) mit der [M.I.B.-Toolbox](https://github.com/Mr-MIBonk/M.I.B._More-Incredible-Bash) | Skripte im Auto starten (Vorbild: V3.7.1). Fremdes Projekt, liegt nicht bei |
| zweiter Zugang (siehe oben) | Rettung |

### `lsd.jar` aus der eigenen Einheit

Die Audi-Oberfläche liegt als `lsd.jxe` (IBM-J9-Format) im Gerät; laut Startskript `lsd.sh` im Normalbetrieb unter `/ifs/lsd.jxe`. Ein frei verfügbares Werkzeug wie `jxe2jar` wandelt sie in ein normales `lsd.jar`. **[Rechner]** Wie du `lsd.jxe` sicherst und umwandelst: [02-eigene-firmware.md](02-eigene-firmware.md).

`lsd.jar`, dekompilierter Code und alles daraus Abgeleitete bleiben bei dir. **Nie hochladen oder ins Repository legen.** Trage sie in `.gitignore` ein.

## 2. Wie das Jar geladen wird

Das Startskript `lsd.sh` der getesteten Firmware hängt jede Datei `*.jar` und `*.zip` aus `/mnt/app/eso/hmi/lsd/jars/` an den Bootclasspath, und zwar **vor** `lsd.jxe`. Eine Klasse in deinem Jar mit demselben Paket- und Klassennamen gewinnt deshalb gegen das Original ("Shadowing"). **[Auto]**

Daraus folgt:

- Ein Neustart des MMI lädt das neue Jar, vorher nicht.
- Zwei Jars, die dieselbe Klasse ersetzen, vertragen sich nicht.
- Lege dort **nie** eine Kopie oder Sicherung mit Endung `.jar` oder `.zip` ab. Sie würde mitgeladen.

Für das Menü ersetzt das Vorbild im Kern zwei Klassen (du schreibst sie selbst aus deiner `lsd.jar` neu, sie dürfen nicht weitergegeben werden):

| Klasse | Änderung in Worten |
|---|---|
| `de.audi.app.car.evo.app.CarEvoApplication` | am Ende des Konstruktors **eine** Zeile in `try/catch`, die deinen Startcode aufruft. Alles andere unverändert **[Auto]** |
| `de.esolutions.hmi.widgets.audi.evo.widgets.AbstractPlaceholderMenuController$1` | Hülle um jeden Eintrag eines Menüs: im Hauptmenü eine eigene Zeile einhängen und deren Text liefern **[Auto]** (Menüzeile erschien im Auto) |

**Andere Mods:** Manche (zum Beispiel CarPlay-Erweiterungen) verändern zur Laufzeit dieselben Zustandstabellen des MMI. Bei starr angenommenen Längen öffnet sich das eigene Menü dann nicht, obwohl am Rechner alles grün ist. **[Auto]** Also Tabellenlängen nie fest annehmen, sondern hinten anhängen.

## 3. Bauen

Java-Regeln für die J9 im MMI:

- `-source 1.2 -target 1.2`, Klassenversion 46. Keine Generics, `StringBuffer` statt `StringBuilder`.
- `javac` merkt **nicht**, wenn du eine neuere Methode benutzt, die es im MMI nicht gibt. Prüfe die Aufrufe im Bytecode (`javap -c -p`). Das Vorbild verbietet sich vorsorglich `java.util.regex`, `java.nio`, `java.util.concurrent`, `String.split/contains/isEmpty/replaceAll/matches/format`.
- Jeder Einstieg aus dem Original in deinen Code steht in `try/catch (Throwable)`.

Ordner: `java/` (deine Klassen, Paket `org.mib2q.performance`), `java_patch/` (ersetzte Klassen, mit Originalpaketnamen, **nicht veröffentlichen**). Eigene Klassen und Tests als Ausgangspunkt liegen in [`../vorlage/`](../vorlage/); das ist kein fertiges, hier gebautes Jar.

Eine kleine Vorlage für `build.sh` (mit einer Attrappen-Klasse durchgelaufen, **[Rechner]**):

```bash
#!/bin/bash
set -e
HERE="$(cd "$(dirname "$0")" && pwd)"
JH="$(/usr/libexec/java_home -v 1.8)"          # macOS; sonst Pfad zum JDK 8
LSD_JAR="${LSD_JAR:?Pfad zur lsd.jar deiner Einheit}"
OUT="$HERE/build"; rm -rf "$OUT"; mkdir -p "$OUT/classes"
find "$HERE/java" "$HERE/java_patch" -name '*.java' | sed 's/.*/"&"/' > "$OUT/quellen.txt"
"$JH/bin/javac" -source 1.2 -target 1.2 -encoding UTF-8 -Xlint:-options \
    -cp "$LSD_JAR" -d "$OUT/classes" @"$OUT/quellen.txt"
printf '%s\n' 'Implementation-Title: performance' \
    'Implementation-Vendor: In cooperation with DEB and LuKa_dev' \
    'Notice: Free software for the community - must NEVER be sold' > "$OUT/manifest.txt"
"$JH/bin/jar" cfm "$OUT/performance.jar" "$OUT/manifest.txt" -C "$OUT/classes" .
cksum "$OUT/performance.jar" | awk '{print $1, $2}' > "$OUT/performance.jar.cksum"
```

Dein Seiten-Design kommt danach als reine Datendatei `layout.dat` ins Jar (`jar uf`), neben die Klasse, die sie liest. Siehe Kapitel 09.

Gutes Muster für den Bau: erst in einen Arbeitsordner bauen, alle Tests laufen lassen, **nur bei Erfolg** das fertige Jar ersetzen.

## 4. Testen ohne Auto

Alles in diesem Abschnitt ist naturgemäß **[Rechner]**.

| Prüfung | Was sie fängt |
|---|---|
| Übersetzen gegen `lsd.jar` | falsche Namen und Signaturen |
| Ersetzte Klassen **methodenweise im Bytecode** mit dem Original vergleichen (`javap -c -p`, Konstanten-Nummern ignorieren) | ungewollte Änderungen beim Neuschreiben. Nur die erwarteten Methoden dürfen abweichen |
| Testprogramme mit Schein-Diensten (kleine Stellvertreter für fehlende Bibliotheken, Schein-OBD-Stecker) | Logik, Seitenaufbau, Stecker-Protokoll |
| Feindliche Eingaben für Layout und Einstellungsdateien: leer, kaputt, riesig, tief verschachtelt, `NaN`, Zufall | Abstürze beim Lesen |
| Formeln: Editor und Jar mit denselben Fällen rechnen und vergleichen | Unterschiede zwischen Vorschau und Auto |
| Speicherort per Java-Systemeigenschaft umbiegbar machen | Tests schreiben nur in temporäre Ordner |
| Installationsskripte gegen ein **Schein-Auto** (Ordner statt Gerät, per Umgebungsvariable), in mehreren Shells (`sh`, `bash`, `ksh`, `dash`) | falsche Pfade, halbe Kopien, volle oder schreibgeschützte Karte, Abbruch mitten im Kopieren |

**Was der Rechner nicht findet** (im Vorbild alles passiert, **[Auto]**):

- Klassen, die dein Jar im Auto gar nicht sehen kann. Alles unter `de.audi.remotehmi` war für das Jar unsichtbar (`NoClassDefFoundError`). Darauf gebaute Seiten liefen am Rechner und nie im Auto. **Baue nichts darauf**, solange kein Weg zum richtigen Klassenlader belegt ist.
- Veränderungen durch andere Mods (siehe oben).
- Echtes Aussehen: Positionen, Schrift, abgeschnittene Texte.
- Verhalten beim Abschalten, Timing, Flash.

Deshalb in kleinen Schritten ins Auto: erst nur Menüzeile, dann leerer Schirm, dann Werte.

### Selbstschutz, den dein Jar mitbringen sollte

| Schutz | Stand |
|---|---|
| Beim Start `/mnt/app/version_info.txt` prüfen (`Product=mmx2qc`, `OEM=AU`, `Region=ER`, `Variant=G22`, `HMI=HMI_AU_MIB2_HQC_ER_G22_C10_180901`, `DSI=2_69`); passt es nicht, nichts tun | Prüfung **[Rechner]**, die Werte stammen von der getesteten Einheit **[Auto]** |
| Vor dem Öffnen des Menüs "offen" in eine Datei schreiben, nach einigen gesunden Sekunden "frei". Steht beim nächsten Start noch "offen", bleibt das Menü aus, bis ein neues Jar oder Design kommt | **[Rechner]**, im Auto nie ausgelöst |
| Eigenes Layout nach 3 missglückten Öffnungen überspringen, eingebaute Seiten zeigen | **[Rechner]** |

Grenze: Lässt sich eine **ersetzte Audi-Klasse** selbst nicht laden, hilft keiner dieser Schutze.

## 5. Installieren per SD-Karte

Ein fertiges Skript liegt hier nicht bei. Lass es dir nach dieser Beschreibung schreiben und prüfe es zuerst gegen das Schein-Auto. Die Logik des Vorbilds: Installieren und Aktualisieren über eine eigene GEM-Seite **[Auto]**.

### Aufbau auf der Karte

```
mod/performance/
    install.sh  status.sh  uninstall.sh  restore.sh  lib.sh
    performance.jar
    performance.jar.cksum
    backup/      (legt das Skript an)
    log/         (legt das Skript an)
```

Starten über die Toolbox: entweder "Run Custom Script" (führt `mod/custom.sh` aus; es gibt nur **einen** solchen Platz je Karte, andere Pakete nicht überschreiben) oder eine eigene Menüseite in der Menüdatei `esd/...` der Toolbox mit je einer Zeile pro Skript. Das GEM öffnest du wie in der Anleitung der Toolbox beschrieben.

Am Rechner beim Beschreiben: Zeilenenden LF, keine `._`-Dateien von macOS zurücklassen, erst Jar, dann Prüfsumme schreiben, zurücklesen, `sync`.

### Was die Skripte beachten müssen (QNX)

- `/bin/sh` ist eine pdksh. Nicht jedes übliche Werkzeug ist da (auf `awk`/`sed` nicht verlassen). `PATH` selbst setzen.
- Eigenen Ordner über `$0` finden, keine festen Kartenpfade im Skript.
- Die Uhr steht nach dem Start oft auf 1970: Sicherungen **fortlaufend nummerieren**, nicht nach Datum benennen.
- `/mnt/app` und die SD sind oft nur lesbar. Nur bei Bedarf mit `mount -uw` umschalten und nur das Selbstgeänderte mit `mount -ur` zurückstellen.

### Ablauf "Installieren / Aktualisieren"

1. **Prüfen, noch nichts ändern:** MMI-Version wie oben (bei jeder Abweichung Abbruch); Jar auf der Karte vorhanden und Prüfsumme (`cksum`) passt; Ordner `jars/` existiert; kein anderes Jar dort, das dieselben Klassen ersetzt (dann abbrechen und melden, **fremde Dateien nie löschen**).
2. **Anzeigen:** Version im Auto, Version auf der Karte, was passieren wird. Ist es dasselbe Jar, hier enden.
3. **Sichern** auf die SD: `backup/<Nummer>_<Schritt>_<Prüfsumme>/`, mit Vergleich. Ohne Sicherung keine Änderung.
4. **Kopieren** nach `performance.jar.canew` im Zielordner, Prüfsumme vergleichen, erst dann per `mv` auf `performance.jar`. So liegt nie ein halbes Jar unter dem echten Namen.
5. **Zurücklesen:** Jar gleich der Karte, alle **anderen** Dateien im Ordner `jars/` unverändert (Prüfsummen vorher und nachher), keine Zwischendatei übrig.
6. **Protokoll** auf die Karte, Mounts zurückstellen.
7. **Nicht von selbst neu starten.** Meldung: "bitte neu starten" (Power-Taste etwa 10 Sekunden halten, **[Vermutung]** für jede Einheit). Karte bis dahin nicht ziehen.

"Status" (nur lesen) zeigt MMI-Prüfung, Version im Auto und auf der Karte und die letzte Aktion. "Vorherige Version" spielt das Jar aus der neuesten Sicherung zurück. "Status" und "Vorherige Version" sind im Auto nicht erprobt: **[Rechner]**.

## 6. Prüfen im Auto

Nur im Stand, mit Zündung an.

1. MMI startet normal und bleibt stehen. Zweimal neu starten.
2. Radio, Navigation, Telefon, CarPlay und die serienmäßigen Car-Menüs funktionieren wie vorher.
3. Die neue Zeile erscheint im Hauptmenü.
4. Erst danach öffnen; jede Seite einzeln. `--` bedeutet: Wert kommt nicht.
5. Zündung aus, Tür öffnen: Schaltet das MMI ab wie gewohnt?
6. Erst dann fahren. Bedienung während der Fahrt ist deine Verantwortung.

Bekannte offene Punkte des Vorbilds:

- Mit geladenem Jar ging das Radio nach dem Öffnen der Tür erst etwa 6 Sekunden später aus als ohne Jar. **[Auto]** Ursache nicht gefunden, eine Abhilfe ist nicht belegt.
- Der Ladedruck-Balken blieb leer und saß höher als im Editor, manche Einstellungstexte waren abgeschnitten. **[Auto]** Die Korrekturen sind **[Rechner]**.

**Protokoll:** Ein Datei-Protokoll, das nur bei vorhandener Schalter-Datei schreibt, ist nützlich. Lege es unter `/mnt/persist/<dein-name>/` ab und begrenze die Größe: Auf der Testeinheit waren dort nur wenige MB frei. Dort liegen auch Einstellungen, Höchstwerte und die Sperr-Datei. Dass `/mnt/persist` beschreibbar ist, ist **[Auto]** (andere Mods tun es).

## 7. Aktualisieren

Neues Jar bauen, auf die Karte schreiben, "Installieren / Aktualisieren", neu starten. **[Auto]** Einstellungen unter `/mnt/persist` bleiben erhalten; ein neues Jar oder Design hebt die Selbstsperre auf **[Rechner]**. Jede Version, die im Auto gut lief, als Rückweg-Jar aufheben.

## 8. Deinstallieren

Reihenfolge: ansehen, sichern, entfernen, prüfen.

1. Jar (und `*.canew`, eigene Protokoll- und Schalter-Dateien) aus `jars/` auf die SD sichern.
2. Nur Dateien mit **deinem** Namen entfernen, dazu deinen Ordner unter `/mnt/persist`.
3. Prüfen: Jar weg, andere Jars unverändert.
4. Neu starten. Danach läuft die Serie.

Deinstallation: **[Rechner]** (gegen ein Schein-Auto), im Auto nicht erprobt.

### Notfall: Oberfläche startet nicht

Über Telnet, **auf dem MMX** (vom RCC aus überall `/net/mmx/mnt/app`, auch bei `mount`). **[Vermutung]**, bei totem MMI nie ausprobiert:

```sh
mount -uw /mnt/app
rm /mnt/app/eso/hmi/lsd/jars/performance.jar
sync
mount -ur /mnt/app
```

Dann neu starten.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
