# Performance

## How to measure

With the game closed, put the jar in `mods`, create the file `vitrux-client/run-benchmark` in the game folder (write `exit` in it to close the game at the end) and start a singleplayer world. Use a world you can spare: the player is put in spectator mode above one spot and turns once around during each run, with vertical sync and the frame limit off. Settings, modules and the player are put back afterwards; the world is left in clear weather, around noon. It takes about 13 minutes. Leave the PC alone meanwhile.

A run during which a screen opens, or the window is minimised or loses exclusive fullscreen, is started again.

Results are written to `vitrux-client/bench` as text and CSV. Each scenario is run three times, 45 seconds each, and the median is reported. *1% low* is the frame rate of the slowest 1% of the frames taken together.

## With Lithium, BadOptimizations, ImmediatelyFast and More Culling, 3 December 2026

Same PC and settings as the baseline below, with the four mods added. Discord was open in the background. No run had to be started again.

| Render distance | Modules | Average FPS | 1% low | 0.1% low | 99th percentile frame |
|---|---|---|---|---|---|
| 12 | off | 279 (+10%) | 207 (+29%) | 147 (+27%) | 4.5 ms |
| 12 | heavy | 213 (+16%) | 141 (+28%) | 102 (+21%) | 6.0 ms |
| 32 | off | 131 (+10%) | 102 (+29%) | 75 (+21%) | 9.0 ms |
| 32 | heavy | 114 (+13%) | 82 (+17%) | 75 (+21%) | 11.2 ms |

The averages of the three runs differ by less than 1%; one run at 32 chunks with modules off had a 0.1% low of 45. The percentages compare two separate sessions on one PC, and the code of Vitrux changed between them too, so not all of the difference is owed to the four mods.

## Baseline, 3 December 2026

Vitrux before those four mods were added (FerriteCore and spark bundled), Fabric API installed. Minecraft 26.3, Java 25, 1920x1080, AMD Ryzen 7 9700X, NVIDIA GeForce GTX 1650. *Heavy modules* are Seed XRay, ESP, Tracers, Nametags, Storage ESP and the HUD.

| Render distance | Modules | Average FPS | 1% low | 0.1% low | 99th percentile frame |
|---|---|---|---|---|---|
| 12 | off | 254 | 160 | 116 | 5.7 ms |
| 12 | heavy | 184 | 110 | 84 | 8.2 ms |
| 32 | off | 119 | 79 | 62 | 11.6 ms |
| 32 | heavy | 101 | 70 | 62 | 13.8 ms |

The averages of the three runs differ by less than 3%. No comparison with other clients or with plain Minecraft has been made.
