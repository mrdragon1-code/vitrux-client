# GUI morbida e animata (restyle del tema Vexora)

## Intento
Rendere il pannello dei moduli e il resto dell'interfaccia di Vexora più carini: angoli tondi, ombre morbide, nuovi font, animazioni ovunque, texture animate. Richiesta dell'utente; il motivo oltre all'estetica non è stato detto.

## Obiettivi
- Angoli tondi e ombre su finestre, righe dei moduli, pulsanti, checkbox, slider, caselle di testo, dropdown, sezioni, tooltip, top bar.
- Font tondi inclusi nel jar: Nunito per il testo, Fredoka per i titoli. Rajdhani, Comfortaa e JetBrains Mono restano selezionabili.
- Animazioni (una sola curva ease-out, senza rimbalzo, onda al click o scintille): apertura delle schermate, finestre che entrano una dopo l'altra, hover in dissolvenza, switch a pillola dei moduli, checkbox, dropdown, tooltip.
- Quarto stile "Sakura", predefinito: superfici scure, un accento rosa, il lilla solo nell'artwork; al massimo 12 petali lenti sullo sfondo e due o tre che cadono dallo switch acceso.
- Stesso linguaggio nei menu di gioco ridisegnati da Vexora, nei toast e negli sfondi dell'HUD.

## Non obiettivi
- Nessuna modifica al comportamento dei moduli.
- Nessun cambio di struttura: restano le finestre trascinabili, le posizioni salvate, le schermate delle impostazioni. Le righe dei moduli si allargano per fare posto allo switch.
- Nessuna texture di blocchi, oggetti o mob di Minecraft.
- Nessun secondo tema separato.

## Anti-obiettivi
- Configurazioni o colori personalizzati persi.
- Testo meno leggibile a scala 1.
- Calo di FPS visibile con la GUI aperta o con l'HUD.
- Testo o click che non seguono ciò che si vede durante un'animazione.

## Vincoli
- Minecraft 26.3, Java 25, un solo jar, GPL-3.0. Asset solo ridistribuibili (OFL per i font, con testo della licenza nel jar e riga in `CREDITS.md`).
- Font: TrueType statici (`FontUtils` accetta solo l'intestazione `00 01 00 00 00`; stb_truetype di un font variabile disegna solo l'istanza di default). Presi dai repository ufficiali; accenti italiani da verificare.
- La GUI disegna con `GuiRenderer`/`Renderer2D` (triangoli, pipeline `pos_color`); i menu di gioco con `GuiGraphicsExtractor` (solo rettangoli e blit).

## Approcci
- **A. Restyle del tema attuale (scelto dall'utente).** Tutti gli schermi migliorano insieme, layout e configurazioni restano; la struttura resta a finestre.
- B. Secondo tema "Soft". Il tema attuale resta intatto; circa venti widget da duplicare.
- C. GUI rifatta con barra laterale e card. Salto visivo più grande; molto più lavoro e rischio.

## Come (scelte di chi costruisce, correggibili)
- **Angoli tondi:** geometria in `Renderer2D` (ventagli di triangoli per gli angoli, bordo sfumato per l'antialiasing e le ombre) sulle pipeline esistenti, senza shader nuovi. Serve anche la variante con texture per il motivo dei pannelli. Nei menu di gioco, angoli a righe di `fill`.
- **Impostazioni nuove:** nel tema raggio degli angoli (12; 0 = squadrato), animazioni sì/no e velocità; nell'HUD `rounded-corners` (raggio 4); watermark dei menu fermo (predefinito) o "breathing".
- **Header** delle finestre a colore pieno (scurito se troppo chiaro) con linea d'accento; logo dello sfondo fermo; titoli dei moduli allineati a sinistra.
- **Animazioni:** una piccola classe condivisa (easing ease-out e molla, avanzamento in base al tempo del frame). Durate indicative 120-200 ms. Con animazioni spente tutto va subito allo stato finale.
- **Font:** nuovo default Nunito. Nessun codice di migrazione: si salvano solo i valori diversi dal default, quindi chi usava il default passa a Nunito da solo e chi ha scelto un altro font lo tiene. Fredoka (fuori da `BUILTIN_FONTS`) per i titoli tramite un secondo renderer di testo, solo quando il font scelto è Nunito; il renderer dei titoli è usato anche per misurarli.
- **Stile Sakura:** nuovo valore di `VexoraStyle`, artwork disegnato da `tools/MakeTextures.java`; particelle animate da codice. I tre stili attuali restano. Chi non ha mai cambiato stile (o è tornato su Night Teal, il vecchio default) passa a Sakura; i colori scelti dall'utente restano.
- **Tema Mono:** prende angoli e animazioni, tiene i suoi colori e i pannelli senza motivo.

## Scelte emerse dal controllo sul codice
- Le pipeline `UI_COLORED` e `UI_TEXTURED` hanno il culling attivo: il perimetro delle forme gira come i quad attuali. L'antialiasing è un anello di circa 1 px verso alpha 0, su copie dei colori. La molla è limitata perché l'alpha non superi 255.
- Raggio delle finestre 12 per unità di `theme.scale` (slider 0-16), controlli due terzi, 3-12 segmenti per angolo, mai oltre metà lato. Menu e toast leggono il raggio del tema attivo in unità GUI.
- Bordi come anelli, non come due rettangoli sovrapposti. Ombre disegnate fuori dagli scissor, nessuna ombra sulle righe che scorrono.
- Prima delle animazioni: alpha annidabile in `GuiRenderer`, salvato anche nelle operazioni di testo.
- Entrata delle finestre con dissolvenza e rivelazione dall'alto, senza spostamento, così i click coincidono. La cascata si ripete a ogni apertura, cambio di tab e ritorno da una sottoschermata. 
- Chiusura di una finestra: il corpo si disegna con l'altezza animata; da chiusa, l'header è tondo su tutti gli angoli. In `ModulesScreen` evidenziazione rientrata e margine inferiore pari al raggio.
- Switch a pillola sulle righe dei moduli; il pomello si allunga un poco nel tragitto.
- Sakura va in coda a `VexoraStyle` e imposta anche il colore di sfondo dei pannelli. Particelle in un nuovo `VexoraParticles`, massimo 40, ferme con le animazioni spente. Icone generate da `MakeTextures`; logo e Discord invariati.

## Fasi
1. Angoli tondi e ombre nella GUI.
2. Font nuovi.
3. Animazioni.
4. Stile Sakura, particelle, icone.
5. Menu di gioco, toast (senza lo sprite vanilla), HUD.

## Verifica
- `gradlew build verifyOreSim verifyMixins` dopo ogni fase (JAVA_HOME su JDK 25). Non esistono unit test.
- Self-test in gioco con screenshot (aggiungere lo stile Sakura e la galleria dei widget), solo quando l'utente non sta usando il PC.
