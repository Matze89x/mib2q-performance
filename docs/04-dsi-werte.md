**English** · [Deutsche Fassung weiter unten](#deutsch)

# 04 - Reading vehicle values via DSI

DSI is the internal interface through which the MMI software (HMI) gets values from the vehicle. A custom jar can read them too, without an adapter and without internet.

Applies only to the tested unit: MHI2Q EU, firmware `MHI2Q_ER_AUG22_P5092` (MU1329), Audi A4 B9 2.0 TDI. On other firmware or another car, everything may differ.

Markers:

- **[car]** = tested in the car
- **[desktop-tested only]** = desktop-tested only (firmware bytecode, tests)
- **[assumption]** = an assumption, not proven

"[car]" means: seen in the car with earlier versions of the reference (the jar this guide came from).

## 1. How to subscribe

### 1.1 Getting into the HMI

- The firmware class `de.audi.app.car.evo.app.CarEvoApplication` is replaced by your own version ("shadowing"). The only change: at the end of the constructor, one line in `try/catch` that starts your own code and passes it `this` (an `ICarApplication`). **[car]**
- Everyone builds this replacement class from the `lsd.jar` of their own unit. It must not be passed on.
- Before starting, check the unit's software version (`/mnt/app/version_info.txt`) and do nothing if it differs. **[desktop-tested only]**
- Compile for Java 1.2 (class version 46) against your own `lsd.jar`: no generics, `StringBuffer` instead of `StringBuilder`. The MMI's JVM does not know some things that a newer JDK offers. **[car]**

### 1.2 Your own reader component

One class per DSI service, which extends `de.audi.app.car.common.comp.AbstractCarComponent` and implements the matching `...Listener` interface. **[car]**

| Method | Content |
|---|---|
| Constructor | `super(app, "App.Car.Performance.<Name>")` |
| `getID()` | your own, unique number (tested here: 910 to 942) |
| `getDSIClassName()` | e.g. `org.dsi.ifc.carvehiclestates.DSICarVehicleStates` |
| `getDSIListenerClassName()` | the same name with `Listener` |
| `isUsingDSI()` | `true` |
| `getDSIAttributesSets()` | `new CarDSIAttributesSet(0, ATTRS, new int[0])` |
| `initModels`, `deinitModels`, `initVisibility`, `deinitVisibility` | empty |
| `dsiAvailable(boolean)` | call `super` |

Then call `init()` once. The interface requires **all** methods, including the empty ones (`DSICarKombi` has over 90). `javap` on your own `lsd.jar` gives you the list.

```java
package org.mib2q.performance;

/* Sketch: only the parts that matter. */
private static final int[] ATTRS = { 12, 13, 14, 15, 18 };

public void updateDynamicVehicleInfoMidFrequent(DynamicVehicleInfoMidFrequent d, int valid) {
    try {
        if (valid != 1 || d == null) { return; }
        LiveValues.mid(d);   // only store; LiveValues.set checks the limits for each value
    } catch (Throwable ignored) { }
}
```

- The attribute numbers are the `ATTR_...` constants of the interface. Never guess: with a wrong number, nothing usable arrives. **[car]**
- Only subscribe to what you display. This goes easy on the MMI. **[car]**
- A component number may only be registered once. **[desktop-tested only]**
- The values only arrive by callback when they change. No polling, no fixed cycle. The car determines the actual rate. **[desktop-tested only]**

## 2. Validity: three different "state"s

| Where | Meaning | Status |
|---|---|---|
| last parameter of every callback | 0 unknown, **1 valid**, 2 invalid | [car] |
| `...ViewOptions.<Feld>.state` | **2 = the car delivers the value**, 0 = not fitted or not enabled (value stays 0/false forever) | [car] |
| `state` in the data object from the instrument cluster (tank, range, consumption ...) | 1 = valid | [car] |

Subscribe to the ViewOptions first and display them. That is the quickest way to find out what your own car can do: `DSICarKombi` attribute 4, `DSICarVehicleStates` attributes 12, 13, 16.

## 3. Services and attributes used

| Service (`org.dsi.ifc...`) | Attributes | Purpose |
|---|---|---|
| `carvehiclestates.DSICarVehicleStates` | 2 oil level, 12/14 fast driving data (options/data), 13/15 medium data (options/data), 16/17 vehicle data, 18 AdBlue (SCR) | core of Performance |
| `carkombi.DSICarKombi` | 2 service, 3 oil change, 4 options, 5 indications, 8 range, 10 odometer reading, 11 consumption, 13 short-term memory, 23 tank, 25 refuelled, 63 coolant, 65 outside temperature, 109 daily average | service, trip computer |
| `generalvehiclestates.DSIGeneralVehicleStates` | 4 tank warning, 22 standstill | optional |
| `powermanagement.DSIPowerManagement` | 1 operating state, 4 terminals (`clamp15` = ignition) | ignition |

All rows: subscribing works **[car]**. The exact package name for each service is in your own `lsd.jar`.

Attributes 3 and 4 of `DSICarVehicleStates` belong to the vehicle identification number. Performance does not need the vehicle identification number or position data: do not subscribe, do not store, do not display.

## 4. Values, units and what the test car delivers

"yes" = delivered, "no" = did not arrive or `state 0`.

### 4.1 Fast driving data (`DynamicVehicleInfoHighFrequent`, attribute 14)

| Value | Field | Unit / conversion | Delivered? | Status |
|---|---|---|---|---|
| Engine speed | `engineSpeed` | rpm | yes | [car] |
| Speed (displayed / true) | `vehicleSpeed.speedValue`, `realVehicleSpeed` | object with its own unit | yes | [car], unit [assumption] km/h |
| Longitudinal acceleration | `longitudinalAcceleration` | m/s², g = value / 9.81 | yes | [car] |
| Lateral acceleration | `lateralAcceleration` | already in g (steps of 0.16 / 9.81) | yes | [car] |
| Yaw rate | `yawRate` | unknown | yes | [car], not used |
| Boost pressure "absolute" | `absChargingAirPressure` (float) | bar assumed | option yes, 0.0 at idle | see 5.2 |
| Boost pressure relative | `relChargingAirPressure` (byte) | scale open, the factory display calculates 0 to 100 | yes | [car] option, scale [assumption] |
| Accelerator pedal | `acceleratorPosition` (byte, with `& 0xff`) | % assumed | yes | [car], unit [assumption] |
| Brake pressure | `brakePressure` | bar assumed | yes | [car], unit [assumption] |
| Steering angle | `wheelAngle` | degrees assumed, positive = left | yes | [car], unit [assumption] |
| Power | `currentOutputPower` | kW assumed | **no** | [car] |
| Torque | `currentTorque` | Nm assumed | **no** | [car] |
| Torque distribution, all-wheel-drive torque, wheel speeds, ESP, shift light | - | - | **no** | [car] |

### 4.2 Medium data (`DynamicVehicleInfoMidFrequent`, attribute 15)

| Value | Field | Unit / conversion | Delivered? | Status |
|---|---|---|---|---|
| Gearbox oil temperature | `gearboxOilTemperature` | °C, **-58 = not specified** | yes | [car] (plausible, not checked against a display) |
| Gear / shift recommendation | `currentGear`, `recommendedGear` | number | yes | [car] |
| Clutch, kickdown, braking, coasting, indicators, ACC active, shift mode, valet | `clutch`, `acceleratorKickDown`, `driverIsBraking`, `coastingIsActive`, `blinkingState` ... | number / yes-no | yes | [car] |
| On-board voltage | `batteryVoltage` | V | **no** | [car] |
| Lights (low beam, high beam, fog, daytime running) | `...IsActive` | - | **no** | [car] |
| Tyre pressure (4x) | `tirePressure...` | - | **no** (indirect system [assumption]) | [car] |

### 4.3 Vehicle data, oil, AdBlue (`DSICarVehicleStates`)

| Value | Object / field | Unit / conversion | Delivered? | Status |
|---|---|---|---|---|
| Oil level | `OilLevelData.level` (attr. 2) | bar step, **not percent**; can change while driving | yes | [car], scale unknown |
| Oil warning code | `OilLevelData.warnings` | 4 = OK; 1 too low, 2 too high, 5 check, 3/11 fault, 6/7/8/10 no measurement | yes | only 4 [car], rest [assumption] |
| AdBlue range | `DynamicVehicleInfoSCR.range` (attr. 18) | km, if `rangeUnit == 0`; only > 0 | yes | [car] |
| AdBlue fill level | `.level` | number, presumably % | yes | [car], unit [assumption] |
| AdBlue tank size | `.tankVolume` | litres, 0 = unknown | yes | [car] |
| AdBlue status | `.status` | number, meaning unknown | yes | [car] |
| Max. boost pressure | `SemiStaticVehicleData.maxChargingAirPressure` (attr. 17) | bar assumed | option yes, value 0/empty | [car] |
| Max. power, max. torque, displacement | `maxOutputPower`, `maxTorque`, `engineDisplacement` | - | **no** | [car] |

### 4.4 Instrument cluster / trip computer (`DSICarKombi`)

| Value | Field (attr.) | Unit / conversion | Delivered? | Status |
|---|---|---|---|---|
| Service in km / days | `SIAServiceData` (2): `distance`, `time` | `...Status` 2 = remaining, 3 = overdue (show as negative); km only if unit is 0 | yes | [car] |
| Oil change in km / days | `SIAOilInspection` (3) | like service | yes | [car] |
| Daily average | `updateSIADailyAverageMileage` (109) | km | yes | [car] |
| Odometer reading | `CarBCDistance.distanceValue` (10) | `distanceValueState == 1`, unit 0 = km | yes | [car] |
| Range | `CarBCCurrentRange.currentRangeValue` (8) | `state == 1`, unit 0 = km | yes | [car] |
| Tank fill level | `BCTankLevel.tankLevelValue` (23) | 0 to 100 % | yes | [car] |
| Average consumption | `CarBCConsumption.consumptionValue` (11) | l/100 km, only 0 < x < 60 | yes | [car] |
| Short-term memory | `BCShortTermGeneralData`: `distance`, `speed`, `timeValue` (13) | distance, average, time, each with its own `state` | yes | [car], time unit [assumption] minutes |
| Outside temperature | `CarBCTemperature.temperatureValue` (65) | `state == 1`, unit 0 = °C | contradictory, see 5.3 | [car] |
| Coolant temperature | `CarBCTemperature.temperatureValue` (63) | as above | contradictory, see 5.3 | [car] |
| Engine oil temperature | `updateBCOilTemperatureValue` (64) | as above | **no** (`BCViewOptions.oilTemperature.state` = 0) | [car] |
| Instantaneous consumption | - | - | **no** (`state 0`) | [car] |
| Refuelled amount | `BCRefuelVolume` (25) | - | **no** (`state 0`) | [car] |
| Indications oil/tyres/tank/washer fluid | `BCIndications` (5) | yes-no | **no** | [car] |
| Maximum values G and speed | `BCMaxValues` (76) | - | not subscribed | [assumption], untested |

### 4.5 Other

| Value | Source | Delivered? | Status |
|---|---|---|---|
| Ignition | `ClampSignal.clamp15` | yes | [car] |
| Standstill, tank warning | `DSIGeneralVehicleStates` | yes | [car] |
| DPF (soot, ash, regeneration), NOx | **not available via DSI** | - | [desktop-tested only] (interfaces searched) |

On the test car, DPF values, engine oil temperature, 12 V voltage, power/torque and the fault memory are only available through an OBD adapter.

## 5. Pitfalls

### 5.1 G-meter: sign

- The data object states no unit. On the test car longitudinal comes in m/s², lateral already in g. **[car]**
- Assumption for the raw values: longitudinal + = accelerating, lateral + = to the right. **[assumption]**
- Recommendation: like the instrument cluster, draw the dot towards where you are being pushed (braking = up, accelerating = down). The number keeps + = accelerating. **[desktop-tested only]**
- Provide both signs as constants (`LON_SIGN`, `LAT_SIGN`) and check them in the car: pull away, brake, left bend, right bend.
- In the callback, only keep track of maximum values using comparisons; write the file later and only when something has changed. **[desktop-tested only]**

### 5.2 Boost pressure

- `absChargingAirPressure` reports 0.0 at idle. A real absolute pressure would be about 1 bar. So the meaning is unclear. **[car]** / interpretation **[assumption]**
- Whether values arrive under load is not proven. The bar stayed empty when tried in the car. Before designing a display, check while driving (passenger, or store the maximum value and read it off while stationary).

### 5.3 Temperatures from the instrument cluster

- Outside and coolant temperature did not arrive in every case, the oil temperature not at all. Cause open. **[car]**
- So: show "--" as long as nothing valid has arrived. Unit 0 = °C is **[assumption]**.

### 5.4 Values that freeze or are missing

- Without a new message, the last value stays. For consumption this also applies when 0 or at least 60 is reported and therefore discarded. **[car]**
- Fixed values (units, vehicle data) often arrive only once when subscribing. Store them immediately. **[desktop-tested only]**
- Power/torque: treat a 0 before the first real value as "not delivered", not as a measurement. **[desktop-tested only]**
- Check plausibility limits and catch NaN/infinity. Never reported yet = "--". **[desktop-tested only]**

### 5.5 Threads

- Callbacks run in the DSI thread, many times per second. Only set fields there: no file, no network, no log, no long locks. **[car]**
- **Never** throw an exception out of the callback: put everything in `try/catch (Throwable)`. **[desktop-tested only]**
- Only change MMI widgets in the MMI's thread. A separate daemon thread reads the stored values (here every 500 ms, G-meter 150 ms) and only runs while the page is visible. **[car]**
- If someone reads a stored value under a lock, the callbacks wait for it. Only fetch the reference under the lock and build the text outside it. **[desktop-tested only]**
- Anyone who subscribes to "everything" (to explore) should build in an emergency brake (here: more than 4000 callbacks in 10 s = mute). **[desktop-tested only]**

### 5.6 Only in the instrument cluster

- `DCElementContent...`, `DCAdditionalInfo` (gMeter, boostPressure, oilTemperature ...) only say **what the instrument cluster can display** (yes/no or a selection). They are not measurements. **[desktop-tested only]**
- If the Virtual Cockpit shows a value, that does not mean the MMI gets it. Presumably it gets it directly from the vehicle bus. **[assumption]**

### 5.7 The original sport display

- The firmware has a page with power, torque, oil temperature and boost pressure. It uses the same attributes. There is no second, faster data path. **[desktop-tested only]**
- On this TDI, power, torque and oil temperature are missing, so the page would stay largely empty. **[assumption]**
- The factory software uses `setCarMenuState(true)` to tell the car that a car menu is open. The custom jar does this too, as long as its page is open and the ignition is on, and then sends `false`. Power and torque still did not arrive. **[car]**; the reset on "ignition off" **[desktop-tested only]**
- That is the only call made **to** the car. Do not call any `set...` methods of `DSICarKombi` (e.g. `setBCOilTemperature`): they change settings. **[desktop-tested only]**

## 6. Exploring your own car

1. Subscribe to the ViewOptions and display the `state` for each field (section 2).
2. For everything with `state 2`, subscribe to the data and display the raw value plus validity.
3. Look at it while stationary with the engine running, and once more after a drive.
4. Check every unit against a display in the car before labelling it.
5. Hide the vehicle identification number, position, key and user data while doing so.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.

---

# Deutsch

# 04 - Fahrzeugwerte über DSI lesen

DSI ist die interne Schnittstelle, über die die MMI-Software (HMI) Werte vom Fahrzeug bekommt. Ein eigenes Jar kann sie mitlesen, ohne Stecker und ohne Internet.

Gilt nur für das getestete Gerät: MHI2Q EU, Firmware `MHI2Q_ER_AUG22_P5092` (MU1329), Audi A4 B9 2.0 TDI. Auf anderer Firmware oder anderem Auto kann alles abweichen.

Kennzeichnung:

- **[Auto]** = im Auto erprobt
- **[Rechner]** = nur am Rechner geprüft (Bytecode der Firmware, Tests)
- **[Vermutung]** = Annahme, nicht belegt

"[Auto]" meint: mit früheren Ständen des Vorbilds (der Jar, aus der diese Anleitung entstand) im Auto gesehen.

## 1. So meldet man sich an

### 1.1 Einstieg ins HMI

- Die Firmware-Klasse `de.audi.app.car.evo.app.CarEvoApplication` wird durch eine eigene Fassung ersetzt ("Shadowing"). Die einzige Änderung: am Ende des Konstruktors eine Zeile in `try/catch`, die den eigenen Code startet und `this` (eine `ICarApplication`) übergibt. **[Auto]**
- Diese Ersatzklasse baut sich jeder aus dem `lsd.jar` seines eigenen Geräts. Sie darf nicht weitergegeben werden.
- Vor dem Start den Gerätestand prüfen (`/mnt/app/version_info.txt`) und bei Abweichung nichts tun. **[Rechner]**
- Übersetzen für Java 1.2 (Klassenversion 46) gegen das eigene `lsd.jar`: keine Generics, `StringBuffer` statt `StringBuilder`. Die JVM des MMI kennt manches nicht, was ein neueres JDK anbietet. **[Auto]**

### 1.2 Eine eigene Lese-Komponente

Je DSI-Dienst eine Klasse, die von `de.audi.app.car.common.comp.AbstractCarComponent` erbt und das passende `...Listener`-Interface implementiert. **[Auto]**

| Methode | Inhalt |
|---|---|
| Konstruktor | `super(app, "App.Car.Performance.<Name>")` |
| `getID()` | eigene, eindeutige Zahl (hier erprobt: 910 bis 942) |
| `getDSIClassName()` | z. B. `org.dsi.ifc.carvehiclestates.DSICarVehicleStates` |
| `getDSIListenerClassName()` | derselbe Name mit `Listener` |
| `isUsingDSI()` | `true` |
| `getDSIAttributesSets()` | `new CarDSIAttributesSet(0, ATTRS, new int[0])` |
| `initModels`, `deinitModels`, `initVisibility`, `deinitVisibility` | leer |
| `dsiAvailable(boolean)` | `super` aufrufen |

Danach einmal `init()` aufrufen. Das Interface verlangt **alle** Methoden, auch die leeren (`DSICarKombi` hat über 90). `javap` auf das eigene `lsd.jar` liefert die Liste.

```java
package org.mib2q.performance;

/* Skizze: nur die Teile, auf die es ankommt. */
private static final int[] ATTRS = { 12, 13, 14, 15, 18 };

public void updateDynamicVehicleInfoMidFrequent(DynamicVehicleInfoMidFrequent d, int valid) {
    try {
        if (valid != 1 || d == null) { return; }
        LiveValues.mid(d);   // nur merken; die Grenzen je Wert prüft LiveValues.set
    } catch (Throwable ignored) { }
}
```

- Die Attributnummern sind die `ATTR_...`-Konstanten des Interfaces. Nie raten: Mit einer falschen Nummer kommt nichts Brauchbares. **[Auto]**
- Nur abonnieren, was man anzeigt. Das schont das MMI. **[Auto]**
- Eine Komponenten-Nummer darf nur einmal angemeldet werden. **[Rechner]**
- Die Werte kommen nur per Rückruf bei Änderung. Kein Abfragen, kein Takt. Die tatsächliche Rate bestimmt das Auto. **[Rechner]**

## 2. Gültigkeit: drei verschiedene "state"

| Wo | Bedeutung | Status |
|---|---|---|
| letzter Parameter jedes Rückrufs | 0 unbekannt, **1 gültig**, 2 ungültig | [Auto] |
| `...ViewOptions.<Feld>.state` | **2 = das Auto liefert den Wert**, 0 = nicht verbaut oder freigeschaltet (Wert bleibt für immer 0/false) | [Auto] |
| `state` im Datenobjekt des Kombi (Tank, Reichweite, Verbrauch ...) | 1 = gültig | [Auto] |

Zuerst die ViewOptions abonnieren und anzeigen. Das ist der schnellste Weg zu erfahren, was das eigene Auto kann: `DSICarKombi` Attribut 4, `DSICarVehicleStates` Attribute 12, 13, 16.

## 3. Verwendete Dienste und Attribute

| Dienst (`org.dsi.ifc...`) | Attribute | Zweck |
|---|---|---|
| `carvehiclestates.DSICarVehicleStates` | 2 Ölstand, 12/14 schnelle Fahrdaten (Optionen/Daten), 13/15 mittlere Daten (Optionen/Daten), 16/17 Fahrzeugdaten, 18 AdBlue (SCR) | Kern von Performance |
| `carkombi.DSICarKombi` | 2 Service, 3 Ölwechsel, 4 Optionen, 5 Anzeigen, 8 Reichweite, 10 Kilometerstand, 11 Verbrauch, 13 Kurzzeitspeicher, 23 Tank, 25 nachgetankt, 63 Kühlmittel, 65 Außentemperatur, 109 Tagesschnitt | Service, Bordcomputer |
| `generalvehiclestates.DSIGeneralVehicleStates` | 4 Tankwarnung, 22 Stillstand | optional |
| `powermanagement.DSIPowerManagement` | 1 Betriebszustand, 4 Klemmen (`clamp15` = Zündung) | Zündung |

Alle Zeilen: Anmeldung läuft **[Auto]**. Der genaue Paketname je Dienst steht im eigenen `lsd.jar`.

Die Attribute 3 und 4 von `DSICarVehicleStates` gehören zur Fahrgestellnummer. Fahrgestellnummer und Positionsdaten braucht Performance nicht: nicht abonnieren, nicht speichern, nicht anzeigen.

## 4. Werte, Einheiten und was das Testauto liefert

"ja" = geliefert, "nein" = kam nicht oder `state 0`.

### 4.1 Schnelle Fahrdaten (`DynamicVehicleInfoHighFrequent`, Attribut 14)

| Wert | Feld | Einheit / Umrechnung | Liefert? | Status |
|---|---|---|---|---|
| Drehzahl | `engineSpeed` | 1/min | ja | [Auto] |
| Tempo (Anzeige / echt) | `vehicleSpeed.speedValue`, `realVehicleSpeed` | Objekt mit eigener Einheit | ja | [Auto], Einheit [Vermutung] km/h |
| Längsbeschleunigung | `longitudinalAcceleration` | m/s², g = Wert / 9,81 | ja | [Auto] |
| Querbeschleunigung | `lateralAcceleration` | schon in g (Schritte von 0,16 / 9,81) | ja | [Auto] |
| Gierrate | `yawRate` | unbekannt | ja | [Auto], nicht verwendet |
| Ladedruck "absolut" | `absChargingAirPressure` (float) | bar angenommen | Option ja, im Leerlauf 0,0 | siehe 5.2 |
| Ladedruck relativ | `relChargingAirPressure` (byte) | Skala offen, Serienanzeige rechnet 0 bis 100 | ja | [Auto] Option, Skala [Vermutung] |
| Gaspedal | `acceleratorPosition` (byte, mit `& 0xff`) | % angenommen | ja | [Auto], Einheit [Vermutung] |
| Bremsdruck | `brakePressure` | bar angenommen | ja | [Auto], Einheit [Vermutung] |
| Lenkwinkel | `wheelAngle` | Grad angenommen, positiv = links | ja | [Auto], Einheit [Vermutung] |
| Leistung | `currentOutputPower` | kW angenommen | **nein** | [Auto] |
| Drehmoment | `currentTorque` | Nm angenommen | **nein** | [Auto] |
| Momentverteilung, Allradmoment, Radgeschwindigkeiten, ESP, Schaltblitz | - | - | **nein** | [Auto] |

### 4.2 Mittlere Daten (`DynamicVehicleInfoMidFrequent`, Attribut 15)

| Wert | Feld | Einheit / Umrechnung | Liefert? | Status |
|---|---|---|---|---|
| Getriebeöltemperatur | `gearboxOilTemperature` | °C, **-58 = keine Angabe** | ja | [Auto] (plausibel, nicht gegen eine Anzeige geprüft) |
| Gang / Schaltempfehlung | `currentGear`, `recommendedGear` | Zahl | ja | [Auto] |
| Kupplung, Kickdown, Bremst, Segeln, Blinker, ACC aktiv, Schaltmodus, Valet | `clutch`, `acceleratorKickDown`, `driverIsBraking`, `coastingIsActive`, `blinkingState` ... | Zahl / Ja-Nein | ja | [Auto] |
| Bordspannung | `batteryVoltage` | V | **nein** | [Auto] |
| Licht (Abblend, Fern, Nebel, Tagfahr) | `...IsActive` | - | **nein** | [Auto] |
| Reifendruck (4x) | `tirePressure...` | - | **nein** (indirektes System [Vermutung]) | [Auto] |

### 4.3 Fahrzeugdaten, Öl, AdBlue (`DSICarVehicleStates`)

| Wert | Objekt / Feld | Einheit / Umrechnung | Liefert? | Status |
|---|---|---|---|---|
| Ölstand | `OilLevelData.level` (Attr. 2) | Balkenstufe, **keine Prozent**; kann sich während der Fahrt ändern | ja | [Auto], Skala unbekannt |
| Öl-Warncode | `OilLevelData.warnings` | 4 = in Ordnung; 1 zu wenig, 2 zu viel, 5 prüfen, 3/11 Fehler, 6/7/8/10 keine Messung | ja | nur 4 [Auto], Rest [Vermutung] |
| AdBlue-Reichweite | `DynamicVehicleInfoSCR.range` (Attr. 18) | km, wenn `rangeUnit == 0`; nur > 0 | ja | [Auto] |
| AdBlue-Füllstand | `.level` | Zahl, vermutlich % | ja | [Auto], Einheit [Vermutung] |
| AdBlue-Tankgröße | `.tankVolume` | Liter, 0 = unbekannt | ja | [Auto] |
| AdBlue-Status | `.status` | Zahl, Bedeutung unbekannt | ja | [Auto] |
| Max. Ladedruck | `SemiStaticVehicleData.maxChargingAirPressure` (Attr. 17) | bar angenommen | Option ja, Wert 0/leer | [Auto] |
| Max. Leistung, max. Drehmoment, Hubraum | `maxOutputPower`, `maxTorque`, `engineDisplacement` | - | **nein** | [Auto] |

### 4.4 Kombiinstrument / Bordcomputer (`DSICarKombi`)

| Wert | Feld (Attr.) | Einheit / Umrechnung | Liefert? | Status |
|---|---|---|---|---|
| Service in km / Tagen | `SIAServiceData` (2): `distance`, `time` | `...Status` 2 = verbleibend, 3 = überfällig (negativ zeigen); km nur bei Einheit 0 | ja | [Auto] |
| Ölwechsel in km / Tagen | `SIAOilInspection` (3) | wie Service | ja | [Auto] |
| Tagesschnitt | `updateSIADailyAverageMileage` (109) | km | ja | [Auto] |
| Kilometerstand | `CarBCDistance.distanceValue` (10) | `distanceValueState == 1`, Einheit 0 = km | ja | [Auto] |
| Reichweite | `CarBCCurrentRange.currentRangeValue` (8) | `state == 1`, Einheit 0 = km | ja | [Auto] |
| Tankfüllstand | `BCTankLevel.tankLevelValue` (23) | 0 bis 100 % | ja | [Auto] |
| Durchschnittsverbrauch | `CarBCConsumption.consumptionValue` (11) | l/100 km, nur 0 < x < 60 | ja | [Auto] |
| Kurzzeitspeicher | `BCShortTermGeneralData`: `distance`, `speed`, `timeValue` (13) | Strecke, Schnitt, Zeit mit je eigenem `state` | ja | [Auto], Zeiteinheit [Vermutung] Minuten |
| Außentemperatur | `CarBCTemperature.temperatureValue` (65) | `state == 1`, Einheit 0 = °C | widersprüchlich, siehe 5.3 | [Auto] |
| Kühlmitteltemperatur | `CarBCTemperature.temperatureValue` (63) | wie oben | widersprüchlich, siehe 5.3 | [Auto] |
| Motoröltemperatur | `updateBCOilTemperatureValue` (64) | wie oben | **nein** (`BCViewOptions.oilTemperature.state` = 0) | [Auto] |
| Momentanverbrauch | - | - | **nein** (`state 0`) | [Auto] |
| Nachgetankte Menge | `BCRefuelVolume` (25) | - | **nein** (`state 0`) | [Auto] |
| Anzeigen Öl/Reifen/Tank/Wischwasser | `BCIndications` (5) | Ja-Nein | **nein** | [Auto] |
| Höchstwerte G und Tempo | `BCMaxValues` (76) | - | nicht abonniert | [Vermutung], ungetestet |

### 4.5 Sonstiges

| Wert | Quelle | Liefert? | Status |
|---|---|---|---|
| Zündung | `ClampSignal.clamp15` | ja | [Auto] |
| Stillstand, Tankwarnung | `DSIGeneralVehicleStates` | ja | [Auto] |
| DPF (Ruß, Asche, Regeneration), NOx | **gibt es nicht über DSI** | - | [Rechner] (Schnittstellen durchsucht) |

DPF-Werte, Motoröltemperatur, 12-V-Spannung, Leistung/Drehmoment und der Fehlerspeicher gehen auf dem Testauto nur über einen OBD-Stecker.

## 5. Stolperfallen

### 5.1 G-Meter: Vorzeichen

- Das Datenobjekt nennt keine Einheit. Auf dem Testauto kommt längs in m/s², quer schon in g. **[Auto]**
- Annahme der Rohwerte: längs + = beschleunigen, quer + = nach rechts. **[Vermutung]**
- Empfehlung: den Punkt wie das Kombiinstrument dorthin zeichnen, wohin es einen drückt (Bremsen = oben, Gasgeben = unten). Die Zahl behält + = beschleunigen. **[Rechner]**
- Beide Vorzeichen als Konstanten (`LON_SIGN`, `LAT_SIGN`) vorsehen und im Auto prüfen: anfahren, bremsen, Linkskurve, Rechtskurve.
- Höchstwerte im Rückruf nur mit Vergleichen merken, Datei erst später und nur bei Änderung schreiben. **[Rechner]**

### 5.2 Ladedruck

- `absChargingAirPressure` meldet im Leerlauf 0,0. Ein echter Absolutdruck wäre etwa 1 bar. Bedeutung also unklar. **[Auto]** / Deutung **[Vermutung]**
- Ob unter Last Werte kommen, ist nicht belegt. Der Balken blieb beim Versuch im Auto leer. Vor dem Gestalten einer Anzeige während der Fahrt prüfen (Beifahrer, oder Höchstwert merken und im Stand ablesen).

### 5.3 Temperaturen aus dem Kombi

- Außen- und Kühlmitteltemperatur kamen nicht in jedem Fall an, die Öltemperatur gar nicht. Ursache offen. **[Auto]**
- Also: "--" zeigen, solange nichts Gültiges kam. Einheit 0 = °C ist **[Vermutung]**.

### 5.4 Werte, die stehen bleiben oder fehlen

- Ohne neue Meldung bleibt der letzte Wert stehen. Beim Verbrauch gilt das auch, wenn 0 oder mindestens 60 gemeldet und deshalb verworfen wird. **[Auto]**
- Feste Werte (Einheiten, Fahrzeugdaten) kommen oft nur einmal beim Anmelden. Sofort merken. **[Rechner]**
- Leistung/Drehmoment: eine 0 vor dem ersten echten Wert als "nicht geliefert" behandeln, nicht als Messwert. **[Rechner]**
- Plausibilitätsgrenzen prüfen und NaN/Unendlich abfangen. Noch nie gemeldet = "--". **[Rechner]**

### 5.5 Threads

- Rückrufe laufen im DSI-Thread, viele Male je Sekunde. Dort nur Felder setzen: keine Datei, kein Netz, kein Protokoll, keine langen Sperren. **[Auto]**
- **Nie** eine Ausnahme aus dem Rückruf werfen: alles in `try/catch (Throwable)`. **[Rechner]**
- MMI-Bausteine nur im Thread des MMI ändern. Ein eigener Daemon-Thread liest die gemerkten Werte (hier alle 500 ms, G-Meter 150 ms) und läuft nur, solange die Seite zu sehen ist. **[Auto]**
- Liest jemand einen gemerkten Wert unter einer Sperre, warten die Rückrufe darauf. Nur die Referenz unter der Sperre holen, den Text außerhalb bauen. **[Rechner]**
- Wer "alles" abonniert (zum Erkunden), sollte eine Notbremse einbauen (hier: über 4000 Rückrufe in 10 s = stumm). **[Rechner]**

### 5.6 Nur im Kombiinstrument

- `DCElementContent...`, `DCAdditionalInfo` (gMeter, boostPressure, oilTemperature ...) sagen nur, **was das Kombi anzeigen kann** (Ja/Nein oder Auswahl). Es sind keine Messwerte. **[Rechner]**
- Zeigt das Virtual Cockpit einen Wert, heißt das nicht, dass das MMI ihn bekommt. Vermutlich holt es ihn direkt vom Fahrzeugbus. **[Vermutung]**

### 5.7 Die Original-Sportanzeige

- Die Firmware hat eine Seite mit Leistung, Drehmoment, Öltemperatur und Ladedruck. Sie nutzt dieselben Attribute. Es gibt keinen zweiten, schnelleren Datenweg. **[Rechner]**
- Auf diesem TDI fehlen Leistung, Drehmoment und Öltemperatur, die Seite bliebe weitgehend leer. **[Vermutung]**
- Die Serie meldet mit `setCarMenuState(true)` an das Auto, dass ein Car-Menü offen ist. Das eigene Jar tut das ebenfalls, solange seine Seite offen und die Zündung an ist, und sendet danach `false`. Leistung und Drehmoment kamen damit trotzdem nicht. **[Auto]**; das Zurücksetzen bei "Zündung aus" **[Rechner]**
- Das ist der einzige Aufruf **an** das Auto. Keine `set...`-Methoden von `DSICarKombi` aufrufen (z. B. `setBCOilTemperature`): sie verstellen Einstellungen. **[Rechner]**

## 6. Das eigene Auto erkunden

1. ViewOptions abonnieren und je Feld den `state` anzeigen (Abschnitt 2).
2. Für alles mit `state 2` die Daten abonnieren und Rohwert plus Gültigkeit anzeigen.
3. Im Stand mit laufendem Motor und noch einmal nach einer Fahrt ansehen.
4. Jede Einheit gegen eine Anzeige im Auto prüfen, bevor man sie beschriftet.
5. Fahrgestellnummer, Position, Schlüssel- und Nutzerdaten dabei ausblenden.

---

In cooperation with DEB and LuKa_dev. Free software for the community - must NEVER be sold.
