**English** · [Deutsche Fassung weiter unten](#deutsch)

# Getting the required classes from your OWN firmware

This project contains no Audi files. To build it you need the Java classes of **your own** MMI. They stay on your computer.

Markers: **[car]** = tested in the car, **[desktop-tested only]** = desktop-tested only, **[assumption]** = not proven.

## You need

- An MMI with exactly the matching software (step 1)
- An SD card with the M.I.B. toolkit: https://github.com/Mr-MIBonk/M.I.B._More-Incredible-Bash (non-commercial; follow its instructions, including those for unlocking the Green Engineering Menu)
- JDK 8, Python 3
- A `jxe2jar` converter and a decompiler (CFR or Vineflower)

## Step 1: Check the version

On the device it is in `/mnt/app/version_info.txt`. Expected: **[car]**

| Key | Value |
|---|---|
| Product | mmx2qc |
| OEM | AU |
| Region | ER |
| Variant | G22 |
| HMI | HMI_AU_MIB2_HQC_ER_G22_C10_180901 |
| DSI | 2_69 |

Train `MHI2Q_ER_AUG22_P5092`, MU1329. If anything differs: **stop.** The template is then not applicable. Everything concerning class names, numbers and table sizes would have to be investigated anew.

## Step 2: Back up `lsd.jxe`

`lsd.jxe` is the MMI's Java program in a romized J9 format.

- The backup function of M.I.B. copies `/net/mmx/ifs/lsd.jxe` to the SD card, under a name such as `MU1329-lsd.jxe`. **[desktop-tested only]** (read in the M.I.B. script)

**Important:** Such a backup also contains data of your car and device (including vehicle identity and activations). Never share it, never upload it.

## Step 3: Convert to `lsd.jar`

`jxe2jar` is used for the conversion:

- https://github.com/moradek/jxe2jar
- https://github.com/andrewleech/jxe2jar

The reference used an extended version. **[assumption]** that the two mentioned are sufficient for this file (not tried).

```bash
python3 src/jxe2jar.py MU1329-lsd.jxe lsd.jar
```

Result with this firmware: an `lsd.jar` of about 47 MB with about 35,000 entries. **[desktop-tested only]** Spot checks that must be contained:

```bash
unzip -l lsd.jar | grep -E "SystemSMM.class|MainWizardController.class|DSICarVehicleStates.class|osgi/framework/BundleContext.class"
```

Store it outside the project folder, or in a folder that is excluded via `.gitignore` (e.g. `vendor/`).

## Step 4: Read

```bash
# signatures and bytecode of a class
javap -p -c -classpath lsd.jar de.audi.app.car.evo.app.CarEvoApplication

# readable source code
java -jar cfr.jar lsd.jar --jarfilter 'de\.audi\.app\.car\.evo\.app\.CarEvoApplication' --outputdir decompiliert
```

- CFR: https://github.com/leibnitz27/cfr. Vineflower: https://github.com/Vineflower/vineflower. **[desktop-tested only]** (CFR was used)
- A decompilation is only an approximation. The bytecode (`javap -c`) is authoritative.

## Step 5: Write your two own versions

Which two classes, and what to change, is described in [01-aufbau.md](01-aufbau.md), section 3. Put them e.g. under `java_patch/` with the **original** package path.

- `CarEvoApplication`: decompile, add only the one call at the end of the constructor, nothing else.
- `AbstractPlaceholderMenuController$1`: the file is really called `AbstractPlaceholderMenuController$1.java`, and so is the class inside it (`$` is allowed in Java names). Write it method by method after the original. That way it compiles against `lsd.jar` and replaces the anonymous class. **[car]**

After that, comparing is **mandatory**: for every method, `javap -p -c` of the original and your own version side by side. The only differences allowed are your additions (and, in the menu wrapper, a direct access where the original uses a compiler-generated accessor method). Fields, signatures and access modifiers must remain the same. The comparison scripts of the reference are not included; have your own written. **[desktop-tested only]**

Never pass these decompiled files on. They are Audi code. `.gitignore` should exclude them too.

## Step 6: Compile against `lsd.jar`

The sources are `vorlage/java` (here as `java`) and your own folder `java_patch`.

```bash
JAVA_HOME=...      # JDK 8
mkdir -p build/classes
"$JAVA_HOME/bin/javac" -source 1.2 -target 1.2 -Xlint:-options -encoding UTF-8 \
    -cp vendor/lsd.jar -d build/classes $(find java java_patch -name '*.java')
"$JAVA_HOME/bin/jar" cf build/performance.jar -C build/classes .
cksum build/performance.jar
```

Check:

```bash
javap -v -classpath build/classes org.mib2q.performance.LiveValues | grep "major version"   # 46
unzip -l build/performance.jar          # only your own classes and your two replacement classes
```

Note: in the shell, always put `$` in a file name in single quotes, or pass it via `find`.

`lsd.jar` goes **only** onto the classpath, never into the jar.

## Step 7: Test on the computer

On the computer, the real classes from `lsd.jar` can be loaded into a normal JDK 8 with stand-ins placed next to them (state machine tables, overlapping of texts, behaviour of the locks, bytecode comparison). **[desktop-tested only]** `vorlage/test/` contains two short checks (OBD code, settings list with locks).

Limit: passing on the computer does **not** prove that it runs in the car. Class loader, drawing, timing and vehicle values behave differently there (example: RemoteHMI, see 01).

## Working with an AI

- Give it these documents and the template's own source code, and let it query your `lsd.jar` **locally** with `javap`/CFR.
- For every statement, demand: tested in the car, desktop-tested only, or assumption.
- Demand the method-by-method comparison after every change to the replacement classes.
- Whether you may give parts of the decompilation to an online service is something you have to clarify yourself.

## Own images

Anyone who puts graphics from their firmware into the jar has a jar containing Audi material. That is only for your own car, never to be passed on.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# Die nötigen Klassen aus der EIGENEN Firmware holen

Dieses Projekt enthält keine Audi-Dateien. Zum Bauen brauchst du die Java-Klassen **deines eigenen** MMI. Sie bleiben auf deinem Rechner.

Kennzeichen: **[Auto]** = im Auto erprobt, **[Rechner]** = nur am Rechner geprüft, **[Vermutung]** = nicht belegt.

## Du brauchst

- Ein MMI mit genau der passenden Software (Schritt 1)
- SD-Karte mit dem M.I.B.-Toolkit: https://github.com/Mr-MIBonk/M.I.B._More-Incredible-Bash (nicht kommerziell; dessen Anleitung beachten, auch zum Freischalten des Green Engineering Menu)
- JDK 8, Python 3
- Einen Konverter `jxe2jar` und einen Decompiler (CFR oder Vineflower)

## Schritt 1: Version prüfen

Auf dem Gerät steht sie in `/mnt/app/version_info.txt`. Erwartet wird: **[Auto]**

| Schlüssel | Wert |
|---|---|
| Product | mmx2qc |
| OEM | AU |
| Region | ER |
| Variant | G22 |
| HMI | HMI_AU_MIB2_HQC_ER_G22_C10_180901 |
| DSI | 2_69 |

Train `MHI2Q_ER_AUG22_P5092`, MU1329. Weicht etwas ab: **Stopp.** Die Vorlage ist dann nicht anwendbar. Alles, was Klassennamen, Nummern und Tabellengrößen betrifft, müsste neu untersucht werden.

## Schritt 2: `lsd.jxe` sichern

`lsd.jxe` ist das Java-Programm des MMI in einem romisierten J9-Format.

- Die Backup-Funktion von M.I.B. kopiert `/net/mmx/ifs/lsd.jxe` auf die SD-Karte, unter einem Namen wie `MU1329-lsd.jxe`. **[Rechner]** (im M.I.B.-Skript gelesen)

**Wichtig:** Ein solches Backup enthält auch Daten deines Autos und Geräts (u. a. Fahrzeug-Identität und Freischaltungen). Nie teilen, nie hochladen.

## Schritt 3: In `lsd.jar` umwandeln

Zum Umwandeln dient `jxe2jar`:

- https://github.com/moradek/jxe2jar
- https://github.com/andrewleech/jxe2jar

Das Vorbild nutzte eine erweiterte Fassung. **[Vermutung]**, dass die beiden genannten für diese Datei genügen (nicht ausprobiert).

```bash
python3 src/jxe2jar.py MU1329-lsd.jxe lsd.jar
```

Ergebnis bei dieser Firmware: eine `lsd.jar` von rund 47 MB mit rund 35.000 Einträgen. **[Rechner]** Stichproben, die enthalten sein müssen:

```bash
unzip -l lsd.jar | grep -E "SystemSMM.class|MainWizardController.class|DSICarVehicleStates.class|osgi/framework/BundleContext.class"
```

Lege sie außerhalb des Projektordners ab, oder in einen Ordner, der per `.gitignore` ausgeschlossen ist (z. B. `vendor/`).

## Schritt 4: Lesen

```bash
# Signaturen und Bytecode einer Klasse
javap -p -c -classpath lsd.jar de.audi.app.car.evo.app.CarEvoApplication

# lesbarer Quelltext
java -jar cfr.jar lsd.jar --jarfilter 'de\.audi\.app\.car\.evo\.app\.CarEvoApplication' --outputdir decompiliert
```

- CFR: https://github.com/leibnitz27/cfr. Vineflower: https://github.com/Vineflower/vineflower. **[Rechner]** (CFR wurde benutzt)
- Ein Dekompilat ist nur eine Näherung. Maßgeblich ist der Bytecode (`javap -c`).

## Schritt 5: Die zwei eigenen Fassungen schreiben

Welche zwei Klassen und was zu ändern ist, steht in [01-aufbau.md](01-aufbau.md), Abschnitt 3. Lege sie z. B. unter `java_patch/` mit dem **originalen** Paketpfad ab.

- `CarEvoApplication`: dekompilieren, nur den einen Aufruf am Ende des Konstruktors ergänzen, sonst nichts.
- `AbstractPlaceholderMenuController$1`: Datei heißt wirklich `AbstractPlaceholderMenuController$1.java`, die Klasse darin ebenso (`$` ist in Java-Namen erlaubt). Methode für Methode nach dem Original schreiben. So übersetzt sie gegen `lsd.jar` und ersetzt die anonyme Klasse. **[Auto]**

Danach **zwingend** vergleichen: für jede Methode `javap -p -c` von Original und eigener Fassung nebeneinander. Erlaubt sind nur deine Zusätze (und, bei der Menü-Hülle, ein direkter Zugriff, wo das Original eine vom Compiler erzeugte Zugriffsmethode benutzt). Felder, Signaturen und Zugriffsrechte müssen gleich bleiben. Die Vergleichsskripte des Vorbilds liegen nicht bei; lass dir eigene schreiben. **[Rechner]**

Gib diese dekompilierten Dateien nie weiter. Sie sind Audi-Code. Auch `.gitignore` sollte sie ausschließen.

## Schritt 6: Gegen `lsd.jar` übersetzen

Die Quellen sind `vorlage/java` (hier als `java`) und dein eigener Ordner `java_patch`.

```bash
JAVA_HOME=...      # JDK 8
mkdir -p build/classes
"$JAVA_HOME/bin/javac" -source 1.2 -target 1.2 -Xlint:-options -encoding UTF-8 \
    -cp vendor/lsd.jar -d build/classes $(find java java_patch -name '*.java')
"$JAVA_HOME/bin/jar" cf build/performance.jar -C build/classes .
cksum build/performance.jar
```

Kontrolle:

```bash
javap -v -classpath build/classes org.mib2q.performance.LiveValues | grep "major version"   # 46
unzip -l build/performance.jar          # nur eigene Klassen und deine zwei Ersatzklassen
```

Hinweis: `$` im Dateinamen in der Shell immer in einfache Anführungszeichen setzen oder über `find` übergeben.

Die `lsd.jar` kommt **nur** in den Klassenpfad, nie ins Jar.

## Schritt 7: Am Rechner testen

Am Rechner lassen sich die echten Klassen aus der `lsd.jar` in ein normales JDK 8 laden und Attrappen daneben stellen (Tabellen der Zustandsmaschine, Überlappung der Texte, Verhalten der Sperren, Bytecode-Vergleich). **[Rechner]** In `vorlage/test/` liegen zwei kurze Prüfungen (OBD-Code, Einstellungsliste mit Sperren).

Grenze: Grün am Rechner beweist **nicht**, dass es im Auto läuft. Klassenlader, Zeichnen, Zeitverhalten und Fahrzeugwerte verhalten sich dort anders (Beispiel: RemoteHMI, siehe 01).

## Zusammenarbeit mit einer KI

- Gib ihr diese Dokumente, den eigenen Quelltext der Vorlage und lass sie deine `lsd.jar` **lokal** mit `javap`/CFR befragen.
- Verlange zu jeder Aussage: im Auto erprobt, nur am Rechner geprüft oder Vermutung.
- Verlange den Methode-für-Methode-Vergleich nach jeder Änderung an den Ersatzklassen.
- Ob du Teile des Dekompilats an einen Online-Dienst geben darfst, musst du selbst klären.

## Eigene Bilder

Wer Grafiken aus seiner Firmware ins Jar legt, hat ein Jar mit Audi-Material. Das ist nur für das eigene Auto, nie zum Weitergeben.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
