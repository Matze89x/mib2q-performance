**English** · [Deutsche Fassung weiter unten](#deutsch)

*Code comments and the example layout are in German.*

# mib2q-performance

A guide and source code building blocks for using an AI to build your **own jar** that adds a **"Performance"** menu to the Audi MMI (MIB2 High, MHI2Q EU): live displays, G-meter, DPF and oil values, fault memory (read only), settings. The menu needs no internet.

This is **not a ready-made jar** and not an installation package. No Audi files are included.

> [!WARNING]
> **A faulty jar can render the infotainment system unusable** (no picture, no sound, no SD menu), and there is not a tested way back for every case.
>
> - Everything is **at your own risk**. No warranty, no support.
> - Tested on only **one** unit: firmware `MHI2Q_ER_AUG22_P5092` (MU1329), Audi A4 B9 2.0 TDI. **Do not install** on other firmware.
> - Modifications can affect your warranty and the vehicle's type approval (road-use approval). Do not install or try out anything while driving that distracts you.
> - Read [Safety and the way back](docs/03-sicherheit-rueckweg.md) first.

## Contents

| File | Topic |
|---|---|
| [KI-START.md](KI-START.md) | ready-made start prompt for your AI |
| [docs/01-aufbau.md](docs/01-aufbau.md) | how the jar works |
| [docs/02-eigene-firmware.md](docs/02-eigene-firmware.md) | getting the required classes from your own firmware |
| [docs/03-sicherheit-rueckweg.md](docs/03-sicherheit-rueckweg.md) | risks, protection, way back |
| [docs/04-dsi-werte.md](docs/04-dsi-werte.md) | reading vehicle values via DSI |
| [docs/05-obd-stecker.md](docs/05-obd-stecker.md) | integrating an OBD2 adapter, read only |
| [docs/06-wlan-hotspot.md](docs/06-wlan-hotspot.md) | getting the adapter into the MMI's Wi-Fi hotspot |
| [docs/07-seiten-und-versuche.md](docs/07-seiten-und-versuche.md) | pages that were tried, and dead ends |
| [docs/08-bauen-testen-installieren.md](docs/08-bauen-testen-installieren.md) | building, testing, installing via SD card |
| [docs/09-layout-und-editor.md](docs/09-layout-und-editor.md) | layout format and page editor |
| [docs/10-neuer-stand.md](docs/10-neuer-stand.md) | **new, 31 Dec 2026:** pages, DSI values per page, how to build wheel, list, header, bars; corrections |
| [vorlage/](vorlage/README.md) | Java building blocks and two short tests |
| [beispiel/layout.json](beispiel/layout.json) | example of a page design |

## What has been tested and what has not

"Reference jar" means the jar this guide was derived from. It is not included.

The documents state **tested in the car** ([car]), **desktop-tested only** ([desktop-tested only]) or **assumption**.

**Tested in the car** (with the reference jar, only on the unit named above):

- loading the jar ahead of the Audi user interface, startup hook, row in the main menu, own screen with a page list
- many DSI values (not all: power, torque and engine oil temperature did not arrive)
- round gauges, G-meter page, settings list, each with display errors
- OBD2 adapter in the hotspot: voltage, DPF values, search for control units
- installing and updating via an SD card menu
- the reference jar in its current form (31 December 2026): the pages, the settings in the MMI's menu list, the images after a restart, see [docs/10](docs/10-neuer-stand.md)

**Desktop-tested only:**

- the last fix of the reference jar (the wheel on the settings pages) and the look of the drop-down field
- the source code in `vorlage/`: compiled and checked with two short tests, **never in the car**
- later corrections to the display, fault memory page, fault search with flow control
- protective locks (never triggered in the car), "Previous version" and "Uninstall"

**Not tested or open:**

- any other firmware and any other vehicle
- way back if the user interface no longer starts
- unit and scale of boost pressure, signs of the raw G values
- open problem: with the jar loaded, the MMI switched off about 6 seconds later after the door was opened. Cause unknown.

## Principles

- **Read only.** There is no function for clearing fault codes, and please do not build one in.
- **Do not pass on any Audi files:** no firmware, `lsd.jar`, decompiled classes, graphics or fonts.
- **No passwords** in source code, logs or the chat with the AI.

## Sources

The OBD identifiers and conversions in `docs/05` and `beispiel/layout.json` come largely from [OBDb](https://github.com/OBDb) (license [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)); shortened and rearranged.

## Contributors

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

## Support

If this helps you, you can support me on [Ko-fi](https://ko-fi.com/matze89x). Voluntary; everything here stays free.

This project is not affiliated with Audi or Volkswagen. Names and trademarks mentioned belong to their owners.

## English summary

Notes and Java building blocks (documentation in German) for building your **own** jar, with the help of an AI, that adds a "Performance" menu (live gauges, G-meter, DPF/oil values, read-only fault reader, settings) to an Audi MIB2 High head unit. No ready-made jar and no Audi files are included.

**Warning:** a faulty jar can brick the infotainment system. Use at your own risk. Tested on a single unit only (MHI2Q_ER_AUG22_P5092, MU1329, Audi A4 B9 2.0 TDI). The reference jar ran in the car (31 December 2026); the template code here has only been checked on a computer. Everything published here is read-only by design: no clearing of fault codes. OBD identifiers and formulas largely come from OBDb (CC BY-SA 4.0), shortened and rearranged.

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# mib2q-performance

Anleitung und Quelltext-Bausteine, um dir mit Hilfe einer KI eine **eigene Jar** zu bauen, die im Audi MMI (MIB2 High, MHI2Q EU) ein Menü **"Performance"** ergänzt: Live-Anzeigen, G-Meter, DPF- und Öl-Werte, Fehlerspeicher (nur lesen), Einstellungen. Das Menü braucht kein Internet.

Das ist **keine fertige Jar** und kein Installationspaket. Audi-Dateien liegen nicht bei.

> [!WARNING]
> **Ein fehlerhaftes Jar kann das Infotainment unbrauchbar machen** (kein Bild, kein Ton, kein SD-Menü), und es gibt nicht für jeden Fall einen erprobten Rückweg.
>
> - Alles auf **eigene Gefahr**. Keine Gewährleistung, kein Support.
> - Erprobt nur auf **einem** Gerät: Firmware `MHI2Q_ER_AUG22_P5092` (MU1329), Audi A4 B9 2.0 TDI. Auf anderer Firmware **nicht installieren**.
> - Eingriffe können Garantie und Betriebserlaubnis berühren. Nichts während der Fahrt installieren oder ausprobieren, was ablenkt.
> - Zuerst [Sicherheit und Rückweg](docs/03-sicherheit-rueckweg.md) lesen.

## Inhalt

| Datei | Thema |
|---|---|
| [KI-START.md](KI-START.md) | fertiger Startauftrag für deine KI |
| [docs/01-aufbau.md](docs/01-aufbau.md) | wie das Jar funktioniert |
| [docs/02-eigene-firmware.md](docs/02-eigene-firmware.md) | die nötigen Klassen aus der eigenen Firmware holen |
| [docs/03-sicherheit-rueckweg.md](docs/03-sicherheit-rueckweg.md) | Risiken, Schutz, Rückweg |
| [docs/04-dsi-werte.md](docs/04-dsi-werte.md) | Fahrzeugwerte über DSI lesen |
| [docs/05-obd-stecker.md](docs/05-obd-stecker.md) | OBD2-Stecker einbinden, nur lesen |
| [docs/06-wlan-hotspot.md](docs/06-wlan-hotspot.md) | Stecker in den WLAN-Hotspot des MMI bringen |
| [docs/07-seiten-und-versuche.md](docs/07-seiten-und-versuche.md) | probierte Seiten und Sackgassen |
| [docs/08-bauen-testen-installieren.md](docs/08-bauen-testen-installieren.md) | bauen, testen, per SD-Karte installieren |
| [docs/09-layout-und-editor.md](docs/09-layout-und-editor.md) | Layout-Format und Seiten-Editor |
| [docs/10-neuer-stand.md](docs/10-neuer-stand.md) | **neu, 31.12.2026:** Seiten, DSI-Werte je Seite, Bau von Rad, Liste, Kopfzeile, Balken; Korrekturen |
| [vorlage/](vorlage/README.md) | Java-Bausteine und zwei kurze Tests |
| [beispiel/layout.json](beispiel/layout.json) | Beispiel für ein Seiten-Design |

## Was erprobt ist und was nicht

"Vorbild" heißt die Jar, aus der diese Anleitung entstanden ist. Sie liegt nicht bei.

In den Dokumenten steht **im Auto erprobt** ([Auto]), **nur am Rechner geprüft** ([Rechner]) oder **Vermutung**.

**Im Auto erprobt** (mit dem Vorbild, nur auf dem genannten Gerät):

- Laden des Jars vor der Audi-Oberfläche, Start-Haken, Zeile im Hauptmenü, eigener Bildschirm mit Seitenliste
- viele DSI-Werte (nicht alle: Leistung, Drehmoment und Motoröltemperatur kamen nicht)
- Rundinstrumente, G-Meter-Seite, Einstellungsliste, jeweils mit Darstellungsfehlern
- OBD2-Stecker im Hotspot: Spannung, DPF-Werte, Suche nach Steuergeräten
- Installieren und Aktualisieren über ein SD-Kartenmenü
- das Vorbild in seiner jetzigen Form (31.12.2026): die Seiten, die Einstellungen in der Menüliste des MMI, die Bilder nach dem Neustart, siehe [docs/10](docs/10-neuer-stand.md)

**Nur am Rechner geprüft:**

- die letzte Korrektur am Vorbild (das Rad auf den Einstellungsseiten) und das Aussehen des Aufklappfelds
- der Quelltext in `vorlage/`: übersetzt und mit zwei kurzen Tests geprüft, **nie im Auto**
- spätere Korrekturen an der Darstellung, Fehlerspeicher-Seite, Fehlersuche mit Flow Control
- Schutzsperren (im Auto nie ausgelöst), "Vorherige Version" und "Deinstallieren"

**Nicht erprobt oder offen:**

- jede andere Firmware und jedes andere Fahrzeug
- Rückweg, wenn die Oberfläche nicht mehr startet
- Einheit und Skala des Ladedrucks, Vorzeichen der rohen G-Werte
- offenes Problem: Mit geladenem Jar ging das MMI nach dem Öffnen der Tür rund 6 Sekunden später aus. Ursache unbekannt.

## Grundsätze

- **Nur lesen.** Es gibt keine Funktion zum Löschen von Fehlercodes, und bitte baue keine ein.
- **Keine Audi-Dateien weitergeben:** keine Firmware, `lsd.jar`, dekompilierten Klassen, Grafiken oder Schriften.
- **Keine Passwörter** in Quelltext, Protokolle oder den Chat mit der KI.

## Quellen

Die OBD-Kennungen und Umrechnungen in `docs/05` und `beispiel/layout.json` stammen großteils aus [OBDb](https://github.com/OBDb) (Lizenz [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)); gekürzt und umgestellt.

## Mitwirkende

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

## Unterstützen

Wenn es dir hilft, kannst du mich auf [Ko-fi](https://ko-fi.com/matze89x) unterstützen. Freiwillig, alles hier bleibt kostenlos.

Dieses Projekt ist nicht mit Audi oder Volkswagen verbunden. Genannte Namen und Marken gehören ihren Inhabern.

## English summary

Notes and Java building blocks (documentation in German) for building your **own** jar, with the help of an AI, that adds a "Performance" menu (live gauges, G-meter, DPF/oil values, read-only fault reader, settings) to an Audi MIB2 High head unit. No ready-made jar and no Audi files are included.

**Warning:** a faulty jar can brick the infotainment system. Use at your own risk. Tested on a single unit only (MHI2Q_ER_AUG22_P5092, MU1329, Audi A4 B9 2.0 TDI). The reference jar ran in the car (31 December 2026); the template code here has only been checked on a computer. Everything published here is read-only by design: no clearing of fault codes. OBD identifiers and formulas largely come from OBDb (CC BY-SA 4.0), shortened and rearranged.

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
