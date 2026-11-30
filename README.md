# Iron Age Architecture

![Iron Age Architecture](art/branding/iron-age-architecture-logo-v1.png)

Cob cottages, timber-framed houses and upper floors that reach out over narrow streets.

Iron Age Architecture adds building materials and structural details for medieval villages,
market towns and fantasy cities. Inspired by places such as Rye in East Sussex, it gives you
more control over the walls, framing and rooflines that give these buildings their character.

## Walls and roofs

Build with earthy cob or a pale limewashed finish, then choose how much timber you want to show.
The wattle-and-daub kit includes plain infill, substantial posts, horizontal rails, narrow studs,
close studding and diagonal braces. You choose the spacing and pattern, from a modest cottage
to a richly framed townhouse. Matching timbers join around corners and through intersections.

All six vanilla wood types are available. Cob comes in blocks, slabs and stairs, and smooth
slate and clay tile roofs have automatic corners and separate ridge caps.
Smart thatch turns a stepped outline into joined slopes, hips, valleys and ridges,
with a weathered straw finish, thick cut edges and a sloping underside.
Clay tiles also come as full and half-depth hanging panels for gables and upper walls.
Finish clay roofs with timber fascia boards at the eaves and matching trim along the gable and ridge.
Fit a dark oak soffit underneath to line the eaves.
Fit iron guttering to the fascia and run a downpipe under the overhang. Connected outlets and pipes drip in the rain.

Leaded windows bring some light into the houses. Choose diamond or rectangular leading,
match the timber and daub to your walls, then stack sections to make taller casements.
They swing outwards with a right-click or redstone, and each column opens separately.
Full and half-depth surrounds fit both ordinary walls and projecting upper floors.

## Rounded cob

Smart cob makes continuous earthen walls with softer corners and rounded outlines.
Build a connected wall from full blocks, using a stepped outline for a curved bay or
an oval cottage. The shaping stays inside the blocks you've placed, so thicker walls
give it more room. Raw cob has a warm earth finish with a little straw; limewashed cob is pale and softly mottled.

Four matching cob in a square make four smart cob. Craft one alone to recover the
ordinary block, or limewash it singly or in batches of eight. Smart cob is available
in Automatic and Hybrid, independently of timber framing. Existing cob blocks keep their original shapes.

Smart cob works with the existing doors and windows and the new smart thatch.
Cob-specific windows remain a later addition.

## Smart thatch

The architect's workbench lets you plan a roof before building it. Lay the attic floor
between the walls, at the same block level as their top course, and put the bench
on it. If the floor is already on top of the walls, use **Floor > Fit floor inside**
at the bench. It lowers the floor and bench one block and returns the edge pieces.
Reopen the bench and rebuild the roof at its new level. Choose a pitch,
raise the roof, adjust each overhang and let the eaves drop over the wall edge.
Choose traditional ties, room-height collars or an open vault.

Every bench comes with its clipboard ready on top. Sneak-use an empty hand to
take it, or lift it from the tool slot. Use it on the bench to put it back.
The clipboard is removed when its bench is broken. Walk around your personal preview. Add openable roof
windows, gabled or wide shed dormers, or turn either roof side into a mansard.
Choose the timber, leading and wall finish for each feature. Undo and redo
let you try changes before committing to them.

Return to the bench to check what to add, reuse and recover. Supply the materials
and build the changed sections. Dormers include their framing, cheeks and windows.
Their roofs start bare, just like the main roof. The clipboard leaves the covering
to the workbench instead of choosing thatch for you.
Once the frame is built, open **Roofing** at the bench. Choose thatch, slate or
clay tiles, supply the displayed amount and press **Apply roofing**. It fills bare
sections and keeps any covering already fitted. You can still fit individual
sections by holding Smart Thatch, Slate Roof or Clay Tile Roof and clicking a
sloping rafter or batten.
The bench can close each gable
with matching cob, framed daub or hanging tiles, cut to meet the roof slope.
Choose each end separately on its gables page, or leave it open. Unchanged sections keep their
covering and window state. Fit existing gutters to the planned fascia, and add a
soffit underneath or choose boxed eaves. Downpipe routing remains your choice.
The bench can be moved afterwards; the roof and its drawing remain.

Breaking a timber removes the whole beam and returns matching planks. Crossings
share their material cost, so recovered wood is paid only once; repairing that
part of the frame needs timber again. Use **Deconstruct** at the bench to recover
the whole roof's materials while keeping the attic floor and workbench.

Stand by the gable and sneak-right-click in the air to open clipboard settings. Choose
the height, timber, finish and leading, then **Place gable window**. Right-click
the wall preview to mark the bottom of the window. An open end gains matching
infill in the drawing. Use **Place roof window** for a flush rooflight. Return
to the bench to supply the materials and build the opening. These use the same outward-opening leaded casements as the wall kit.

Place a rough roof in steps, choosing its height and overhang. Smart thatch chooses
slopes, corners and ridges from the blocks beside it. Three wheat above three sticks
make six pieces. Leave holes for chimneys and roof openings.

The shapes update with ordinary block changes, using a small set of shared models.
Lay one rising course per row for a pitched roof. Add another row beyond the walls
for an overhang, and continue the pitch past the gable for a thick raking edge.

