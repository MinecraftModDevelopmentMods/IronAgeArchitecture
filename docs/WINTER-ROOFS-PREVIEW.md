# Winter roofs · 0.1.18

This is a local preview. Publication is a separate step.

The save point before this work is `90f2735`, pushed to SkyBlade1978's
`feature/1.10-gable-windows`. Snow work uses `feature/1.10-roof-snow` in the
existing 1.10 checkout.

## Behaviour

Snow follows manual thatch, slate and clay roofs, finite smart thatch and the
architect's saved roof coverings. The first stage is a sparse dusting; eight
further stages use vanilla eighth-block depths, measured vertically.

Defaults are about a minute to the first dusting, 150 seconds per deeper stage,
and 150 seconds per melting stage. An exposed roof reaches a full block in
about 20 minutes of continuous, loaded snowfall. Cold roofs retain their snow.
Warm biome conditions and block light above 11 cause gradual melting. This uses
Forge's snow eligibility and dimension weather hooks, without inventing seasons.

Shovelling clears the selected local covering before the roof can be mined.
Drops depend on the actual snow volume, including clipping and partial panels.
The dusting has no drop. Roof salvage and workbench payments remain separate.
Opening a casement clears loose snow from its swing.

Icicles are decorative. Their attachment follows the actual edge, including
half-cell overhangs, and allows for the covering and fascia beneath it.
Slides follow at most 32 loaded route cells, transferring one source patch to
supported, clear ground. They do not damage blocks, hurt entities or increase
the quantity of snow. An obstructed or unavailable landing cancels the slide.

## Performance and storage

One hidden, itemless block represents snow fragments in otherwise empty cells.
All roofing names and metadata stay unchanged. The helper remains registered
when weather is disabled. No recipes or creative items are added.

Versioned chunk data holds the sparse roof index, snow depth, progress and
immutable surface descriptors. Loading does not survey roofs or build meshes.
The final unload save uses an immutable snapshot keyed weakly by its chunk:
Forge can fire the unload event before asking for the chunk's saved data.
Progress changes mark the chunk for saving even before its next depth stage.
Old roofs are indexed in small queued batches; empty storage sections are skipped
and a mutable scan position avoids allocating a block position for every voxel.
Rendering, collision and targeting use cached, clipped local geometry.

Weather has a one-millisecond soft server-wide tick budget, with bounded jobs.
One job can exceed that target; qualification reports the observed maximum.
Snow has 32 KiB and half a millisecond of the existing network allocation;
workbench traffic retains 224 KiB and 1.5 ms. Snapshots use a per-packet surface
dictionary. Weather deltas coalesce briefly; player clearing is immediate.
No chunks are forced to load and unloaded time is not simulated.

Fresh Automatic registration is 327 block IDs, 167 visible variants and 353
recipes. Iron Age survival remains at 59 recipes. Manual and Hybrid keep 473
block IDs. The only new ID is the hidden snow helper; roofing recipes and item
counts are unchanged.

## Verification

Use fresh destinations and retain failed attempts:

```
gradlew.bat check build auditArtifacts prepareEclipse verifyEclipseProductionClasspath prepareProbe
scripts/invoke-runtime-probe.ps1 -Mode roof-snow -RuntimeRoot <fresh-root>
scripts/invoke-runtime-probe.ps1 -Mode roof-snow-reload -RuntimeRoot <same-root>
scripts/invoke-client-preview.ps1 -RoofSnow -Runtime <fresh-client> -PreviewName "Winter Roofs Preview"
node scripts/audit-roof-snow.cjs <saved-world>
```

The city workload uses a separate snowy copy of the existing 500-house fixture.
It tests cold loading, snowy idle, an accelerated ten-second thaw during
simultaneous building, and travel, with 1, 5 and 10 native clients grouped and
spread out. Compare with the same candidate and roof weather disabled.

The dedicated server uses a 2 GiB heap and four reported processors. The clients
share this host and GPU, so this is not a ten-PC frame-rate benchmark. Loopback
does not cover internet latency or limited upload bandwidth. Automated results,
visual review and the player's gameplay acceptance are separate.

Candidate hashes, final receipts and any remaining limitations are recorded with
the delivered preview after qualification.

## Local results

The player candidate is SHA-256
`7ba59f116a7b283c9e00df5aa51ad9701619463f77be0f1300d19eb3b927ee54`,
from runtime source `4186733`. The final multiplayer probe is `89896723…844c6caf`
from `5d4f24d`. The 175 unit tests, resource/package/Eclipse checks, 13 packaged
runtime configurations and native cottage checks passed on this player binary.

All twelve final multiplayer cases passed their runtime and saved ownership
checks. Every saved world had zero orphan snow helpers and zero missing owners.
The final receipts are in
`D:/IronAgeArchitecture/manual-testing/roof-snow-0.1.18-matrix/qualified-final`.

Building phases achieved 19.76–20 TPS, with p95 ticks below 40 ms. That meets the
defined steady-play target, but it is not stall-free acceptance: the widest snowy
case had a 2,513 ms building tick, including 1,785 ms of GC. The largest weather
batch took 120 ms elapsed. Cold loading and travel also have long ticks. These
limits remain visible in the delivered qualification report; beta performance
and manual gameplay acceptance are still pending.

The earlier `ae4038…631dc9` candidate was rejected after a disk audit found lost
ownership on unloaded chunks. Its failed audit and the red save-order regression
are retained. The corrected candidate passed that regression and the full city
disk audits. Earlier runtime passes do not qualify the rejected JAR.
