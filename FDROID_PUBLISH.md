# Pubblicare LWS+ su F-Droid

F-Droid è un repository di app Android completamente open source.  
A differenza del Play Store, F-Droid **compila il sorgente** del progetto dai propri server anziché accettare un APK pre-compilato — questo garantisce la riproducibilità e l'assenza di backdoor.

---

## Panoramica del processo

```
1. Fork del repo fdroiddata
2. Aggiunta del file metadata YAML per LWS+
3. Test locale con fdroidserver
4. Pull request sul repo ufficiale
5. Revisione da parte dei maintainer F-Droid
6. Pubblicazione (tempi tipici: 1–4 settimane)
```

---

## Prerequisiti

- Account GitHub
- Git installato
- Python 3.8+ (per fdroidserver)
- Android SDK installato e `ANDROID_HOME` impostato

---

## Passo 1 — Preparare il repository sorgente

Il sorgente di LWS+ deve essere in un **repository Git pubblico** (GitHub, GitLab, Codeberg…).

```bash
# Creare il repository su GitHub, poi:
git init lws-plus
cd lws-plus
# Copiare il contenuto della cartella lws_patched/ qui dentro
git add .
git commit -m "LWS+ 1.0 — fork of lWS with HTTPS support"
git remote add origin https://github.com/TUO_UTENTE/lws-plus.git
git push -u origin main

# Creare un tag per la release
git tag -a v1.0.0 -m "LWS+ 1.0.0"
git push origin v1.0.0
```

> Il tag è importante: F-Droid usa i tag Git per identificare le versioni da compilare.

---

## Passo 2 — Fork di fdroiddata

```bash
# Fork su GitHub: https://github.com/fdroid/fdroiddata → "Fork"
git clone https://github.com/TUO_UTENTE/fdroiddata.git
cd fdroiddata
```

---

## Passo 3 — Installare fdroidserver

```bash
pip install fdroidserver
# oppure, su Debian/Ubuntu:
sudo apt install fdroidserver
```

---

## Passo 4 — Creare il file metadata

Ogni app in F-Droid è descritta da un file YAML in `metadata/`.  
Il nome del file è il **package ID** dell'app.

```bash
nano metadata/net.basov.lws.fdroid.yml
```

Contenuto del file (adattare i campi in grassetto):

```yaml
Categories:
  - Internet
License: GPL-3.0-only
AuthorName: Daniele Lolli (UncleDan)
AuthorEmail: TUA_EMAIL
SourceCode: https://github.com/TUO_UTENTE/lws-plus
IssueTracker: https://github.com/TUO_UTENTE/lws-plus/issues

AutoName: LWS+
Summary: Lightweight web server with HTTPS for Android
Description: |-
  LWS+ is a fork of lWS (by Mikhail Basov) that adds HTTPS support via
  a self-signed RSA certificate generated on-device, along with full
  Android 16 (API 36) compatibility and several security fixes.

  Features:
  * Serves static files (HTML, images, video, audio, PDF, archives)
  * HTTPS enabled by default with a self-signed certificate (RSA 2048, TLS 1.2/1.3)
  * Interactive directory listing with sort by name/date/size
  * Range request support for video/audio streaming
  * Works on WiFi and Hotspot/Tethering
  * Stops automatically when network disconnects
  * Optional folder picker via CX File Explorer or system picker

  Based on lWS by Mikhail Basov (GPL-3.0), itself based on
  androidwebserver by Markus Bode.

RepoType: git
Repo: https://github.com/TUO_UTENTE/lws-plus.git

Builds:
  - versionName: '1.0.0'
    versionCode: 70002
    commit: v1.0.0
    subdir: app
    gradle:
      - fdroid
    # F-Droid applica automaticamente la patch per il flavor 'fdroid'
    # (applicationId net.basov.lws.fdroid è già impostato nel build.gradle)

AutoUpdateMode: Version v%v
UpdateCheckMode: Tags
CurrentVersion: '1.0.0'
CurrentVersionCode: 70002
```

> **Nota sul flavor `fdroid`:** il `build.gradle` originale di lWS prevede già il flavor `fdroid` tramite commenti di patch attorno ad `applicationId`. F-Droid usa questo meccanismo per distinguere le build. Il flavor è già correttamente configurato nel progetto.

---

## Passo 5 — Validare il metadata localmente

```bash
cd fdroiddata
# Controlla la sintassi YAML e la coerenza del metadata
fdroid lint net.basov.lws.fdroid

# Output atteso: nessun errore
```

---

## Passo 6 — Build locale di test

Prima di inviare la pull request, verificare che F-Droid riesca a compilare il progetto:

```bash
# Dalla root di fdroiddata (richiede Android SDK)
fdroid build --verbose net.basov.lws.fdroid:70002
```

Se la build ha successo il file APK viene generato in `unsigned/`.

Errori comuni in questa fase:

| Errore | Causa | Soluzione |
|--------|-------|----------|
| `No such file: gradlew` | gradlew mancante nel repo | Aggiungere `gradlew` e `gradle/` al commit |
| `SDK not found` | `ANDROID_HOME` non impostato | `export ANDROID_HOME=~/Android/Sdk` |
| `compileSdk 36 not found` | SDK Platform 36 non installato | `sdkmanager "platforms;android-36"` |
| `Build failed: git describe` | Nessun tag nel repo | Creare il tag e fare push |

---

## Passo 7 — Pull Request su fdroiddata

```bash
cd fdroiddata
git checkout -b add-lws-plus
git add metadata/net.basov.lws.fdroid.yml
git commit -m "Add LWS+ — lightweight web server with HTTPS"
git push origin add-lws-plus
```

Aprire la Pull Request su GitHub: [github.com/fdroid/fdroiddata/compare](https://github.com/fdroid/fdroiddata/compare).

### Cosa aspettarsi dalla revisione

I maintainer di F-Droid verificheranno:

- Che la licenza sia realmente GPL-3.0 (controllano il file `LICENSE`)
- Che il codice sorgente sia buildabile dai loro server
- Assenza di tracker, ads, o dipendenze non-free
- Correttezza del metadata YAML

Rispondere prontamente ai commenti nella PR accelera significativamente il processo.

---

## Aggiornamenti futuri

Per ogni nuova versione:

```bash
# 1. Incrementare versionCode e versionName in app/build.gradle
# 2. Fare commit e push del sorgente
git tag -a v1.1.0 -m "LWS+ 1.1.0"
git push origin v1.1.0

# 3. Aggiungere il nuovo blocco Builds nel file metadata
```

Aggiungere in `metadata/net.basov.lws.fdroid.yml`:

```yaml
  - versionName: '1.1.0'
    versionCode: 70003
    commit: v1.1.0
    subdir: app
    gradle:
      - fdroid
```

E aggiornare i campi `CurrentVersion` e `CurrentVersionCode`.

---

## Risorse utili

| Risorsa | URL |
|---------|-----|
| Documentazione F-Droid per sviluppatori | https://f-droid.org/docs/ |
| Inclusione di una nuova app (guida ufficiale) | https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/ |
| fdroiddata su GitHub | https://github.com/fdroid/fdroiddata |
| fdroidserver (strumenti CLI) | https://gitlab.com/fdroid/fdroidserver |
| Controllo stato build esistente | https://f-droid.org/en/packages/net.basov.lws.fdroid/ |
| Forum sviluppatori F-Droid | https://forum.f-droid.org/c/development/ |
