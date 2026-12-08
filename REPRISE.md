# REPRISE — PhoneColibrinanoLink (@F5PBG 2026) — lire CECI SEULEMENT

**État (2026-12-08 soir)** : 1.00 PUBLIÉE 2026-12-08 soir (dépôt public F5pbgLudovic/PhoneColibrinanoLink, tag v1.00, APK en release ; méthode : git push + gh release create comme ColibrinanoLink). **1.01 PUBLIÉE le même soir (tag v1.01, versionCode 2)** : son réellement joué (la 1.00 jetait tout : contrôle du retard sur la position de lecture, piste en veille au bout d'1 s ; maintenant écriture sans attente dans 0,4 s de mémoire + relance de play) et niveau automatique (le PC envoie le son avant son volume, ≈ -55 dBFS : gain 1 à 60 dB vers -14 dBFS). Validé à l'oreille par l'utilisateur sur sa station réelle (192.168.0.1:7830). Prochaine 1.02 (versionCode 3).
**Rôle** : affichage « essentiel » de ColibrinanoLink sur smartphone Android (portrait). Serveur = ColibrinanoLink 1.42+ (Options > Serveur distant, port 7830 par défaut, mot de passe). Protocole : `J:\claude\colibrinano\docs\protocole-distant.md` (code serveur `src\remote.inc`).
**Aspect** : REPRIS DE PHONESDRLINK (demande de l'utilisateur, 2026-12-08) ; Ui.java copié (couleurs, boutons, fenêtres), FreqBar.java repris. Le client PC reste ColibrinanoLink lui-même (source 4), 100 % identique ; seul le smartphone s'adapte.
**Écran** :
- ligne 1 : COLIBRI (connexion ; vert = relié), SET, ● REC (WAV du son reçu dans Android/data/…/files/Music ; appui long = dossier), Muet, Verrou (appui long = Quitter) ;
- ligne 2 : fréquence (appui = clavier en kHz comme PhoneSDRLink), Mode + largeur (appui = mode, appui long = largeur) ;
- ligne 3 : PTT (un appui = émission, un second = réception, demande de l'utilisateur ; relâché si le poste n'émet pas dans les 3 s), Bande, Pas ;
- ligne 4 : réglette d'accord de PhoneSDRLink (14 dp par pas, accélération sous 1 kHz, effet de roue) ;
- ligne d'état, puis spectre + cascade de ColibrinanoLink (SpecView : S-mètre en tête, appui = accord arrondi au pas, glisser = accord, pincer = zoom ; boutons ronds + / −).
- **SET = réglages de ColibrinanoLink en 5 onglets** (étape 5 ; `filtersDialog(tab)`, aides `slider` / `choices` / `toggle` / `btnState`) :
  - Filtres : largeur (4 filtres rapides + USER), NR, NB RF, NB IF, ANotch, Notch, AFC, AGC, seuil AGC, squelch (tout à gauche = coupé, -200) ;
  - Niveaux : type NR (0-3) + niveau (nrAmt en adaptatif, nrLvl sinon), seuils NB RF / IF (2-20), type ANotch (dnfType) + niveau, largeur des notchs, tonalité CW ;
  - Égaliseur : eq + eq0..eq9 (±20 dB), Tout à 0 dB ;
  - Clé : ATT Auto, ATT (-31,5 à +6), cadence IQ (rate 1-7), moyenne (avg), FFT (fftN) ;
  - Poste : `btn 55` HamRadioLink, `btn 56` Piloter, `btn 78` Sync, `btn 77` VFO, muteTx, syncNoTx, syncNoMode.
  - Essai : `--ez set true --ei tab N` ouvre SET sur l'onglet N après 2,5 s.
- **COLIBRI** : adresse, port, mot de passe (masqué : `Ui.edit` remet le masquage après `setSingleLine`), **Son** Normal / Économe / Très économe (prefs `audio`, défaut 1) et **Images/s** Toutes / 15 / 8 (prefs `fps`, défaut 15), appliqués tout de suite (`net.sendOpts()`), bouton **Aide** (`showHelp`).
- **Étape 4** : `Net` en protocole 2 : nonce client, clé SHA-256("CLK2"+mdp+nS+nC), AES/GCM/NoPadding (`crypt`, compteurs `ctrTx/ctrRx`, chiffrement dans l'exécuteur `txq` pour garder l'ordre), trames `X` ; `Adpcm.java` (identique au C++) : son `B`, micro `J` (16 kHz, 8 kHz en très économe).
- Volume = touches du téléphone (gain fixe dans Net) ; service premier plan (son écran éteint) ; reconnexion automatique.**Compiler** : `pwsh -File .\build.ps1` → dist\PhoneColibrinanoLink-X.XX.apk (chaîne d'outils de `J:\claude\SDRLINK Smartphone\toolchain`). **Clé `phonecolibrinanolink.jks`** (mot de passe dans app\build.gradle) sauvegardée dans `_hors-github\cle-signature-2026-12-08.zip` : la perdre empêche toute mise à jour.
**Essais (téléphone USB de l'utilisateur, autorisé)** :
- serveur = copie isolée `scratchpad\rem\exe` avec `COLIBRI_DATA=…\rem\srv`, `COLIBRI_SRVLOCAL=4` (écoute 127.0.0.1), `COLIBRI_FAKEIQ=1`, `COLIBRI_FAKEPTT=1` ; port 7931, mot de passe essai123 ;
- `adb reverse tcp:7931 tcp:7931` (adb = `J:\claude\SDRLINK Smartphone\toolchain\sdk\platform-tools\adb.exe`) ;
- `am start -n fr.f5pbg.phonecolibrinanolink/.MainActivity -e host 127.0.0.1 --ei port 7931 -e pw essai123` ;
- vérifier `mCurrentFocus` avant chaque appui adb.
**ESSAYÉ le 2026-12-08** :
- connexion, fréquence, S-mètre, spectre et cascade ;
- son joué (AudioTrack actif) ;
- LSB depuis le téléphone suivi par le serveur ;
- accord par appui sur le spectre, par la fréquence et par la réglette (+10 kHz pour 400 px) ;
- PTT en deux appuis (le serveur répond « aucune sortie audio vers le poste ») ;
- reconnexion après redémarrage du serveur ; service au premier plan actif ;
- nouvel aspect : SET → 2,8k et NR suivis par le serveur (vu sur son écran), REC (WAV 3 s, 138 Ko, effacé ensuite) ;
- (soir) liaison chiffrée « ColibrinanoLink 1.41, chiffré » ; son ADPCM 22 050 Hz enregistré puis analysé : tons 1800 / 2400 Hz propres ; 5 onglets SET affichés ; « Fréquence seule » renvoyé par le serveur après 4 s ; fenêtre Aide ; mot de passe masqué.
**PAS essayé** : vrai Wi-Fi, vrai Internet / 4G, vrai poste en émission, micro compressé `J` à l'oreille, écoute écran éteint de longue durée, pincement réel.
**Aide** : README.md (FR/EN : mise en route, écran, Internet, sécurité) + bouton Aide dans COLIBRI.
**Reste** : rien ; publier les prochaines versions sur demande seulement.