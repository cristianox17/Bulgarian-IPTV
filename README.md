# Balkan TV – Android TV & Amazon Fire TV IPTV-Player

> [!NOTE]
> **KI-Hinweis:** Dieses Projekt (Architektur, Kotlin-Quellcode, TV-Benutzeroberfläche, Gradle-Konfiguration, Tests und Dokumentation) wurde mithilfe von **Künstlicher Intelligenz (Google Antigravity)** nach den Anforderungen, Ideen und Praxistests des Repository-Inhabers erstellt und iterativ weiterentwickelt.

**Balkan TV** ist eine schlanke, werbefreie Android-TV- und Amazon-Fire-TV-Anwendung in deutscher Sprache, die speziell für den **Amazon Fire TV Stick 4K** und die Bedienung per Fernbedienung (D-Pad) entwickelt wurde.

Die App konzentriert sich ausschließlich auf **bulgarische Fernsehsender** und kombiniert zwei offizielle Quellen:
1. **Dynamische bulgarische IPTV-Senderliste** von IPTV-org
2. **Dedizierter NOVA-Live-Bereich** mit dem offiziellen Webplayer von NOVA Bulgaria

---

## Inhaltsverzeichnis

- [Funktionen](#funktionen)
- [Offizielle Datenquellen](#offizielle-datenquellen)
- [Steuerung mit der Fire TV Fernbedienung](#steuerung-mit-der-fire-tv-fernbedienung)
- [APK selbst erstellen (Build-Anleitung)](#apk-selbst-erstellen-build-anleitung)
- [Installation auf dem Amazon Fire TV Stick 4K](#installation-auf-dem-amazon-fire-tv-stick-4k)
- [Fehlerbehebung bei Wiedergabeproblemen](#fehlerbehebung-bei-wiedergabeproblemen)
- [Hinweise zur Stream-Verfügbarkeit & Grenzen](#hinweise-zur-stream-verfügbarkeit--grenzen)

---

## Funktionen

- **Startseite (Home):** Dunkles Streaming-Design (`#090D16` / `#111827` / `#20283A` / `#62D6A5`), hervorgehobener **NOVA LIVE**-Bereich, Schnellzugriff auf **LIVE TV**, **FAVORITEN** und **EINSTELLUNGEN** sowie dynamische Sender-Vorschau.
- **Zweispaltiger Live-TV-Bildschirm:**
  - **Links:** Scrollbare Liste aller bulgarischen Sender mit Originalnamen, Logos (oder sauberer Text-Kachel als Fallback) und deutlichem Fokusrahmen.
  - **Rechts:** AndroidX Media3 ExoPlayer mit HLS-, MPEG-DASH- und progressiver HTTP-Unterstützung, Ladeanzeige, deutschen Fehlermeldungen, Neuversuch-Button, Pause/Play, Favoriten-Button und Vollbildmodus.
- **NOVA · Offizieller Livestream:** Eigene Vollbild-Aktivität (`NovaActivity`) mit Hardware-beschleunigtem Android WebView, JavaScript, DOM-Storage, Drittanbieter-Cookies, HTML5-Vollbildvideo, sauberer Zurück-Navigation und Fallback-Option **„Im Browser öffnen“** (z. B. Amazon Silk).
- **Favoriten:** Lokale Speicherung über Jetpack DataStore.
- **Einstellungen:** Manuelle Playlist-Aktualisierung, Anzeige der Quellen & App-Version, Favoriten zurücksetzen sowie Wiedergabeoptionen (letzten Sender automatisch starten, automatischer Neuversuch).
- **Datenschutz & Schlankheit:** Keine Werbung, kein Tracking, keine Analyse-SDKs, keine Abonnements.

---

## Offizielle Datenquellen

- **Bulgarische IPTV-Playlist (IPTV-org):**  
  `https://iptv-org.github.io/iptv/countries/bg.m3u`  
  Die Playlist wird beim App-Start dynamisch im Hintergrund geladen und geparst (`#EXTM3U`, `#EXTINF`, `tvg-id`, `tvg-name`, `tvg-logo`, `group-title`, `http-user-agent`, `http-referrer`, `#EXTVLCOPT`). Es sind keine Senderlisten fest im Code hinterlegt.
- **NOVA Bulgaria offizieller Webplayer:**  
  `https://nova.bg/live`  
  Der offizielle Player wird direkt geöffnet. Es werden keine inoffiziellen Stream-URLs erfunden oder ausgelesen.

---

## Steuerung mit der Fire TV Fernbedienung

| Taste | Funktion |
| --- | --- |
| **Hoch / Runter / Links / Rechts (D-Pad)** | Navigation zwischen Menü, Senderliste und Player-Steuerung |
| **OK / Auswählen** | Sender starten, Button auslösen oder Bereich öffnen |
| **Play / Pause** | Laufenden Live-Stream pausieren oder fortsetzen |
| **Zurück (Back)** | Vollbild beenden → von Unterseiten zur Startseite zurückkehren → aus NOVA Live zur Startseite zurückkehren; auf der Startseite 2× drücken zum Beenden der App |

---

## APK selbst erstellen (Build-Anleitung)

### Voraussetzungen

- **JDK 17** (oder JDK 21 mit Java-17-Zielkompilierung)
- **Android SDK** (Compile SDK 35, Build Tools 35.0.0)
- Optional: **Android Studio Ladybug** oder neuer

### Über die Kommandozeile (Linux / macOS / Windows)

```bash
# 1. Projektverzeichnis öffnen
cd Bulgarian-IPTV

# 2. Unit-Tests ausführen
./gradlew testDebugUnitTest

# 3. Debug-APK erstellen
./gradlew assembleDebug
```

Die fertige APK liegt anschließend unter:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Über Android Studio

1. Projektverzeichnis in Android Studio öffnen (**File → Open**).
2. Gradle-Synchronisierung abwarten.
3. Menü **Build → Build Bundle(s) / APK(s) → Build APK(s)** wählen.

---

## Installation auf dem Amazon Fire TV Stick 4K

### Schritt 1: Entwickleroptionen auf dem Fire TV Stick aktivieren

1. Auf dem Fire TV Startbildschirm zu **Einstellungen** (Zahnrad-Symbol) navigieren.
2. **Mein Fire TV** → **Info** öffnen.
3. Den Eintrag **Fire TV Stick 4K** markieren und **7× schnell hintereinander auf OK** drücken, bis die Meldung *„Du bist jetzt ein Entwickler“* erscheint.
4. Eine Ebene zurückgehen und **Entwickleroptionen** öffnen.
5. **ADB-Debugging** aktivieren (falls Installation über ADB gewünscht).
6. **Apps unbekannter Herkunft** öffnen und für die gewünschte Transfer-App (z. B. *Downloader* oder *Send Files to TV*) aktivieren.

### Schritt 2: APK auf den Fire TV Stick übertragen und installieren

#### Methode A: Installation über ADB im lokalen WLAN (empfohlen)

1. IP-Adresse des Fire TV Sticks unter **Einstellungen → Mein Fire TV → Info → Netzwerk** ablesen (z. B. `192.168.178.42`).
2. Auf dem PC/Mac im selben WLAN ausführen:

```bash
adb connect 192.168.178.42:5555
adb install -r Balkan-TV.apk
```

3. Auf dem Fernseher ggf. die ADB-Autorisierung mit **OK** bestätigen.

#### Methode B: Lokale Übertragung über „Send Files to TV“

1. Die App **Send Files to TV** aus dem Amazon Appstore auf dem Fire TV Stick und auf dem Smartphone/PC installieren.
2. Auf dem Fire TV **Receive** wählen und vom Smartphone/PC die Datei `Balkan-TV.apk` senden.
3. Anschließend die übertragene APK über einen Dateimanager auf dem Fire TV öffnen und **Installieren** wählen.

---

## Fehlerbehebung bei Wiedergabeproblemen

- **„Dieser Sender ist momentan nicht verfügbar.“ / „Stream konnte nicht geladen werden.“**  
  - Drücke auf **Erneut versuchen** oder **Neu laden**.
  - Aktualisiere unter **Einstellungen → Senderliste aktualisieren** die IPTV-org Playlist.
  - Manche öffentliche bulgarische Streams sind zeitweise offline, überlastet oder nur innerhalb Bulgariens abrufbar (Geo-Sperre).
- **NOVA Live lädt nicht oder Video startet nicht im WebView:**  
  - Prüfe zunächst, ob auf der Seite ein Cookie-Hinweis bestätigt werden muss.
  - Nutze oben rechts in der NOVA-Ansicht den Button **„Im Browser öffnen“**, um `https://nova.bg/live` im offiziellen Fire TV Browser (**Amazon Silk**) zu öffnen.
  - Beachte, dass NOVA für bestimmte Sendungen regionale Beschränkungen (Geo-Blocking außerhalb Bulgariens) anwenden kann.
- **Kein Bild, aber Ton (oder ruckelnde Wiedergabe):**  
  - Prüfe deine WLAN-Verbindung am Fire TV Stick 4K (5-GHz-WLAN empfohlen).
  - Starte den Stream über **Neu laden** neu.

---

## Hinweise zur Stream-Verfügbarkeit & Grenzen

- Die Verfügbarkeit, Bildqualität, Stabilität und eventuelle Geo-Sperren der einzelnen IPTV-Streams liegen vollständig in der Verantwortung der jeweiligen Sender und öffentlichen Stream-Anbieter – nicht der App Balkan TV.
- Die App wurde mit automatisierten Unit-Tests (Playlist-Parsing, Caching, Fehlerbehandlung) sowie einem vollständigen Android-Gradle-Build geprüft. Mangels physischem Fire TV Stick 4K bzw. Android-TV-Emulator in der Build-Umgebung sollten Live-Video-Decodierung (Media3 ExoPlayer), WebView-Wiedergabe auf `nova.bg/live` sowie das D-Pad-Verhalten direkt auf dem Zielgerät verifiziert werden.