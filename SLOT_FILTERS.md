# Slot filters

Use the **Slot Filter** lock button beside a machine's inventory to enter or leave **Filter Configuration**. Filters remain active when you finish editing. They apply to machine slots, including individual bus slots. Your inventory and hotbar stay available for picking up and returning samples.

## Set a filter

A yellow outline marks slots you can edit. Pick up a sample from your inventory and click the target slot. The sample stays on your cursor. You can return it to your inventory or hotbar, place one item with a right-click, or drag a stack across your own slots. Drags skip machine slots. Shift transfers are disabled while editing, and a double-click acts as a single click so it cannot collect items from the machine.

| Action | Result |
| --- | --- |
| Click an empty slot with an empty cursor | Block all insertion into that slot. |
| Click an occupied slot with an empty cursor | Match the item already in the slot. |
| Click an unfiltered slot with an item on the cursor | Use that item as the filter sample. |
| Drag an item from EMI onto a slot | Set the filter without needing the item in your inventory. |
| Shift + left or right click | Clear the filter. |
| Ctrl + left or right click | Open comparison settings. A sample on the cursor takes precedence over the stored item and the current filter. |

After you leave edit mode, a **green outline** indicates a matching rule and a **red outline** indicates a blocked slot. An empty slot with a matching rule displays a translucent preview. The preview is only a reference and cannot be extracted. If you insert an item that fails the rule, you keep the full stack.

## Super Chests

LV through IV Super Chests use the same lock button. Set the filter on the center slot to reserve the chest for an item even when the chest is empty. The rule applies to the menu, front-face deposits, item pipes, and AE2. Void mode never consumes rejected items.

Breaking and placing the chest preserves its filter. You can also copy the rule between Super Chest tiers with the clipboard. If the rule conflicts with the destination's contents, the destination keeps its current filter.

## Clear all filters

Click **Clear All Filters** twice without moving the pointer off the button. The confirmation stays visible while you hover. Moving away or closing the screen cancels it.

On a machine this removes item and fluid rules on both inputs and outputs, including blocked slots, filters loaded from EMI and all pages of the open bus. A fluid output hatch also clears its dedicated output filter. Stored resources, items on the cursor and automatic transfer settings stay intact.

On ME hatches, use the filter page. The button clears all 36 samples and keeps the buffer and target amounts. On robot arms and pumps it clears the current attachment's transfer filters while preserving stock limits. Clearing the causal isolator resets it to an empty whitelist so it stops removing mobs.

## Match item data

**Match Item** checks the item ID. **Match Components** checks the item's data. Enable both to require the same item and data, or enable only **Match Components** to allow different items with matching data. At least one option must stay enabled.

Enter component IDs separated by commas. Leave the field empty to compare all components.

| Entry | What it checks |
| --- | --- |
| `minecraft:damage` | The amount of durability damage |
| `minecraft:custom_data#machine.level` | The nested `machine.level` value in custom data |

The server rejects a rule that conflicts with the current contents of a slot.

## Load a recipe from EMI

Open a single machine and select a recipe that its voltage tier supports. Click **+** to save the input filters and add one batch from your inventory. **Shift + click** fills as many complete item batches as the inputs can hold. Items already in place count toward the total. A reusable mold or catalyst only needs to be supplied once.

- If you lack items for a complete batch, the machine saves the filters without moving a partial set. For a tag, the filter uses a matching item from the slot or your inventory when available.
- The machine draws fluid from regular and super tanks in your inventory. Buckets stay untouched. Missing fluid never blocks item placement.
- Unused input slots are blocked. Output filters stay unchanged. If an occupied input conflicts with the layout, clear it and try again. The failed request leaves all slots and filters intact.

This button also supplies fuel to generators and water to boilers. Multiblock recipes and rock generator surroundings cannot be loaded this way.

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
