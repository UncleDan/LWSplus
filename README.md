# LWS+ — lightweight Web Server with HTTPS

> **LWS+** è un fork aggiornato e potenziato di [lWS](https://github.com/mvbasov/lWS) di Mikhail Basov.  
> Serve contenuto statico dalla memoria del dispositivo Android tramite HTTP o **HTTPS con certificato auto-firmato**, senza dipendenze esterne.

---

## Credits

| Ruolo | Autore | Progetto |
|-------|--------|---------|
| Autore originale | **Markus Bode** | [androidwebserver](https://github.com/bodeme/androidwebserver) (2009–2014) |
| Autore principale lWS | **Mikhail Basov** | [mvbasov/lWS](https://github.com/mvbasov/lWS) (2017–2018) |
| Icone file listing | **Feather Icons** | [feathericons.com](https://feathericons.com/) — MIT License |
| Ordinamento directory | **wmentzel** | [table-sort](https://github.com/wmentzel/table-sort) — GPL-3.0 |
| Fork LWS+ | **UncleDan / Daniele Lolli** | questo repository |

LWS+ è distribuito sotto licenza **GPL-3.0**, come il progetto originale.  
Vedere il file [LICENSE](LICENSE) per il testo completo.

---

## Cosa fa

- Serve file statici (HTML, immagini, video, audio, PDF, archivi…) dalla memoria del dispositivo
- **HTTPS abilitato di default** con certificato RSA 2048-bit auto-firmato, generato al primo avvio e persistito — nessuna dipendenza esterna (usa Bouncy Castle già incluso in Android)
- Listing directory interattivo con ordinamento per nome / data / dimensione
- Supporto Range requests (streaming video/audio)
- Funziona su WiFi e in modalità Hotspot/Tethering
- Si ferma automaticamente se la rete si disconnette
- Notifica persistente con pulsante Stop
- Integrazione opzionale con **CX File Explorer** per selezionare la document root

---

## Novità rispetto a lWS originale

| Area | Modifica |
|------|---------|
| **HTTPS** | Certificato auto-firmato generato internamente, keystore BKS persistente, TLS 1.2/1.3 |
| **Target SDK** | Aggiornato a API 36 (Android 16) |
| **Sicurezza** | Directory traversal fix post-URL-decode; `PendingIntent FLAG_IMMUTABLE` |
| **Network API** | `ConnectivityManager.NetworkCallback` (API 24+) al posto del broadcast deprecato |
| **Preferenze** | Migrazione a `androidx.preference` |
| **File explorer** | OI File Manager → CX File Explorer + `ACTION_OPEN_DOCUMENT_TREE` nativo (API 21+) |
| **Build** | AGP 8.7, Gradle 8.9, Java 17, `mavenCentral()` (jcenter offline) |
| **Bug fix** | NPE su `readLine()`, MIME type per `.c/.cpp/.sh/.py`, memory leak `clientList` |

---

## Requisiti

- Android 5.0+ (API 21)
- Connessione WiFi oppure Hotspot attivo (o loopback 127.0.0.1 per test locali)

---

## Utilizzo rapido

1. Avviare l'app e premere il pulsante **Start**
2. Il server parte su `https://IP:8080/` (porta e document root configurabili)
3. Nel log viene stampato il fingerprint SHA-256 del certificato
4. Aprire l'URL nel browser → accettare l'avviso di sicurezza una volta
5. Per condividere l'URL con un altro dispositivo usare il pulsante **Send URL** o il QR Code

### HTTPS e certificato auto-firmato

Il certificato viene generato al primo avvio e salvato in `filesDir/lws_keystore.bks`.  
Il fingerprint SHA-256 è visibile nel log ogni volta che il server parte in modalità HTTPS.  
Per verificarlo nel browser: *Dettagli certificato → Impronta digitale SHA-256*.

Per disabilitare HTTPS: **Impostazioni → Enable HTTPS** → deselezionare.

---

## Struttura del progetto

```
app/src/main/java/net/basov/lws/
├── Constants.java          Costanti globali e nomi keystore
├── Server.java             Thread TCP/SSL che accetta connessioni
├── ServerHandler.java      Gestisce ogni singola richiesta HTTP/HTTPS
├── ServerService.java      Foreground Service Android
├── SslHelper.java          Generazione certificato auto-firmato e SSLServerSocket
├── StartActivity.java      Activity principale (UI)
└── PreferencesActivity.java Schermata impostazioni

app/src/main/res/
├── xml/preferences.xml     Definizione preferenze
├── xml/backup_rules.xml    Esclusione keystore dal backup (legacy)
└── xml/data_extraction_rules.xml  Esclusione keystore (API 31+)
```
