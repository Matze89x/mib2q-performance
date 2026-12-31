**English** · [Deutsche Fassung weiter unten](#deutsch)

# 10 – What is new (31 December 2026)

What has been learned since the other documents were written. Where they disagree, this file is the newer one.

Test unit: only MHI2Q_ER_AUG22_P5092 (MU1329), Audi A4 B9 2.0 TDI. The reference jar has now **run in the car in its current form**, with the exceptions marked below.

Markers: **[car]** seen in the car · **[desktop]** built and tested on a computer only · **[open]** not solved.

Classes named `Fs...` that are not in `vorlage/` belong to the reference jar and are not included.

## 1. The pages as they are now

| Page | What it shows | Source |
|---|---|---|
| Driving dynamics | brake pressure and accelerator as round gauges, G-meter with four maximum values, transmission oil temperature bar, steering angle bar | DSI **[car]** |
| Fluids | oil level and AdBlue as Audi's own segment bars, oil change (distance / days), AdBlue range | DSI **[car]** |
| Particle filter | calculated soot (of 50 g) and oil ash (of 80 g) as bars, a filter drawing, temperature before and after, differential pressure | adapter **[car]** |
| Regeneration | measured soot, distance / hours / fuel since the last regeneration, aborted attempts | adapter **[car]** |
| Fault memory | codes per control unit as tiles, the selected tile opens up | adapter **[car]** |
| Settings | sub pages: general, adapter, fault codes, maximum values | MMI menu list **[car]** |

Pages that need the adapter are hidden when "show OBD" is switched off in the settings (this only hides them, the adapter stays connected).

**Do not show what the instrument cluster already shows** (speed, engine speed, gear), and remove values your car does not deliver. Charge pressure, power and torque never arrived in a usable form on the test car and were removed. **[car]**

## 2. Audi images: ask only when the module is there

Image numbers from 100000 upwards belong to a module of the MMI (number / 100000, for example 6 = vehicle). Shortly after a restart the module is not registered yet. If you ask for an image then, the MMI returns an **empty replacement and caches it under that number for the whole system until the next restart**. Symptom: no icons in the drawer, no bar frames. **[car]**

```java
/* true = the image with this number may be requested now (call in the MMI thread) */
static boolean ready(int id) {
    if (id < 100000) {
        return true;                                   /* system images are always there */
    }
    HMIService service = AbstractWidget.framework.getHMIService();
    return service == null || service.getHMIBundle(id) != null;
}
```

Keep a widget without its image invisible, ask again later and redraw. With this the images were present in the car. **[car]**

## 3. Settings with the menu list of the MMI

Rebuilt lists never looked quite right. Use the original: a `MenuController` with glass plate, focus cursor and scroll bar as children, and one `MenuItemController` per row, composed like the menus in the vehicle settings (`CarScreenBag1`, `SettingsScreenBag1`). The MMI then does turning, the sliding frame and scrolling itself; you only deliver texts, tick state and value. **[car]**

- Page header: use `TitleBarWidget` with a parent name, the back arrow and the page name. **[car]**
- A choice opens as a drop-down field (`ComboBoxController` without a model). **[desktop]**, tested against the firmware classes, look and animation in the car not confirmed.
- **Decorative wheel on the right** (image 464): reserve the space with `setContentRightOffset(245)` and add the icon **after** the menu. Added before it, the glass plate of the list covers it completely. **[car]** (the mistake), **[desktop]** (the fix).

## 4. Input pitfalls

- Pressing an entry in the left drawer closes it, and **the same key press then reaches your page**. Check `e.isConsumed()` first, otherwise the press triggers whatever sits on the new page. **[car]**
- `requestDrawerClose` alone takes effect only at the next screen change or after several seconds. Try `requestDrawerState(main)` first. **[desktop]**
- When there is nothing left to scroll, the rotary knob can move on to the next page (not on the settings pages). Built, not expressly confirmed.

## 5. Segment bars like Audi

Subclass `OilLevelController` with `OilLevelRendererHigh` and set the number of lit segments yourself instead of through a model. The images are those of the original pages (600075–600077 and 600084–600086, loaded from your own unit, see section 2). **[car]**

## 6. Values: corrections to document 04

| Value | What is true on the test car |
|---|---|
| `lateralAcceleration` | already in **g** (steps of 0.16 / 9.81) **[car]** |
| `longitudinalAcceleration` | m/s², g = value / 9.81 **[car]** |
| `wheelAngle` | positive = steering to the **left** **[car]** |
| DPF differential pressure `22162F` (engine unit, 7E0) | two bytes, signed **[assumption]**, 1 step = 1 hPa; about 20 hPa idling, about 180 hPa while driving **[car]** |

The signs of the G-meter dot are still kept as two constants. Check them on your own car.

## 7. What the reference jar dropped

- The **self-lock** (`FsLock`, still in `vorlage/` as an option) and the **"car menu open" signal**. With the signal and the lock in place, the MMI took longer to switch off. Whether removing them fully solves this has **not been confirmed**. **[open]**
- Without the self-lock, the start counter and the SD card way back are what protect you. Read [03](03-sicherheit-rueckweg.md) before the first installation.

## 8. Which values are on which page

`CVS` = `org.dsi.ifc.carvehiclestates.DSICarVehicleStates`, `Kombi` = `org.dsi.ifc.carkombi.DSICarKombi`. The number is the attribute.

| Page | On the screen | Source |
|---|---|---|
| Driving dynamics | brake pressure (0 to 100) | CVS 14 `brakePressure` |
| | accelerator (0 to 100 %) | CVS 14 `acceleratorPosition` (`& 0xff`) |
| | G-meter and maximum values | CVS 14 `longitudinalAcceleration`, `lateralAcceleration` |
| | steering angle bar (-180 to 180) | CVS 14 `wheelAngle` |
| | transmission oil temperature bar (45 to 165 °C) | CVS 15 `gearboxOilTemperature` (-58 = no value) |
| Fluids | oil level bar, min to max | CVS 2 `OilLevelData.level` and `.warnings` |
| | AdBlue bar and range | CVS 18 `DynamicVehicleInfoSCR.level` (%), `.range` (km if `rangeUnit` is 0) |
| | oil change in ... km / days | Kombi 3 `SIAOilInspection` (status 2 = value, 3 = overdue) |
| Particle filter | calculated soot, oil ash | adapter `222609`, `221ABD` |
| | temperature before / after | adapter `2211B2`, `2210F9` |
| | differential pressure | adapter `22162F` |
| Regeneration | measured soot, distance, hours, fuel, aborted | adapter `221ABE`, `221ABA`, `221AC3`, `221AC1`, `221AC9` |

Conversions for the adapter values are in [document 05](05-obd-stecker.md); for `22162F` see section 6.

Oil level bars as the original calculates them: warnings 4 to 7 give level + 1 segments (level 8 = all 10), warning 1 = empty, warning 2 = full, anything else = no bar (rule as in the firmware; the bar itself seen in the car **[car]**).

## 9. How to build the pieces

All widgets are the MMI's own. Build them once, then only change text, value, position and visibility, always in the MMI thread. The snippets are shortened; catch `Throwable` around them.

**Decorative wheel** (the fix is **[desktop]**)

```java
/* after the menu has been added to the same container, so that the wheel lies on top */
IconController wheel = new IconController();
wheel.setRenderer(new IconRendererHigh(wheel));
wheel.setBitmaps(new int[] { 464 });                  // image of your own unit, nothing to ship
wheel.setColorIndices(new int[] { 4, 4, 4, 4, 4, 4 }); // 4 = grey
wheel.setProcessStateChange(2);
wheel.setBounds(744, 69, 190, 190);                   // same place as on the Audi settings pages
body.add(wheel);
```

**Settings list** **[car]**

```java
MenuController menu = new MenuController();
menu.setRenderer(new MenuRendererHigh(menu));
MenuLayout l = menu.getLayout();
l.setBackgroundInsetsVert(7);
l.setContentLeftOffset(12);
l.setContentRightOffset(245);                         // room for the wheel, 25 without it
l.setContentRightOffsetSmallStage(25);
l.setItemsGap(9);
l.setOptionsIconAdditionalRightInsets(26);
l.setScrollbarLayoutMode(1);
l.setScrollbarOffset(-13);
menu.setBounds(59, 77, 946, 280);
menu.setColorIndices(new int[] { 1, 0, 4, 0, 2, 3 });
menu.add(glassPlate, MenuController.ROLE_BACKGROUND);     // GlassplateController, bounds 0,0,100,100
menu.add(scrollBar, MenuController.ROLE_SCROLLBAR);       // ScrollbarController, bounds 933,8,5,264
menu.add(focusFrame, MenuController.ROLE_CURSOR_FOCUS);   // FocusCursorController, colors 1,2,4,0
for (int i = 0; i < rows.length; i++) {
    rows[i].setWidgetID(i);
    menu.add(rows[i]);
}

/* one row */
class Row extends MenuItemController {
    Row(int type) {                                   // 2 = action, 8 = tick box, 256 = radio button
        setRenderer(new CompositeRendererHigh(this));
        setType(type);
        setGlassplateInsetsBottom(6);
        setGlassplateInsetsTop(7);
    }
    protected void autoSetup() {
        super.autoSetup();                            // the MMI builds label, tick box, ... as children
        // now find the LabelController in getChildren() and set your text
    }
}
```

**Page header** **[car]**: a `TitleBarWidget` with `TitleBarRendererHigh`, `setBitmaps(new int[] { 58 })` (back arrow), bounds 187, 28, 650, 20, colors 1, 8, 4, 0; add the parent name with `addBreadcrumb(label)` and the page name with `addTitle(label)`.

**Segment bar** **[car]**

```java
class Tank extends OilLevelController {
    private int lit;                                  // -1 = no value
    Tank() {
        setRenderer(new OilLevelRendererHigh(this));
        setColorIndices(new int[] { 0, 0, 0, 0, 0, 0 });
        setBitmaps(new int[] { 600075, 600077, 600076 });  // frame, segment, end segment (see section 2)
        setMaxBars(10);
        setMaxLevel(10);
        setBarOffset(12, 4);
    }
    void show(int bars) { lit = bars; }
    public int getBarCount() { return lit; }
}
```

Round gauges, temperature bar and boost display come from the sport display, see [document 07, section 3](07-seiten-und-versuche.md). The page drawer on the left is in section 2 there.

---

# Deutsch

# 10 – Was neu ist (31. Dezember 2026)

Was dazugekommen ist, seit die anderen Dokumente geschrieben wurden. Wo sie sich widersprechen, ist diese Datei die neuere.

Testgerät: nur MHI2Q_ER_AUG22_P5092 (MU1329), Audi A4 B9 2.0 TDI. Das Vorbild **ist in seiner jetzigen Form im Auto gelaufen**, mit den unten gekennzeichneten Ausnahmen.

Kennzeichnung: **[Auto]** im Auto gesehen · **[Rechner]** nur am Rechner gebaut und geprüft · **[offen]** nicht gelöst.

Klassen mit `Fs...`, die nicht in `vorlage/` liegen, gehören zum Vorbild und liegen nicht bei.

## 1. Die Seiten im jetzigen Stand

| Seite | Was sie zeigt | Quelle |
|---|---|---|
| Fahrdynamik | Bremsdruck und Gaspedal als Rundinstrumente, G-Meter mit vier Höchstwerten, Balken Getriebeöltemperatur, Balken Lenkwinkel | DSI **[Auto]** |
| Füllstände | Ölstand und AdBlue als Audis eigene Segmentbalken, Ölwechsel (Strecke / Tage), AdBlue-Reichweite | DSI **[Auto]** |
| Partikelfilter | berechneter Ruß (von 50 g) und Ölasche (von 80 g) als Balken, Filterzeichnung, Temperatur davor und danach, Differenzdruck | Stecker **[Auto]** |
| Regeneration | gemessener Ruß, Strecke / Stunden / Diesel seit der letzten Regeneration, abgebrochene Versuche | Stecker **[Auto]** |
| Fehlerspeicher | Codes je Steuergerät als Kacheln, die markierte klappt auf | Stecker **[Auto]** |
| Einstellungen | Unterseiten: Allgemein, Stecker, Fehlercodes, Höchstwerte | Menüliste des MMI **[Auto]** |

Seiten, die den Stecker brauchen, sind ausgeblendet, wenn "OBD anzeigen" in den Einstellungen aus ist (nur ausgeblendet, der Stecker bleibt verbunden).

**Nicht zeigen, was der Tacho schon zeigt** (Tempo, Drehzahl, Gang), und Werte entfernen, die dein Auto nicht liefert. Ladedruck, Leistung und Drehmoment kamen auf dem Testauto nie brauchbar an und wurden entfernt. **[Auto]**

## 2. Audi-Bilder erst anfragen, wenn das Modul da ist

Bildnummern ab 100000 gehören einem Modul des MMI (Nummer / 100000, zum Beispiel 6 = Fahrzeug). Kurz nach dem Neustart ist das Modul noch nicht angemeldet. Fragst du dann nach einem Bild, liefert das MMI ein **leeres Ersatzbild und merkt es sich unter dieser Nummer für das ganze System bis zum nächsten Neustart**. Zeichen: keine Symbole in der Schublade, keine Balkenrahmen. **[Auto]**

```java
/* true = das Bild zu dieser Nummer darf jetzt angefragt werden (im Faden des MMI aufrufen) */
static boolean ready(int id) {
    if (id < 100000) {
        return true;                                   /* Systembilder sind immer da */
    }
    HMIService service = AbstractWidget.framework.getHMIService();
    return service == null || service.getHMIBundle(id) != null;
}
```

Ein Baustein ohne sein Bild bleibt unsichtbar, später neu fragen und neu zeichnen. Damit waren die Bilder im Auto da. **[Auto]**

## 3. Einstellungen mit der Menüliste des MMI

Nachgebaute Listen sahen nie ganz richtig aus. Nimm das Original: ein `MenuController` mit Glasplatte, Fokusrahmen und Rollbalken als Kindern und je Zeile ein `MenuItemController`, zusammengesetzt wie die Menüs der Fahrzeugeinstellungen (`CarScreenBag1`, `SettingsScreenBag1`). Drehen, gleitender Rahmen und Rollen macht dann das MMI selbst; du lieferst nur Texte, Haken und Wert. **[Auto]**

- Kopfzeile: `TitleBarWidget` mit übergeordneter Seite, Zurück-Pfeil und Seitenname. **[Auto]**
- Eine Auswahl öffnet sich als Aufklappfeld (`ComboBoxController` ohne Modell). **[Rechner]**, gegen die Firmware-Klassen geprüft, Aussehen und Animation im Auto nicht bestätigt.
- **Zierrad rechts** (Bild 464): Platz mit `setContentRightOffset(245)` freihalten und das Bild **nach** dem Menü einhängen. Davor eingehängt verdeckt es die Glasplatte der Liste vollständig. **[Auto]** (der Fehler), **[Rechner]** (die Korrektur).

## 4. Fallen bei der Bedienung

- Ein Druck auf einen Eintrag der linken Schublade schließt sie, und **derselbe Tastendruck erreicht danach deine Seite**. Zuerst `e.isConsumed()` prüfen, sonst löst der Druck aus, was auf der neuen Seite liegt. **[Auto]**
- `requestDrawerClose` allein wirkt erst beim nächsten Bildschirmwechsel oder nach einigen Sekunden. Zuerst `requestDrawerState(main)` versuchen. **[Rechner]**
- Gibt es nichts mehr zu rollen, kann das Drehrad zur nächsten Seite blättern (nicht in den Einstellungen). Gebaut, nicht ausdrücklich bestätigt.

## 5. Segmentbalken wie bei Audi

`OilLevelController` mit `OilLevelRendererHigh` ableiten und die Zahl der leuchtenden Segmente selbst setzen statt über ein Modell. Die Bilder sind die der Originalseiten (600075–600077 und 600084–600086, sie kommen vom eigenen Gerät, siehe Abschnitt 2). **[Auto]**

## 6. Werte: Korrekturen zu Dokument 04

| Wert | So ist es auf dem Testauto |
|---|---|
| `lateralAcceleration` | kommt schon in **g** (Schritte von 0,16 / 9,81) **[Auto]** |
| `longitudinalAcceleration` | m/s², g = Wert / 9,81 **[Auto]** |
| `wheelAngle` | positiv = Lenkrad nach **links** **[Auto]** |
| DPF-Differenzdruck `22162F` (Motorsteuergerät, 7E0) | zwei Bytes, mit Vorzeichen **[Vermutung]**, 1 Schritt = 1 hPa; im Leerlauf etwa 20 hPa, beim Fahren etwa 180 hPa **[Auto]** |

Die Vorzeichen des G-Punkts bleiben als zwei Konstanten im Quelltext. Am eigenen Auto prüfen.

## 7. Was das Vorbild gestrichen hat

- Die **Selbstsperre** (`FsLock`, in `vorlage/` noch als Möglichkeit enthalten) und das Signal **"Car-Menü offen"**. Mit Signal und Sperre schaltete sich das MMI erst später ab. Ob das Entfernen das ganz behebt, ist **nicht bestätigt**. **[offen]**
- Ohne Selbstsperre schützen dich der Startzähler und der Rückweg über die SD-Karte. Vor der ersten Installation [03](03-sicherheit-rueckweg.md) lesen.

## 8. Welche Werte auf welcher Seite stehen

`CVS` = `org.dsi.ifc.carvehiclestates.DSICarVehicleStates`, `Kombi` = `org.dsi.ifc.carkombi.DSICarKombi`. Die Zahl ist das Attribut.

| Seite | Auf dem Bildschirm | Quelle |
|---|---|---|
| Fahrdynamik | Bremsdruck (0 bis 100) | CVS 14 `brakePressure` |
| | Gaspedal (0 bis 100 %) | CVS 14 `acceleratorPosition` (`& 0xff`) |
| | G-Meter und Höchstwerte | CVS 14 `longitudinalAcceleration`, `lateralAcceleration` |
| | Balken Lenkwinkel (-180 bis 180) | CVS 14 `wheelAngle` |
| | Balken Getriebeöltemperatur (45 bis 165 °C) | CVS 15 `gearboxOilTemperature` (-58 = kein Wert) |
| Füllstände | Balken Ölstand, min bis max | CVS 2 `OilLevelData.level` und `.warnings` |
| | Balken AdBlue und Reichweite | CVS 18 `DynamicVehicleInfoSCR.level` (%), `.range` (km, wenn `rangeUnit` 0 ist) |
| | Ölwechsel in ... km / Tagen | Kombi 3 `SIAOilInspection` (Status 2 = Wert, 3 = überfällig) |
| Partikelfilter | berechneter Ruß, Ölasche | Stecker `222609`, `221ABD` |
| | Temperatur davor / danach | Stecker `2211B2`, `2210F9` |
| | Differenzdruck | Stecker `22162F` |
| Regeneration | gemessener Ruß, Strecke, Stunden, Diesel, abgebrochen | Stecker `221ABE`, `221ABA`, `221AC3`, `221AC1`, `221AC9` |

Die Umrechnungen der Stecker-Werte stehen in [Dokument 05](05-obd-stecker.md); zu `22162F` siehe Abschnitt 6.

Balken des Ölstands, wie das Original rechnet: Meldung 4 bis 7 ergibt Stufe + 1 Segmente (Stufe 8 = alle 10), Meldung 1 = leer, Meldung 2 = voll, alles andere = kein Balken (Regel wie in der Firmware; der Balken selbst im Auto gesehen **[Auto]**).

## 9. So baut man die Teile

Alle Bausteine sind die des MMI. Einmal bauen, danach nur Text, Wert, Lage und Sichtbarkeit ändern, immer im Faden des MMI. Die Ausschnitte sind gekürzt; mit `catch Throwable` absichern.

**Zierrad** (die Korrektur ist **[Rechner]**)

```java
/* nach dem Menue in denselben Behaelter haengen, damit das Rad oben liegt */
IconController wheel = new IconController();
wheel.setRenderer(new IconRendererHigh(wheel));
wheel.setBitmaps(new int[] { 464 });                  // Bild des eigenen Geraets, nichts mitliefern
wheel.setColorIndices(new int[] { 4, 4, 4, 4, 4, 4 }); // 4 = grau
wheel.setProcessStateChange(2);
wheel.setBounds(744, 69, 190, 190);                   // Stelle wie auf den Audi-Einstellungsseiten
body.add(wheel);
```

**Einstellungsliste** **[Auto]**

```java
MenuController menu = new MenuController();
menu.setRenderer(new MenuRendererHigh(menu));
MenuLayout l = menu.getLayout();
l.setBackgroundInsetsVert(7);
l.setContentLeftOffset(12);
l.setContentRightOffset(245);                         // Platz fuer das Rad, ohne 25
l.setContentRightOffsetSmallStage(25);
l.setItemsGap(9);
l.setOptionsIconAdditionalRightInsets(26);
l.setScrollbarLayoutMode(1);
l.setScrollbarOffset(-13);
menu.setBounds(59, 77, 946, 280);
menu.setColorIndices(new int[] { 1, 0, 4, 0, 2, 3 });
menu.add(glassPlate, MenuController.ROLE_BACKGROUND);     // GlassplateController, bounds 0,0,100,100
menu.add(scrollBar, MenuController.ROLE_SCROLLBAR);       // ScrollbarController, bounds 933,8,5,264
menu.add(focusFrame, MenuController.ROLE_CURSOR_FOCUS);   // FocusCursorController, colors 1,2,4,0
for (int i = 0; i < rows.length; i++) {
    rows[i].setWidgetID(i);
    menu.add(rows[i]);
}

/* eine Zeile */
class Row extends MenuItemController {
    Row(int type) {                                   // 2 = ausloesen, 8 = Haken, 256 = Auswahlpunkt
        setRenderer(new CompositeRendererHigh(this));
        setType(type);
        setGlassplateInsetsBottom(6);
        setGlassplateInsetsTop(7);
    }
    protected void autoSetup() {
        super.autoSetup();                            // das MMI baut Beschriftung, Haken, ... als Kinder
        // jetzt den LabelController in getChildren() suchen und den Text setzen
    }
}
```

**Kopfzeile** **[Auto]**: ein `TitleBarWidget` mit `TitleBarRendererHigh`, `setBitmaps(new int[] { 58 })` (Zurück-Pfeil), Grenzen 187, 28, 650, 20, Farben 1, 8, 4, 0; übergeordnete Seite mit `addBreadcrumb(label)`, Seitenname mit `addTitle(label)`.

**Segmentbalken** **[Auto]**

```java
class Tank extends OilLevelController {
    private int lit;                                  // -1 = kein Wert
    Tank() {
        setRenderer(new OilLevelRendererHigh(this));
        setColorIndices(new int[] { 0, 0, 0, 0, 0, 0 });
        setBitmaps(new int[] { 600075, 600077, 600076 });  // Rahmen, Balken, Endstueck (siehe Abschnitt 2)
        setMaxBars(10);
        setMaxLevel(10);
        setBarOffset(12, 4);
    }
    void show(int bars) { lit = bars; }
    public int getBarCount() { return lit; }
}
```

Rundinstrumente, Temperaturbalken und Ladedruckanzeige stammen aus der Sportanzeige, siehe [Dokument 07, Abschnitt 3](07-seiten-und-versuche.md). Die Seitenschublade links steht dort in Abschnitt 2.
