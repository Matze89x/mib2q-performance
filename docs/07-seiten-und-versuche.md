**English** · [Deutsche Fassung weiter unten](#deutsch)

# 07 – Pages and experiments

What was designed and tried in the way of displays for the MMI, what worked, what did not and what can be learned from it. So you do not have to walk down the dead ends again.

Test unit: only MHI2Q_ER_AUG22_P5092 (MU1329), Audi A4 B9 2.0 TDI. "Reference jar" means the jar this guide came from; classes such as `FsStock`, `FsDrawer`, `FsImage` and `FsGlass` belong to it and are not in `vorlage/`. "Earlier version" and "latest version" refer to this jar.

**Markers**

- **[tested in the car]** – seen in the car (even if the result was "does not work").
- **[desktop-tested only]** – built, tested or looked up in the bytecode, never confirmed in the car.
- **[assumption]** – a conclusion or assumption.

The state described here as "latest version" is from 29 December 2026. Later versions ran in the car, see [document 10](10-neuer-stand.md).

## Overview

| Experiment | Result | Status |
|---|---|---|
| Own screen with a row in the main menu | works | tested in the car |
| Drawer on the left with a page list | works | tested in the car |
| Audi round gauges and boost pressure display on own screen | draw, position has to be adjusted | tested in the car |
| Sport page (rings, boost, G-meter) | runs, with display errors | tested in the car |
| Settings in the look of the Audi lists | displayed, texts too long | tested in the car, later rework not |
| Gliding selection frame | built | desktop-tested only |
| Fault memory page | built | desktop-tested only |
| Pages via RemoteHMI, from the jar | does not work this way | tested in the car |
| Enabling/opening the original Audi sport display | no success | partly in the car, partly desktop only |

## 1. Own screen with a row in the main menu

**Idea.** Everything on a separate, native page, without a network, with the values straight from the car.

**How it was done.**
- An additional row in the main menu before "Settings", with a built-in icon (Audi radiator grille).
- A small Audi class is replaced for this: the wrapper around the entries of the placeholder menus (`AbstractPlaceholderMenuController$1`).
- A new state in the state machine (SystemSMM) leads from the main menu to the own screen. The original tables stay where they are; longer copies are hooked in.
- A fingerprint of the tables is checked beforehand. If it does not match, nothing happens.
- The screen consists only of MMI widgets (glass pane, text fields, bars, gauges). Everything is built once; after that only text, position and visibility change, and only in the MMI thread.
- Only turn, press, Back and MENU are consumed.

**Result.** **[tested in the car]** The row appeared, but pressing it opened nothing, because a CarPlay mod, if installed, adds its own transition to the same table, and the fingerprint then does not match. With tolerance (accept longer tables, append after them) it ran.

**Lesson.**
- Check tables against the unit **with all installed jars**, not just against your own `lsd.jar`.
- The MMI's screen cache does not replace a stored screen. For new pages, reconfigure the same screen. **[desktop-tested only]**
- A custom menu icon would need modified graphics files. **[assumption]**
- If the replaced class cannot be loaded, all menus of this type may be affected. A boot loop counter sits behind it and is then no help. The way back must be in place before the first installation.

## 2. Drawer on the left and icons

**Idea.** A page list like the left selection drawer with tabs in the sport display, instead of a fixed list.

**How it was done.** `DrawerController` + `SelectionMenuController` + ordinary menu entries + tabs made of icons, as in the original (`CarScreenBag1.cARSEL`). The state machine knows no drawer for our state, so it is attached by the jar itself after the screen change (`DrawerManagerEvoHigh.connectDrawer`, `setSelectionDrawer`). The MMI then handles opening, turning and closing. If this fails, the fixed list remains (`FsDrawer`, `FsPageItem`).

**Result.** **[tested in the car]** The drawer works. Without `setBitmaps`, dark boxes appeared instead of the icons. That the icons look clean with this fix is not expressly confirmed.

**Lesson.** A menu entry without an image is not drawn empty, but as a dark box. Take icons from the MMI's built-in stock (only numbers, do not ship image files).

## 3. Sport page with gauges

**Idea.** A page like the Audi sport display: rings, boost pressure, G-meter.

**How it was done.** The renderers and templates of the factory software are used on the own screen:

| Widget | Template in the vehicle | freely selectable |
|---|---|---|
| Round gauge | `sportgauge_large` | value, position, scaling; the number in the middle shows the value instead of percent |
| Temperature gauge | `tg_temp` | position; scale fixed 45–165 °C |
| Boost pressure display (MIN – BOOST – MAX) | `tg_boost` | position, fill 0–100 % |
| Bar | `ProgressBarController` without a model (`FsBar`) | value, position |

The pages themselves are designed in a browser editor and put into the jar as data (see layout documentation).

**Result.**
- **[tested in the car]** Gauges also draw on a foreign screen. Two rings at scaling 1.15 are tested; more or other sizes are not.
- **[tested in the car]** In the car some things sit differently from the editor: the boost pressure display sits about 65 pixels higher ("BOOST" lay on top of a label), the dial image behind the ring sat about 15 pixels too far to the left, the red G maximum values were white, the boost bar stayed empty (cause open).
- **[desktop-tested only]** Fixes for this in the latest version.
- **[tested in the car]** The factory software colours according to the vehicle: which colour table appears depends on the vehicle. If you want a different colour, set the colour tables yourself.

**Values on the test car.** **[tested in the car]** The car does not deliver power and torque to the MMI, so the rings for them stay empty. Engine oil temperature from the instrument cluster does not arrive. Boost pressure is reported and is 0 while stationary; behaviour under load and unit (bar) are **[assumption]**.

An attempt to wake up power/torque with the "car menu open" signal (`setCarMenuState`, as in the factory car menus) achieved nothing **[tested in the car]**.

**Lesson.** The editor is only an approximation. Each template has its own reference point, so take photos in the car and re-measure. Only plan for values that your own car really reports.

## 4. G-meter

**Idea.** Longitudinal and lateral acceleration as a dot in crosshairs, with maximum values.

**How it was done.**
- First draft: only text fields, rings and cross made of dots, the moving dot a large "•". **[desktop-tested only]**
- Second draft: disc and dot as an image in an icon field (`FsImage`, own texture via `EALManager.createTextureDescription`).
- Values from `DSICarVehicleStates`, attribute 14, without an additional subscription. Pressing clears the maximum values.

**Result.** **[tested in the car]** The page with maximum values ran (maximum values white instead of red). **[assumption]** Unit m/s², sign and direction. The latest version turns the display so that the dot shows where you are being pushed (braking = up) **[desktop-tested only]**.

**Lesson.** Only check the signs during a drive and keep them switchable as two constants. For a published jar, draw your own graphics, none from the vehicle; with own graphics this has not yet been tested in the car.

## 5. Lists

**Idea.** Pages with "name – value" rows (service, oil, particulate filter, regeneration) and collective lists "All DSI values" / "All OBD values".

**How it was done.** Text fields, one row per value, scrolling with the rotary knob. OBD values only appear as fast as the adapter is queried; stale ones become "--".

**Result.** **[tested in the car]** In an earlier version, long values in the DSI list overlapped, and bar displays on the engine page lay on top of each other. Redesigned afterwards: one row per value, no help rows.

**Lesson.** Texts are not wrapped cleanly by themselves. Design widths for the longest value, wrap or shorten long values yourself. Free-form pages do not scroll.

Showing things twice is not worth it: speed, engine speed, gear, coolant, tank and range are already in the instrument cluster.

## 6. Fault memory (read only)

**Idea.** Fault codes per control unit with text on a separate page.

**How it was done.** A "Tap" row, then search status and codes, set off per control unit, wrapped by the jar itself (at most 45 characters, continuation lines indented).

**Result.** **[desktop-tested only]** Reading out via this page has not been confirmed in the car. You have to build the wiring of this page to the adapter's reading logic yourself; in this form it has never run in the car. This page is intended exclusively for reading.

**Lesson.** Without wrapping of your own, the MMI cuts off and puts the rest underneath without indentation.

## 7. Settings in the look of the Audi lists

**Idea.** The settings page should look like "Vehicle settings".

**How it was done.** `FsStock` takes the widgets of the original lists, without their list management (which needs fixed texts and models):

| Part | Widget |
|---|---|
| frame of the selected row | `FocusCursorController` |
| dark selection field | `ComboBoxBackgroundController` |
| checkbox | `CheckboxController` |
| scrollbar | `ScrollbarController` |

Row types: switch, selection, number, IP address (digit by digit), action, display. Actions that delete something have to be pressed twice. If drawing fails, the page remains usable as text.

**Result.**
- **[desktop-tested only]** The first attempt was a plain list; after that frame, fields and checkboxes as in the original.
- **[tested in the car]** Displayed; long names were cut off.
- **[desktop-tested only]** Latest version: without subheadings, checkmarks at the far right, selection field without a triangle, text level with the checkmarks, adapter rows gone when OBD is switched off.
- **[desktop-tested only]** Latest version: **gliding frame** (`FsGlide`), with the same menu animation as Audi (type 78, about 0.2 s). On an error the frame jumps as before.

A separate "Adapter & diagnostics" page made of the same widgets ran properly in an earlier version **[tested in the car]**.

**Lesson.** Keep row names short (about 22 characters including the value). The original widgets can also be used without a model if you set position and state yourself.

## 8. Pages via RemoteHMI (dead end)

**Idea.** No custom widgets, but pages in the Audi connect interface (RemoteHMI).

**Result.** **[tested in the car]** In the car, every start produced `NoClassDefFoundError: de.audi.remotehmi.impl.Mediator`. The classes of this package are not visible to the jar (separate class loader). On the computer, the tests against `lsd.jar` had been green.

**Lesson.** A desk test against `lsd.jar` says nothing about whether another package is visible in the car. First put a small experiment into the car that only reports "class visible: yes/no". Only then build on it.

## 9. The original Audi sport display

**Idea.** Rebuild nothing, but open and feed the existing screen (ID 600289, `CarScreenBag1.cARSPORTMAIN`): power, torque, oil temperature, boost pressure.

**Coding alone is not enough.** The coding `menu_display_SportHMI` alone does not produce a menu entry: in the bytecode the row in the drawer is hard-wired to be invisible. **[desktop-tested only]**

**Opening it with the jar.** The screen belongs to state 604147, which no factory transition points to. The plan: briefly redirect one line of the state machine, trigger the CAR button, then navigate to the screen, in stages with a switch. The trigger was to be a RemoteHMI page. **[tested in the car]** Because of section 8, the trigger never arrived. The screen itself was **never** opened in the car.

**Arguments against it** **[desktop-tested only]**:
- The factory software writes power, torque **and** boost pressure only if maximum power and maximum torque are not equal to 0.
- The boost pressure sits in the same container as the oil temperature and disappears with it.
- The test car delivers neither of the two. **[assumption]** The original page would stay practically empty here.
- A black or frozen picture until the MMI restarts cannot be ruled out. **[assumption]**

**A trap on the side** **[desktop-tested only]**: Do not confuse screen ID and event number. A `fireSMEvent` with 600289 on the unmodified unit opens something completely different (the hybrid's charging timer).

**Lesson.** Using the widgets of the sport display on your own screen (section 3) is simpler and safer than opening the original page.

## 10. Miscellaneous

- **Stage switch** (row only / empty screen / pages) for the first experiments: good for narrowing down errors. Later replaced by a **self-lock**: after the first problem when opening, the menu stays off until a new jar or a new design is installed (`FsLock`). The triggering of the lock is **[desktop-tested only]**.
- **Transparent glass pane:** The pane needs its own container as in the sport display (`FsGlass`), otherwise its content image is missing. Effect in the car **not confirmed**.
- **Lap time/stopwatch:** No user interface for it was found in the MMI of this unit **[assumption]**.

## Open

- **[tested in the car]** With the jar loaded, the MMI switched off about 6 seconds later than without the jar when shutting down, even without "Performance" having been opened. **Cause not found.** Later changes at suspect places (withdrawing the car menu signal, leaving the page on ignition off) are **[desktop-tested only]**. So after installation, watch the shutdown behaviour.
- Re-check all later display fixes in the car.

---

# Deutsch

# 07 – Seiten und Versuche

Was an Anzeigen für das MMI entworfen und probiert wurde, was ging, was nicht und was man daraus lernt. So muss man die Sackgassen nicht noch einmal gehen.

Testgerät: nur MHI2Q_ER_AUG22_P5092 (MU1329), Audi A4 B9 2.0 TDI. "Vorbild" heißt die Jar, aus der diese Anleitung entstanden ist; Klassen wie `FsStock`, `FsDrawer`, `FsImage` und `FsGlass` gehören dazu und liegen nicht in `vorlage/`. "Früherer Stand" und "neuester Stand" meinen diese Jar.

**Kennzeichnung**

- **[im Auto erprobt]** – im Auto gesehen (auch wenn das Ergebnis "geht nicht" war).
- **[nur am Rechner geprüft]** – gebaut, getestet oder im Bytecode nachgelesen, nie im Auto bestätigt.
- **[Vermutung]** – Schluss oder Annahme.

Der hier "neueste Stand" genannte ist vom 29.12.2026. Spätere Stände liefen im Auto, siehe [Dokument 10](10-neuer-stand.md).

## Überblick

| Versuch | Ergebnis | Stand |
|---|---|---|
| Eigener Bildschirm mit Zeile im Hauptmenü | geht | im Auto erprobt |
| Schublade links mit Seitenliste | geht | im Auto erprobt |
| Audi-Rundinstrumente und Ladedruckanzeige auf eigenem Bildschirm | zeichnen, Lage muss angepasst werden | im Auto erprobt |
| Sportseite (Ringe, Boost, G-Meter) | läuft, mit Darstellungsfehlern | im Auto erprobt |
| Einstellungen im Aussehen der Audi-Listen | angezeigt, Texte zu lang | im Auto erprobt, späterer Umbau nicht |
| Gleitender Auswahlrahmen | gebaut | nur am Rechner geprüft |
| Fehlerspeicher-Seite | gebaut | nur am Rechner geprüft |
| Seiten über RemoteHMI, aus der Jar | geht so nicht | im Auto erprobt |
| Originale Audi-Sportanzeige freischalten/öffnen | kein Erfolg | teils im Auto, teils nur am Rechner |

## 1. Eigener Bildschirm mit Zeile im Hauptmenü

**Idee.** Alles auf einer eigenen, nativen Seite, ohne Netz, die Werte direkt aus dem Auto.

**So gemacht.**
- Eine zusätzliche Zeile im Hauptmenü vor "Einstellungen", mit einem eingebauten Symbol (Audi-Kühlergrill).
- Ersetzt wird dafür eine kleine Audi-Klasse: die Hülle um die Einträge der Platzhaltermenüs (`AbstractPlaceholderMenuController$1`).
- Ein neuer Zustand in der Zustandsmaschine (SystemSMM) führt vom Hauptmenü auf den eigenen Bildschirm. Die Originaltabellen bleiben stehen, eingehängt werden längere Kopien.
- Vorher wird ein Fingerabdruck der Tabellen geprüft. Passt er nicht, passiert nichts.
- Der Bildschirm besteht nur aus MMI-Bausteinen (Glasplatte, Textfelder, Balken, Instrumente). Alles wird einmal gebaut, danach ändern sich nur Text, Ort und Sichtbarkeit, und nur im Faden des MMI.
- Verbraucht werden nur Drehen, Drücken, Zurück und MENU.

**Ergebnis.** **[im Auto erprobt]** Die Zeile erschien, aber Drücken öffnete nichts, weil ein CarPlay-Mod, falls installiert, selbst einen Übergang an dieselbe Tabelle hängt und der Fingerabdruck dann nicht passt. Mit Toleranz (längere Tabellen akzeptieren, dahinter anhängen) lief es.

**Lehre.**
- Tabellen gegen das Gerät **mit allen installierten Jars** prüfen, nicht nur gegen die eigene `lsd.jar`.
- Der Bildschirmspeicher des MMI ersetzt einen abgelegten Bildschirm nicht. Bei neuen Seiten denselben Bildschirm neu einstellen. **[nur am Rechner geprüft]**
- Ein eigenes Menüsymbol bräuchte geänderte Grafikdateien. **[Vermutung]**
- Lässt sich die ersetzte Klasse nicht laden, können alle Menüs dieser Bauart betroffen sein. Ein Startschleifen-Zähler liegt dahinter und hilft dann nicht. Vor der ersten Installation muss der Rückweg stehen.

## 2. Schublade links und Symbole

**Idee.** Seitenliste wie die linke Auswahlschublade mit Reiter in der Sportanzeige, statt einer festen Liste.

**So gemacht.** `DrawerController` + `SelectionMenuController` + gewöhnliche Menüeinträge + Reiter aus Symbolen, wie im Original (`CarScreenBag1.cARSEL`). Die Zustandsmaschine kennt für unseren Zustand keine Schublade, deshalb wird sie nach dem Bildschirmwechsel selbst angehängt (`DrawerManagerEvoHigh.connectDrawer`, `setSelectionDrawer`). Öffnen, Drehen und Schließen macht dann das MMI. Scheitert das, bleibt die feste Liste (`FsDrawer`, `FsPageItem`).

**Ergebnis.** **[im Auto erprobt]** Die Schublade geht. Ohne `setBitmaps` standen statt der Symbole dunkle Kästchen. Dass die Symbole mit dieser Korrektur sauber aussehen, ist nicht ausdrücklich bestätigt.

**Lehre.** Ein Menüeintrag ohne Bild wird nicht leer gezeichnet, sondern als dunkles Kästchen. Symbole aus dem eingebauten Vorrat des MMI nehmen (nur Nummern, keine Bilddateien mitliefern).

## 3. Sportseite mit Instrumenten

**Idee.** Eine Seite wie die Audi-Sportanzeige: Ringe, Ladedruck, G-Meter.

**So gemacht.** Die Renderer und Vorlagen der Serie werden auf dem eigenen Bildschirm benutzt:

| Baustein | Vorlage im Fahrzeug | frei wählbar |
|---|---|---|
| Rundinstrument | `sportgauge_large` | Wert, Lage, Skalierung; Zahl in der Mitte zeigt den Wert statt Prozent |
| Temperaturanzeige | `tg_temp` | Lage; Skala fest 45–165 °C |
| Ladedruckanzeige (MIN – BOOST – MAX) | `tg_boost` | Lage, Füllung 0–100 % |
| Balken | `ProgressBarController` ohne Modell (`FsBar`) | Wert, Lage |

Die Seiten selbst werden in einem Browser-Editor gestaltet und als Daten in die Jar gelegt (siehe Layout-Doku).

**Ergebnis.**
- **[im Auto erprobt]** Instrumente zeichnen auch auf einem fremden Bildschirm. Zwei Ringe bei Skalierung 1,15 sind erprobt; mehr oder andere Größen nicht.
- **[im Auto erprobt]** Im Auto liegt manches anders als im Editor: Die Ladedruckanzeige sitzt rund 65 Pixel höher ("BOOST" lag auf einer Beschriftung), das Zifferblatt-Bild hinter dem Ring saß rund 15 Pixel zu weit links, die roten G-Höchstwerte waren weiß, der Boost-Balken blieb leer (Ursache offen).
- **[nur am Rechner geprüft]** Korrekturen dafür im neuesten Stand.
- **[im Auto erprobt]** Die Serie färbt nach Fahrzeug: Welche Farbtafel erscheint, hängt vom Fahrzeug ab. Wer eine andere Farbe will, setzt die Farbtafeln selbst.

**Werte auf dem Testauto.** **[im Auto erprobt]** Leistung und Drehmoment liefert das Auto dem MMI nicht, die Ringe dafür bleiben leer. Motoröltemperatur aus dem Kombi kommt nicht. Ladedruck wird gemeldet, steht im Stand auf 0; Verhalten unter Last und Einheit (bar) sind **[Vermutung]**.

Ein Versuch, Leistung/Drehmoment durch das Signal "Car-Menü offen" (`setCarMenuState`, wie bei den Serien-Car-Menüs) zu wecken, brachte nichts **[im Auto erprobt]**.

**Lehre.** Der Editor ist nur eine Näherung. Jede Vorlage hat ihren eigenen Bezugspunkt, also im Auto fotografieren und nachmessen. Nur Werte einplanen, die das eigene Auto wirklich meldet.

## 4. G-Meter

**Idee.** Längs- und Querbeschleunigung als Punkt im Fadenkreuz mit Höchstwerten.

**So gemacht.**
- Erster Entwurf: nur Textfelder, Ringe und Kreuz aus Punkten, der bewegliche Punkt ein großes "•". **[nur am Rechner geprüft]**
- Zweiter Entwurf: Scheibe und Punkt als Bild in einem Icon-Feld (`FsImage`, eigene Textur über `EALManager.createTextureDescription`).
- Werte aus `DSICarVehicleStates`, Attribut 14, ohne zusätzliches Abo. Drücken löscht die Höchstwerte.

**Ergebnis.** **[im Auto erprobt]** Die Seite mit Höchstwerten lief (Höchstwerte weiß statt rot). **[Vermutung]** Einheit m/s², Vorzeichen und Richtung. Der neueste Stand dreht die Anzeige so, dass der Punkt zeigt, wohin es einen drückt (Bremsen = oben) **[nur am Rechner geprüft]**.

**Lehre.** Vorzeichen erst bei einer Fahrt prüfen und als zwei Konstanten umschaltbar halten. Für eine veröffentlichte Jar eigene Grafiken zeichnen, keine aus dem Fahrzeug; mit eigenen Grafiken ist das noch nicht im Auto erprobt.

## 5. Listen

**Idee.** Seiten mit "Name – Wert"-Zeilen (Service, Öl, Partikelfilter, Regeneration) und Sammellisten "Alle DSI-Werte" / "Alle OBD-Werte".

**So gemacht.** Textfelder, je Wert eine Zeile, Blättern mit dem Drehknopf. OBD-Werte erscheinen nur so schnell, wie der Stecker gefragt wird; veraltete werden zu "--".

**Ergebnis.** **[im Auto erprobt]** In einem früheren Stand überlappten lange Werte in der DSI-Liste, und Balkenanzeigen auf der Motorseite lagen übereinander. Danach neu gestaltet: eine Zeile je Wert, keine Hilfezeilen.

**Lehre.** Texte werden nicht von selbst sauber umbrochen. Breiten für den längsten Wert auslegen, lange Werte selbst umbrechen oder kürzen. Freie Seiten blättern nicht.

Doppelt anzeigen lohnt nicht: Tempo, Drehzahl, Gang, Kühlwasser, Tank und Reichweite stehen schon im Kombiinstrument.

## 6. Fehlerspeicher (nur lesen)

**Idee.** Fehlercodes je Steuergerät mit Text auf einer eigenen Seite.

**So gemacht.** Eine Zeile "Antippen", dann Suchstatus und Codes, je Steuergerät abgesetzt, selbst umbrochen (höchstens 45 Zeichen, Folgezeilen eingerückt).

**Ergebnis.** **[nur am Rechner geprüft]** Ein Auslesen über diese Seite ist im Auto nicht bestätigt. Das Verdrahten dieser Seite mit der Lese-Logik des Steckers muss man selbst bauen; so ist es nie im Auto gelaufen. Diese Seite ist ausschließlich zum Lesen gedacht.

**Lehre.** Ohne eigenen Umbruch schneidet das MMI ab und setzt den Rest ohne Einzug darunter.

## 7. Einstellungen im Aussehen der Audi-Listen

**Idee.** Die Einstellungsseite soll aussehen wie "Fahrzeugeinstellungen".

**So gemacht.** `FsStock` nimmt die Bausteine der Originallisten, ohne deren Listenverwaltung (die braucht feste Texte und Modelle):

| Teil | Baustein |
|---|---|
| Rahmen der gewählten Zeile | `FocusCursorController` |
| dunkles Auswahlfeld | `ComboBoxBackgroundController` |
| Kästchen | `CheckboxController` |
| Laufleiste | `ScrollbarController` |

Zeilenarten: Schalter, Auswahl, Zahl, IP-Adresse (Ziffer für Ziffer), Aktion, Anzeige. Aktionen, die etwas löschen, muss man zweimal drücken. Scheitert das Zeichnen, bleibt die Seite als Text bedienbar.

**Ergebnis.**
- **[nur am Rechner geprüft]** Der erste Anlauf war eine schlichte Liste; danach Rahmen, Felder und Kästchen wie im Original.
- **[im Auto erprobt]** Angezeigt; lange Namen wurden abgeschnitten.
- **[nur am Rechner geprüft]** Neuester Stand: ohne Zwischenüberschriften, Haken ganz rechts, Auswahlfeld ohne Dreieck, Schrift auf Höhe der Haken, Stecker-Zeilen weg, wenn OBD ausgeschaltet ist.
- **[nur am Rechner geprüft]** Neuester Stand: **gleitender Rahmen** (`FsGlide`), mit derselben Menüanimation wie bei Audi (Art 78, rund 0,2 s). Bei einem Fehler springt der Rahmen wie bisher.

Eine eigene Seite "Stecker & Diagnose" aus denselben Bausteinen lief in einem früheren Stand ordentlich **[im Auto erprobt]**.

**Lehre.** Zeilennamen kurz halten (mit Wert rund 22 Zeichen). Die Original-Bausteine lassen sich auch ohne Modell benutzen, wenn man Ort und Zustand selbst setzt.

## 8. Seiten über RemoteHMI (Sackgasse)

**Idee.** Keine eigenen Widgets, sondern Seiten in der Audi-connect-Oberfläche (RemoteHMI).

**Ergebnis.** **[im Auto erprobt]** Im Auto kam bei jedem Start `NoClassDefFoundError: de.audi.remotehmi.impl.Mediator`. Die Klassen dieses Pakets sind für die Jar nicht sichtbar (eigener Klassenlader). Am Rechner waren die Tests gegen `lsd.jar` grün gewesen.

**Lehre.** Ein Schreibtischtest gegen `lsd.jar` sagt nichts darüber, ob ein anderes Paket im Auto sichtbar ist. Zuerst einen kleinen Versuch ins Auto bringen, der nur meldet "Klasse sichtbar: ja/nein". Dann erst darauf bauen.

## 9. Die originale Audi-Sportanzeige

**Idee.** Nichts nachbauen, sondern den vorhandenen Bildschirm (ID 600289, `CarScreenBag1.cARSPORTMAIN`) öffnen und füttern: Leistung, Drehmoment, Öltemperatur, Ladedruck.

**Codieren allein reicht nicht.** Die Codierung `menu_display_SportHMI` allein bringt keinen Menüeintrag: Im Bytecode ist die Zeile in der Schublade fest unsichtbar geschaltet. **[nur am Rechner geprüft]**

**Per Jar öffnen.** Der Bildschirm gehört zu Zustand 604147, auf den kein Serienübergang zeigt. Geplant: eine Zeile der Zustandsmaschine kurz umbiegen, die CAR-Taste auslösen, dann den Bildschirm ansteuern, in Stufen mit Schalter. Auslöser sollte eine RemoteHMI-Seite sein. **[im Auto erprobt]** Wegen Abschnitt 8 kam der Auslöser nie an. Der Bildschirm selbst wurde im Auto **nie** geöffnet.

**Was dagegen spricht** **[nur am Rechner geprüft]**:
- Die Serie schreibt Leistung, Drehmoment **und** Ladedruck nur, wenn Höchstleistung und Höchstmoment ungleich 0 sind.
- Der Ladedruck steckt im selben Behälter wie die Öltemperatur und verschwindet mit ihr.
- Beides liefert das Testauto nicht. **[Vermutung]** Die Originalseite bliebe hier praktisch leer.
- Ein schwarzes oder hängendes Bild bis zum MMI-Neustart ist nicht auszuschließen. **[Vermutung]**

**Falle am Rande** **[nur am Rechner geprüft]**: Bildschirm-ID und Ereignisnummer nicht verwechseln. Ein `fireSMEvent` mit 600289 auf dem unveränderten Gerät öffnet etwas ganz anderes (den Lade-Timer des Hybrids).

**Lehre.** Die Bausteine der Sportanzeige auf dem eigenen Bildschirm zu benutzen (Abschnitt 3) ist einfacher und sicherer, als die Originalseite zu öffnen.

## 10. Sonstiges

- **Stufenschalter** (nur Zeile / leerer Bildschirm / Seiten) für die ersten Versuche: gut, um Fehler einzugrenzen. Später durch eine **Selbstsperre** ersetzt: Nach dem ersten Problem beim Öffnen bleibt das Menü aus, bis eine neue Jar oder ein neues Design installiert ist (`FsLock`). Das Auslösen der Sperre ist **[nur am Rechner geprüft]**.
- **Durchsichtige Glasplatte:** Die Platte braucht einen eigenen Behälter wie in der Sportanzeige (`FsGlass`), sonst fehlt ihr Inhaltsbild. Wirkung im Auto **nicht bestätigt**.
- **Rundenzeit/Stoppuhr:** Im MMI dieses Geräts wurde keine Oberfläche dafür gefunden **[Vermutung]**.

## Offen

- **[im Auto erprobt]** Mit geladenem Jar ging das MMI beim Ausschalten rund 6 Sekunden später aus als ohne Jar, auch ohne geöffnetes "Performance". **Ursache nicht gefunden.** Spätere Änderungen an Verdachtsstellen (Car-Menü-Signal zurücknehmen, Seite bei Zündung aus verlassen) sind **[nur am Rechner geprüft]**. Nach dem Einbau also das Ausschaltverhalten beobachten.
- Alle späteren Darstellungskorrekturen im Auto nachprüfen.
