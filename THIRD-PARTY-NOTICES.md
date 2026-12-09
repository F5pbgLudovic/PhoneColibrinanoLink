# Composants de tiers / Third-party components

Depuis la 1.02, PhoneColibrinanoLink reprend les décodeurs de [PhoneSDRLink](https://github.com/F5pbgLudovic/PhoneSDRLink) (même auteur), avec leur code natif (dossier `app/src/main/cpp`) :

| Composant | Rôle | Licence | Dossier |
|---|---|---|---|
| **ft8_lib** (Kārlis Goba) | FT8, FT4, FT2 | MIT | `ft8lib/` (LICENSE) |
| **radae_nopy** / **rade_c** (David Rowe, Peter B Marks, FreeDV) | FreeDV RADE V1 et V2 | BSD 2 clauses | `rade/`, `rade2/` (LICENSE) |
| **Opus** (Xiph.Org, dnn et celt) | réseaux de neurones et vocodeur FARGAN | BSD 3 clauses | `opus/` (COPYING) |
| **MFSK de Pawel Jalocha** (repris de fldigi, W1HKJ) | Olivia, Contestia | GNU GPL | `jalocha/` |
| **JS8Call** (Jordan Sherer KN4CRD et contributeurs) | données du décodeur JS8 (LDPC, CRC, Costas, Varicode, Huffman, dictionnaire `assets/js8jsc.bin`) | GNU GPL v3 | `Js8Engine.java`, `Js8Text.java` |

Sources : https://github.com/kgoba/ft8_lib · https://github.com/drowe67/radae_nopy · https://github.com/freedv/rade_c · https://github.com/xiph/opus (commit 940d4e5) · https://github.com/w1hkj/fldigi · https://github.com/JS8Call-improved/JS8Call-improved

WSPR, JT9, CW, RTTY, PSK31, Hell, SSTV, WEFAX : code écrit pour SDRLink / PhoneSDRLink d'après les descriptions publiées des protocoles (GPL v3). Hell : paramètres repris de fldigi (GPL v3).

Traduction : l'application appelle le service Google Gemini avec la clé personnelle de l'utilisateur ; aucun code de Google n'est embarqué.

**Licence** : à cause de JS8Call et de fldigi (GPL), PhoneColibrinanoLink est distribué sous **GNU GPL v3** depuis la 1.02 (fichier LICENSE). Les composants MIT et BSD gardent leur licence et sont compatibles avec la GPL v3.

---

**EN** — Since 1.02 PhoneColibrinanoLink reuses the PhoneSDRLink decoders (same author) and their native code: ft8_lib (MIT), radae_nopy / rade_c (BSD-2), Opus (BSD-3), Pawel Jalocha's MFSK library from fldigi (GPL) and data from JS8Call (GPL v3). WSPR, JT9, CW, RTTY, PSK31, Hell, SSTV and WEFAX decoders were written for SDRLink / PhoneSDRLink (GPL v3). Because of the GPL parts, PhoneColibrinanoLink is released under the **GNU GPL v3** from 1.02 on (see LICENSE). The translator calls Google Gemini with the user's own key; no Google code is bundled.
