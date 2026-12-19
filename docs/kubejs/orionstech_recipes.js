// Copy this event handler into a .js file under kubejs/server_scripts/.
// Keep the examples you want and run /reload.
//
// Use event.add(machine, data) or event.add(machine, id, data).
// Omitting the ID or passing an empty string generates a stable kubejs:<UUID>
// from the machine name and recipe data. Supply an explicit ID to keep it
// across ingredient or balance changes. The default namespace is kubejs.
// Power is in FE/t (W), duration in ticks, and fluid amounts in mB.
//
// Use single-block machine names without a voltage prefix.
// assembler, circuit_assembler, crusher, bender, compressor, wiremill, electrolyzer,
// chemical_reactor, mixer, alloy_smelter, lathe, extruder, extractor, fluid_solidifier,
// ore_washer, ore_concentrator, disassembler
// The disassembler accepts eligible items at 2,048 W for 200 ticks.
//
// Supported multiblocks include electric_blast_furnace, distillation_tower,
// large_chemical_reactor, vacuum_cooler, and precision_laser_engraver.
// Distillation towers assign fluid_outputs from the bottom floor up.
// When the engraver's first output is an OT chip, specify 100 mB of
// orionstech:photoresist. OT supplies the lens requirement as a catalyst,
// so leave the lens out of item_inputs.
//
// Use OT's native JSON formats for generator, steam_furnace, and ore_washing_byproduct.
// For concentration byproducts, set machine: 'ore_concentrator' in ore_washing_byproduct.

OrionsTechEvents.recipes(event => {
  // Crush one amethyst block into three shards with a 25% chance of a fourth.
  event.add('crusher', {
    item_inputs: [{ item: 'minecraft:amethyst_block' }],
    item_outputs: [{ item: 'minecraft:amethyst_shard', count: 3 }],
    chance_item_outputs: [{ item: 'minecraft:amethyst_shard', count: 1, chance: 0.25 }],
    energy_per_tick: 12,
    duration_ticks: 60
  })

  // Single-block machines accept item tags and reusable catalysts.
  event.add('assembler', 'example/compass', {
    item_inputs: [
      { tag: 'c:ingots/iron', count: 4 },
      { item: 'minecraft:redstone' },
      { item: 'minecraft:compass', consumed: false }
    ],
    fluid_inputs: [{ fluid: 'minecraft:water', amount: 100 }],
    item_outputs: [{ item: 'minecraft:compass' }],
    energy_per_tick: 12,
    duration_ticks: 100
  })

  // Use exact item and fluid IDs for multiblocks. OT handles power consumption.
  event.add('vacuum_cooler', '', {
    fluid_inputs: [{ fluid: 'minecraft:water', amount: 1000 }],
    item_outputs: [{ item: 'minecraft:ice' }],
    energy_per_tick: 48,
    duration_ticks: 100
  })

  // Electric blast furnace coil grades start at 1.
  event.add('electric_blast_furnace', 'example/obsidian', {
    item_inputs: [{ item: 'minecraft:obsidian', count: 4 }],
    item_outputs: [{ item: 'minecraft:crying_obsidian' }],
    required_coil_grade: 2,
    energy_per_tick: 192,
    duration_ticks: 200
  })
})
