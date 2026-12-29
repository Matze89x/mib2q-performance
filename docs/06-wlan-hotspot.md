**English** · [Deutsche Fassung weiter unten](#deutsch)

# Getting the OBD2 adapter into the MMI's Wi-Fi hotspot

Goal: the MMI is the hotspot, the adapter joins it as a client, and the jar opens a TCP connection from the MMI to the adapter (port 35000).

```
MMI (hotspot, jar)  <---- Wi-Fi ---->  OBD2 adapter (client) ---- CAN ---- car
```

Markers: **[car]** tested in the car, **[desktop-tested only]** desktop-tested only, **[assumption]** not checked.

**Passwords do not belong anywhere:** not in source code, scripts, logs, screenshots or the chat with the AI. You read the hotspot key yourself in your MMI's Wi-Fi/hotspot settings and type it in yourself.

## 1. Requirements

- An adapter that can join another Wi-Fi network as a **client** ("STA mode"). Tested: Vgate iCar Pro WiFi with a Hi-Flying HF-LPT230 module. **[car]** Many simple ELM327 adapters can only provide their own Wi-Fi. **[assumption]**
- The adapter can only do **2.4 GHz**. The hotspot must transmit there.
- The hotspot name must **not contain a comma**, the adapter rejects it (`+ERR=-4`). **[desktop-tested only]**
- The adapter remembers only **one** target network. It is retained without power. **[desktop-tested only]**
- Wi-Fi hotspot switched on in the MMI. This guide does not describe the exact menu path; it is in the car's owner's manual.
- A computer with Wi-Fi (tested: Mac).

## 2. Setting up the adapter

The method below uses the Wi-Fi module's command interface over **UDP port 48899**. This is how the adapter was brought into another network. **[desktop-tested only]** It then joined the MMI hotspot and was given an address there. **[car]**

1. Power the adapter (in the car with the ignition on).
2. Connect the computer to the **adapter's own Wi-Fi** (the factory name is in its manual). There the adapter has the factory address `192.168.0.10`.
3. Send commands. The following script asks for the network name and key; the key is not displayed and not stored. (Shortened version of the script that was used; this short form itself was not run.)

```bash
#!/bin/bash
IP=192.168.0.10
read -r -p "Name of the MMI hotspot: " NAME
read -r -s -p "Key (from the MMI settings): " KEY; echo

read -r -s -p "Login word of the Wi-Fi module (see its manual): " WORD; echo

udp() {   # one session: login, then the commands
  { printf '%s' "$WORD"; sleep 1; printf '+ok'; sleep 1
    for c in "$@"; do printf '%s\r' "$c"; sleep 1.5; done
    sleep 1; } | nc -u -w 8 "$IP" 48899 | tr -d '\r'
}

# 1. write the name and read it back
udp "AT+WSSSID=$NAME" 'AT+WSSSID'
read -r -p "Is the name above exactly right? (j/n, j = yes) " ok; [ "$ok" = j ] || exit 1

# 2. key, address via DHCP, mode
udp "AT+WSKEY=WPA2PSK,AES,$KEY" 'AT+WANN=DHCP,0' 'AT+WMODE=APSTA' >/dev/null
unset KEY

# 3. check, then restart the adapter
udp 'AT+WMODE' 'AT+WSSSID' 'AT+WANN'
udp 'AT+Z'
```

- `APSTA` = client in the MMI network **and** its own Wi-Fi remains as a way back.
- If the target network is not in range at the moment, the adapter can only be reached through its own Wi-Fi. That is normal.
- To change the target network: do the same again.
- The adapter also has a web interface (port 80, with a login according to its manual). Setting it up that way has not been tested. **[assumption]**

### Security
An ELM327 does not ask who is talking to it. Anyone in its Wi-Fi or in the same hotspot can send commands to the car; the jar's whitelist does **not** protect against that. In `APSTA` mode, the adapter's own Wi-Fi also stays open, as it does from the factory. Therefore: set a password for its own Wi-Fi in the web interface, only let people you trust into the hotspot, unplug the adapter when the car stands for a longer time. **[assumption: not tested in detail]**

## 3. Checking in the car

1. Plug the adapter into the OBD2 socket, ignition on, MMI hotspot on.
2. Wait 1 to 2 minutes.
3. As a test, connect a computer or phone to the MMI hotspot and find the adapter's address. Then query the voltage (read-only):

```bash
(printf 'ATRV\r'; sleep 3) | nc -G 3 <adapter-address> 35000
```

Something like `12.4V >` is expected. **[car, from the Mac]** On Linux use `-w 3` instead of `-G 3`. Then close the connection, otherwise the adapter is occupied for the jar.

## 4. How the jar finds the adapter

The MMI assigns the address (DHCP), it is not fixed. Order:

1. Address set by hand (then no search).
2. The address that worked last.
3. Addresses from the hotspot's lease list, `/ramdisk/dnsmasq.leases`. **[assumption: whether the file is readable there is not proven]**
4. Knocking via TCP on port 35000 at all addresses `.2` to `.254` in the hotspot's network.

**Finding out the network:** connect a phone to the MMI hotspot and look at the router address in the Wi-Fi details. The first three numbers (with a dot at the end) are the search prefix in the jar. Do not take it over unchecked from someone else's code.

Important when searching:
- An address with no device often **never** answers, and the old Java interface has no time limit. Therefore use many daemon threads at the same time with limited waiting (be careful in the MMI: 32; without `setMaxParallel(32)` the template uses 128), at most 3 s per batch.
- Only count addresses that were actually tried. Report "not found" only after the whole range.
- On the computer in the MMI hotspot, the search found the real adapter after about 3.5 s (128 threads). **[desktop-tested only]** Duration and reliability in the MMI itself have not been measured.
- No searching via UDP from the MMI: its firewall presumably discards the replies. **[assumption]**
- TCP from the MMI's Java environment to the adapter works. **[car]**
- Search sparingly when there is no adapter. This connection is **not** included in the template, you build it yourself. The reference knows two modes: "after start" (begin 10 s after ignition on, give up after 5 minutes) and "with ignition" (default: keeps searching, but throttled; after 3 minutes the whole address range at most every 60 s, after 15 minutes at most every 300 s). **[desktop-tested only]**

Useful settings in the menu: address automatic or by hand, search (with ignition / only after start / only by hand), waiting time, interval, duration, "Reconnect", "Disconnect", display of status and address.

A fixed address in the adapter (`AT+WANN=static,...`) is possible but not tested; it would have to lie outside the MMI's lease range, which we do not know. **[assumption]**

## 5. Troubleshooting

| Observation | Likely cause | Remedy |
|---|---|---|
| Adapter does not appear in the hotspot | wrong key or name, 5 GHz, comma in the name | check via the adapter's own Wi-Fi (`AT+WSSSID`, `AT+WMODE`, `AT+WANN`), write again |
| `+ERR=-4` for the name | comma in the network name | rename the hotspot |
| Jar reports "not found", computer reaches it | wrong search prefix, search given up | check the prefix, "Reconnect", address by hand |
| "Busy" / connected but no answer | phone app or an old connection is stuck in the adapter (observed after an MMI restart **[car]**) | close the app, briefly unplug the adapter |
| `nc` returns nothing at all | connection closed too early | keep it open with `sleep` |
| Voltage arrives, vehicle values do not | ignition off, or the identifier is not supported | ignition on; look at the raw response (`05-obd-stecker.md`) |
| Address has changed | DHCP | normal; the search finds it again |
| Adapter cannot be reached at all any more | configured wrongly | use its own Wi-Fi (`192.168.0.10`, stays with `APSTA`); otherwise factory reset according to the manufacturer |

---

# Deutsch

# OBD2-Stecker in den WLAN-Hotspot des MMI bringen

Ziel: Das MMI ist der Hotspot, der Stecker meldet sich dort als Teilnehmer an, die Jar öffnet aus dem MMI eine TCP-Verbindung zum Stecker (Port 35000).

```
MMI (Hotspot, Jar)  <---- WLAN ---->  OBD2-Stecker (Teilnehmer) ---- CAN ---- Auto
```

Kennzeichnung: **[Auto]** im Auto erprobt, **[Rechner]** nur am Rechner geprüft, **[Vermutung]** nicht geprüft.

**Passwörter gehören nirgends hin:** nicht in Quelltext, Skripte, Protokolle, Bildschirmfotos oder den Chat mit der KI. Den Schlüssel des Hotspots liest du selbst in den WLAN-/Hotspot-Einstellungen deines MMI ab und tippst ihn selbst ein.

## 1. Voraussetzungen

- Stecker, der als **Teilnehmer** in ein fremdes WLAN gehen kann ("STA-Modus"). Erprobt: Vgate iCar Pro WiFi mit Modul Hi-Flying HF-LPT230. **[Auto]** Viele einfache ELM327-Stecker können nur eigenes WLAN. **[Vermutung]**
- Der Stecker kann nur **2,4 GHz**. Der Hotspot muss dort funken.
- Im Namen des Hotspots darf **kein Komma** stehen, der Stecker lehnt es ab (`+ERR=-4`). **[Rechner]**
- Der Stecker merkt sich nur **ein** Zielnetz. Es bleibt ohne Strom erhalten. **[Rechner]**
- WLAN-Hotspot im MMI eingeschaltet. Den genauen Menüweg beschreibt diese Anleitung nicht; er steht in der Bedienungsanleitung des Autos.
- Ein Rechner mit WLAN (erprobt: Mac).

## 2. Stecker einrichten

Der Weg unten nutzt die Befehlsschnittstelle des WLAN-Moduls über **UDP Port 48899**. So wurde der Stecker in ein fremdes Netz gebracht. **[Rechner]** Dem MMI-Hotspot ist er danach beigetreten und bekam dort eine Adresse. **[Auto]**

1. Stecker mit Strom versorgen (im Auto mit Zündung an).
2. Rechner mit dem **eigenen WLAN des Steckers** verbinden (Werksname steht in seiner Anleitung). Der Stecker hat dort die Werksadresse `192.168.0.10`.
3. Befehle senden. Das folgende Skript fragt Netzname und Schlüssel ab, der Schlüssel wird nicht angezeigt und nicht gespeichert. (Gekürzte Fassung des benutzten Skripts; diese Kurzform selbst wurde nicht ausgeführt.)

```bash
#!/bin/bash
IP=192.168.0.10
read -r -p "Name des MMI-Hotspots: " NAME
read -r -s -p "Schluessel (aus den MMI-Einstellungen): " KEY; echo

read -r -s -p "Anmeldewort des WLAN-Moduls (steht in dessen Anleitung): " WORD; echo

udp() {   # eine Sitzung: Anmeldung, dann die Befehle
  { printf '%s' "$WORD"; sleep 1; printf '+ok'; sleep 1
    for c in "$@"; do printf '%s\r' "$c"; sleep 1.5; done
    sleep 1; } | nc -u -w 8 "$IP" 48899 | tr -d '\r'
}

# 1. Name schreiben und zuruecklesen
udp "AT+WSSSID=$NAME" 'AT+WSSSID'
read -r -p "Steht der Name oben exakt richtig? (j/n) " ok; [ "$ok" = j ] || exit 1

# 2. Schluessel, Adresse per DHCP, Modus
udp "AT+WSKEY=WPA2PSK,AES,$KEY" 'AT+WANN=DHCP,0' 'AT+WMODE=APSTA' >/dev/null
unset KEY

# 3. pruefen, dann Neustart des Steckers
udp 'AT+WMODE' 'AT+WSSSID' 'AT+WANN'
udp 'AT+Z'
```

- `APSTA` = Teilnehmer im MMI-Netz **und** eigenes WLAN bleibt als Rückweg.
- Ist das Zielnetz gerade nicht in Reichweite, bleibt der Stecker nur über sein eigenes WLAN erreichbar. Das ist normal.
- Zielnetz ändern: dasselbe noch einmal.
- Der Stecker hat auch eine Weboberfläche (Port 80, mit Anmeldung laut seiner Anleitung). Die Einrichtung darüber ist nicht erprobt. **[Vermutung]**

### Sicherheit
Ein ELM327 fragt nicht, wer mit ihm spricht. Wer in seinem WLAN oder im selben Hotspot ist, kann Befehle ans Auto schicken; die Whitelist der Jar schützt davor **nicht**. Im Modus `APSTA` bleibt außerdem das eigene WLAN des Steckers offen, wie ab Werk. Deshalb: in der Weboberfläche ein Kennwort für das eigene WLAN setzen, nur Vertraute in den Hotspot lassen, den Stecker bei längerem Stehen ziehen. **[Vermutung: nicht im Einzelnen erprobt]**

## 3. Im Auto prüfen

1. Stecker in die OBD2-Buchse, Zündung an, MMI-Hotspot an.
2. 1 bis 2 Minuten warten.
3. Zur Probe Rechner oder Handy in den MMI-Hotspot und die Adresse des Steckers suchen. Dann die Spannung abfragen (nur lesend):

```bash
(printf 'ATRV\r'; sleep 3) | nc -G 3 <adresse-des-steckers> 35000
```

Erwartet wird etwas wie `12.4V >`. **[Auto, vom Mac aus]** Unter Linux `-w 3` statt `-G 3`. Danach die Verbindung schließen, sonst ist der Stecker für die Jar besetzt.

## 4. Wie die Jar den Stecker findet

Die Adresse vergibt das MMI (DHCP), sie ist nicht fest. Reihenfolge:

1. Von Hand eingestellte Adresse (dann keine Suche).
2. Zuletzt funktionierende Adresse.
3. Adressen aus der Vergabeliste des Hotspots, `/ramdisk/dnsmasq.leases`. **[Vermutung: ob die Datei dort lesbar ist, nicht belegt]**
4. Anklopfen per TCP auf Port 35000 bei allen Adressen `.2` bis `.254` im Netz des Hotspots.

**Netz herausfinden:** Handy in den MMI-Hotspot, in den WLAN-Details die Router-Adresse ansehen. Die ersten drei Zahlen (mit Punkt am Ende) sind das Such-Präfix in der Jar. Nicht ungeprüft aus fremdem Code übernehmen.

Wichtig beim Suchen:
- Eine Adresse ohne Gerät antwortet oft **nie**, die alte Java-Schnittstelle hat kein Zeitlimit. Deshalb viele Daemon-Threads gleichzeitig mit begrenztem Warten (im MMI vorsichtig: 32; die Vorlage nimmt ohne `setMaxParallel(32)` 128), je Stapel höchstens 3 s.
- Nur wirklich versuchte Adressen zählen. "Nicht gefunden" erst nach dem ganzen Bereich.
- Am Rechner im MMI-Hotspot fand die Suche den echten Stecker nach etwa 3,5 s (128 Threads). **[Rechner]** Dauer und Zuverlässigkeit im MMI selbst sind nicht gemessen.
- Kein Suchen per UDP aus dem MMI: vermutlich verwirft seine Firewall die Antworten. **[Vermutung]**
- TCP aus der MMI-Java-Umgebung zum Stecker funktioniert. **[Auto]**
- Ohne Stecker sparsam suchen. Diese Anbindung liegt der Vorlage **nicht** bei, du baust sie selbst. Das Vorbild kennt zwei Arten: "nach Start" (10 s nach Zündung an beginnen, nach 5 Minuten aufgeben) und "bei Zündung" (Standard: sucht weiter, aber gedrosselt; den ganzen Adressbereich nach 3 Minuten höchstens alle 60 s, nach 15 Minuten höchstens alle 300 s). **[Rechner]**

Sinnvolle Einstellungen im Menü: Adresse automatisch oder von Hand, Suche (bei Zündung / nur nach Start / nur von Hand), Wartezeit, Abstand, Dauer, "Neu verbinden", "Trennen", Anzeige von Zustand und Adresse.

Eine feste Adresse im Stecker (`AT+WANN=static,...`) ist möglich, aber nicht erprobt; sie müsste außerhalb des Vergabebereichs des MMI liegen, den wir nicht kennen. **[Vermutung]**

## 5. Fehlersuche

| Beobachtung | Wahrscheinliche Ursache | Abhilfe |
|---|---|---|
| Stecker taucht nicht im Hotspot auf | Schlüssel oder Name falsch, 5 GHz, Komma im Namen | über das eigene WLAN des Steckers prüfen (`AT+WSSSID`, `AT+WMODE`, `AT+WANN`), neu schreiben |
| `+ERR=-4` beim Namen | Komma im Netznamen | Hotspot umbenennen |
| Jar meldet "nicht gefunden", Rechner erreicht ihn | falsches Such-Präfix, Suche aufgegeben | Präfix prüfen, "Neu verbinden", Adresse von Hand |
| "Besetzt" / verbunden, aber keine Antwort | Handy-App oder alte Verbindung hängt im Stecker (nach MMI-Neustart beobachtet **[Auto]**) | App schließen, Stecker kurz ziehen |
| `nc` liefert gar nichts | Verbindung zu früh geschlossen | mit `sleep` offen halten |
| Spannung kommt, Fahrzeugwerte nicht | Zündung aus, oder Kennung wird nicht unterstützt | Zündung an; Rohantwort ansehen (`05-obd-stecker.md`) |
| Adresse hat sich geändert | DHCP | normal; die Suche findet ihn wieder |
| Stecker ist gar nicht mehr erreichbar | falsch eingestellt | sein eigenes WLAN nutzen (`192.168.0.10`, bleibt bei `APSTA`); sonst Werksreset laut Hersteller |
