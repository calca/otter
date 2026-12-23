# Calm Otter — Privacy Policy

*Last updated: 23 December 2026*

**Short version: Calm Otter collects nothing. Everything stays on your phone.**

## What the app stores, and where

Everything Calm Otter stores lives **only on your device**, inside the app's
private storage:

- **Your pause history**: when each pause started, how long it lasted, how
  it ended, how it started (by your tap, on a schedule, instead of an app…,
  never which app), the first names of the people you paused with, the
  activity suggested for a shared pause, and your optional answer and short
  note after a pause.
- **Your settings**: theme, durations, the lists of apps that stay, scheduled
  pauses, and the other switches in Settings.
- **"On waking up"**, only if you turn it on: when the pause will next
  start, worked out from the time of your next alarm. Android gives the app
  only that one time and which app set it, not your list of alarms; the
  "Sleep and wake-up" page also reads it to show it to you.
- **"A breath before"**, only if you turn it on: the apps you chose and, for
  those apps only, how many times you opened each today and until when an
  app you opened won't ask again; if you give each app a few free minutes a
  day, also today's time in it. It resets at midnight. History also keeps
  each breath, when it happened and how it ended (let it go, opened, a
  pause), never which app; "Clear history" deletes it.
- **The password**, never in plain text: only a salted PBKDF2-HMAC-SHA256
  hash, encrypted with a key held by Android Keystore.
- **The pebble**, only if you pair one: never the NFC tag's identifier
  itself, only a salted SHA-256 hash of it, enough to recognise the same
  tag later. Nothing else is read from or written to the tag. "Remove" in
  Settings deletes it.

None of this is ever sent anywhere. Calm Otter does not have the
`INTERNET` permission: it **cannot** connect to the internet. There is no
account, no server, no analytics, no advertising, no crash reporting and no
third-party SDK that collects data (the QR scanner, ZXing, works entirely on
the device).

**Android backup.** If you have Android's own backup turned on, Android may
include the app's history and settings (never the password) in *your*
backup, in your Google account, like it does for other apps. That's
Android, under your control, not Calm Otter sending data: you can turn it
off in the phone's settings.

Uninstalling the app, or clearing its storage from Android settings,
deletes all of it. You can also clear History from inside the app. History
can be exported as a CSV file through Android's share menu: it goes only
where you choose to send it, by your own tap. The same goes for sharing a
finished pause or inviting a friend: the app prepares a short text with
the Play Store link, and you choose whether and where to send it.

## Permissions, and why

- **Accessibility service**: to know which app is in the foreground, so it
  can be covered with the pause screen during a pause. If you turn on
  "After long use", it also counts how long the screen has been on without
  a break; that count is a few timestamps on the phone, with no record of
  which apps you used. It does not read what is on the screen or what you
  type (`canRetrieveWindowContent` is off), and the app in the foreground
  is used on the spot, never stored or sent. If you turn on "A breath
  before", it also shows a breath when you open one of the apps you chose,
  outside a pause. If you turn on the bubble, the
  same service draws it over other apps to show the time of the pause. The
  app explains this and asks for your consent before you enable it.
- **Do Not Disturb access**: to silence notifications during a pause, and
  to restore your own settings afterwards.
- **Notifications**: the ongoing notification of a pause, the heads-up
  before a scheduled pause or a pause after long use, and the optional
  Sunday note.
- **Camera** (only if you scan a QR to join a shared pause): the image is
  read on the device to decode the code and is not saved.
- **Bluetooth and NFC** (only for shared pauses): to let two phones in the
  same room find each other and agree on the start time. What they
  exchange is a device name, the duration, a start time and the suggested
  activity; the connection ends when the pause begins.
- **NFC** (only if you pair a pebble): during a pause the phone listens
  for your tag to end it early; the tag's identifier is compared with the
  stored hash and never saved or sent.
- **Run at startup**: to restore a pause in progress and re-arm scheduled
  pauses after the phone restarts.
- **Media playback in the background** (only if you choose a relax sound):
  to play, during the pause, a sound the app generates itself on the
  phone. No audio file is downloaded and nothing is recorded.

## Links that leave the app

Settings contains links to the source code, the licence, the developer's
page and a feedback form on GitHub (the form is pre-filled with the app
version and phone model, which you can see and edit before sending). Tapping one opens your browser; from then on
you are on GitHub, under GitHub's own privacy policy.

## Children

Calm Otter is not directed at children under 13.

## Changes and contact

If this policy changes, the new version will be published at this same
address with a new date. Questions: open an issue at
<https://github.com/calca/otter/issues>.

---

# Calm Otter — Informativa sulla privacy

*Ultimo aggiornamento: 20 dicembre 2026*

**In breve: Calm Otter non raccoglie nulla. Tutto resta sul tuo telefono.**

## Cosa salva l'app, e dove

Tutto ciò che Calm Otter salva resta **solo sul tuo dispositivo**, nella
memoria privata dell'app:

