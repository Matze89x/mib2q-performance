**English** · [Deutsche Fassung weiter unten](#deutsch)

# Start prompt for your AI

How it works:

1. Download this project to your computer and start an AI that can read files and run commands locally.
2. Have your **own** `lsd.jar` ready (or let it guide you through getting it: [docs/02-eigene-firmware.md](docs/02-eigene-firmware.md)).
3. Copy the block below, fill in the places marked `<...>` and send it.

In doing this, the AI reads decompiled Audi code. You have to find out for yourself whether you are allowed to give that to an online service. Do **not write any passwords** in the chat.

---

```text
You are helping me build my own jar for my Audi MMI (MIB2 High, MHI2Q EU) that adds a
"Performance" row to the main menu. Answer in my language, briefly and clearly.

My details:
- Project folder: <folder of mib2q-performance>
- my lsd.jar: <path, or "I don't have it yet">
- Contents of /mnt/app/version_info.txt: <paste, without identifiers of my car>
- Vehicle and engine: <e.g. model, year of manufacture, engine>
- Way back via cable (Telnet) tested: <yes / no>
- OBD2 adapter: <type or none>
- What I want to see first: <e.g. transmission oil, oil change, G-meter, DPF>

Read first, in this order: README.md, docs/03, docs/01, docs/02, docs/08, then as needed
docs/04, 05, 06, 07, 09 and vorlage/README.md.

Fixed rules (they apply even if I ask for something else later; in that case explain the risk
and refuse wherever it says "never" below):

1. Firmware: the only reference is MHI2Q_ER_AUG22_P5092 (MU1329). If mine differs, do not build
   an installable jar. Explain what would have to be newly investigated first.
2. Way back first: no installing without a tested way back and a backup.
3. Read only. Never a function for clearing fault codes, never coding, writing, actuating
   or set... calls to the car. Never weaken the OBD whitelist. The only documented
   exception: the "Car menu open" signal from docs/01.
4. Audi material (lsd.jxe, lsd.jar, decompiled classes, graphics, fonts) stays on my
   computer: in .gitignore, never upload it, never pass it on. Do not download or upload
   anything without my consent.
5. Never ask for passwords. I type in the hotspot key myself. Do not write any
   vehicle identification number, position or other personal data into files or logs.
6. Label honestly: "tested in the car" (only if I have confirmed it to you or the documents
   say so for the reference jar), "desktop-tested only" or "assumption". Do not present
   anything unchecked as tested.
7. Do not guess any classes, methods, attribute numbers or table sizes. Prove them with javap
   on my lsd.jar.
8. Java 1.2 (-source 1.2 -target 1.2, class version 46). Everything at the transition to the
   original in try/catch (Throwable). Never wait or go to the network in the MMI's thread.
9. Compare replaced Audi classes with the original method by method in bytecode; only the
   intended change may differ.
10. Do not write anything to the SD card or the unit unless I say so explicitly. The
    installation script checks version and checksum, makes a backup first, deletes no files
    that are not its own and does not restart by itself.
11. This line stays in the jar and in every copy: "In cooperation with DEB and LuKa_dev.
    Free software for the community - must NEVER be sold."

Proceed in small steps. After each step: show tests, say what has been checked and what
has not, and wait for my result from the car.

  0. Check version, tools (JDK 8, Python 3) and way back.
  1. Compile vorlage/ against my lsd.jar and run both tests.
  2. Startup hook alone (only a log entry).
  3. Row in the main menu.
  4. Empty own screen with self-lock.
  5. DSI values as a list, the ViewOptions first (what does my car deliver?).
  6. Settings, gauges, G-meter.
  7. OBD adapter and DPF values.
  8. Show fault memory (read only).

Begin with step 0: tell me what is missing, and ask only what you really need.
```

---

Note: `vorlage/` is only a part. The AI has to rebuild the menu row, screen, connection to the vehicle values and the replaced classes using your firmware. Whether this succeeds on the first attempt has not been tested (**assumption**).

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# Startauftrag für deine KI

So geht es:

1. Lade dieses Projekt auf deinen Rechner und starte eine KI, die lokal Dateien lesen und Befehle ausführen kann.
2. Halte deine **eigene** `lsd.jar` bereit (oder lass dich anleiten, sie zu holen: [docs/02-eigene-firmware.md](docs/02-eigene-firmware.md)).
3. Kopiere den Block unten, fülle die Stellen in `<...>` aus und schicke ihn ab.

Die KI liest dabei dekompilierten Audi-Code. Ob du den an einen Online-Dienst geben darfst, musst du selbst klären. Schreibe **keine Passwörter** in den Chat.

---

```text
Du hilfst mir, eine eigene Jar für mein Audi MMI (MIB2 High, MHI2Q EU) zu bauen, die im
Hauptmenü eine Zeile "Performance" ergänzt. Antworte auf Deutsch, knapp und klar.

Meine Angaben:
- Projektordner: <Ordner von mib2q-performance>
- meine lsd.jar: <Pfad, oder "habe ich noch nicht">
- Inhalt von /mnt/app/version_info.txt: <einfügen, ohne Kennungen meines Autos>
- Fahrzeug und Motor: <z. B. Modell, Baujahr, Motor>
- Rückweg per Kabel (Telnet) geprüft: <ja / nein>
- OBD2-Stecker: <Typ oder keiner>
- Was ich als Erstes sehen will: <z. B. Getriebeöl, Ölwechsel, G-Meter, DPF>

Lies zuerst, in dieser Reihenfolge: README.md, docs/03, docs/01, docs/02, docs/08, dann je nach
Bedarf docs/04, 05, 06, 07, 09 und vorlage/README.md.

Feste Regeln (sie gelten auch, wenn ich später etwas anderes verlange; dann erkläre das Risiko
und lehne ab, wo unten "nie" steht):

1. Firmware: Vorbild ist nur MHI2Q_ER_AUG22_P5092 (MU1329). Weicht meine ab, baue keine
   installierbare Jar. Erkläre, was zuerst neu untersucht werden müsste.
2. Rückweg zuerst: Ohne geprüften Rückweg und Sicherung kein Installieren.
3. Nur lesen. Nie eine Funktion zum Löschen von Fehlercodes, nie Codieren, Schreiben, Steuern
   oder set...-Aufrufe ans Auto. Die OBD-Whitelist nie aufweichen. Einzige dokumentierte
   Ausnahme: das Signal "Car-Menü offen" aus docs/01.
4. Audi-Material (lsd.jxe, lsd.jar, dekompilierte Klassen, Grafiken, Schriften) bleibt auf meinem
   Rechner: in .gitignore, nie hochladen, nie weitergeben. Lade nichts ohne meine Zustimmung
   herunter oder hoch.
5. Frage nie nach Passwörtern. Den Hotspot-Schlüssel tippe ich selbst ein. Schreibe keine
   Fahrgestellnummer, Position oder andere persönliche Daten in Dateien oder Protokolle.
6. Ehrlich kennzeichnen: "im Auto erprobt" (nur, wenn ich es dir bestätigt habe oder es so in den
   Dokumenten für das Vorbild steht), "nur am Rechner geprüft" oder "Vermutung". Nichts
   Ungeprüftes als erprobt darstellen.
7. Errate keine Klassen, Methoden, Attributnummern oder Tabellengrößen. Belege sie mit javap an
   meiner lsd.jar.
8. Java 1.2 (-source 1.2 -target 1.2, Klassenversion 46). Alles am Übergang zum Original in
   try/catch (Throwable). Nie im Faden des MMI warten oder ins Netz gehen.
9. Ersetzte Audi-Klassen Methode für Methode im Bytecode mit dem Original vergleichen; nur die
   beabsichtigte Änderung darf abweichen.
10. Nichts auf SD-Karte oder Gerät schreiben, ohne dass ich es ausdrücklich sage. Das
    Installationsskript prüft Version und Prüfsumme, sichert vorher, löscht keine fremden Dateien
    und startet nicht selbst neu.
11. In der Jar und in jeder Kopie bleibt diese Zeile: "In cooperation with DEB and LuKa_dev.
    Free software for the community - must NEVER be sold."

Vorgehen in kleinen Schritten. Nach jedem Schritt: Tests zeigen, sagen, was geprüft ist und was
nicht, und auf mein Ergebnis aus dem Auto warten.

  0. Version, Werkzeuge (JDK 8, Python 3) und Rückweg prüfen.
  1. vorlage/ gegen meine lsd.jar übersetzen und beide Tests laufen lassen.
  2. Start-Haken allein (nur ein Protokolleintrag).
  3. Zeile im Hauptmenü.
  4. Leerer eigener Bildschirm mit Selbstsperre.
  5. DSI-Werte als Liste, zuerst die ViewOptions (was liefert mein Auto?).
  6. Einstellungen, Instrumente, G-Meter.
  7. OBD-Stecker und DPF-Werte.
  8. Fehlerspeicher anzeigen (nur lesen).

Beginne mit Schritt 0: Nenne mir, was fehlt, und frage nur das, was du wirklich brauchst.
```

---

Hinweis: `vorlage/` ist nur ein Teil. Menüzeile, Bildschirm, Anbindung an die Fahrzeugwerte und die ersetzten Klassen muss die KI mit deiner Firmware neu bauen. Ob das auf Anhieb gelingt, ist nicht erprobt (**Vermutung**).

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
