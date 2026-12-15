<p align="center">
  <img src="docs/lake.gif" width="576" alt="KHPlay — eine Katze mit Kopfhörern beobachtet die Polarlichter vom verschneiten Steg aus">
</p>

<p align="center">
  Ein inoffizieller Android-Player für Videospielmusik von <a href="https://downloads.khinsider.com/">KHInsider</a>.<br>
  <a href="https://github.com/BigFabe/KHPlay/releases/latest"><strong>Aktuelle APK herunterladen</strong></a> · Android 8.0+ · <a href="README.md">English</a>
</p>

# Musik hören

Lade im aktuellen Release unter **Assets** die signierte `.apk` herunter und öffne sie auf deinem Handy. Die passende `.sha256` enthält die Prüfsumme. KHPlay übernimmt die Systemsprache und verwendet bei nicht unterstützten Sprachen Englisch. Unter **Einstellungen → Sprache** kannst du Deutsch oder Englisch fest auswählen.

Suche nach einem Spiel oder Soundtrack, stöbere in neuen Alben und zwei Top-100-Listen oder entdecke auf der Albumseite ähnliche Musik.

- **Mix** zeigt den ersten Titel, sein Album und die Anzahl der Stücke. Tippe auf die Karte für die Titelliste. Play startet den angezeigten Titel, auch bei eingeschalteter Zufallswiedergabe.
- **Zuletzt gehört** merkt sich die letzten 50 verschiedenen Alben auf deinem Gerät. Ein Tipp auf das Cover öffnet das Album. Auch im Miniplayer kommst du über das Cover zum aktuellen Album.
- **Wiedergabe** funktioniert im Hintergrund und lässt sich auf dem Sperrbildschirm steuern. Mit einer Mindestlänge überspringst du kurze Jingles bei automatischer Wiedergabe und Shuffle. Du kannst sie weiterhin einzeln antippen.
- **Audioformat** ist standardmäßig FLAC, sofern verfügbar. Mit MP3 sparst du mobile Daten. Der Audio-Cache ist standardmäßig 4 GB groß. Wenn er voll ist, entfernt KHPlay ältere Audiodaten. Die App streamt Musik und bietet keine Downloads an.

Melde dich bei KHInsider an, wenn du deine Lieblingsalben synchronisieren möchtest. KHInsider kann dafür eine Bestätigung im eingebetteten Browser verlangen. Für optionales Last.fm-Scrobbling trägst du in den Einstellungen deinen [API-Schlüssel und das zugehörige Shared Secret](https://www.last.fm/api/account/create) ein.

# Ein Jahr am See

![Frühlingsblüten im Morgenlicht, die angelnde Katze im Sommer und eine beleuchtete Hütte am Herbstabend](docs/seasons.png)

Der See verändert sich mit der Uhrzeit, den Jahreszeiten und dem Wetter. Regen fällt aufs Wasser, Nebel zieht vor der Hütte vorbei und bei Hitze flimmert die Luft über dem Ufer. Nachts schaut die Katze in die Sterne oder schläft am Fenster. Die Polarlichter sind Teil der Illustration.

## Wetter am eigenen Standort

1. Richte in [Breezy Weather](https://github.com/breezy-weather/breezy-weather) deinen aktuellen Standort ein.
2. Aktiviere dort unter „Datenaustausch mit anderen Apps“ die Gadgetbridge-Freigabe für KHPlay und aktualisiere das Wetter.
3. Unter **Wetter am See** in KHPlay siehst du, wann die letzten Wetterdaten erfasst wurden.

KHPlay verwendet den als aktuell markierten Ort, sonst den ersten übermittelten Ort. Setze bei älteren Breezy-Versionen deinen Standort an die erste Stelle. KHPlay benötigt keine Standortberechtigung und speichert weder Ortsnamen noch Koordinaten. Ohne Meldung oder nach drei Stunden ohne frische Daten richten sich die Szenen nach Kalender und Gerätezeit.

# Entwicklung und Releases

Installiere JDK 21, die Android-SDK-Plattform 37 und die Build Tools 37.0.0. Setze `ANDROID_HOME` oder `sdk.dir` in `local.properties` auf den SDK-Pfad.

```sh
./gradlew :app:test :app:lintRelease :app:assembleDebug
```

Die Grafiken sind im Projekt enthalten. Mit Python und Pillow kannst du die Landschaften und Figuren über [`python3 tools/art.py`](tools/art.py) neu erzeugen.

> [!WARNING]
> Debug- und Release-APK haben unterschiedliche Signaturen. Beim Wechsel zur Release-Version musst du die Debug-App deinstallieren. Dabei gehen lokale Einstellungen, Anmeldungen und Hörverlauf verloren. Spätere Releases kannst du direkt als Update installieren.

<details>
<summary>Signiertes Release veröffentlichen</summary>

Veröffentliche auf GitHub ein Release mit einem neuen Tag wie `v0.2.1`. Der [Release-Workflow](.github/workflows/release.yml) testet und baut den getaggten Stand. Der Versionsname stammt aus dem Tag, der Android-Versionscode aus der fortlaufenden Workflow-Nummer plus eins.

Ein separater Job signiert die APK, prüft das Zertifikat und lädt die APK samt SHA-256-Prüfsumme zum Release hoch. Er verwendet die Actions-Secrets `ANDROID_KEYSTORE_BASE64` und `ANDROID_KEYSTORE_PASSWORD` mit dem Schlüsselalias `khplay`. Für eigene Builds mit einem anderen Schlüssel musst du auch den erwarteten Zertifikatsfingerabdruck im Workflow anpassen.

</details>

---

Inhalte und Verfügbarkeit hängen von KHInsider ab. Musik und Cover gehören den jeweiligen Rechteinhabern. Die Schriftart Nunito steht unter der [SIL Open Font License](app/src/main/assets/Nunito-OFL.txt).
