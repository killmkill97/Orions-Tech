// 원하는 예제만 kubejs/server_scripts/ 안의 .js 파일에 복사한 뒤 /reload 하세요.
// add(기계 이름, OT 레시피 데이터) 또는 add(기계 이름, 고유 레시피 ID, OT 레시피 데이터)
// ID를 생략하거나 빈 문자열로 두면 기계 이름과 데이터로 kubejs:<UUID>를 만듭니다.
// 같은 내용은 재시작과 /reload 후에도 같은 ID를 씁니다. 재료나 수치가 바뀌어도 ID를 유지하려면 직접 지정하세요.
// ID에 네임스페이스를 생략하면 kubejs가 붙습니다. 전력은 FE/t(W), 시간은 틱, 유체는 mB입니다.
//
// 단일 기계는 전압 접두사 없이 아래 이름을 씁니다.
// assembler, circuit_assembler, crusher, bender, compressor, wiremill, electrolyzer,
// chemical_reactor, mixer, alloy_smelter, lathe, extruder, extractor, fluid_solidifier,
// ore_washer, ore_concentrator, disassembler
// 분해기는 기존 분해 대상과 2048 W, 200틱 조건을 따릅니다.
//
// 멀티블록은 electric_blast_furnace, distillation_tower, large_chemical_reactor,
// vacuum_cooler, precision_laser_engraver를 지원합니다.
// 증류탑은 fluid_outputs 순서대로 아래층부터 채웁니다.
// 각인기에서 OT 칩을 첫 출력으로 지정할 때는 포토레지스트(orionstech:photoresist) 100 mB를 명시하세요.
// 해당 칩의 렌즈는 OT가 촉매로 요구하므로 item_inputs에 넣지 않습니다.
//
// generator, steam_furnace, ore_washing_byproduct는 각각 기존 OT JSON 형식을 씁니다.
// 농축 부산물은 ore_washing_byproduct에 machine: 'ore_concentrator'를 지정합니다.

OrionsTechEvents.recipes(event => {
  // 자수정 블록 1개를 분쇄해 조각 3개를 얻고, 25% 확률로 조각 1개를 더 얻습니다.
  event.add('crusher', {
    item_inputs: [{ item: 'minecraft:amethyst_block' }],
    item_outputs: [{ item: 'minecraft:amethyst_shard', count: 3 }],
    chance_item_outputs: [{ item: 'minecraft:amethyst_shard', count: 1, chance: 0.25 }],
    energy_per_tick: 12,
    duration_ticks: 60
  })

  // 단일 기계 입력에는 태그와 소비하지 않는 촉매를 쓸 수 있습니다.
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

  // 멀티블록에는 정확한 아이템과 유체 ID를 씁니다. 전력 처리 훅은 OT가 붙입니다.
  event.add('vacuum_cooler', '', {
    fluid_inputs: [{ fluid: 'minecraft:water', amount: 1000 }],
    item_outputs: [{ item: 'minecraft:ice' }],
    energy_per_tick: 48,
    duration_ticks: 100
  })

  // 전기 용광로의 최소 코일 등급은 1부터 시작합니다.
  event.add('electric_blast_furnace', 'example/obsidian', {
    item_inputs: [{ item: 'minecraft:obsidian', count: 4 }],
    item_outputs: [{ item: 'minecraft:crying_obsidian' }],
    required_coil_grade: 2,
    energy_per_tick: 192,
    duration_ticks: 200
  })
})
