# Audit — Fase 0

Data: 3 dicembre 2026. Analisi senza modifiche al codice (le correzioni di Seed XRay fatte prima dell'audit sono in un commit separato). Percorsi relativi a `src/main/java/dev/vitrux/client/` salvo diverso avviso.

**Nome:** confermato **Vitrux** (la richiesta diceva "Voxera").

**Aggiornamento dopo l'audit (3 dicembre 2026):** le funzioni restano tutte. Corretti i difetti della sezione 3.6, tolto `Pixelation.ttf`, aggiunti i testi di licenza mancanti, `CREDITS.md` e le frasi mancanti nel README, uniti i 2 commit di Meteor della sezione 2. Resta da fare la misura di partenza con spark. Le sezioni sotto descrivono il codice com'era al momento dell'audit.

## 1. Versioni

| Componente | Versione | Fonte |
|---|---|---|
| Minecraft | 26.3 | `gradle/libs.versions.toml` |
| Fabric Loader | 0.19.5 o superiore | `libs.versions.toml`, `fabric.mod.json` |
| Fabric API | 0.162.0+26.3 in build | `libs.versions.toml` |
| Java | 25 | `libs.versions.toml` (toolchain) |
| Gradle | 9.8.1 | wrapper |
| Loom | 1.18-SNAPSHOT | `libs.versions.toml` |

## 2. Distanza dal Meteor ufficiale

Misurata con `git fetch upstream` il 3 dicembre 2026.

- Base comune: `f2fdbcb5b` (1 dicembre 2026). Meteor ufficiale è su Minecraft 26.3.
- Meteor ha **2 commit** che mancano: `633ac88eb` (livello di compatibilità dei mixin a Java 25) e `e55811569` (tasti destro e centrale scambiati caricando vecchie config). In tutto 7 file, 12 righe aggiunte e 7 tolte.
- Unione di prova (`git merge-tree`, senza toccare i file): **6 conflitti**, tutti nei `*.mixins.json`; `Keybind.java` si unisce da solo.
- **Costo oggi:** basso, circa mezz'ora compresi build e test in gioco.
- **Costo ricorrente:** Vitrux ha rinominato i pacchetti (circa 990 file spostati). Ogni modifica di Meteor che tocca import o righe con il vecchio nome andrà in conflitto. Meteor ha avuto 67 commit dal 1° settembre 2026. Conviene unire spesso (ogni 1–2 settimane).

## 3. Moduli combat e render

### 3.1 Traiettorie (`systems/modules/render/Trajectories.java`, `utils/entity/simulator/ProjectileEntitySimulator.java`)

**C'è già:** arco, balestra, tridente, wind charge, palle di neve, uova, ender pearl, bottiglie XP, pozioni, canna da pesca; proiettili in volo (opzione spenta); Multishot (±10° fissi); collisioni con blocchi ed entità, Piercing; linea 3D, riquadro sulla faccia colpita e sull'entità; attrito in acqua. Il simulatore è usato anche da `ArrowDodge`.

| Richiesta Fase 1 | Stato |
|---|---|
| Valori letti dal gioco | velocità, gravità e attrito sono costanti scritte a mano (righe 78–96); letti dal gioco solo carica di arco e balestra, posizione e dimensioni |
| Attrito in lava | manca |
| Velocità del giocatore | solo con l'opzione `accurate`, spenta |
| Tridente | velocità fissa, ignora tempo di carica e Riptide |
| Balestra con fuochi | senza durata né raggio di esplosione |
| Pozioni, wind charge | senza area di effetto e spinta |
| Distanza, tempo di volo | mancano |
| Danno stimato (Power, armatura, Protection) | manca |
| Bersagli in movimento | manca |
| Cono di dispersione | manca |
| Prestazioni | percorso ricalcolato a ogni fotogramma, con un'entità nuova |

Riferimento per le frecce già presente nel codice: gravità 0,05, attrito 0,99, in acqua 0,6, ordine movimento → attrito → gravità. In Fase 1 va ricontrollato sui sorgenti 26.3.

### 3.2 Moduli combat presenti (30 file in `systems/modules/combat`)

AnchorAura, AntiAnchor, AntiAnvil, AntiBed, ArrowDodge, AttributeSwap, AutoAnvil, AutoArmor, AutoCity, AutoEXP, AutoLog, AutoTotem, AutoTrap, AutoWeapon, AutoWeb, BedAura, BowAimbot, BowSpam, Burrow, Criticals, CrystalAura, Hitboxes, HoleFiller, KillAura, Offhand, Quiver, SelfAnvil, SelfTrap, SelfWeb, Surround.

| Stile | C'è già | Lacune |
|---|---|---|
| Mace | danno con bonus mace e Density (`DamageUtils`); scelta arma in `AttributeSwap`; `NoFall` si ferma con la mace; wind charge con `MiddleClickExtra` | nessun display di altezza di caduta o danno smash; Breach e Wind Burst non calcolati; nessuna gestione wind charge |
| Crystal | calcolo danno a sé e al bersaglio, limiti, anti-suicidio, predizione di un tick (spenta), molti ritardi | nessuna gestione di totem e totem pop; scelta senza rapporto danno inflitto/subito; nessuna cache del danno |
| Spear | scambio per Lunge e portata (`AttributeSwap`), `KillAura` accetta le lance, `Hitboxes` | nessun supporto alla carica, nessun danno previsto né portata minima e massima |
| Sword e axe | `KillAura` con cooldown, `Criticals`, rottura scudo (spenta), `Reach`, `AutoWeapon` | distanza misurata dai piedi e non dagli occhi; cooldown dello scudo del bersaglio non seguito |
| Arco | `BowAimbot`, `BowSpam`, `Quiver` | `BowAimbot` ignora attrito, movimento del bersaglio e simulatore; accetta la balestra ma usa la carica dell'arco |

### 3.3 HUD di combattimento

`CombatHud` mostra il giocatore più vicino: modello, nome, ping, distanza, equipaggiamento, barra della vita. `ArmorHud`, `ItemHud` e `PotionTimersHud` riguardano il proprio giocatore. **Mancano:** collegamento al bersaglio di `KillAura`/`CrystalAura`, vita in numeri, totem pop (oggi contati solo dentro `Notifier`), totem rimasti, effetti del bersaglio, cooldown di attacco e oggetti.

### 3.4 Render

36 moduli in `systems/modules/render` più `blockesp`, `marker`, `seedxray`: ESP, Nametags, Tracers, StorageESP, HoleESP, CityESP, Chams, PopChams, LogoutSpots, Breadcrumbs, Trail, Xray, Seed XRay, Freecam, FreeLook, Zoom, Fullbright, NoRender, WaypointsModule e altri di resa visiva. Le fasi richieste toccano Trajectories e l'HUD.

### 3.5 Interfaccia (per la Fase 3: estendere, non rifare)

| Voce | Stato |
|---|---|
| Ricerca nel ClickGUI | c'è (moduli, impostazioni, alias, Ctrl+F) |
| Icone di categoria | ci sono (icone di oggetti, spente) |
| Preferiti | ci sono |
| Profili | ci sono (hud, macro, moduli, waypoint; caricamento all'ingresso) |
| Editor HUD con trascinamento | c'è (selezione multipla, aggancio, frecce) |
| Main menu personalizzato | **manca**: solo crediti, splash, titolo finestra, filigrana |

### 3.6 Difetti trovati (corretti dopo l'audit)

| Dove | Difetto | Verifica |
|---|---|---|
| `utils/entity/DamageUtils.java:229` | Density aggiunge `0,5 × caduta` senza moltiplicare per il livello; nel gioco è 0,5 per livello per blocco | confermato su `density.json` e `MaceItem` 26.3 |
| `utils/entity/DamageUtils.java:96` | la formula delle esplosioni usa sempre 12: letti e ancore (10) risultano sovrastimati | confermato nel codice e su `ExplosionDamageCalculator` |
| `systems/modules/combat/Offhand.java` (tick) | per spostare il totem controlla la mano principale invece della secondaria | sospetto, non riprodotto |
| `utils/Utils.java` `getWorldName` | in singleplayer su 26.3 tutti i mondi si chiamano `minecraft`: waypoint, stash e profili sono condivisi. Ereditato da Meteor. Seed XRay ora usa un nome suo | confermato |

## 4. Conflitti con l'ambito d'uso richiesto

L'ambito è: singleplayer, server propri o che permettono il client; nessun bypass di anticheat, nessun modulo per crashare o laggare, nessuna raccolta di dati o token. Il codice di oggi **non lo rispetta del tutto**.

**Attivi senza che l'utente faccia nulla**

| Voce | Effetto | Origine |
|---|---|---|
| `server-spoof`, attivato al primo avvio (`VitruxClient.java:102`) | si presenta come client `vanilla` e nasconde i canali Fabric | modulo di Meteor; **l'attivazione automatica è di Vitrux**, descritta nel README come privacy |
| `mixin/AddressCheckMixin` | disattiva la blocklist dei server di Mojang | Meteor |
| `mixin/DownloadQueueMixin` | cache dei resource pack separata per account | Meteor |

**Spenti finché l'utente non li accende**

- **Seed XRay**: il suo scopo è vedere i minerali dove l'anti-xray del server li nasconde. È la funzione su cui è presentato il progetto (README, descrizione, release, Discord).
- Opzioni anti-anticheat: `Criticals` (pacchetti falsi; `smash-attack` per la mace simula la caduta), `NoFall` (Packet), `Flight` anti-kick, `EntityControl` anti-fly-kick, `SpeedMine` grim-bypass, `NoSlow` air-strict, `Jesus` ncp-bypass, `Speed` NCP, `Spam` bypass.
- Altri: `AntiPacketKick`, `PacketCanceller`, `Blink`; `BookBot` (modalità PaperMC: libri enormi, abusabile); comando `.server`, che evidenzia gli anticheat.

Moduli dichiaratamente fatti per crashare i server: nessuno trovato.

**Dati e sicurezza:** nessuna raccolta o invio di token trovato nelle parti lette. Però il token di sessione e il refresh token Microsoft degli account aggiunti sono salvati **in chiaro** nella cartella del client; `Swarm` apre una porta TCP (`SwarmHost.java:21`) senza autenticazione che si veda. Chiamate a terzi: thealtening.com, laby.net, API di Mojang, solo su richiesta o per nomi di giocatori.

## 5. Licenze e crediti

### 5.1 Codice

| Componente | Licenza | Obblighi | Manca |
|---|---|---|---|
| Meteor Client (base) | GPL-3.0 | stessa licenza, sorgente, header originali, avviso di modifica **con data** | la data delle modifiche nel README |
| FerriteCore 9.0.0 (malte0811), incluso nel jar | MIT | copyright e testo della licenza insieme alle copie | testo nel jar; credito nel README |
| spark 1.10.187 (lucko), incluso nel jar | GPL-3.0 | licenza e sorgente corrispondente | credito e link al sorgente della versione |
| fabric-permissions-api 0.7.0 (dentro spark) | MIT | testo della licenza | testo |
| Fabric API (2 moduli) | Apache-2.0 | copia della licenza | niente, inclusa |
| Orbit, Starscript | MIT | testo della licenza | testo |
| MinecraftAuth 5.0.2 | LGPL-3.0 | licenza, sorgente, libreria sostituibile | link al sorgente (licenza inclusa) |
| WaybackAuthLib | Apache-2.0 | copia della licenza | niente, inclusa |
| Netty handler-proxy e codec-socks | Apache-2.0 | copia della licenza | testo |
| Reflections | WTFPL / Apache-2.0 | — / copia | credito |
| Javassist | MPL-1.1 / LGPL-2.1 / Apache-2.0 | secondo la licenza scelta | scelta (Apache) e testo |
| lenni0451 commons (gson, httpclient) | MIT | testo della licenza | testo |
| Baritone | LGPL-3.0 | usato solo in compilazione, non incluso | — |

### 5.2 Font

| File | Licenza (dai metadati del font) | Stato |
|---|---|---|
| `Rajdhani Medium.ttf` | OFL-1.1 | a posto, `OFL-Rajdhani.txt` incluso |
| `Comfortaa.ttf` | OFL-1.1 | manca il testo OFL |
| `JetBrains Mono.ttf` | Apache-2.0 | manca il testo della licenza |
| `Pixelation.ttf` (SLembas, FontStruct) | **FontStruct Non-Commercial License** | **problema:** le licenze FontStruct [vietano la ridistribuzione](https://fontstruct.com/news/2013/07/05/new-licensing-options/) a chi non è l'autore. È nel repository pubblico e nei jar delle release. Arriva da Meteor. Da togliere, salvo permesso scritto |

`Tw Cen MT.ttf` (commerciale) è stato tolto nella 1.0.0 ma resta nella storia git ereditata da Meteor.

### 5.3 Immagini e icone

| File | Provenienza | Stato |
|---|---|---|
| Logo Uomo Vitruviano (`icon.png`, `textures/vitrux*.png`, icone `vitrux.png`) | disegno di Leonardo (pubblico dominio); autore e fonte di **questa** versione digitale non registrati | da dichiarare |
| `textures/icons/gui/discord.png` | marchio di Discord, rasterizzato dal tracciato vettoriale del logo | marchio altrui: usarlo solo per il link al server; registrare la fonte |
| `textures/chams.jpg` | da Meteor, sfondo di una nebulosa di origine non indicata | da verificare o sostituire |
| `textures/steve.png` | volto di Steve (asset di Mojang), da Meteor | soggetto alle regole d'uso di Mojang |
| altre icone, texture, shader, traduzioni | da Meteor | GPL-3.0 come parte di Meteor |

### 5.4 Crediti da aggiungere

Manca `CREDITS.md`. Il README nomina solo Meteor. Manca la frase che il progetto non è affiliato a Mojang né a Microsoft.

## 6. Piano delle fasi

| Fase | Contenuto | Rischi | Come si verifica |
|---|---|---|---|
| 0bis (proposta) | togliere Pixelation, testi di licenza, `CREDITS.md`; decidere nome e ambito (sezione 4); unire i 2 commit di Meteor; **misurare con spark FPS e frame time di partenza** | senza misura di partenza la Fase 4 non può confrontare | build, test automatico, report spark |
| 1 Traiettorie | estendere il simulatore: costanti lette dai sorgenti, lava, distanza, tempo, danno, bersagli in movimento, cono di dispersione, cache del percorso | la dispersione è casuale; il simulatore serve anche ad `ArrowDodge`; ordine delle operazioni diverso per classe | confronto previsione/impatto a 10, 30, 60 e 100 blocchi in singleplayer, errore medio |
| 2 Combat | uno stile alla volta, massimo 3 proposte; correggere i difetti 3.6; tracker condiviso dei totem pop; HUD comune | il client non ha `ServerLevel`: gli incantesimi vanno letti dai dati; lancia e attribute swapping da verificare sui sorgenti 26.3 | confronto danno previsto/reale in singleplayer |
| 3 Interfaccia | `DESIGN.md` con 3 direzioni, main menu nuovo, estendere ricerca, preferiti, profili, editor HUD | assenti prove automatiche a GUI scale 1–4 e 21:9; asset solo originali o compatibili | screenshot per scala e formato |
| 4 Rilascio | spark prima/dopo (perdita < 5%), changelog, README, checksum | build non riproducibile: Loom e Baritone sono `SNAPSHOT`, i jar non hanno ordine e date fissi, la CI non pubblica checksum | due build identiche, checksum nella release |

## 7. Decisioni

1. **Nome:** Vitrux.
2. **Ambito:** le funzioni restano tutte (Seed XRay, `server-spoof` all'avvio, blocklist di Mojang, opzioni anti-anticheat). Il vincolo "nessun bypass" quindi non è rispettato e non va dichiarato nel README.
3. **Pixelation:** tolto dal codice. Resta nella storia git e nei jar delle release 1.0.0 e 1.0.1.
