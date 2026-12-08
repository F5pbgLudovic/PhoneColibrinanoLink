# PhoneColibrinanoLink

**FR** — Écran déporté Android de [ColibrinanoLink](https://github.com/F5pbgLudovic/ColibrinanoLink) (version 1.42 ou suivante), avec l'aspect de PhoneSDRLink. Le récepteur, c'est ColibrinanoLink sur le PC de la station : le téléphone affiche son spectre, sa cascade et son S-mètre, joue son son et commande ses réglages. On peut aussi passer en émission.

**EN** — Android remote screen for [ColibrinanoLink](https://github.com/F5pbgLudovic/ColibrinanoLink) (version 1.42 or later), with the PhoneSDRLink look. The receiver is ColibrinanoLink on the station PC: the phone shows its spectrum, waterfall and S-meter, plays its sound and controls its settings. You can also transmit.

## Mise en route / Getting started

1. **PC de la station** : ColibrinanoLink > **Options > Serveur distant** : cocher « Activer le serveur », port (7830 par défaut), **mot de passe**, et la sortie audio « vers le poste » pour le micro. La fenêtre affiche l'adresse IP du PC. Au premier lancement, autoriser ColibrinanoLink dans le pare-feu de Windows (réseaux privés).
2. **Téléphone** : installer l'APK, ouvrir l'appli, **COLIBRI** : adresse IP du PC, port, mot de passe, **Connecter**. Autoriser le micro (pour le PTT) et les notifications (liaison gardée écran éteint).

1. **Station PC**: ColibrinanoLink > **Options > Remote server**: tick "Enable the server", port (7830 by default), **password**, and the "to the radio" audio output for the microphone. The window shows the PC's IP address. On first start, allow ColibrinanoLink through the Windows firewall (private networks).
2. **Phone**: install the APK, open the app, **COLIBRI**: PC IP address, port, password, **Connect**. Allow the microphone (for PTT) and notifications (link kept with the screen off).

## L'écran / The screen

| Élément | Effet |
|---|---|
| **COLIBRI** | Connexion (adresse, port, mot de passe) et débit de la liaison (son, images par seconde) |
| **SET** | Réglages de ColibrinanoLink en 5 onglets : **Filtres** (largeurs, NR, NB, notchs, AFC, AGC, seuil, squelch), **Niveaux** (types et niveaux NR / ANotch, seuils NB, largeur des notchs, tonalité CW), **Égaliseur** (10 bandes ±20 dB), **Clé** (ATT, cadence IQ, moyenne et FFT du spectre), **Poste** (HamRadioLink, Piloter, Sync, VFO, mute en émission) |
| **● REC** | Enregistre le son reçu en WAV (appui long : dossier) |
| **Muet** / **Verrou** | Coupe le son / bloque les commandes (appui long sur Verrou : quitter) |
| Fréquence | Appui = clavier en kHz |
| Mode | Appui = mode ; appui long = largeur du filtre |
| **PTT** | Un appui = émission, un second = réception |
| **Bande** / **Pas** | Choix de la bande / du pas d'accord |
| Réglette | Glisser à gauche ou à droite pour accorder (plus vite = pas plus grands) |
| Spectre | Toucher = accord ; glisser = accord ; pincer ou + / − = zoom |

| Item | Effect |
|---|---|
| **COLIBRI** | Connection (address, port, password) and link bit rate (sound, frames per second) |
| **SET** | ColibrinanoLink settings in 5 tabs: **Filters** (widths, NR, NB, notches, AFC, AGC, threshold, squelch), **Levels** (NR / ANotch types and levels, NB thresholds, notch width, CW pitch), **Equalizer** (10 bands ±20 dB), **Key** (ATT, IQ rate, spectrum averaging and FFT), **Radio** (HamRadioLink, Control, Sync, VFO, mute on transmit) |
| **● REC** | Records the received sound as WAV (long press: folder) |
| **Muet** / **Verrou** | Mute / lock the controls (long press on Verrou: quit) |
| Frequency | Tap = keypad in kHz |
| Mode | Tap = mode; long press = filter width |
| **PTT** | One tap = transmit, a second = receive |
| **Bande** / **Pas** | Band / tuning step |
| Slider | Drag left or right to tune (faster = bigger steps) |
| Spectrum | Tap = tune; drag = tune; pinch or + / − = zoom |

Le volume se règle avec les touches du téléphone. / Volume is set with the phone's keys.

## Par Internet / Over the Internet

**FR** — La liaison est **toujours chiffrée** (AES-256-GCM ; la clé est tirée du mot de passe, qui ne circule jamais).
- Sur la **box** du PC de la station : rediriger le port TCP (7830 par défaut) vers l'adresse locale du PC.
- Dans l'appli : saisir l'**adresse publique** de la box (ou un nom DynDNS / No-IP si l'adresse change).
- Choisir un **mot de passe long** (12 caractères ou plus).
- **COLIBRI > Son** : « Économe » (≈ 100 kbit/s) par défaut, « Très économe » (≈ 50 kbit/s, bande 5 kHz) en 4G faible, « Normal » (≈ 400 kbit/s) sur le Wi-Fi de la maison. **Images par seconde** : 15 par défaut, 8 si la liaison est lente.

**EN** — The link is **always encrypted** (AES-256-GCM; the key is derived from the password, which is never sent).
- On the station PC's **router**: forward the TCP port (7830 by default) to the PC's local address.
- In the app: enter the router's **public address** (or a DynDNS / No-IP name if the address changes).
- Choose a **long password** (12 characters or more).
- **COLIBRI > Son**: "Économe" (economy, about 100 kbit/s) by default, "Très économe" (high economy, about 50 kbit/s, 5 kHz band) on weak 4G, "Normal" (about 400 kbit/s) on home Wi-Fi. **Frames per second**: 15 by default, 8 on a slow link.

## Sécurité de l'émission / Transmit safety

- Le PTT passe par HamRadioLink sur le PC (« Piloter » actif). / PTT goes through HamRadioLink on the PC ("Control" on).
- Sans nouvelles du téléphone pendant 1 s, le PC repasse en réception. / With no news from the phone for 1 s, the PC returns to receive.
- Si le poste n'est pas passé en émission dans les 3 s, l'appli relâche le PTT. / If the radio has not gone to transmit within 3 s, the app releases PTT.

## Compiler / Build

`pwsh -File .\build.ps1` → `dist\PhoneColibrinanoLink-<version>.apk` (Java, SDK Android, sans Android Studio). Protocole : `docs/protocole-distant.md` du dépôt ColibrinanoLink.

## Licence / License
MIT (voir `LICENSE`). Fait par F5PBG — 73.
