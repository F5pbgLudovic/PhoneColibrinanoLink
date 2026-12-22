# PhoneColibrinanoLink

**FR** — Écran déporté Android de [ColibrinanoLink](https://github.com/F5pbgLudovic/ColibrinanoLink) (version 1.42 ou suivante), avec l'aspect de [PhoneSDRLink](https://github.com/F5pbgLudovic/PhoneSDRLink). Le récepteur, c'est ColibrinanoLink sur le PC de la station : le téléphone affiche son spectre, sa cascade et son S-mètre, joue son son et commande ses réglages. On peut aussi passer en émission. Depuis la 1.02, le téléphone décode aussi les modes numériques (FT8, FT4, WSPR, JT9, JS8, CW, RTTY, PSK31, Olivia, Hell, SSTV, WEFAX, FreeDV RADE) et traduit les QSO.

**EN** — Android remote screen for [ColibrinanoLink](https://github.com/F5pbgLudovic/ColibrinanoLink) (version 1.42 or later), with the [PhoneSDRLink](https://github.com/F5pbgLudovic/PhoneSDRLink) look. The receiver is ColibrinanoLink on the station PC: the phone shows its spectrum, waterfall and S-meter, plays its sound and controls its settings. You can also transmit. Since 1.02 the phone also decodes digital modes (FT8, FT4, WSPR, JT9, JS8, CW, RTTY, PSK31, Olivia, Hell, SSTV, WEFAX, FreeDV RADE) and translates QSOs.

**Installer / Install** (Android 8+) : télécharger `PhoneColibrinanoLink-x.yy.apk` dans la [dernière version](https://github.com/F5pbgLudovic/PhoneColibrinanoLink/releases/latest), l'ouvrir, autoriser l'installation, Installer. Mise à jour : installer le nouvel APK par-dessus. / Download the APK from the latest release, open it, allow installing unknown apps, tap Install; update by installing the new APK over the old one.

## Mise en route / Getting started

1. **PC de la station** : ColibrinanoLink > **Options > Serveur distant** : cocher « Activer le serveur », port (7830 par défaut), **mot de passe**, et la sortie audio « vers le poste » pour le micro. Au premier lancement, autoriser ColibrinanoLink dans le pare-feu de Windows (réseaux privés).
2. **Téléphone** : ouvrir l'appli, **COLIBRI > Connexion à ColibrinanoLink…** : adresse IP du PC, port, mot de passe, **Connecter**. Autoriser le micro (PTT) et les notifications (liaison gardée écran éteint).

1. **Station PC**: ColibrinanoLink > **Options > Remote server**: tick "Enable the server", port (7830 by default), **password**, and the "to the radio" audio output for the microphone. On first start, allow ColibrinanoLink through the Windows firewall (private networks).
2. **Phone**: open the app, **COLIBRI > Connexion à ColibrinanoLink…** (connection): PC IP address, port, password, **Connect**. Allow the microphone (PTT) and notifications (link kept with the screen off).

## L'écran

| Élément | Appui | Appui long |
|---|---|---|
| **COLIBRI** | Connexion (sous-fenêtre) + réglages de ColibrinanoLink en 5 onglets : **Filtres**, **Niveaux**, **Égaliseur**, **Clé**, **Poste** | — |
| **SET** | Réglages du téléphone (voir plus bas) ; si un décodeur tourne : sa fenêtre | **Traducteur** |
| **● REC** | Enregistre le son reçu (WAV, copié dans `Music/PhoneColibrinanoLink`) | Dossier des enregistrements |
| **Muet** | Coupe le son | **Timer** : arrêt programmé |
| **Verrou** | Bloque les commandes | Quitter |
| Fréquence | Clavier en kHz | — |
| Mode | Mode | Largeur du filtre |
| **PTT** | Un appui = émission, un second = réception | — |
| **Bande** / **Pas** | Bande / pas d'accord | Pas : **Égaliseur** |
| Réglette | Glisser pour accorder (lancer = effet de roue) | 2 s : en haut ou en bas de l'écran, squelch |
| Spectre | Toucher ou glisser = accord ; pincer ou **+ / −** = zoom | 2 s sur + ou − : coin et sens des boutons |

**SET** (sans doublon avec COLIBRI) : Décodeurs FT8 / FT4 / WSPR / JT9 / CW / RTTY / PSK31 / SSTV / FreeDV… · FreeDV auto · Mode économie (son Normal / Économe / Très économe, images/s) · Mode sombre · Interdire l'extinction de l'écran · Zoom du spectre · Notch automatique (ANotch) et Réducteur de bruit (NR) de ColibrinanoLink · Mémoire tampon · Limiteur · Écoute de contrôle (diagnostic) · Casque Sony WH-1000 · Molette (bague JX-11) · Traduction · Applications récentes · Couleurs · Langue · Mises à jour (+ Auto) · Ressources · Exporter / Importer · Réinitialiser le programme.

Les décodeurs analysent le son reçu par le téléphone, même en Muet. FT8, FT4, WSPR, JT9 et JS8 demandent l'heure exacte du téléphone. Le traducteur demande une clé personnelle Google Gemini (SET > Traduction). Le volume se règle avec les touches du téléphone.

## The screen (English)

| Item | Tap | Long press |
|---|---|---|
| **COLIBRI** | Connection (sub-window) + ColibrinanoLink settings in 5 tabs: Filters, Levels, Equalizer, Key, Radio | — |
| **SET** | Phone settings (below); if a decoder runs: its window | **Translator** |
| **● REC** | Records the received sound (WAV, copied to `Music/PhoneColibrinanoLink`) | Recordings folder |
| **Muet** (mute) | Mute | **Timer**: sleep timer |
| **Verrou** (lock) | Locks the controls | Quit |
| Frequency | Keypad in kHz | — |
| Mode | Mode | Filter width |
| **PTT** | One tap = transmit, a second = receive | — |
| **Bande** / step | Band / tuning step | Step: **Equalizer** |
| Slider | Drag to tune (fling = wheel effect) | 2 s: top or bottom of the screen, squelch |
| Spectrum | Tap or drag = tune; pinch or **+ / −** = zoom | 2 s on + or −: corner and direction of the buttons |

**SET** (no duplicate of COLIBRI): Decoders · FreeDV auto · Economy mode (sound Normal / Economy / High economy, frames per second) · Dark mode · Keep screen on · Spectrum zoom · ColibrinanoLink auto notch (ANotch) and noise reducer (NR) · Buffer · Limiter · Monitor (diagnostic) · Sony WH-1000 headset · Wheel (JX-11 ring) · Translation · Recent apps · Colours · Language · Updates (+ Auto) · Resources · Export / Import · Reset.

Decoders analyse the sound received by the phone, even when muted; FT8, FT4, WSPR, JT9 and JS8 need the phone's clock to be exact. The translator needs your own Google Gemini key. Volume = the phone's keys. The app's own new texts are in French only; the parts taken from PhoneSDRLink follow the chosen language.

## Par Internet / Over the Internet

**FR** — La liaison est **toujours chiffrée** (AES-256-GCM ; la clé est tirée du mot de passe, qui ne circule jamais). Sur la box : rediriger le port TCP (7830) vers le PC. Dans l'appli : adresse publique de la box (ou nom DynDNS / No-IP). Mot de passe long (12 caractères ou plus). **SET > Mode économie** : « Économe » (≈ 100 kbit/s) par défaut, « Très économe » (≈ 50 kbit/s) en 4G faible, « Normal » (≈ 400 kbit/s) en Wi-Fi ; 15 images/s, 8 si la liaison est lente.

**EN** — The link is **always encrypted** (AES-256-GCM; the key is derived from the password, which is never sent). On the router: forward TCP port 7830 to the PC. In the app: the router's public address (or a DynDNS / No-IP name). Use a long password (12+ characters). **SET > Economy mode**: "Économe" (about 100 kbit/s) by default, "Très économe" (about 50 kbit/s) on weak 4G, "Normal" (about 400 kbit/s) on Wi-Fi; 15 frames/s, 8 on a slow link.

## Sécurité de l'émission / Transmit safety

- Le PTT passe par HamRadioLink sur le PC (« Piloter » actif). / PTT goes through HamRadioLink on the PC ("Control" on).
- Sans nouvelles du téléphone pendant 1 s, le PC repasse en réception. / With no news from the phone for 1 s, the PC returns to receive.
- Si le poste n'est pas passé en émission dans les 3 s, l'appli relâche le PTT. / If the radio has not gone to transmit within 3 s, the app releases PTT.

## Versions

- **1.05** : compatible ColibrinanoLink 1.62 (protocole inchangé depuis la 1.47) ; bande 11 m en USB à 27,555 MHz ; curseur « Signal/bruit de l'AGC Auto » (clé `agcSnr`, 1.61) ; bouton « Volume auto du son » (SET) | compatible with ColibrinanoLink 1.62 (protocol unchanged since 1.47); 11 m band in USB at 27.555 MHz; « AGC Auto signal/noise » slider (`agcSnr` key, 1.61); « Automatic sound level » button (SET)
- **1.04** : nouvelle icône (PHONE / COLIBRINANO / LINK) ; toutes les fenêtres vérifiées dans les 22 langues sur téléphone réel ; corrigés : titre « Mode », fenêtre Ressources, réglages WEFAX, libellé « Type » du notch. / New icon (PHONE / COLIBRINANO / LINK); every window checked in all 22 languages on a real phone; fixed: "Mode" title, Resources window, WEFAX settings, notch "Type" label.
- **1.03** : écran principal traduit dans les 22 langues (libellés raccourcis là où ils débordaient) ; fréquence de 1 GHz et plus : la taille du texte se réduit pour qu'elle tienne en entier. / Main screen translated into all 22 languages (labels shortened where they overflowed); frequencies of 1 GHz and above: the text size shrinks so the whole frequency fits.
- **1.02** : décodeurs de PhoneSDRLink, traducteur, réglages SET de PhoneSDRLink, COLIBRI = connexion (sous-fenêtre) + 5 onglets, REC copié dans Music, minuterie, égaliseur sur la touche du pas, réglette en haut ou en bas, boutons + / − déplaçables, icône de ColibrinanoLink, mots de passe masqués. Licence GPL v3. / PhoneSDRLink decoders, translator, PhoneSDRLink SET settings, COLIBRI = connection + 5 tabs, REC copied to Music, timer, equalizer on the step key, slider top or bottom, movable + / − buttons, ColibrinanoLink icon, masked passwords. GPL v3 licence.
- **1.01** : son joué en continu, niveau automatique. / Continuous sound, automatic level.
- **1.00** : première version. / First release.

## Compiler / Build

`pwsh -File .\build.ps1` → `dist\PhoneColibrinanoLink-<version>.apk`. Chaîne d'outils (JDK 17, SDK Android, NDK 26.1.10909125, CMake 3.22.1) : celle de PhoneSDRLink (`tools\install-toolchain.ps1` du dépôt PhoneSDRLink). Le code natif des décodeurs (`app/src/main/cpp`) est compilé pour arm64-v8a et armeabi-v7a. La clé de signature n'est pas publiée. Protocole : `docs/protocole-distant.md` du dépôt ColibrinanoLink. / Same toolchain as PhoneSDRLink; native decoders built for arm64-v8a and armeabi-v7a; the signing key is not published.

## Licence / License

**GNU GPL v3** depuis la 1.02 (fichier [LICENSE](LICENSE)), à cause des parties reprises de JS8Call et fldigi ; composants de tiers : [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md). Les versions 1.00 et 1.01 restent sous MIT. / GNU GPL v3 from 1.02 on, because of the JS8Call and fldigi parts; 1.00 and 1.01 remain MIT. Copyright © 2026 F5PBG — 73.
