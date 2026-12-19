# Orion's Tech 1.2 release notes

Minecraft 1.21.1 · NeoForge · December 13, 2026 · [한국어](CHANGELOG-1.0-1.2.ko.md)

Version 1.2 adds grid-scale power storage, laser transmission, and recipe selection through AE2 processing patterns. New production lines turn coal tar into photoresist and ilmenite into titanium.

These notes compare **1.0 and 1.2**. For the current build's dependencies, see the [installation guide](README.md#playing-the-mod).

## Before upgrading

**Back up your world first**, especially if you have facilities on the Moon or Mars or use custom data packs.

- Orion's Tech now incorporates the previously bundled Kmutliblock 1.0 and Spaced Core 0.1.0. They share one mod entry and creative tab. Version 1.2 requires Grid Engineering 1.4.3 or later and Fusion 1.3.9 or later.
- Legacy `kmutliblock:` hatches, buses, coils, controllers, and items remap to `orionstech:` when loaded. SHV becomes EV, CHV becomes IV, and PLV becomes LuV. If an older save already replaced a block with air, use a backup that still contains the block.
- For dimension folders and data packs, stop the game and server and follow the [world migration guide](README.md#migrate-an-existing-world). The [converter](tools/world-migration/MigrateIntegratedWorld.py) operates on a copy. Use `--scripts` separately for external scripts and check dynamically constructed IDs by hand.

### Production lines to update

| Process | 1.0 | 1.2 |
| --- | --- | --- |
| Coke Oven, one coal | 1 coke and 1,500 mB creosote | 1 coke and **10,000 mB coal tar** |
| Coke Oven, one log | 2 charcoal and 1,000 mB creosote | 2 charcoal |
| Crushing raw ore | 2 crushed ore | 1 guaranteed, plus a chance of 1 more based on voltage |
| Washing iron or nickel | Manganese or chromium dust | Crushed manganese or chromium ore |
| Processed ores for Electric Blast Furnace metals | Smelt directly into ingots | Smelt into dust in a vanilla furnace or blast furnace, then process the dust |
| Titanium ingots | Smelt titanium dust in a furnace | Reduce titanium tetrachloride, then vacuum-cool the hot ingot |

Drain any creosote left in the Coke Oven into a separate tank. Update the output filter and pipes for coal tar and allow 10,000 mB of free capacity per coal.

## New features

### Six multiblocks

| Machine | What it does |
| --- | --- |
| Substation | Stores power in a cube with sides of 5, 7, 9, or 11 blocks. Mix LV through LuV batteries for capacity. Hatches set voltage and current and can occupy edges and corners. |
| Active Transformer | Converts directly between tiers and supplies several output voltages at once. It draws power on demand from input hatches. The 3×3×3 structure needs a central Active Transform Management Unit and at least eight High-Current Safety Casings. |
| Large Chemical Reactor | Runs six dedicated processes and standard Chemical Reactor recipes. Standard recipes take half their usual time. Install a pipe casing at the core, one coil in the center of any face except the front, and at least six regular chemical reaction casings. |
| Vacuum Cooler | Produces liquid air with a reusable air intake and cools hot titanium ingots. |
| Precision Laser Engraver | Uses silicon wafers and photoresist to make RAM, CPU, NAND, PMIC, ASIC, and SoC chips. The installed lens determines the process and beam color. |
| S7 Entities | The 9×9 footprint is 13 blocks tall. Each tick it copies the first slot of the first standard input bus in structure order into available output space. It keeps the original and stops when that slot is empty. |

### Power and lasers

- Energy input and output hatches now come in 4 A, 8 A, and 16 A variants alongside the original 2 A model. The rating sets the maximum. Actual transfer follows demand.
- Diodes cover LV through LuV. Right-click with a wrench to raise the limit through 1, 2, 4, 8, and 16 A. Sneak and right-click to lower it. Diodes cannot share a face with a transformer or another diode.
- The 24 laser input and output hatches cover HV, EV, IV, and LuV at 64, 128, and 256 A. Only an Active Transformer can transmit. Each beam travels up to 256 blocks without loss. Standard substations do not accept laser hatches.
- A Laser Distributor splits one input across up to five outputs. Each output starts a fresh 256-block segment. Combined output cannot exceed input.
- Beams pass through air and blocks tagged `orionstech:laser_transparent`. Glass and grass block beams by default. Connections remain visible at zero demand.
- Hold the use button with a Laser Core to project a red pointer and mark the target face. Other players can see both.

### AE2 automation and storage

- ME item and fluid hatches handle 36 resource types each, with separate filter and buffer pages. The ME Pattern Buffer supports reusable ingredients such as lenses and air intakes.
- Attach ME Integration Modules to any face of a single-block processing machine except the front. All modules on that machine share one channel and 36 processing pattern slots. Each slot previews the pattern's main output.
- A pattern binds automatically when exactly one recipe matches its inputs and outputs. The machine keeps requests separate and returns results to the ME network. Breaking it preserves the current batch's ingredients, queued materials, completed products, and patterns in a recovery module.
- Super Chests and Super Tanks span LV through IV. Capacity quadruples per tier, reaching 1,048,576 items or 262,144,000 mB at IV. Void mode discards overflow.
- Void Bubble Storage has 1,200 item slots. Void Bubble Fluid Storage has 360 fluid slots. Each slot holds up to 2,147,483,647 items or mB. Both support AE2 and retain their contents when moved.

### Ores and materials

The Ore Washer now has three output slots, up from two. The Ore Concentrator has four, up from one. Each successful byproduct roll yields one crushed ore.

| Process | Feed | Byproduct | Chance in 1.2 | Change from 1.0 |
| --- | --- | --- | ---: | --- |
| Washing | Iron | Manganese | 25% | Replaces dust |
| Washing | Nickel | Chromium | 40% | Replaces dust |
| Washing | Copper | Molybdenum | 20% | New |
| Washing | Tin | Lithium | 20% | New |
| Concentration | Iron | Ilmenite | 50% | New |
| Concentration | Nickel | Magnesium | 50% | New |
| Concentration | Aluminum | Phosphorus | 20% | New |

- Each of the four ore-processing stages can yield one extra primary product. The chance starts at 20% at LV and increases by 10 percentage points per tier. The byproduct chances above stay fixed.
- Neodymium and the seven byproducts now have processed ore forms. Ilmenite and phosphorus can be processed into dust. Smelt magnesium in a regular furnace and lithium in an Electric Blast Furnace.
- Mix one chromium dust and two nickel dust to make three nichrome dust. Nichrome has metal parts, wire, and a grade 3 coil. A 1 mm wire carries HV at 2 A. At 1 A, loss per block is 0.1% for bare wire and 0.01% for insulated wire.
- Added fluid pipes made of titanium, tungsten steel, tungsten, and polypropylene, plus polypropylene bars, plates, foil, and frames.

### Production lines

#### Titanium

1. Process ilmenite dust, carbon dust, and chlorine in the Large Chemical Reactor to make titanium tetrachloride.
2. Feed 1,000 mB of titanium tetrachloride and two magnesium dust into an Electric Blast Furnace with a nichrome coil or better. Each batch yields one hot titanium ingot and two magnesium chloride dust.
3. Cool the ingot in a Vacuum Cooler. Electrolyze the magnesium chloride to recover magnesium and chlorine.

#### Semiconductors and photoresist

1. Distill 10,000 mB of liquid air into 7,000 mB of nitrogen, 2,000 mB of oxygen, and 1,000 mB of argon.
2. Process 16 silicon ingots and 1,000 mB of argon in an Electric Blast Furnace at a base draw of 180 W. Use a nichrome coil or better. A Lathe turns the monocrystalline silicon into 32 wafers at 192 W in 10 seconds.
3. Distill 5,000 mB of coal tar. From bottom to top, collect 3,500 mB of coal tar pitch, 250 mB of anthracene, 750 mB of naphthalene, and 500 mB of phenol.
4. In a Large Chemical Reactor, convert naphthalene into naphthoquinone and then into DNQ sensitizer. Mix equal amounts of sensitizer and decane to make photoresist.
5. Each of the six chip recipes consumes 100 mB of photoresist per batch and reuses the lens.

#### Petrochemicals and generation

- Each Distillation Tower controller can select standard or HV fractionation for refinery gas and naphtha. A blocked output pauses the selected process.
- Distilling Light Oil yields hexadecane, dodecane, and decane from bottom to top. Gas Turbines accept LPG, and Combustion Generators accept Cetane-Boosted Diesel. An HV Gas Turbine supplies up to 768 FE/t on LPG.
- Propylene produces polypropylene. Styrene and butadiene produce styrene-butadiene rubber (SBR). Insulating wire in an Assembler takes half as much SBR as liquid rubber.

### Other additions

- EV and IV Disassemblers recover item and fluid ingredients from motors, pistons, robot arms, conveyors, emitters, single-block processing machines, and multiblock controllers. They process a full batch using the recipe with the lowest material cost per output. A batch takes 10 seconds at 2,048 W.
- Added the Basement Universe casing, Ontological Expander and Sustainer, generator, Field Stabilizer, hyperoptical cooling unit, Magmatter Frame, and Matryoshka Void Bubble S7 Intelligence Containment Core.
- The Black Hole block renders an accretion disk and spatial distortion. The Surreal Rash test dimension uses procedural terrain.
- You can eat NoCoZo's Delicious S3 Orange even at full hunger. It fills hunger and saturation to 20 and grants Saturation V for five minutes.

## Balance and interface changes

### Machines and recipes

- Acceleration mode for Electric Blast Furnace dust-to-ingot recipes uses 2,000 mB of nitrogen per LV–HV batch or argon per EV–LuV batch. The recipe's base tier determines the gas. Acceleration reduces base time by 20% before overclocking. If gas runs out, the machine waits and keeps the ingredients. Other processes work in either mode.
- The Large Chemical Reactor takes 100% of base time with cupronickel coils, 90% with Kanthal, and 80% with nichrome. Like the fluid and mineral drills, it supports perfect overclocking. Each tier quadruples both speed and power draw.
- The Large Parallel Furnace can switch between smelting and alloy smelting. The stainless steel blend now uses chromium and manganese dust.
- The Circuit Assembler gains chip-based basic circuit recipes and keeps the original basic chip and module recipes. Shared component tags allow a mix of standard and SMD parts. Assembler batches of diodes, transistors, and inductors now yield eight each, up from four.
- Updated crafting recipes across Ore Washer and Ore Concentrator tiers. The MV Ore Washer accepts the MV circuit tag. Energy input hatches require thicker or multiple wires as their current rating increases.
- To reverse a supported hatch or bus, sneak and right-click it with a wrench, or combine it with a wrench in a shapeless recipe. Craft the input variant first, then convert it to obtain the output variant.

### Controls and displays

- EMI shows 35 builds across 16 multiblocks. Left-drag to rotate, right-drag to pan, and scroll to zoom. Isolate a layer or change the coil grade and position, tower height, substation size, or battery tier to update the material list.
- EMI renders Fusion connected textures and hatch camouflage. The 13 generators now share three categories by fuel system. Changing voltage updates parallel operations, fuel consumption, and power output.
- Multiblock controllers share a font and black terminal panel. Processing machines share a progress bar. Substations display input and output per second, while Active Transformers display output per second.
- Fluid slots use the same light blue background in machine screens and EMI. Fluid filters now cover more single-block machines, hatches, boilers, generators, pumps, and tanks.
- Tiered item names use voltage colors. Transformer faces show the model's current rating. Wormhole refraction and the edges of remote scenes have been updated. The Void Bubble dimension keeps a black background and constant brightness.

## Removals and replacements

- Coke Ovens no longer produce creosote. The existing fluid and bucket IDs remain available.
- Removed regular furnace recipes for turning titanium dust into ingots and generated Electric Blast Furnace recipes that converted processed ore directly into multiple ingots.
- Twelve manual pipe recipes now require Orion's Tech wrench and hammer tags. This affects iron and bronze fluid pipes and tin and cupronickel item pipes.
- Removed separate mod registrations and nested JARs for Kmutliblock and Spaced Core. Existing multiblocks and the Moon and Mars dimensions use the integrated IDs.

## Fixes and performance

- Overlapping Distillation Towers now display their own heights.
- Corrected capacity calculations that could stop a transformer from powering an LV input hatch through Grid Engineering wires.
- Fluid output hatches now accept filter samples from EMI and filled containers.
- Restored missing drops for several space center and ground logistics parts, astronomical devices, launch pads, and copper wires.
- Improved texture connections and appearance synchronization between formed multiblock hatches, buses, and nearby casings.
- Lasers update connections when blocks or chunk availability change along the beam. Path checks avoid loading chunks. Fluid pipes rebuild outlet lists less often, and single-block machines copy fewer item stacks during recipe searches.

## Modpacks and development

- [KubeJS server scripts](docs/kubejs/orionstech_recipes.js) can add recipes through `OrionsTechEvents.recipes`. An omitted or blank ID produces a stable UUID from the machine name and recipe data.
- In development builds, press **K** to edit crafting, furnace, and machine recipes using slots. The editor supports tags, catalysts, chance outputs, and fluids. Changing the result lets you save a separate recipe. Generated recipes are read-only. Release JARs exclude the editor.
- Added a multiblock validation engine that subscribes to chunk section changes. In this release, the existing validator still handles formation and operation for established multiblocks.

## Comparison method

The comparison used `orionstech-1.21.1-neoforge-1.0.jar` and `orionstech-1.21.1-neoforge-1.2.jar`. Features already present in the two companion mods bundled with 1.0 count as existing features.

| Data path | 1.0 | 1.2 | Added | Changed at same path | Removed |
| --- | ---: | ---: | ---: | ---: | ---: |
| `data/orionstech/recipe/` | 632 | 951 | 320 | 28 | 1 |
| `data/orionstech/kmutliblock/recipes/` | 36 | 62 | 26 | 0 | 0 |

The counts cover JSON files under each path. Comparisons ignore whitespace and object key order. Additions include files moved to new paths during integration and recipes moved from code to JSON. Runtime-generated recipes are excluded.
