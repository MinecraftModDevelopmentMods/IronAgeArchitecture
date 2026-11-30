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

## Original preview results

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

## City performance work

The ten-player recording traced a long building tick to an autosave. Melting
snow had changed the chunks, so the server was writing every rafter and slate
again on the same tick. Roof cells now keep a packed copy that can go straight
back to disk until a player changes the structure. Opening a window, replacing
a covering or taking down a beam invalidates that copy.

Each chunk saves its snow surfaces once and refers to them by number. On the
500-house save, 138,780 snowy sections used just 390 distinct surfaces. The
server looks up the snow touching a block when something collides with it or
a player points at it. Each player's send queue records changed positions in a
bit set and sends the latest state as bandwidth becomes available.

The new reader accepts the previous roof and snow formats. Use a copy of a
world for testing if you intend to return to the earlier JAR. Once a chunk has
been saved with the new format, the earlier preview cannot read its roof data.

On the original 500-house snowy save, ten players building in different
districts held 20 TPS. The 95th percentile was 10.4 ms and the worst building
tick was 195 ms, down from 39.8 ms and 2,513 ms in the previous preview.
The first simultaneous join still took a 1.70-second tick. Of the 930 chunks
in those districts, 464 had terrain waiting for its first vanilla lighting pass.

Two separate server starts on an established copy with that lighting complete
had worst building ticks of 220 ms and 217 ms. Their worst simultaneous join
ticks were 244 ms and 746 ms. The latter coincided with 740 ms of JVM pause
time when class metadata reached the collection threshold. All runs used the
normal collector. The local timing receipts are under
`D:/IronAgeArchitecture/manual-testing/roof-snow-0.1.18-tuning`.

### Revisiting the slowest city runs

Snow now reuses an unchanged chunk's saved data, and a weather check reads the
outer roof covering directly. Snow growing or melting beside a cob corner also
leaves the wall's curve alone. Placing a solid block in the same spot still
changes the joint. In the 500-house replay the new weather check produced the
same snow surface in all 330,706 comparisons. Across 960,000 lookups it used
21 MB of temporary memory, down from 367 MB.

The first-visit and established saves have the same buildings. On the
first-visit save, 464 of the 930 chunks around the players were still waiting
for Minecraft to light them. In three previously recorded slow join ticks,
182 of 183 server CPU samples fell inside that lighting pass. The established
copy lets us measure what happens when players return to districts that are
already lit.

Ten players then built at once in different parts of the established city.
In the first comparison the 95th-percentile building tick fell from 32.0 to
6.8 ms. With the old and new builds run in reverse order it fell from 30.4 to
12.6 ms. Both pairs held 20 TPS while building. The worst building tick went
from 225 to 346 ms in the first pair and from 234 to 222 ms in the second.
The nine background clients used smaller heaps and silent audio in the second
pair. The server and the visible client's settings were the same within each
pair.

On first visits, the previous build recorded a 1.51-second join tick. The
revised build recorded 2.87 seconds in one attempt and 2.31 seconds in a
fresh run with the same settings. The first of those attempts later stopped
during the return trip when the shared test host ran low on memory. The
first-visit timings still warrant holding this preview back from beta.
The [local comparison](D:/IronAgeArchitecture/candidates/0.1.18.110021-winter-roofs-city-review/QUALIFICATION.md)
includes each attempt, the client frame timings and the saved-world checks.

### Comparing 2 GiB and 4 GiB servers

We replayed the same 500-house saves with ten separate Minecraft clients.
Each player built, travelled out of their district and returned. Only the
server heap changed within each pair. Both sizes used four server processors,
six-chunk view distance and the normal Java 8 garbage collector.

| Server measure | 2 GiB | 4 GiB |
| --- | ---: | ---: |
| Established city, 95th-percentile building tick | 5.7 ms | 5.7 ms |
| Established city, worst building tick | 175 ms | 134 ms |
| First visit, worst building tick | 308 ms | 130 ms |
| First visit, worst join tick | 1.07 s | 1.09 s |

Both servers held 20 TPS while building. The worst first-visit join tick used
about a second of server-thread CPU on both heaps, with zero recorded garbage
collection during either tick. In the established city the 4 GiB server's
worst join tick took 372 ms, including 359 ms of garbage collection. These
figures come from one run per build setting and save. We use the 4 GiB setup
for the next round of tuning and keep the 2 GiB results for smaller servers.

In a separate 4 GiB recording, 55 of 58 server samples from the four slowest
first-visit join ticks were inside Minecraft's lighting pass. During building,
the recording also caught the server searching through chunks with colliding
keys in a player's snow update queue. The snow chunk index and the per-player
queues now spread those keys across the map while keeping their delivery order.

With that change and the shelter lookup improvement, all three 4 GiB city
runs held 20 TPS during building. The worst building ticks went from 134 to
174 ms in established districts, from 130 to 158 ms on a first visit to
separate districts, and from 116 to 150 ms with everyone in the same district.
The peaks overlapped autosaves. In the recording, four of five samples in
that tick were in vanilla or Forge serialization and one was in the mod's
snow writer. The tuned build stays a local preview.

### Timing the autosave

With ten players building in the 500-house city, the original building
autosave ticks took 153–166 ms. The roof and snow save callbacks accounted
for 8.7–14.9 ms of those ticks. The roof callbacks reused every snapshot
and took about half a millisecond. Most of the mod's measured work was in
the snow snapshots. This measures the callbacks on the server thread. Anvil
queues the chunk compression and region writes for its file I/O thread.

The first autosave on the copy with older roof data was a different case.
It packed 546 legacy roof chunks during the save. Preparing those snapshots
through the existing chunk-work queue reduced the roof callbacks from
98 ms to 0.8 ms and the whole autosave tick from 318 to 176 ms in the matched
comparison. A save that arrives before the queue finishes still writes the
current roof. The largest join tick in the revised run took 1.54 seconds.

When only snow timers change, the save can now reuse the immutable layout
and shape palette. The new snapshot has its own timer records so Anvil can
finish any earlier write independently. The whole building autosave took
152 ms in the revised first-visit run and 210 ms on the established copy,
compared with 153–166 ms before the changes. The city tests establish a
shorter legacy conversion autosave. Routine building autosaves still vary
between runs.
