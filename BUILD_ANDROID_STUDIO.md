# Compilare LWS+ con Android Studio

Questa guida copre l'installazione dell'ambiente, l'importazione del progetto e la generazione dell'APK firmato pronto per l'installazione.

---

## Prerequisiti

### 1. Java Development Kit (JDK)

Android Studio include una JDK bundled; non è necessario installarla separatamente.  
Se si usa la JDK di sistema, assicurarsi che sia **JDK 17** o superiore.

### 2. Android Studio

Scaricare la versione più recente da [developer.android.com/studio](https://developer.android.com/studio).  
La versione minima supportata per questo progetto è **Android Studio Iguana (2023.2.1)** o superiore.

Durante l'installazione, accettare l'installazione del seguente componente quando richiesto:

- **Android SDK** (verrà installato automaticamente)

### 3. SDK Components richiesti

Aprire **SDK Manager** (`File → Settings → Appearance & Behavior → System Settings → Android SDK`) e verificare che siano installati:

| Componente | Versione |
|------------|---------|
| Android SDK Platform | **API 36** (Android 16) |
| Android SDK Build-Tools | **35.0.0** o superiore |
| Android SDK Platform-Tools | ultima versione disponibile |

---

## Importare il progetto

1. Estrarre l'archivio `lws_patched_v2.tar.gz`:
   ```bash
   tar -xzf lws_patched_v2.tar.gz
   ```

2. Aprire Android Studio.

3. Scegliere **File → Open** (oppure *Open* dalla schermata di benvenuto).

4. Navigare alla cartella estratta `lws_patched/` e fare clic su **OK**.

5. Android Studio scaricherà automaticamente Gradle 8.9 e le dipendenze al primo avvio.  
   Attendere il completamento della barra di avanzamento in basso.

> **Nota:** Se compare il messaggio *"Gradle sync failed"* verificare la connessione a Internet e riprovare con **File → Sync Project with Gradle Files**.

---

## Eseguire la build in modalità debug

La build debug non richiede un keystore personale ed è sufficiente per l'installazione su un dispositivo con *"Sorgenti sconosciute"* abilitato.

### Tramite UI

1. Nel menu **Build** selezionare **Build Bundle(s) / APK(s) → Build APK(s)**.
2. Al termine compare una notifica in basso a destra: cliccare **locate** per aprire la cartella.
3. Il file si trova in:
   ```
   app/build/outputs/apk/debug/LWSplus.1.0.0-debug.apk
   ```

### Tramite terminale (Gradle wrapper)

```bash
cd lws_patched/
./gradlew assembleDebug
```

L'APK viene generato in `app/build/outputs/apk/debug/`.

---

## Generare un APK firmato (release)

Un APK firmato con una chiave personale è necessario per pubblicare su F-Droid o distribuire ufficialmente. Non è richiesto per installazione diretta su dispositivo.

### Passo 1 — Creare un keystore (solo la prima volta)

1. **Build → Generate Signed Bundle / APK**.
2. Selezionare **APK** → **Next**.
3. Cliccare **Create new…** accanto al campo *Key store path*.
4. Compilare i campi:

   | Campo | Suggerimento |
   |-------|-------------|
   | Key store path | scegliere una posizione sicura fuori dalla cartella di progetto, es. `~/keystore/lwsplus.jks` |
   | Password | scegliere una password robusta e conservarla |
   | Alias | `lwsplus` |
   | Validity | `25` anni |
   | First and last name | nome o organizzazione |
   | Country code | `IT` |

5. Cliccare **OK** per generare il keystore.

> ⚠️ **Backup del keystore:** senza questo file non sarà possibile aggiornare l'app su dispositivi che hanno già la versione precedente installata. Conservarlo in un luogo sicuro (es. gestore di password, cloud cifrato).

### Passo 2 — Firmare e generare l'APK

1. Dalla finestra *Generate Signed APK*, selezionare il keystore appena creato.
2. Inserire le password.
3. Selezionare la variante **release**.
4. Lasciare spuntate entrambe le opzioni di firma: **V1 (Jar Signature)** e **V2 (Full APK Signature)**.
5. Cliccare **Finish**.

Il file firmato si trova in:
```
app/build/outputs/apk/release/LWSplus.1.0.0.apk
```

### Alternativa da terminale

```bash
# Compilazione
./gradlew assembleRelease

# Firma (richiede apksigner dal Build-Tools)
apksigner sign \
  --ks ~/keystore/lwsplus.jks \
  --ks-key-alias lwsplus \
  --out LWSplus.1.0.0-signed.apk \
  app/build/outputs/apk/release/LWSplus.1.0.0.apk
```

---

## Installare l'APK su un dispositivo

### Via ADB (cavo USB)

1. Abilitare **Opzioni sviluppatore** sul dispositivo (toccare 7 volte *Numero build* in *Impostazioni → Informazioni sul telefono*).
2. Attivare **Debug USB**.
3. Collegare il dispositivo e verificare il riconoscimento:
   ```bash
   adb devices
   ```
4. Installare:
   ```bash
   adb install app/build/outputs/apk/debug/LWSplus.1.0.0-debug.apk
   ```

### Trasferimento diretto

Copiare l'APK sul dispositivo (via cavo, email, cloud) e aprirlo dal file manager dopo aver abilitato *Installa app da sorgenti sconosciute* per l'app usata per aprirlo.

---

## Varianti di build disponibili

| Variante | Minificazione | Debug symbols | Uso consigliato |
|---------|--------------|---------------|----------------|
| `debug` | No | Sì | sviluppo e test |
| `betta` | Sì | No | beta testing interno |
| `release` | Sì | No | distribuzione |

Selezionare la variante da **Build Variants** (pannello in basso a sinistra di Android Studio).

---

## Risoluzione problemi comuni

| Problema | Soluzione |
|----------|----------|
| *SDK location not found* | `File → Project Structure → SDK Location` → impostare il path SDK |
| *Gradle sync failed: connection refused* | Verificare proxy o connessione; riprovare con **File → Sync Project with Gradle Files** |
| *Duplicate class kotlin.collections* | Aggiungere `implementation platform('org.jetbrains.kotlin:kotlin-bom:1.8.0')` nelle dipendenze |
| *AAPT2 error on API 36* | Verificare che Build-Tools ≥ 35.0.0 sia installato nell'SDK Manager |
