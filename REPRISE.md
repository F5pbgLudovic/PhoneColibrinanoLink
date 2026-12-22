# REPRISE — PhoneColibrinanoLink (@F5PBG 2026) — lire CECI SEULEMENT

**État (2026-12-22)** : **1.05 PUBLIÉE (2026-12-22, tag v1.05, versionCode 6, installée sur le téléphone, compatible ColibrinanoLink 1.62 ; détail ci-dessous)**. Prochaine : **1.06 (versionCode 7)**. 1.04 PUBLIÉE (2026-12-11) (republiée le 2026-12-11 avec la nouvelle icône, tag v1.04 déplacé, versionCode 5, avec ColibrinanoLink 1.47). Publier seulement sur demande (méthode : git add -A, commit, tag vX.YY, gh release create avec dist\PhoneColibrinanoLink-X.YY.apk et _hors-github\notes-X.YY.md).

**1.05 (2026-12-22, publiée)** : vérifié que ColibrinanoLink 1.48 à 1.62 n'a ajouté aucune clé ni commande au protocole distant (`git diff v1.47 HEAD -- src/remote.inc` : seulement le volume auto du client PC) → rien d'obligatoire. Fait : (1) bouton « 11 m » = 27,555 MHz USB (avant « 27 MHz (CB) » 27,205 AM) et mode par défaut USB de la bande « 27 » (Bands.java) ; (2) curseur « Signal/bruit de l'AGC Auto » 6-60 dB, clé `agcSnr`, page Filtres (MainActivity) ; (3) SET > bouton « Volume auto du son » (Store `PhoneVolAuto`, Net.volAuto, défaut actif = comportement 1.04 ; coupé = gain 1) ; 2 textes ajoutés aux 21 `lang/*.txt`. Le volume auto du PC (1.61/1.63, cible, porte sur le bruit) n'est PAS porté : le téléphone garde son niveau auto simple. Cadence IQ relevée (1.63) : gérée par le serveur. Essayé : bouton visible (capture), jamais essayé connecté (serveur arrêté) : curseur S/N non vu. Débogage Wi-Fi : `adb connect 192.168.0.231:<port>` (port change : 37713 le 2026-12-22).

**1.04 (2026-12-11)** : nouvelle icône (texte PHONE / COLIBRINANO / LINK centré à la place du colibri, spectre inchangé ; les 5 `mipmap-*/ic_launcher.png`, faits avec PIL) ; toutes les fenêtres vérifiées sur téléphone réel dans 21 langues + fr/en (captures, rien ne déborde). Corrigés : titre « Mode » (Lang.T), DlgPerf (lignes françaises), WEFAX (réglages empilés), clé « Type » du notch ajoutée aux 21 `assets/lang/*.txt`. Nouvel extra d'essai `--es dlg NOM` (MainActivity.testDialog : mode width step band keypad zoomside barplace squelch eq timer connect quit eco freedv buffer limiter sony ring colors apps perf translate decoder dnf nr import reset pick decsetN). Non vérifié : qualité des traductions, sélecteur de couleurs, choix de langue, mise à jour, export ; textes tronqués « … » (liste Voix du traducteur) ; lignes de diagnostic en anglais. Pour tester connecté : `adb reverse tcp:7830 tcp:7830`, mot de passe lu dans `%APPDATA%\ColibrinanoLink\reglages.ini` (srvPass), jamais affiché.

1.03 (2026-12-09) : écran principal entièrement traduit (119 textes passés par Lang.T, 22 langues vérifiées par captures, libellés raccourcis là où ça débordait : sl, hu, bg, el, lv, fi, es) ; « Casque Sony WH-1000 » traduit ; Lang décode `\n` ; fréquence ≥ 1 GHz : `fitFreq()` réduit la taille (36 sp max, 14 sp min, marge 16 dp) quand le texte ne tient pas, vérifié 1,2965 / 2,4 / 10,368 GHz. Extras d'essai adb (rien n'est enregistré) : `--es lang xx`, `--ez nonet true`, `--es thost H --ei tport P --es tpw W`, `--el tfreq 1296500000` (affichage seul). Un serveur ColibrinanoLink de test avec source simulée ne prend pas 1,2965 GHz : utiliser tfreq.
**Rôle** : écran déporté Android de ColibrinanoLink (PC, 1.42+ : Options > Serveur distant, port 7830, mot de passe). Protocole : `J:\claude\colibrinano\docs\protocole-distant.md` (serveur `src\remote.inc`). Liaison chiffrée AES-256-GCM (Net.java, protocole 2), son ADPCM (Adpcm.java).
**Licence** : GPL v3 depuis 1.02 (décodeurs JS8Call / fldigi repris de PhoneSDRLink) ; 1.00-1.01 MIT. Tiers : THIRD-PARTY-NOTICES.md.

