# Slot filters

Use the **Slot Filter** lock button beside a machine's inventory to enter or leave **Filter Configuration**. Filters remain active when you finish editing. They apply to machine slots, including individual bus slots. Your inventory and hotbar stay available for picking up and returning samples.

## Set a filter

A yellow outline marks slots you can edit. Pick up a sample from your inventory and click the target slot. The sample stays on your cursor. While editing, Shift-clicking, dragging a stack, or pressing a hotbar key cannot move items into the machine.

| Action | Result |
| --- | --- |
| Click an empty slot with an empty cursor | Block all insertion into that slot. |
| Click an occupied slot with an empty cursor | Match the item already in the slot. |
| Click an unfiltered slot with an item on the cursor | Use that item as the filter sample. |
| Drag an item from EMI onto a slot | Set the filter without needing the item in your inventory. |
| Shift + left or right click | Clear the filter. |
| Ctrl + left or right click | Open comparison settings. A sample on the cursor takes precedence over the stored item and the current filter. |

After you leave edit mode, a **green outline** indicates a matching rule and a **red outline** indicates a blocked slot. An empty slot with a matching rule displays a translucent preview. The preview is only a reference and cannot be extracted. If you insert an item that fails the rule, you keep the full stack.

## Match item data

**Match Item** checks the item ID. **Match Components** checks the item's data. Enable both to require the same item and data, or enable only **Match Components** to allow different items with matching data. At least one option must stay enabled.

Enter component IDs separated by commas. Leave the field empty to compare all components.

| Entry | What it checks |
| --- | --- |
| `minecraft:damage` | The amount of durability damage |
| `minecraft:custom_data#machine.level` | The nested `machine.level` value in custom data |

The server rejects a rule that conflicts with the current contents of a slot.

## Inputs and outputs

Input filters restrict insertion. You can still remove stored items.

Output filters affect recipe selection and output placement. A machine needs room for every guaranteed result before it starts. Results can go into any compatible slot, regardless of recipe order.

If a filter blocks the results of a running job, the machine pauses without drawing more power. It keeps its progress and remembers which inputs it has already consumed. Restore a compatible output arrangement to resume.

An item bus stores filters by its actual inventory slot number. Each page retains its own rules.

## Chance outputs

Add the optional `chance_item_outputs` field to an `orionstech:machine` recipe or a multiblock recipe under `data/<namespace>/kmutliblock/recipes/`. Keep guaranteed outputs in `item_outputs`. This example gives a 10% chance of one extra diamond.

```json
{
  "chance_item_outputs": [
    { "item": "minecraft:diamond", "count": 1, "chance": 0.1 }
  ]
}
```

Each probability ranges from 0 to 1. The machine reserves space for guaranteed outputs and places them first. It then rolls once per optional entry. If a successful roll has no compatible space, the machine skips that extra result without rerolling.

The machine saves the chance table when the batch starts. Reconnecting or reloading data keeps the current batch's probabilities intact. EMI displays the chances for single-block machines.

## Implementation and testing

[Filter rules and output placement](neoforge-1.21.1/src/main/java/dev/oriontech/neoforge/filter/) use the block entity's persistent data key `orionstech_slot_filters`. Existing worlds without this key start with unrestricted slots. [SlotFilterClient](neoforge-1.21.1/src/main/java/dev/oriontech/neoforge/client/SlotFilterClient.java) handles editing. The [slot and controller mixins](neoforge-1.21.1/src/main/java/dev/oriontech/neoforge/mixin/) enforce the rules during transfers and processing.

The local `checkSlotFilters` test suite checks component matching, NBT round trips, chance-output JSON, and output placement. It compares 3,000 randomized layouts against an exhaustive search. The local test harness is outside this repository. In-game checks also cover the assembler and both standard and super input buses. Multiplayer, chunk transitions, and full multiblock workflows need separate testing.