- **La cronologia delle pause**: quando sono iniziate, quanto sono durate,
  come sono finite, come sono partite (con un tuo tocco, programmate, al
  posto di un'app…, mai quale app), i nomi delle persone con cui le hai
  fatte, l'attività proposta in una pausa di gruppo, e la risposta e la
  breve nota facoltative a fine pausa.
- **Le impostazioni**: tema, durate, liste delle app che restano, pause
  programmate e gli altri interruttori.
- **"Un respiro prima"**, solo se lo attivi: le app che hai scelto e, solo
  per quelle, quante volte oggi le hai aperte e fino a quando un'app che
  hai aperto non chiede di nuovo; se dai a ogni app qualche minuto libero
  al giorno, anche il tempo di oggi in quell'app. Si azzera a mezzanotte.
  La Cronologia tiene anche ogni respiro, quando è stato e com'è finito
  (lasciato stare, app aperta, una pausa), mai quale app; "Cancella
  cronologia" lo cancella.
- **La password**, mai in chiaro: solo un hash PBKDF2-HMAC-SHA256 con sale,
  cifrato con una chiave custodita da Android Keystore.
- **Il sassolino**, solo se ne associ uno: mai l'identificativo del tag NFC
  in sé, solo un hash SHA-256 con sale, quanto basta per riconoscere lo
  stesso tag. Dal tag non si legge né si scrive nient'altro. "Rimuovi" nelle
  Impostazioni lo cancella.

Niente di tutto questo viene mai inviato. Calm Otter non ha il permesso
`INTERNET`: **non può** collegarsi a internet. Nessun account, nessun
server, nessuna analisi, pubblicità, segnalazione di errori o libreria di
terze parti che raccolga dati (il lettore QR, ZXing, lavora tutto sul
telefono).

**Backup di Android.** Se hai attivo il backup di Android, Android può
includere la cronologia e le impostazioni dell'app (mai la password) nel
*tuo* backup, nel tuo account Google, come fa per le altre app. È Android,
sotto il tuo controllo, non Calm Otter che invia dati: puoi disattivarlo
dalle impostazioni del telefono.

Disinstallare l'app, o cancellarne i dati dalle impostazioni di Android, li
elimina tutti. Puoi anche cancellare la Cronologia dall'app. La Cronologia
si può esportare in un file CSV dal menu di condivisione di Android: va solo
dove scegli tu di mandarla, con un tuo tocco. Lo stesso vale per condividere
una pausa finita o invitare un amico: l'app prepara un breve testo con il
link al Play Store, e sei tu a decidere se e dove mandarlo.

## Permessi, e perché

- **Servizio di accessibilità**: per sapere quale app è in primo piano e
  coprirla con la schermata della pausa durante una pausa. Se attivi "Dopo
  un uso lungo", conta anche da quanto lo schermo è acceso senza una pausa:
  pochi orari salvati sul telefono, senza traccia di quali app hai usato.
  Non legge il contenuto dello schermo né quello che scrivi, e l'app in
  primo piano si usa sul momento, senza salvarla né inviarla. Se attivi
  "Un respiro prima", mostra anche un respiro quando apri una delle app che
  hai scelto, fuori da una pausa. Se accendi
  la bolla, lo stesso servizio la disegna sopra le altre app per mostrare
  il tempo della pausa. L'app lo spiega e chiede il consenso prima
  dell'attivazione.
- **Accesso a Non disturbare**: per silenziare le notifiche durante una
  pausa e ripristinare le tue impostazioni alla fine.
- **Notifiche**: la notifica della pausa in corso, l'avviso prima di una
  pausa programmata o di una pausa dopo un uso lungo, e la nota facoltativa
  della domenica.
- **Fotocamera** (solo se scansioni un QR per unirti a una pausa di
  gruppo): l'immagine si legge sul telefono per decifrare il codice e non
  viene salvata.
- **Bluetooth e NFC** (solo per le pause di gruppo): per far trovare due
  telefoni nella stessa stanza e accordarsi sull'inizio. Si scambiano il
  nome del dispositivo, la durata, l'orario di inizio e l'attività
  proposta; la connessione si chiude quando la pausa comincia.
- **NFC** (solo se associ un sassolino): durante una pausa il telefono
  resta in ascolto del tuo tag per chiuderla prima; l'identificativo si
  confronta con l'hash salvato e non viene mai salvato né inviato.
- **Avvio all'accensione**: per ripristinare una pausa in corso e le pause
  programmate dopo un riavvio.
- **Riproduzione multimediale in background** (solo se scegli un suono di
  relax): per riprodurre, durante la pausa, un suono che l'app genera da
  sola sul telefono. Nessun file audio scaricato, nessuna registrazione.

## Link che escono dall'app

Nelle Impostazioni ci sono link al codice sorgente, alla licenza, alla
pagina dello sviluppatore e a un modulo di commento su GitHub (il modulo
arriva già compilato con versione dell'app e modello del telefono, che
vedi e puoi modificare prima di inviare). Toccarli apre il browser: da lì sei su
GitHub, con la sua informativa.

## Minori

Calm Otter non è rivolta a minori di 13 anni.

## Modifiche e contatti

Se questa informativa cambia, la nuova versione sarà pubblicata a questo
stesso indirizzo con una nuova data. Domande: apri una segnalazione su
<https://github.com/calca/otter/issues>.
