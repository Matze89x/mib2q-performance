**English** · [Deutsche Fassung weiter unten](#deutsch)

# 09 - Layout file and page editor

Markers: **[car]** tested in the car, **[desktop-tested only]** checked only on the computer, **[assumption]** not checked.

"Reference" means the jar from which these instructions were derived. Own pages ran in the car with it, the latest version never did. Not every function below was individually confirmed there.

## The idea

```
Browser editor  ->  layout.json  ->  generator (Python)  ->  layout.dat  ->  in the jar  ->  MMI draws
```

- You design the pages in the browser on a stage of screen size (1024 x 480), drag widgets and values into it and try them out with simulated values.
- The generator checks the file, writes warnings ("different in the car") and turns it into a compact binary file.
- The jar contains **only data**: numbers and length-limited texts. None of it is executed.

An example is in [`../beispiel/layout.json`](../beispiel/layout.json). This chapter describes the editor and generator so that you can rebuild them (with an AI).

## Format (`performance-layout`, version 1)

UTF-8, JSON.

```json
{
  "format": "performance-layout",
  "version": 1,
  "title": "Performance",
  "background": "original",
  "pages": [
    { "title": "Motor", "type": "values", "mode": "free", "items": [], "elements": [
      { "type": "ring", "x": 95, "y": 101, "w": 209, "h": 266, "scale": 1,
        "value": "pedal", "label": "Gaspedal", "min": 0, "max": 100, "unit": "%" },
      { "type": "row", "x": 152, "y": 347, "w": 720, "h": 32,
        "value": "obd:221ABE", "label": "Ruß gemessen", "unit": "g" }
    ] }
  ]
}
```

### Header and pages

| Field | Meaning | Limit |
|---|---|---|
| `title` | heading at the top | 30 characters |
| `background` | only `original` works in the car | |
| `pages` | pages in order | 10 |
| `pages[].title` | page name | 24 characters |
| `pages[].type` | `values`, `list`, `menu` (settings), `alldsi` (all DSI values), `faults` (fault memory, read only) | |
| `pages[].mode` | `free`: only `elements` count. `auto`: only `items`, the car arranges them itself | |
| `items` | value list in `auto` mode | 60 |
| `elements` | freely placed widgets | 30 |

Coordinates are screen pixels. Stay within the glass plate: x 59 to 1005, y 77 to 405.

`faults`: wiring up the page and the readout is not finished. Your jar has to read the faults via the adapter itself. **[assumption]**, not built this way.

### Elements

Common: `type`, `x`, `y`, `w`, `h`, mostly `value`, `label`, `min`, `max`, `unit` (8 characters). `min` = `max` means: no scale.

| `type` | Appearance in the MMI | Status |
|---|---|---|
| `row` | name on the left, value on the right | ran in the car **[car]** |
| `heading` | heading | ran in the car **[car]** |
| `ring` | round gauge from an MMI template. `scale` 0.5 to 1.5; `under` (value also below it); `ly`, `vy` (shift name/value); `inner` (text inside the ring); `caption: "above"`; `style: "tacho"` | **[car]** with 2 rings and `scale` 1.15; other sizes and 3 to 4 rings not individually confirmed; at most 4 |
| `boost` | boost pressure bar MIN - BOOST - MAX, fixed size | shown in the car, sat too high and stayed empty **[car]**; correction **[desktop-tested only]**; at most 2 |
| `gmeter` | G-force disc with dot and peak values. Square. `style: "plain"`, `full`, `showMax`, `title`, `ty` | used in the car **[car]**; later corrections to the appearance **[desktop-tested only]**; at most 1 |
| `value` | name above, value below | **[desktop-tested only]** as a free element |
| `bar` | like `value` with a bar | **[desktop-tested only]**; at most 20; width 340 to 910 recommended |
| `text` | only the value | **[desktop-tested only]** |
| `list` | several lines from `items` | **[desktop-tested only]**; 12 lines |
| `line` | thin bar as a line | **[desktop-tested only]** |
| `oil` | temperature gauge, size and scale (45 to 165 °C) fixed | **[desktop-tested only]**; at most 2 |
| `image` | your own static PNG, always behind everything | **[desktop-tested only]**; 6 different images, edge 480 |

Free pages do not scroll.

### Values (`value`)

| Form | Example | Meaning |
|---|---|---|
| fast channel | `speed`, `rpm`, `gear`, `boost`, `gearoil`, `pedal`, `brake`, `wheel`, `torque`, `power`, `voltage`, `acc_lon`, `acc_lat` | read directly by the jar |
| DSI name | `kombi.oil_km`, `car.adblue_km` | name that **your** jar assigns (see the DSI chapter) |
| OBD query | `obd:221ABE` | UDS request to the engine control unit; the conversion is in the jar/generator (see the OBD chapter) |
| adapter | `obd.battery_v` | voltage at the OBD adapter |

Honestly: the test car did not deliver power (`power`), torque (`torque`) and on-board voltage (`voltage`) to the MMI. **[car]** Brake pressure (`brake`) can stay at 0; check in the car. The signs of `acc_lon`/`acc_lat` are not reliably proven. **[assumption]**

#### Fast channels and DSI names

Where the fast channels come from is in [`LiveValues.java`](../vorlage/java/org/mib2q/performance/LiveValues.java). The DSI names in the example stand for these values (for the fields see [04-dsi-werte.md](04-dsi-werte.md)):

| Name | Service, attribute | Field |
|---|---|---|
| `kombi.oil_km` / `kombi.oil_days` | `DSICarKombi` 3 | `SIAOilInspection.distance` / `.time` |
| `kombi.service_km` / `kombi.service_days` | `DSICarKombi` 2 | `SIAServiceData.distance` / `.time` |
| `kombi.daily_km` | `DSICarKombi` 109 | `updateSIADailyAverageMileage` |
| `car.oil_level` | `DSICarVehicleStates` 2 | `OilLevelData.level` |
| `car.adblue_km` / `car.adblue_level` | `DSICarVehicleStates` 18 | `DynamicVehicleInfoSCR.range` / `.level` |

Values that the instrument cluster shows anyway (speed, engine speed, coolant, fuel) are not worthwhile.

### Converting: `part`, `formula`, `map`

Order: value -> `part` -> `formula` -> `map` -> format the number, append `unit`. If something is missing or there is an error, the field shows `--`. **[desktop-tested only]**

- `part` (80): one part of a composite value, e.g. `speed.speedValue`.
- `formula` (200): small formula language. Only the variable `value`; `+ - * /`, comparisons, `and or not`, `a if b else c`; filters `int`, `float`, `abs`, `round`, `round(0..6)`, `replace('old','new')`. Filters bind more tightly than arithmetic: `(value / 10)|round(1)`.
- `map` (200): `0=off;1=on;*=otherwise`.

Write your own small evaluator for this in Java (limit the bracket depth), no script engine. Compare it with the editor on the same test cases.

### Settings page (`type: menu`)

`rows`: at most 30, `label` at most 32 characters (lines with a value show 22). `type`: `heading`, `switch`, `select`, `number`, `ip`, `action`, `info`. `key` comes from a fixed catalog; unknown keys are dropped.

| `key` | Meaning |
|---|---|
| `obd.show` | show OBD pages |
| `plug.addr_mode`, `plug.ip` | search for the adapter address or enter it manually |
| `plug.search`, `plug.delay`, `plug.interval`, `plug.duration` | when and how long to search |
| `plug.status`, `plug.detail`, `plug.address`, `plug.last` | display |
| `plug.reconnect`, `plug.disconnect` | actions |
| `diag.read`, `diag.state` | read faults, state (not yet fully wired up, see `faults`) |
| `peak.g_up`, `peak.g_down`, `peak.g_left`, `peak.g_right`, `peak.boost`, `peak.gearoil` | remembered peak values |
| `peak.reset`, `settings.reset` | reset (press twice) |

Operation: turning selects, pressing toggles or opens, Back discards. The list could be seen in the car **[car]**; the revised appearance (without headings, sliding frame, check marks on the right) is **[desktop-tested only]**.

## The generator (`layout.json` -> `layout.dat`)

Neither the generator nor the editor nor the reader for `layout.dat` is in this package; you build them according to this description.

Rules that have proven themselves **[desktop-tested only]**:

- Wrong `format` or `version`, no valid JSON, no page: abort, no jar.
- Unknown page or element types and unknown keys: omit them and **warn**.
- Limit every number (including `NaN` and infinity), shorten every text, remove control characters.
- Limits for total size and images (in the reference: JSON up to 2 MB, images together up to 1.5 MB of image memory).
- Write binary with a fixed header (Java reads with `DataInputStream`, i.e. big endian).

The jar checks everything once more when reading and shows its built-in pages on any error.

## The editor

Reference: a single HTML file plus a small helper program on your own computer (Python standard library only). **[desktop-tested only]**

- Stage 1024 x 480 with glass plate; drag widgets, resize, snap, undo.
- Value list to drag from, with a marker "my car delivers this / does not deliver this".
- Simulation ("test drive") and two modes: design, and operate as in the car (turn, press, Back).
- Warnings directly from the generator, so that editor and build do not diverge.
- Saves by itself, keeps the last 20 versions, writes atomically.
- The "Build jar" and "Write to SD" buttons call **fixed** commands; nothing from the request ends up in a command line.

Security: bind the helper program only to `127.0.0.1`, check `Host` and `Origin`, serve only a fixed list of files.

A ready-made instruction to your AI could be: "Following `docs/09`, build me an editor as a single HTML file with a small local helper program that reads and writes exactly this format."

## Original graphics: only from **your** unit

This project contains **no** graphics, fonts or images from Audi, and you must not add any. It also works without them: an editor can draw simplified shapes in a free font, and the car uses its own templates for rings, bars and lists. Without your own images, the G disc appears as rings made of text dots **[desktop-tested only]**, appearance in the car unchecked.

If you want it true to the original, get the files privately from your own device:

| What | Where on the unit |
|---|---|
| Fonts (TTF) | `/mnt/app/eso/hmi/fonts/` |
| Images by number (PNG) | `/mnt/app/eso/hmi/lsd/images/<Skin>/` |
| Scenes with embedded images (`.kzb`) | `/mnt/app/eso/hmi/lsd/kzbs/<Skin>/` |

- Copy to an SD card via Toolbox backup or Telnet. Read only, change nothing on the device. **[assumption]** for your route.
- PNGs are stored unpacked in `.kzb` files. A script of your own finds them by the PNG signature:

```python
# python3 -I png_suchen.py <file.kzb> <empty-target-folder>
import sys
from pathlib import Path
data = Path(sys.argv[1]).read_bytes()
out = Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True)
start, n = data.find(b"\x89PNG\r\n\x1a\n"), 0
while start >= 0:
    end = data.find(b"IEND\xaeB`\x82", start)
    if end < 0:
        break
    (out / f"{n:03d}.png").write_bytes(data[start:end + 8])
    n += 1
    start = data.find(b"\x89PNG\r\n\x1a\n", end)
print(n, "images")
```

Rules for this:

- Put folders with such files into `.gitignore`. Never upload them, never pass them on, not even as a screenshot of the editor.
- An editor that embeds these graphics in its HTML file is also private.
- A jar that contains your own images taken from them (G disc, `image`, `style: "tacho"`) is **only for your card**. The generator should warn about this.
- A `layout.json` with an embedded image (`data:image/...`) is also private. Remove it before sharing.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# 09 - Layout-Datei und Seiten-Editor

Kennzeichen: **[Auto]** im Auto erprobt, **[Rechner]** nur am Rechner geprüft, **[Vermutung]** nicht geprüft.

"Vorbild" heißt die Jar, aus der diese Anleitung entstanden ist. Eigene Seiten liefen damit im Auto, der letzte Stand nie. Nicht jede Funktion unten wurde dort einzeln bestätigt.

## Die Idee

```
Browser-Editor  ->  layout.json  ->  Erzeuger (Python)  ->  layout.dat  ->  im Jar  ->  MMI zeichnet
```

- Du gestaltest die Seiten im Browser auf einer Bühne in Schirmgröße (1024 x 480), ziehst Widgets und Werte hinein und probierst sie mit simulierten Werten aus.
- Der Erzeuger prüft die Datei, schreibt Warnungen ("im Auto anders") und macht daraus eine kompakte Binärdatei.
- Im Jar stecken **nur Daten**: Zahlen und längenbegrenzte Texte. Nichts davon wird ausgeführt.

Ein Beispiel liegt in [`../beispiel/layout.json`](../beispiel/layout.json). Dieses Kapitel beschreibt Editor und Erzeuger, damit du sie (mit einer KI) nachbauen kannst.

## Format (`performance-layout`, Version 1)

UTF-8, JSON.

```json
{
  "format": "performance-layout",
  "version": 1,
  "title": "Performance",
  "background": "original",
  "pages": [
    { "title": "Motor", "type": "values", "mode": "free", "items": [], "elements": [
      { "type": "ring", "x": 95, "y": 101, "w": 209, "h": 266, "scale": 1,
        "value": "pedal", "label": "Gaspedal", "min": 0, "max": 100, "unit": "%" },
      { "type": "row", "x": 152, "y": 347, "w": 720, "h": 32,
        "value": "obd:221ABE", "label": "Ruß gemessen", "unit": "g" }
    ] }
  ]
}
```

### Kopf und Seiten

| Feld | Bedeutung | Grenze |
|---|---|---|
| `title` | Überschrift oben | 30 Zeichen |
| `background` | nur `original` geht im Auto | |
| `pages` | Seiten in Reihenfolge | 10 |
| `pages[].title` | Seitenname | 24 Zeichen |
| `pages[].type` | `values`, `list`, `menu` (Einstellungen), `alldsi` (alle DSI-Werte), `faults` (Fehlerspeicher, nur lesen) | |
| `pages[].mode` | `free`: nur `elements` zählen. `auto`: nur `items`, das Auto ordnet selbst an | |
| `items` | Werteliste im Modus `auto` | 60 |
| `elements` | frei platzierte Widgets | 30 |

Koordinaten sind Schirmpunkte. Bleib in der Glasplatte: x 59 bis 1005, y 77 bis 405.

`faults`: Das Verdrahten von Seite und Auslesen ist nicht fertig. Dein Jar muss die Fehler selbst über den Stecker lesen. **[Vermutung]**, so nicht gebaut.

### Elemente

Gemeinsam: `type`, `x`, `y`, `w`, `h`, meist `value`, `label`, `min`, `max`, `unit` (8 Zeichen). `min` = `max` heißt: keine Skala.

| `type` | Darstellung im MMI | Stand |
|---|---|---|
| `row` | Name links, Wert rechts | lief im Auto **[Auto]** |
| `heading` | Überschrift | lief im Auto **[Auto]** |
| `ring` | rundes Instrument aus MMI-Vorlage. `scale` 0,5 bis 1,5; `under` (Wert auch darunter); `ly`, `vy` (Name/Wert verschieben); `inner` (Text im Ring); `caption: "above"`; `style: "tacho"` | **[Auto]** bei 2 Ringen und `scale` 1.15; andere Größen und 3 bis 4 Ringe nicht einzeln bestätigt; höchstens 4 |
| `boost` | Ladedruck-Balken MIN - BOOST - MAX, Größe fest | im Auto gezeigt, saß zu hoch und blieb leer **[Auto]**; Korrektur **[Rechner]**; höchstens 2 |
| `gmeter` | G-Kraft-Scheibe mit Punkt und Höchstwerten. Quadratisch. `style: "plain"`, `full`, `showMax`, `title`, `ty` | im Auto verwendet **[Auto]**; spätere Korrekturen am Aussehen **[Rechner]**; höchstens 1 |
| `value` | Name oben, Wert darunter | **[Rechner]** als freies Element |
| `bar` | wie `value` mit Balken | **[Rechner]**; höchstens 20; Breite 340 bis 910 empfohlen |
| `text` | nur der Wert | **[Rechner]** |
| `list` | mehrere Zeilen aus `items` | **[Rechner]**; 12 Zeilen |
| `line` | dünner Balken als Linie | **[Rechner]** |
| `oil` | Temperatur-Instrument, Größe und Skala (45 bis 165 °C) fest | **[Rechner]**; höchstens 2 |
| `image` | eigenes stehendes PNG, immer hinter allem | **[Rechner]**; 6 verschiedene Bilder, Kante 480 |

Freie Seiten blättern nicht.

### Werte (`value`)

| Form | Beispiel | Bedeutung |
|---|---|---|
| schneller Kanal | `speed`, `rpm`, `gear`, `boost`, `gearoil`, `pedal`, `brake`, `wheel`, `torque`, `power`, `voltage`, `acc_lon`, `acc_lat` | vom Jar direkt gelesen |
| DSI-Name | `kombi.oil_km`, `car.adblue_km` | Name, den **dein** Jar vergibt (siehe DSI-Kapitel) |
| OBD-Abfrage | `obd:221ABE` | UDS-Anfrage ans Motorsteuergerät; Umrechnung steht in Jar/Erzeuger (siehe OBD-Kapitel) |
| Stecker | `obd.battery_v` | Spannung am OBD-Stecker |

Ehrlich: Leistung (`power`), Drehmoment (`torque`) und Bordspannung (`voltage`) lieferte das Testauto dem MMI nicht. **[Auto]** Bremsdruck (`brake`) kann 0 bleiben; im Auto prüfen. Vorzeichen von `acc_lon`/`acc_lat` nicht sicher belegt. **[Vermutung]**

#### Schnelle Kanäle und DSI-Namen

Woher die schnellen Kanäle kommen, steht in [`LiveValues.java`](../vorlage/java/org/mib2q/performance/LiveValues.java). Die DSI-Namen im Beispiel stehen für diese Werte (Felder siehe [04-dsi-werte.md](04-dsi-werte.md)):

| Name | Dienst, Attribut | Feld |
|---|---|---|
| `kombi.oil_km` / `kombi.oil_days` | `DSICarKombi` 3 | `SIAOilInspection.distance` / `.time` |
| `kombi.service_km` / `kombi.service_days` | `DSICarKombi` 2 | `SIAServiceData.distance` / `.time` |
| `kombi.daily_km` | `DSICarKombi` 109 | `updateSIADailyAverageMileage` |
| `car.oil_level` | `DSICarVehicleStates` 2 | `OilLevelData.level` |
| `car.adblue_km` / `car.adblue_level` | `DSICarVehicleStates` 18 | `DynamicVehicleInfoSCR.range` / `.level` |

Werte, die das Kombiinstrument ohnehin zeigt (Tempo, Drehzahl, Kühlwasser, Tank), lohnen sich nicht.

### Umrechnen: `part`, `formula`, `map`

Reihenfolge: Wert -> `part` -> `formula` -> `map` -> Zahl formatieren, `unit` anhängen. Fehlt etwas oder gibt es einen Fehler, zeigt das Feld `--`. **[Rechner]**

- `part` (80): ein Teil eines zusammengesetzten Werts, z. B. `speed.speedValue`.
- `formula` (200): kleine Formelsprache. Nur die Variable `value`; `+ - * /`, Vergleiche, `and or not`, `a if b else c`; Filter `int`, `float`, `abs`, `round`, `round(0..6)`, `replace('alt','neu')`. Filter binden stärker als Rechnen: `(value / 10)|round(1)`.
- `map` (200): `0=aus;1=an;*=sonst`.

Schreibe dafür einen eigenen kleinen Auswerter in Java (Klammertiefe begrenzen), keine Skript-Engine. Vergleiche ihn mit dem Editor an denselben Testfällen.

### Einstellungsseite (`type: menu`)

`rows`: höchstens 30, `label` höchstens 32 Zeichen (Zeilen mit Wert zeigen 22). `type`: `heading`, `switch`, `select`, `number`, `ip`, `action`, `info`. `key` stammt aus einem festen Katalog; unbekannte Schlüssel fallen weg.

| `key` | Bedeutung |
|---|---|
| `obd.show` | OBD-Seiten zeigen |
| `plug.addr_mode`, `plug.ip` | Adresse des Steckers suchen oder von Hand |
| `plug.search`, `plug.delay`, `plug.interval`, `plug.duration` | wann und wie lange suchen |
| `plug.status`, `plug.detail`, `plug.address`, `plug.last` | Anzeige |
| `plug.reconnect`, `plug.disconnect` | Aktionen |
| `diag.read`, `diag.state` | Fehler lesen, Stand (noch nicht fertig verdrahtet, siehe `faults`) |
| `peak.g_up`, `peak.g_down`, `peak.g_left`, `peak.g_right`, `peak.boost`, `peak.gearoil` | gemerkte Höchstwerte |
| `peak.reset`, `settings.reset` | Zurücksetzen (zweimal drücken) |

Bedienung: Drehen wählt, Drücken schaltet oder öffnet, Zurück verwirft. Die Liste war im Auto zu sehen **[Auto]**; das überarbeitete Aussehen (ohne Überschriften, gleitender Rahmen, Haken rechts) ist **[Rechner]**.

## Der Erzeuger (`layout.json` -> `layout.dat`)

Weder Erzeuger noch Editor noch der Leser für `layout.dat` liegen in diesem Paket; du baust sie nach dieser Beschreibung.

Regeln, die sich bewährt haben **[Rechner]**:

- Falsches `format` oder `version`, kein gültiges JSON, keine Seite: Abbruch, kein Jar.
- Unbekannte Seiten- oder Elementtypen und unbekannte Schlüssel: weglassen und **warnen**.
- Jede Zahl begrenzen (auch `NaN` und Unendlich), jeden Text kürzen, Steuerzeichen entfernen.
- Grenzen für Gesamtgröße und Bilder (im Vorbild: JSON bis 2 MB, Bilder zusammen bis 1,5 MB Bildspeicher).
- Binär mit festem Kopf schreiben (Java liest mit `DataInputStream`, also Big Endian).

Das Jar prüft beim Lesen alles noch einmal und zeigt bei jedem Fehler seine eingebauten Seiten.

## Der Editor

Vorbild: eine einzige HTML-Datei plus ein kleines Hilfsprogramm auf dem eigenen Rechner (nur Python-Standardbibliothek). **[Rechner]**

- Bühne 1024 x 480 mit Glasplatte; Widgets ziehen, Größe ändern, einrasten, rückgängig.
- Werteliste zum Hineinziehen, mit Markierung "liefert mein Auto / liefert nicht".
- Simulation ("Probefahrt") und zwei Modi: Gestalten, Bedienen wie im Auto (Drehen, Drücken, Zurück).
- Warnungen direkt aus dem Erzeuger, damit Editor und Bau nicht auseinanderlaufen.
- Speichern von selbst, die letzten 20 Stände aufheben, atomar schreiben.
- Knöpfe "Jar bauen" und "Auf SD schreiben" rufen **feste** Befehle auf; nichts aus der Anfrage landet in einer Befehlszeile.

Sicherheit: Das Hilfsprogramm nur an `127.0.0.1` binden, `Host` und `Origin` prüfen, nur eine feste Dateiliste ausliefern.

Ein fertiges Auftragswort an deine KI könnte lauten: "Baue mir nach `docs/09` einen Editor als eine HTML-Datei mit kleinem lokalen Hilfsprogramm, der genau dieses Format liest und schreibt."

## Originalgrafiken: nur aus **deiner** Einheit

Dieses Projekt enthält **keine** Grafiken, Schriften oder Bilder von Audi, und du darfst keine hinzufügen. Es geht auch ohne sie: Ein Editor kann vereinfachte Formen in einer freien Schrift zeichnen, und das Auto benutzt für Ringe, Balken und Listen seine eigenen Vorlagen. Die G-Scheibe erscheint ohne eigene Bilder als Ringe aus Textpunkten **[Rechner]**, Aussehen im Auto ungeprüft.

Wer es originalgetreu will, holt die Dateien privat vom eigenen Gerät:

| Was | Wo auf der Einheit |
|---|---|
| Schriften (TTF) | `/mnt/app/eso/hmi/fonts/` |
| Bilder nach Nummer (PNG) | `/mnt/app/eso/hmi/lsd/images/<Skin>/` |
| Szenen mit eingebetteten Bildern (`.kzb`) | `/mnt/app/eso/hmi/lsd/kzbs/<Skin>/` |

- Kopieren auf eine SD-Karte per Toolbox-Sicherung oder Telnet. Nur lesen, auf dem Gerät nichts ändern. **[Vermutung]** für deinen Weg.
- In `.kzb`-Dateien liegen PNGs unverpackt. Ein eigenes Skript findet sie an der PNG-Signatur:

```python
# python3 -I png_suchen.py <datei.kzb> <leerer-zielordner>
import sys
from pathlib import Path
data = Path(sys.argv[1]).read_bytes()
out = Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True)
start, n = data.find(b"\x89PNG\r\n\x1a\n"), 0
while start >= 0:
    end = data.find(b"IEND\xaeB`\x82", start)
    if end < 0:
        break
    (out / f"{n:03d}.png").write_bytes(data[start:end + 8])
    n += 1
    start = data.find(b"\x89PNG\r\n\x1a\n", end)
print(n, "Bilder")
```

Regeln dafür:

- Ordner mit solchen Dateien in `.gitignore`. Nie hochladen, nie weitergeben, auch nicht als Bildschirmfoto des Editors.
- Ein Editor, der diese Grafiken in seine HTML-Datei einbettet, ist ebenfalls privat.
- Ein Jar, das eigene Bilder daraus enthält (G-Scheibe, `image`, `style: "tacho"`), ist **nur für deine Karte**. Der Erzeuger sollte davor warnen.
- Eine `layout.json` mit eingebettetem Bild (`data:image/...`) ist auch privat. Vor dem Teilen entfernen.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
