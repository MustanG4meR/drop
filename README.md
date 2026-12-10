# DROP – Android

Puzzlespiel (Remake-Idee von „Swing“, 1997). Das Spiel selbst ist eine HTML-Seite in `app/src/main/assets/index.html`, die Android-Hülle (`MainActivity.java`) zeigt sie im WebView und kümmert sich um Werbung, Einwilligung und Vibration.

## Bauen (GitHub Actions)

1. Dieses Verzeichnis als Repository `drop` auf GitHub hochladen. Für die kostenlose Datenschutz-Seite über GitHub Pages muss das Repository **öffentlich** sein (der Schlüssel ist nicht enthalten).
2. **Settings → Secrets and variables → Actions → New repository secret**:
   - `DROP_KEYSTORE_BASE64` – Inhalt von `release.jks` als Base64
     (Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks")) | Set-Clipboard`)
   - `DROP_KEYSTORE_PASSWORD` – Passwort aus `LIESMICH.txt`
3. **Actions → Android-Build → Run workflow**. Nach ca. 5 Minuten liegt unter „Artifacts“ eine ZIP mit
   - `app-release.aab` → für Google Play
   - `app-release.apk` → zum direkten Installieren auf dem Handy

Der Schlüssel `release.jks` gehört **nie** ins Repository (`.gitignore` schließt ihn aus).

## Vor der Veröffentlichung ändern

| Datei | Was |
|---|---|
| `app/src/main/res/values/ads.xml` | Die drei Test-IDs durch die eigenen AdMob-IDs ersetzen |
| `app/build.gradle` | `applicationId` festlegen (nach dem ersten Upload endgültig), bei jedem Update `versionCode` +1 |
| `docs/` und Spiel (`CONFIG` in `game.js`) | Name, Anschrift, E-Mail für Impressum und Datenschutz |
| `docs/app-ads.txt` | `pub-XXXXXXXXXXXXXXXX` durch die eigene AdMob-Publisher-ID ersetzen |

## Datenschutz-Seite (GitHub Pages)

**Settings → Pages → Branch `main`, Ordner `/docs`**. Danach ist die Datenschutzerklärung unter
`https://<benutzername>.github.io/drop/datenschutz.html` erreichbar. Diese Adresse kommt in die Play Console.

`app-ads.txt` wirkt nur im Hauptverzeichnis einer Domain. Dafür später ein zweites Repository `<benutzername>.github.io` anlegen und die Datei dort ablegen. Für den Start ist sie nicht Pflicht.

## Eigene Werbung niemals antippen

Beim Testen auf dem eigenen Handy das Gerät in AdMob als Testgerät eintragen oder die Test-IDs nutzen. Klicks auf eigene echte Anzeigen führen zur Sperre des AdMob-Kontos.