## Origine du code (pour économiser la lecture)
- Copié de PhoneSDRLink (`J:\claude\SDRLINK Smartphone\app\src\main\java\fr\f5pbg\phonesdrlink`, seule la ligne `package` change) : Ui, FreqBar, Lang, Translator, DlgTranslate, DlgApps, DlgPerf (adapté), Store, Bands, MyPos, Finder, DlgDecoder, les moteurs *Engine, WsjtCore, SlotDecoder, Decoders, Js8Text, DigitalFreqs, SpecFind, CheckList ; assets `lang/` + `js8jsc.bin` ; `app/src/main/cpp` entier (noms JNI renommés `Java_fr_f5pbg_phonecolibrinanolink_`).
- Pour reprendre une fonction de PhoneSDRLink : chercher dans son MainActivity, adapter (pas de WebSDR ; `frame` = zone du spectre, `net` = liaison).
- **Propre à Colibri** : MainActivity (écran, COLIBRI, liaison, décodeurs branchés sur `net.decTap`), Net, Adpcm, SpecView, DlgSettings (régénéré, liste ci-dessous), DiagLog (logcat « PhoneColibrinanoLink »).
- Store : défauts Colibri `keepScreen=true`, `spectrumZoom=false`, `zoomPos=1` (+ / − en bas à gauche).

## Écran (1.02)
- Ligne 1 : COLIBRI · SET (long = traducteur) · ● REC (long = dossier ; copie dans Music/PhoneColibrinanoLink) · Muet (long = Timer) · Verrou (long = Quitter).
- Fréquence (clavier kHz) · Mode (long = largeur) · PTT (2 appuis ; relâché si pas d'émission en 3 s) · Bande · Pas (long = égaliseur serveur).
- Réglette (2 s = haut/bas + squelch) ; spectre + cascade ; ronds + / − (2 s = coin et sens, `st.zoomPos`, `placeZoom()`) ; texte des décodeurs `placeDecOverlay()`.
- **COLIBRI** = `colibriDialog(tab)` : bouton « Connexion à ColibrinanoLink… » (`connectDialog`) + onglets Filtres, Niveaux, Égaliseur, Clé, Poste.
- **SET** = `DlgSettings.show` (ou DlgDecoder si décodeur actif) : Version, Décodeur…, FreeDV auto, Mode économie (son + images/s), Mode sombre, Extinction écran, Zoom spectre, ANotch + NR (clés serveur anotch/dnfType/dnfLvl/nr/nrType/nrAmt/nrLvl), Mémoire tampon, Limiteur, Écoute de contrôle, Casque Sony, Molette JX-11, Traduction, Applis récentes, Couleurs, Langue, Mises à jour (GitHub API), Ressources, Export/Import, Réinitialiser. **Règle utilisateur : aucune fonction en double entre COLIBRI et SET.**
- Pas repris (WebSDR seulement) : rechargement WebSDR, volume par WebSDR, commande vocale, indicatif.

## Compiler / installer / essayer
- `pwsh -File .\build.ps1` → `dist\PhoneColibrinanoLink-X.XX.apk` (outils de `J:\claude\SDRLINK Smartphone\toolchain`, NDK 26.1.10909125). Clé `phonecolibrinanolink.jks` sauvegardée dans `_hors-github\cle-signature-2026-12-08.zip` (la perdre = plus de mise à jour).
- adb = `J:\claude\SDRLINK Smartphone\toolchain\sdk\platform-tools\adb.exe` ; `install -r` ; vérifier `mCurrentFocus` avant tout appui ; capture `exec-out screencap -p`.
- Extras de `am start -n fr.f5pbg.phonecolibrinanolink/.MainActivity` : `-e host H --ei port P -e pw W` (connexion), `--ez set true --ei tab N` (COLIBRI onglet N), `--ez setp true` (SET), `-e decwav ft8:/chemin.wav` (décodeur sur un WAV : ft8, ft4, cw, rtty, sstv, wspr, jt9, js8, oli, con…), `-e trkey CLE` (clé du traducteur ; ne jamais l'écrire dans le dépôt).
- Serveur d'essai isolé : copie de ColibrinanoLink avec `COLIBRI_DATA` contenant `ColibrinanoLink\reglages.ini` (source=4, hrlOn=0, sync=0, hrlCtl=0 — sinon vrai ColibriNANO / HamRadioLink !), `COLIBRI_SRVLOCAL=4`, `COLIBRI_FAKEIQ=1`, `COLIBRI_FAKEPTT=1` ; `adb reverse tcp:7931 tcp:7931`. Jamais d'émission sur la vraie station.

## Essayé / pas essayé (1.02)
- ESSAYÉ sur le téléphone de l'utilisateur relié à sa station : SET complet affiché, lecture des réglages serveur (ANotch NLMS 1), fenêtre « Boutons + − ».
- PAS ESSAYÉ : décodeurs sur signal réel ou WAV, traducteur dans Colibri, déplacement effectif des + / −, Internet/4G, émission réelle.
- Textes nouveaux de MainActivity en français seulement (non traduits par Lang).

## Publier (méthode qui marche)
`git add -A` · `git commit` · `git push` · `git tag vX.YY` + `git push origin vX.YY` · `gh release create vX.YY dist\PhoneColibrinanoLink-X.YY.apk --title "PhoneColibrinanoLink X.YY" --notes-file <notes FR+EN>`. Mettre à jour la section Versions du README et l'en-tête de ce fichier.
