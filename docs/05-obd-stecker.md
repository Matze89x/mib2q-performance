**English** · [Deutsche Fassung weiter unten](#deutsch)

# OBD2 adapter: find it, talk to it, read only

How your own jar finds a WiFi OBD2 adapter and reads values. For setting up the network, see `06-wlan-hotspot.md`.

## Markers

- **[car]** tested in the car (the adapter was plugged into the vehicle; "from the computer" is added when it was not the jar doing the asking)
- **[desktop-tested only]** checked only on the computer (tests against a simulated adapter, or on the adapter without a car)
- **[assumption]** not checked

Only one vehicle (Audi A4 B9 2.0 TDI) and one adapter were tested. The version of the adapter logic in this project is only **[desktop-tested only]**.

## 1. The adapter

- Vgate iCar Pro WiFi: WiFi module Hi-Flying HF-LPT230 (firmware 4.12.16), behind it an interpreter that identifies itself as `ELM327 v2.3`. **[car]**
- Plain text over TCP, port **35000**. Terminate a command with `\r`; the reply ends with the prompt `>`. **[car]**
- Protocol on the test vehicle: ISO 15765-4 CAN 11 bit / 500 kbit. **[car]**
- The connection must stay open until the reply has arrived. Sending and closing immediately yields nothing. **[desktop-tested only]**
- Assume that only **one** TCP connection works at a time. A second participant (phone app) gets no reply. **[assumption, treated this way in the code]**
- The adapter keeps settings (header, filter, flow control, timeout) across TCP connections. Reset them after every session.

Other ELM327 adapters have not been checked.

## 2. Integrating it into the jar

A structure that has proven itself (names are free to choose, package e.g. `org.mib2q.performance.obd`):

| Part | Task |
|---|---|
| Client | one TCP conversation: send, read until `>`, remove the echo |
| Whitelist | every text going to the adapter must pass through here |
| Probe | find the adapter, set up the session, issue queries when they are due |
| Catalog | list of queries (ID, control unit, request, interval) |
| Response parser | reassemble multiple frames, check the echo, recognize rejections |
| Hookup | own thread, watch the ignition, pass values to the display |

### Rules for the thread
- Its own daemon thread. Never connect or wait in the UI thread: the jar runs in the process of the Audi user interface.
- Everything in `try/catch (Throwable)`.
- Only with **ignition on** (terminal 15). The jar gets it via DSI `powermanagement`, callback `updateClampSignal`, field `clamp15`. **[car]**
- Interval: every 20 s when connected (5 s while OBD values are visible), 10 s during the search; when not connected, every 10 s at first, every 30 s after 3 minutes. **[desktop-tested only]**
- No open connection between two rounds.
- A watchdog restarts a dead or hung thread, but only a few times.

### Limits of the Java runtime in the MMI
- Compile with `-source 1.2 -target 1.2` (class version 46). No generics, no `StringBuilder`, no `String.split`, no regex.
- Do not use `setSoTimeout`, `setConnectTimeout`, `InetSocketAddress`, `nio` directly.
- Therefore read only when `available()` is greater than 0, with your own deadline and `Thread.sleep(10)`. A blocking `read()` can hang forever.
- Proven in the car: `new Socket(host, port)`, streams with `available/read/write`, daemon threads, `StringTokenizer`, `Vector`, `StringBuffer`. **[car]**
- Connecting with a time limit: connect in a helper thread and wait for it only for a limited time. A socket that connects too late closes itself. In addition, `Socket.connect(SocketAddress,int)` can be attempted via reflection. Whether the MMI has it is not established. **[desktop-tested only]**

## 3. Protocol

### Start of every connection
```
ATE0          (echo off; if nothing comes back: repeat once, then "busy")
ATAT1
ATCTM1
ATFCSM0       (do not take over someone else's flow control)
ATRV          (voltage at the adapter)
ATI           (once)
ATDPN         (once, protocol number)
```

### Before the queries
```
ATL0  ATS0  ATH0  ATCAF1  ATST64
ATSH7E0       (only when the control unit changes)
ATCRA7E8      (only when the response address changes)
222609
...
ATSH7DF  ATAR (reset at the end)
```
`ATST64` = 400 ms timeout. No `ATSP0` per connection, that would search for the protocol again.

Limits: at most 12 requests per round, 200 ms pause, always only one at a time, 5 s per request, a round at most 18 s. **[desktop-tested only]**

### Evaluating replies
- Positive reply = service + 0x40, followed by the echo of the identifier. `0142` -> `4142....`, `221ABE` -> `621ABE....`. If the echo does not match, the reply counts as not present.
- Rejection: `7F <service> <reason>`. Reason `78` means "reply is still coming": skip such lines. If only `78` arrives, repeat exactly this request once with a long timeout (`ATAT0`, `ATCTM5`, `ATSTFF`, then `ATST64`, `ATAT1`, `ATCTM1`). **[desktop-tested only]**
- Multiple frames (with `ATH0`): first a line with the length (3 hex digits), then `0: ...`, `1: ...`. Concatenate and truncate to the length. **[desktop-tested only]**
- `NO DATA` = no reply. `BUS BUSY`, `CAN ERROR`, `BUS ERROR`, `BUFFER FULL`, `STOPPED` etc. = bus occupied, not "not present". **[desktop-tested only]**
- Error policy: 3 times no reply or occupied -> 1 hour pause for this query. Rejection `11`, `12`, `31`, `33` -> disable the query.

### Catalog format
```
obd-cat 1
id|hdr|rsp|req|every|when
soot_m|7E0|7E8|221ABE|60|ign
rpm|7E0|7E8|010C|60|ign
```
- `hdr`/`rsp`: 700 to 7FF. Empty `rsp` = `hdr` + 8.
- `every`: 10 to 86400 s. `when`: `ign` (ignition) or `run` (engine running).
- At most 40 lines, 4096 characters, request at most 7 bytes. No `AT` commands.

Suggestion (not in the template): the jar builds the catalog from the `obd:` values of your own layout: all every 60 s, `222A..` to the gateway `710`/`77A`, everything else to `7E0`/`7E8`.

### What arrives

`ObdSink.put` delivers `obd.raw.<id>` for each catalog line: the entire positive reply as hex, e.g. `obd.raw.soot_m` = `621ABE03E8`. Before calculating, cut off service and echo (service `22`: 6 characters, service `01`: 4). Instead of hex, `NEG:<service>:<reason>`, `NONE` or `BUSY` can come. In addition: `obd.battery_v` (voltage at the adapter), `obd.plug` (state) and, during fault search, `obd.ecu.<hdr>.dtc`.

## 4. Read only: the whitelist

It lives **in the code** and checks every text immediately before sending. Anything not allowed is never sent.

In general: only printable ASCII characters, no second command after a line break, at most 40 characters.

| Kind | Allowed |
|---|---|
| ELM327, local only | `ATZ WS E0 E1 L0 L1 S0 S1 H0 H1 DP DPN RV I @1 @2 IGN CAF0 CAF1 AT0 AT1 AT2 AL NL CFC0 CFC1 AR CTM1 CTM5` |
| ELM327 with hex value | `ATSP ATSPA ATST ATSH ATCRA ATCF ATCM ATFCSH ATFCSD ATFCSM` |
| OBD | service `01`, `02`, `09` (with identifier), `03`, `07`, `0A` (without) |
| UDS | `19` (only subfunctions 01, 02, 03, 04, 06, 0A), `22` (with 2-byte identifier) |

Everything else is rejected, among others clearing (04, 14), sessions and reset (10, 11), security access (27), writing (2E, 2F), routines (31), control (08, 85), `ATPP`, `ATMA`, `ATBRD`, `ATD`. **[desktop-tested only]**

This project only reads. Do not build in any exception.

## 5. Control units

| Request | Reply | Unit |
|---|---|---|
| `7E0` | `7E8` | Engine **[car]** |
| `7E1` | `7E9` | Transmission **[assumption: address according to the OBD scheme, not individually proven]** |
| `7E4` | `7EC` | Brakes/ESP (identifies itself with an ESP identifier) **[car]** |
| `710` | `77A` | Gateway **[car: search and scan; for individual values see below]** |
| `7DF` | - | Broadcast, leave out during the search |

On Volkswagen/Audi, a unit at `7xx` outside `7E0`-`7E7` replies on **request + 0x6A** (`710` -> `77A`).

### The flow control trap
Long replies need an acknowledgement after the first frame. The interpreter sends it on its own to "response address - 8". That is only correct for `7E0`-`7E7`. With all other units, otherwise **only the first frame** arrives: truncated part numbers, missing fault lists. (Observed like this in the car.)

Solution for headers that do not start with `7E`:
```
ATSH710
ATCRA77A
ATFCSH710
ATFCSD300000
ATFCSM1
... request ...
ATFCSM0        (before the next 7Ex unit and at the end)
```
The solution is built in and tested **[desktop-tested only]**. That all long replies have arrived completely in the car since then is not individually proven.

## 6. Values on the 2.0 TDI

Identifiers and conversions largely come from [OBDb](https://github.com/OBDb) (license [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)), Audi A5 list; shortened and rearranged. The standard OBD values follow the standard.

Calculation, unless stated otherwise: **all data bytes as one number** (most significant byte first) x factor + offset.

### DPF, engine control unit 7E0: have replied **[car]**

| Value | Request | Factor | Calculation example (data bytes -> result) |
|---|---|---|---|
| Soot measured (g) | `221ABE` | 0.01 | `03E8` -> 10.0 |
| Soot calculated (g) | `222609` | 0.01 | `07D0` -> 20.0 |
| km since regeneration | `221ABA` | 0.1 | `05DC` -> 150.0 |
| Liters since regeneration | `221AC1` | 0.01 | `03E8` -> 10.0 |
| Hours since regeneration | `221AC3` | 0.001953125 | `0A00` -> 5.0 |
| Oil ash (g) | `221ABD` | 0.00000011921 | `01000000` -> 2.0 |

- The factors have only been roughly checked. Oil ash: `1.1921e-7` fits the test vehicle (about 5 g). An earlier version of this page said `1.1921e-6`, which is ten times too large. Compare with a second tester before use.
- `221ABE` is **signed** (2 bytes): with an empty filter a small negative value comes back (e.g. `FFF6` = -0.1 g). Clamp to 0.

### Standard OBD, 7E0

| Value | Request | Conversion | Status |
|---|---|---|---|
| Control unit voltage (V) | `0142` | x 0.001 | **[car]** (with the engine running = alternator voltage) |
| Engine speed | `010C` | x 0.25 | **[car]** |
| Coolant (°C) | `0105` | - 40 | **[car]** |
| Engine fault codes | `03` | see below | **[car]** |
| Speed (km/h) | `010D` | x 1 | standard formula, reply not proven in the car |
| Outside temperature (°C) | `0146` | - 40 | standard formula |
| km since faults cleared / with warning light on | `0131` / `0121` | x 1 | standard formula |

### In the query list, assignment or conversion **not confirmed** **[assumption]**

Unconfirmed candidates: first look at the raw reply and check the conversion with a diagnostic tool.

| Value | Unit | Request | Assumed conversion |
|---|---|---|---|
| Temperature before / after DPF (°C) | 7E0 | `2211B2` / `2210F9` | x 0.1 - 273.1 |
| Oil temperature (°C) | 7E0 | `2211BD` | x 0.1 - 273.1 |
| DPF differential pressure | 7E0 | `22162F` | open |
| Rail pressure | 7E0 | `22F423` | per standard x 10 kPa |
| Aborted regenerations | 7E0 | `221AC9` | x 1 |
| Soot limit driving / overload / ash limit (g) | 7E0 | `221ABB` / `221ABC` / `221ABF` | x 0.01 / x 0.01 / x 0.0078125 (according to OBDb) |
| Regeneration running | 7E0 | `018B` | first byte mod 2 |
| Battery resting voltage (V) | 710 | `222A10` | x 0.1 + 9 |
| Battery state of charge (%) | 710 | `222A0C` | x 1 |
| Battery internal resistance (mOhm) | 710 | `222A0E` | x 0.2 |

There is no confirmed identifier here for boost pressure. According to the standard, `22F449` is the accelerator pedal position, **not** the boost pressure.

The limit values depend on the engine. It is not proven that exactly these identifiers deliver them.

### Not present on the test vehicle **[car]**
`015C` (oil temperature per standard) returned nothing.

Other engines have other identifiers. Always look at the raw reply first, then convert.

## 7. Reading the fault memory

In the template, `requestFullScan()` starts the search, and the raw replies come back via `ObdSink`. You have to wire up the start from the menu and the display with codes yourself. **[assumption: not yet built this way]**

### Sequence
1. **Search:** `ATH1`, `ATCM700`, `ATCF700`, `ATST25`, then for each address `700`-`7FF`: `ATSH<id>`, `1901FF` (count only, always one frame). Whatever replies with an identifier `7xx` (even with a rejection) is there. Then `ATH0`, `ATCF7E8`, `ATCM7F8`, `ATSH7DF`, `ATAR`, `ATST64`. In chunks of at most 10 s, working time at most 90 s. **[car]**
2. **Read per unit:** `1902AF`; for the engine additionally `03`, `07`, `0A`. Skip a unit after 3 failures. Working time at most 180 s. **[car]**
3. **Name (optional):** `22F197` system name.

### Replies
- `1902AF` -> `59 02 <mask>`, then 4 bytes per fault: 2 bytes code, 1 byte failure type, 1 byte status. Code `000000` is padding. Allow for long lists (the template takes 400 bytes).
- `03` / `07` / `0A` -> `43` / `47` / `4A`, one byte count, then 2 bytes per code.
- Code text: upper 2 bits = P, C, B, U; next 2 bits = first digit; the rest hexadecimal (`P0420`).
- A unit that does not reply is **not** "free of faults". Show "no information".

### Known gaps **[car]**
The search does not necessarily find all control units that a workshop diagnostic tool sees, and not every one is readable. The cause has not been clarified. So the list is not complete.

## 8. Further notes

- After an MMI restart the adapter can stay "busy" because the old connection is still stuck in it. Briefly unplugging the adapter helps. **[car, observed]**
- `ATIGN` (ignition at the adapter) returned nothing usable. Take the ignition state from DSI. **[car]**
- The adapter is permanently powered. Quiescent current and sleep behavior have not been measured.
- Some vehicles monitor the diagnostic socket with the alarm system. The effect of a device left permanently plugged in has not been checked. **[assumption]**
- Do not additionally request via OBD the values the car already delivers via DSI (mileage, fuel level, range).

---

# Deutsch

# OBD2-Stecker: finden, ansprechen, nur lesen

Wie die eigene Jar einen WLAN-OBD2-Stecker findet und Werte liest. Netzwerk einrichten: siehe `06-wlan-hotspot.md`.

## Kennzeichnung

- **[Auto]** im Auto erprobt (Stecker steckte im Fahrzeug; "vom Rechner aus" steht dabei, wenn nicht die Jar gefragt hat)
- **[Rechner]** nur am Rechner geprüft (Tests gegen einen nachgebildeten Stecker oder am Stecker ohne Auto)
- **[Vermutung]** nicht geprüft

Getestet wurde nur ein Fahrzeug (Audi A4 B9 2.0 TDI) und ein Stecker. Die Fassung der Stecker-Logik in diesem Projekt ist nur **[Rechner]**.

## 1. Der Stecker

- Vgate iCar Pro WiFi: WLAN-Modul Hi-Flying HF-LPT230 (Firmware 4.12.16), dahinter ein Interpreter, der sich als `ELM327 v2.3` meldet. **[Auto]**
- Reiner Text über TCP, Port **35000**. Befehl mit `\r` abschließen, die Antwort endet mit dem Prompt `>`. **[Auto]**
- Protokoll am Testfahrzeug: ISO 15765-4 CAN 11 Bit / 500 kbit. **[Auto]**
- Die Verbindung muss offen bleiben, bis die Antwort da ist. Senden und sofort schließen liefert nichts. **[Rechner]**
- Nimm an, dass nur **eine** TCP-Verbindung gleichzeitig funktioniert. Ein zweiter Teilnehmer (Handy-App) bekommt keine Antwort. **[Vermutung, so im Code behandelt]**
- Der Stecker behält Einstellungen (Kopfzeile, Filter, Flow Control, Wartezeit) über TCP-Verbindungen hinweg. Nach jeder Sitzung zurückstellen.

Andere ELM327-Stecker sind nicht geprüft.

## 2. Einbinden in die Jar

Aufbau, der sich bewährt hat (Namen frei wählbar, Paket z. B. `org.mib2q.performance.obd`):

| Teil | Aufgabe |
|---|---|
| Client | eine TCP-Unterhaltung: senden, bis `>` lesen, Echo entfernen |
| Whitelist | jeder Text an den Stecker muss hier durch |
| Probe | Stecker suchen, Sitzung aufbauen, Abfragen nach Fälligkeit stellen |
| Katalog | Liste der Abfragen (Kennung, Steuergerät, Anfrage, Takt) |
| Antwort-Parser | Mehrfach-Rahmen zusammensetzen, Echo prüfen, Ablehnungen erkennen |
| Anbindung | eigener Thread, Zündung beachten, Werte an die Anzeige |

### Regeln für den Thread
- Ein eigener Daemon-Thread. Nie im Thread der Oberfläche verbinden oder warten: Die Jar läuft im Prozess der Audi-Oberfläche.
- Alles in `try/catch (Throwable)`.
- Nur bei **Zündung an** (Klemme 15). Die Jar bekommt sie über DSI `powermanagement`, Rückruf `updateClampSignal`, Feld `clamp15`. **[Auto]**
- Takt: verbunden alle 20 s (5 s, solange OBD-Werte sichtbar sind), während der Suche 10 s, nicht verbunden zuerst alle 10 s, nach 3 Minuten alle 30 s. **[Rechner]**
- Zwischen zwei Runden keine offene Verbindung.
- Ein Wächter startet einen toten oder hängenden Thread neu, aber nur wenige Male.

### Grenzen der Java-Laufzeit im MMI
- Übersetzen mit `-source 1.2 -target 1.2` (Klassenversion 46). Keine Generics, kein `StringBuilder`, kein `String.split`, keine Regex.
- `setSoTimeout`, `setConnectTimeout`, `InetSocketAddress`, `nio` nicht direkt verwenden.
- Lesen deshalb nur, wenn `available()` größer 0 ist, mit eigener Frist und `Thread.sleep(10)`. Ein blockierendes `read()` kann ewig hängen.
- Im Auto belegt: `new Socket(host, port)`, Streams mit `available/read/write`, Daemon-Threads, `StringTokenizer`, `Vector`, `StringBuffer`. **[Auto]**
- Verbinden mit Zeitlimit: in einem Hilfsthread verbinden und nur begrenzt darauf warten. Ein zu spät verbundener Socket schließt sich selbst. Zusätzlich kann `Socket.connect(SocketAddress,int)` per Reflection versucht werden. Ob es das im MMI gibt, ist nicht belegt. **[Rechner]**

## 3. Protokoll

### Beginn jeder Verbindung
```
ATE0          (Echo aus; kommt nichts: einmal wiederholen, dann "besetzt")
ATAT1
ATCTM1
ATFCSM0       (keine fremde Flow Control übernehmen)
ATRV          (Spannung am Stecker)
ATI           (einmal)
ATDPN         (einmal, Protokollnummer)
```

### Vor den Abfragen
```
ATL0  ATS0  ATH0  ATCAF1  ATST64
ATSH7E0       (nur wenn sich das Steuergerät ändert)
ATCRA7E8      (nur wenn sich die Antwortadresse ändert)
222609
...
ATSH7DF  ATAR (am Ende zurückstellen)
```
`ATST64` = 400 ms Wartezeit. Kein `ATSP0` pro Verbindung, das würde das Protokoll neu suchen.

Grenzen: höchstens 12 Anfragen je Runde, 200 ms Pause, immer nur eine gleichzeitig, 5 s je Anfrage, eine Runde höchstens 18 s. **[Rechner]**

### Antworten auswerten
- Positive Antwort = Dienst + 0x40, dahinter das Echo der Kennung. `0142` -> `4142....`, `221ABE` -> `621ABE....`. Passt das Echo nicht, gilt die Antwort als nicht vorhanden.
- Ablehnung: `7F <Dienst> <Grund>`. Grund `78` heißt "Antwort kommt noch": solche Zeilen überspringen. Kommt nur `78`, genau diese Anfrage einmal mit langer Wartezeit wiederholen (`ATAT0`, `ATCTM5`, `ATSTFF`, danach `ATST64`, `ATAT1`, `ATCTM1`). **[Rechner]**
- Mehrere Rahmen (bei `ATH0`): erst eine Zeile mit der Länge (3 Hex-Ziffern), dann `0: ...`, `1: ...`. Zusammensetzen und auf die Länge kürzen. **[Rechner]**
- `NO DATA` = keine Antwort. `BUS BUSY`, `CAN ERROR`, `BUS ERROR`, `BUFFER FULL`, `STOPPED` usw. = Bus belegt, nicht "nicht vorhanden". **[Rechner]**
- Fehlerpolitik: 3-mal keine Antwort oder belegt -> 1 Stunde Pause für diese Abfrage. Ablehnung `11`, `12`, `31`, `33` -> Abfrage abschalten.

### Katalogformat
```
obd-cat 1
id|hdr|rsp|req|every|when
soot_m|7E0|7E8|221ABE|60|ign
rpm|7E0|7E8|010C|60|ign
```
- `hdr`/`rsp`: 700 bis 7FF. Leeres `rsp` = `hdr` + 8.
- `every`: 10 bis 86400 s. `when`: `ign` (Zündung) oder `run` (Motor läuft).
- Höchstens 40 Zeilen, 4096 Zeichen, Anfrage höchstens 7 Byte. Keine `AT`-Befehle.

Vorschlag (nicht in der Vorlage): Die Jar baut den Katalog aus den `obd:`-Werten des eigenen Layouts: alle 60 s, `222A..` an das Gateway `710`/`77A`, alles andere an `7E0`/`7E8`.

### Was ankommt

`ObdSink.put` liefert je Katalogzeile `obd.raw.<id>`: die ganze positive Antwort als Hex, z. B. `obd.raw.soot_m` = `621ABE03E8`. Vor dem Rechnen Dienst und Echo abschneiden (Dienst `22`: 6 Zeichen, Dienst `01`: 4). Statt Hex kann `NEG:<Dienst>:<Grund>`, `NONE` oder `BUSY` kommen. Außerdem: `obd.battery_v` (Spannung am Stecker), `obd.plug` (Zustand) und bei der Fehlersuche `obd.ecu.<hdr>.dtc`.

## 4. Nur lesen: die Whitelist

Sie steht **im Code** und prüft jeden Text direkt vor dem Senden. Nicht Erlaubtes wird nie gesendet.

Allgemein: nur druckbare ASCII-Zeichen, kein zweiter Befehl hinter einem Zeilenumbruch, höchstens 40 Zeichen.

| Art | Erlaubt |
|---|---|
| ELM327, nur lokal | `ATZ WS E0 E1 L0 L1 S0 S1 H0 H1 DP DPN RV I @1 @2 IGN CAF0 CAF1 AT0 AT1 AT2 AL NL CFC0 CFC1 AR CTM1 CTM5` |
| ELM327 mit Hex-Wert | `ATSP ATSPA ATST ATSH ATCRA ATCF ATCM ATFCSH ATFCSD ATFCSM` |
| OBD | Dienst `01`, `02`, `09` (mit Kennung), `03`, `07`, `0A` (ohne) |
| UDS | `19` (nur Unterfunktionen 01, 02, 03, 04, 06, 0A), `22` (mit 2-Byte-Kennung) |

Alles andere wird abgelehnt, unter anderem Löschen (04, 14), Sitzungen und Reset (10, 11), Sicherheitszugang (27), Schreiben (2E, 2F), Routinen (31), Steuern (08, 85), `ATPP`, `ATMA`, `ATBRD`, `ATD`. **[Rechner]**

Dieses Projekt liest nur. Baue keine Ausnahme ein.

## 5. Steuergeräte

| Anfrage | Antwort | Gerät |
|---|---|---|
| `7E0` | `7E8` | Motor **[Auto]** |
| `7E1` | `7E9` | Getriebe **[Vermutung: Adresse nach OBD-Schema, nicht einzeln belegt]** |
| `7E4` | `7EC` | Bremse/ESP (meldet sich mit ESP-Kennung) **[Auto]** |
| `710` | `77A` | Gateway **[Auto: Suche und Scan; einzelne Werte siehe unten]** |
| `7DF` | - | Rundruf, bei der Suche auslassen |

Bei Volkswagen/Audi antwortet ein Gerät auf `7xx` außerhalb von `7E0`-`7E7` auf **Anfrage + 0x6A** (`710` -> `77A`).

### Falle Flow Control
Lange Antworten brauchen nach dem ersten Rahmen eine Bestätigung. Der Interpreter schickt sie von selbst an "Antwortadresse - 8". Das stimmt nur für `7E0`-`7E7`. Bei allen anderen Geräten kommt sonst **nur der erste Rahmen** an: abgeschnittene Teilenummern, fehlende Fehlerlisten. (So im Auto beobachtet.)

Lösung für Kopfzeilen, die nicht mit `7E` beginnen:
```
ATSH710
ATCRA77A
ATFCSH710
ATFCSD300000
ATFCSM1
... Anfrage ...
ATFCSM0        (vor dem nächsten 7Ex-Gerät und am Ende)
```
Die Lösung ist eingebaut und getestet **[Rechner]**. Dass im Auto seitdem alle langen Antworten vollständig ankommen, ist nicht einzeln belegt.

## 6. Werte am 2.0 TDI

Kennungen und Umrechnungen stammen großteils aus [OBDb](https://github.com/OBDb) (Lizenz [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)), Liste Audi A5; gekürzt und umgestellt. Die Standard-OBD-Werte folgen der Norm.

Rechnung, wenn nichts anderes steht: **alle Datenbytes als eine Zahl** (höchstes Byte zuerst) x Faktor + Versatz.

### DPF, Motorsteuergerät 7E0: haben geantwortet **[Auto]**

| Wert | Anfrage | Faktor | Rechenbeispiel (Datenbytes -> Ergebnis) |
|---|---|---|---|
| Ruß gemessen (g) | `221ABE` | 0.01 | `03E8` -> 10,0 |
| Ruß berechnet (g) | `222609` | 0.01 | `07D0` -> 20,0 |
| km seit Regeneration | `221ABA` | 0.1 | `05DC` -> 150,0 |
| Liter seit Regeneration | `221AC1` | 0.01 | `03E8` -> 10,0 |
| Stunden seit Regeneration | `221AC3` | 0.001953125 | `0A00` -> 5,0 |
| Ölasche (g) | `221ABD` | 0.00000011921 | `01000000` -> 2,0 |

- Die Faktoren sind nur grob geprüft. Ölasche: `1.1921e-7` passt am Testfahrzeug (etwa 5 g). Ein früherer Stand dieser Seite nannte `1.1921e-6`, das ist zehnmal zu groß. Vor Gebrauch mit einem zweiten Tester vergleichen.
- `221ABE` ist **mit Vorzeichen** (2 Byte): Bei leerem Filter kommt ein kleiner negativer Wert (z. B. `FFF6` = -0,1 g). Auf 0 begrenzen.

### Standard-OBD, 7E0

| Wert | Anfrage | Umrechnung | Stand |
|---|---|---|---|
| Spannung Steuergerät (V) | `0142` | x 0.001 | **[Auto]** (bei laufendem Motor = Generatorspannung) |
| Drehzahl | `010C` | x 0.25 | **[Auto]** |
| Kühlmittel (°C) | `0105` | - 40 | **[Auto]** |
| Fehlercodes Motor | `03` | siehe unten | **[Auto]** |
| Geschwindigkeit (km/h) | `010D` | x 1 | Standardformel, Antwort im Auto nicht belegt |
| Außentemperatur (°C) | `0146` | - 40 | Standardformel |
| km seit Fehler löschen / mit Warnleuchte | `0131` / `0121` | x 1 | Standardformel |

### In der Abfrageliste, Zuordnung oder Umrechnung **nicht bestätigt** **[Vermutung]**

Unbestätigte Kandidaten: erst die Rohantwort ansehen und die Umrechnung mit einem Diagnosegerät prüfen.

| Wert | Gerät | Anfrage | Angenommene Umrechnung |
|---|---|---|---|
| Temperatur vor / nach DPF (°C) | 7E0 | `2211B2` / `2210F9` | x 0.1 - 273.1 |
| Öltemperatur (°C) | 7E0 | `2211BD` | x 0.1 - 273.1 |
| Differenzdruck DPF | 7E0 | `22162F` | offen |
| Raildruck | 7E0 | `22F423` | nach Norm x 10 kPa |
| Abgebrochene Regenerationen | 7E0 | `221AC9` | x 1 |
| Rußgrenze Fahrt / Überladung / Aschegrenze (g) | 7E0 | `221ABB` / `221ABC` / `221ABF` | x 0.01 / x 0.01 / x 0.0078125 (laut OBDb) |
| Regeneration läuft | 7E0 | `018B` | erstes Byte mod 2 |
| Batterie Ruhespannung (V) | 710 | `222A10` | x 0.1 + 9 |
| Batterie Ladezustand (%) | 710 | `222A0C` | x 1 |
| Batterie Innenwiderstand (mOhm) | 710 | `222A0E` | x 0.2 |

Für den Ladedruck gibt es hier keine bestätigte Kennung. `22F449` ist nach Norm die Gaspedalstellung, **nicht** der Ladedruck.

Die Grenzwerte hängen vom Motor ab. Dass genau diese Kennungen sie liefern, ist nicht belegt.

### Beim Testfahrzeug nicht vorhanden **[Auto]**
`015C` (Öltemperatur nach Norm) lieferte nichts.

Andere Motoren haben andere Kennungen. Immer erst die Rohantwort ansehen, dann umrechnen.

## 7. Fehlerspeicher lesen

In der Vorlage startet `requestFullScan()` die Suche, die Rohantworten kommen über `ObdSink` zurück. Start aus dem Menü und Anzeige mit Codes musst du selbst verdrahten. **[Vermutung: so noch nicht gebaut]**

### Ablauf
1. **Suche:** `ATH1`, `ATCM700`, `ATCF700`, `ATST25`, dann je Adresse `700`-`7FF`: `ATSH<id>`, `1901FF` (nur Anzahl, immer ein Rahmen). Wer mit einer Kennung `7xx` antwortet (auch ablehnend), ist da. Danach `ATH0`, `ATCF7E8`, `ATCM7F8`, `ATSH7DF`, `ATAR`, `ATST64`. In Stücken von höchstens 10 s, Arbeitszeit höchstens 90 s. **[Auto]**
2. **Lesen je Gerät:** `1902AF`; beim Motor zusätzlich `03`, `07`, `0A`. Nach 3 Fehlschlägen Gerät überspringen. Arbeitszeit höchstens 180 s. **[Auto]**
3. **Name (optional):** `22F197` Systemname.

### Antworten
- `1902AF` -> `59 02 <Maske>`, dann je Fehler 4 Byte: 2 Byte Code, 1 Byte Fehlerart, 1 Byte Status. Code `000000` ist Füllung. Lange Listen zulassen (die Vorlage nimmt 400 Byte).
- `03` / `07` / `0A` -> `43` / `47` / `4A`, ein Byte Anzahl, dann 2 Byte je Code.
- Codetext: obere 2 Bit = P, C, B, U; nächste 2 Bit = erste Ziffer; Rest hexadezimal (`P0420`).
- Ein Gerät ohne Antwort ist **nicht** "fehlerfrei". Zeige "keine Auskunft".

### Bekannte Lücken **[Auto]**
Die Suche findet nicht unbedingt alle Steuergeräte, die ein Werkstatt-Diagnosegerät sieht, und nicht jedes ist lesbar. Ursache nicht geklärt. Die Liste ist also nicht vollständig.

## 8. Weitere Hinweise

- Nach einem MMI-Neustart kann der Stecker "besetzt" bleiben, weil die alte Verbindung in ihm hängt. Stecker kurz ziehen hilft. **[Auto beobachtet]**
- `ATIGN` (Zündung am Stecker) lieferte nichts Brauchbares. Zündung aus dem DSI nehmen. **[Auto]**
- Der Stecker hat Dauerstrom. Ruhestrom und Schlafverhalten sind nicht gemessen.
- Manche Fahrzeuge überwachen die Diagnosebuchse mit der Alarmanlage. Wirkung eines dauerhaft steckenden Geräts nicht geprüft. **[Vermutung]**
- Werte, die das Auto schon über DSI liefert (Kilometer, Tank, Reichweite), nicht zusätzlich über OBD fragen.