The covering is half a block deep, with its underside following the slope. Low
edges can reach half a block into the cell below; walls and other supports trim
that part of the covering. Point at the top or underside to pick or mine the same
roof section. It still costs and drops one piece.

This update changes the appearance of earlier smart roofs while keeping their
placed material. Earlier rounded helpers are replaced as their chunks load.
Try the change on a copy before updating a world.

Automatic uses smart thatch. Hybrid adds it alongside the original golden slopes and
ridge caps; Manual keeps the individual pieces. Existing configurations retain the old
roof IDs so saved roofs keep their appearance. Leave `building.retainLegacyThatchIds`
enabled for worlds containing those older roofs.

## Snow and winter weather

Exposed thatch, slate and clay roofs gather snow in cold weather, including roofs built
at the architect's workbench. It starts as a light dusting, then builds through eight
depths towards a full block over about a Minecraft day of continuous snowfall.

Snow stays after a cold storm. Warm conditions and strong nearby light melt it slowly.
Point at the snow and shovel it away to leave the roof intact. Short icicles appear
beneath snowy edges, and deep snow can occasionally slide onto clear ground below.
Slides do not hurt anyone or damage the building.

The server's weather settings control the rate, maximum depth, icicles and slides.
Snow is separate from the roof materials, so it does not change the workbench bill
or the wood recovered when a beam is removed.

Back up your world before updating. This version reads older roofs and snow, but
older previews cannot read roof chunks after this version has saved them.

## Smart timber walls

Build the wall, add doors and windows, and let smart wattle and daub arrange the timber.
Posts frame the openings, rails follow the storeys and braces fill the solid bays.
Different sizes and openings give the houses different framing.

Automatic is the default building mode. You build with smart walls, and the manual
wall patterns stay out of the inventory and registry. Choose Hybrid to add deliberate
posts, rails and braces alongside the smart walls, or Manual for the individual pieces.
Existing configurations keep their selected mode and retain the older block IDs for saved buildings.

## Fireplaces and chimneys

Build a small brick hearth or a wider stone inglenook with separate jambs and lintels.
Light the firebox with flint and steel. Run straight flues side by side to carry smoke
from fireplaces on different floors through one stack, with a separate outlet for each fire.
Clay tile collars carry the roof slope up to the sides of the stack.

## Overhanging upper floors

Projecting upper storeys, known as jetties, are a central part of the kit. Half-depth walls,
short returns and matching corner posts let you move a facade out by half a block or a whole
block. Repeat the step on another storey to build the increasingly narrow streets of a fantasy city.

The extra space is usable inside. Timber floors finish the projection with floorboards,
exposed joists and continuous edge beams underneath. Optional brackets add detail below selected
floor edges, and matching corner pieces let the overhang continue around the side of a building.

## Getting started

Iron Age Architecture targets **Minecraft 1.10.2 with Forge**. Everything is crafted from vanilla
ingredients, and the main content families can be enabled or disabled in the configuration.

See the [CurseForge files](https://www.curseforge.com/minecraft/mc-mods/ironagearchitecture/files/all)
for downloads and the [changelog](CHANGELOG.txt) for what's changed since the first alpha.

Start with plain wattle and daub and surround it with four matching planks to make four
smart walls. Build the house and leave openings for doors and windows. Cut full panels
into thin ones for half-block overhangs, then sneak-use two thin panels together to turn
a corner. Item tooltips give a reminder while you build.

In Hybrid and Manual, the same starting recipe makes post panels. Shape those into
rails, studs, braces and corners. Paired designs swap one-for-one, and offcuts can be joined back together.

You can limewash pieces before or after shaping, singly or in batches of eight. The
[crafting guide](docs/BUILDING-GUIDE.md#crafting) covers the wall patterns, floors,
brackets, roofs and fireplaces.

## Building through the ages

The series covers a broad span of traditional buildings. Creative tabs group the pieces by era:
**Iron Age** starts with shared cob, plain daub and thatch, while **Late Medieval & Tudor**
contains the timber-framed houses, jetties and the rest of the current village kit.
Basic materials appear in both palettes.

The framed palette takes its name from the late medieval and Tudor buildings that inspired it.
Mermaid Street grew over several centuries: Historic England dates the
[Mermaid Hotel's timber frame](https://historicengland.org.uk/listing/the-list/list-entry/1251961)
to the late 15th century, and records a 15th-century front range and 16th-century wing at
[5–6 Mermaid Street](https://historicengland.org.uk/listing/the-list/list-entry/1251938).
These are building palettes for Minecraft rather than exact historical reconstructions.

For a survival world set in a particular period, choose one or more eras in
`config/ironagearchitecture.cfg`. Shared recipes stay available when any selected era uses
them. All eras are enabled by default. See the [configuration guide](docs/BUILDING-GUIDE.md#era-palettes)
for the settings.

Iron Age Architecture works independently of Iron Age Furniture. You can use the two together
to build and furnish your village.

- [Building and crafting guide](docs/BUILDING-GUIDE.md)
- [Changelog](CHANGELOG.txt)
- [Report a problem](https://github.com/MinecraftModDevelopmentMods/IronAgeArchitecture/issues)
- [Development and local testing](docs/DEVELOPMENT.md)

This is an early alpha. Feedback on the appearance, crafting and placement of the pieces is
welcome, especially around corners and overhanging floors. Please include the mod version and
a screenshot when reporting a problem.
