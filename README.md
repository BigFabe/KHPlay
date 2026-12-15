# KHPlay

KHPlay ist ein inoffizieller Android-Player für Videospielmusik von [KHInsider](https://downloads.khinsider.com/). Auf der Startseite wechselt die animierte Landschaft mit Tageszeit, Jahreszeit und auf Wunsch dem Wetter vor Ort.

## Installation

Lade die signierte APK aus dem [aktuellen Release](https://github.com/BigFabe/KHPlay/releases/latest) und öffne sie auf einem Gerät mit Android 8.0 oder neuer. Die Datei mit der Endung `.sha256` enthält die Prüfsumme.

Die Debug-Version hat eine andere Signatur. Wer sie bereits nutzt, muss sie vor dem Wechsel zur Release-Version deinstallieren. Dabei gehen lokale Einstellungen, Anmeldungen und Hörverlauf verloren. Spätere Release-Versionen lassen sich direkt als Update installieren.

## Wetter am See

Unter **Einstellungen → Wetter am See → Wettervorschau** kannst du Wetter, Jahreszeit und Tageszeit ausprobieren. Für die Polarlichter wähle „Klar“ oder „Frost“ und „Nacht“. Sie sind ein künstlerischer Effekt.

Für das Wetter am eigenen Standort brauchst du [Breezy Weather](https://github.com/breezy-weather/breezy-weather). Richte dort den aktuellen Standort ein und aktiviere unter „Datenaustausch mit anderen Apps“ die Gadgetbridge-Freigabe für KHPlay. Aktualisiere das Wetter in Breezy Weather. KHPlay zeigt unter „Wetter am See“ den Stand der letzten Meldung an.

KHPlay bevorzugt den als aktuell markierten Ort und verwendet sonst den ersten übermittelten Ort. Bei älteren Breezy-Versionen solltest du den aktuellen Standort an die erste Stelle setzen. KHPlay speichert weder Ortsnamen noch Koordinaten und benötigt keine Standortberechtigung. Ohne Meldung oder nach drei Stunden ohne frische Daten richten sich die Szenen nach Kalender und Gerätezeit.

## Musik hören

- Entdecke Neuerscheinungen, zwei Top-100-Listen und ähnliche Alben. Unter „Zuletzt gehört“ findest du die letzten 50 unterschiedlichen Alben. Ein Tipp auf ein Cover öffnet das Album. Der Verlauf bleibt auf dem Gerät.
- Die Mixkarte zeigt den ersten Titel und das Album. Tippe auf die Karte für die Titelliste oder auf Play, um den Mix direkt zu starten.
- Streame bevorzugt in FLAC oder wähle MP3. Der begrenzte Audio-Cache verwaltet sich automatisch. Die App hat keine Downloadfunktion.
- Steuere die Musik im Hintergrund und auf dem Sperrbildschirm. Tippe im Miniplayer auf das Cover, um zum Album zu gelangen.
- Stelle eine Mindestlänge für die automatische Wiedergabe und Shuffle ein. Kürzere Titel kannst du weiterhin manuell auswählen.
- Melde dich optional bei KHInsider an, um deine Lieblingsalben zu synchronisieren. KHInsider kann eine Bestätigung im eingebetteten Browser verlangen.
- Für optionales Scrobbling brauchst du einen [Last.fm-API-Schlüssel und das zugehörige Shared Secret](https://www.last.fm/api/account/create). Die Einrichtung findest du unter Einstellungen.

Die App ist auf Deutsch und Englisch verfügbar. Inhalte und Verfügbarkeit hängen von KHInsider ab. Musik und Cover gehören den jeweiligen Rechteinhabern. Die Schriftart Nunito steht unter der [SIL Open Font License](app/src/main/assets/Nunito-OFL.txt).

## Entwicklung

Für den Build werden JDK 21, das Android SDK mit Plattform 37 und die Build Tools 37.0.0 benötigt. Lege den SDK-Pfad mit `ANDROID_HOME` oder in `local.properties` fest.

```sh
./gradlew :app:test :app:lintRelease :app:assembleDebug
```

Die Landschaften sind im Projekt enthalten. Mit Python und Pillow kannst du sie über `python3 tools/art.py` neu erzeugen.

## Releases

Veröffentliche auf GitHub ein Release mit einem neuen Versions-Tag wie `v0.2.0`. Der [Workflow](.github/workflows/release.yml) testet und baut den getaggten Stand. Der Versionsname stammt aus dem Tag, der Android-Versionscode aus der fortlaufenden Workflow-Nummer plus eins. Ein separater Job signiert die APK, prüft das Zertifikat und lädt APK und SHA-256-Prüfsumme zum Release hoch.

Der Signaturjob verwendet die Actions-Secrets `ANDROID_KEYSTORE_BASE64` und `ANDROID_KEYSTORE_PASSWORD` mit dem Schlüsselalias `khplay`. Für eigene Builds mit einem anderen Schlüssel muss auch der erwartete Zertifikatsfingerabdruck im Workflow angepasst werden.
