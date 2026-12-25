package dev.oriontech.neoforge.drone;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.client.*;
import dev.oriontech.neoforge.drone.DispatchRules.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.network.PacketDistributor;

public final class DroneScreen extends AbstractContainerScreen<DroneMenu> {
    private record Entry(Resource key, Component name, String match) {}
    private final List<Entry> catalog = new ArrayList<>();
    private List<Entry> matches = List.of();
    private DispatchRules rules;
    private int dockPage;
    private boolean unloading() { return rules == menu.unload; }
    private static final int GRID_X = DroneMenu.INVENTORY_X, GRID_Y = 43, COLS = 9;
    private static final int LIST_Y = 136, ROWS = 4;
    private int selected = -1, scroll;
    private boolean fluids, tags, changing;
    private EditBox amount, search;
    private Button unlink, erase, early, remainder, flightPower;

    public DroneScreen(DroneMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        rules = menu.rules;
        imageWidth = rules == null ? 256 : menu.settings == null ? 212 : 318;
        imageHeight = 214;
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("drone.orionstech." + key, args);
    }
    private Button button(int x, int y, int width, String key, Button.OnPress action) {
        return addRenderableWidget(Button.builder(tr(key), action)
                .bounds(leftPos + x, topPos + y, width, 18).build());
    }
    @Override protected void init() {
        super.init();
        if (rules == null) {
            unlink = button(162, 188, 84, "unlink", b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0));
            return;
        }
        // Leave the bottom search bar clear at the minimum 240-pixel GUI height.
        topPos = Math.min(topPos, Math.max(0, height - imageHeight - 23));
        if (menu.editing) {
            initEditor();
            return;
        }
        if (menu.settings != null) {
            stationControls();
            button(26, 116, 160, unloading() ? "departure" : "unloading", b -> {
                rules = unloading() ? menu.rules : menu.unload;
                rebuildWidgets();
            }).setHeight(14);
            if (unloading()) return;
        }
        button(8, 21, 97, rules.requireAll ? "all" : "any", b -> {
            rules.requireAll = !rules.requireAll;
            b.setMessage(tr(rules.requireAll ? "all" : "any"));
            sendMode(DroneMenu.MODE_ALL, rules.requireAll);
        });
        button(107, 21, 97, rules.exact ? "exact" : "whole", b -> {
            rules.exact = !rules.exact;
            b.setMessage(tr(rules.exact ? "exact" : "whole"));
            sendMode(DroneMenu.MODE_EXACT, rules.exact);
        });
        if (menu.settings != null) return;
        flightPower = button(26, 116, 160, rules.onboard ? "internal" : "external", b -> {
            rules.onboard = !rules.onboard;
            b.setMessage(tr(rules.onboard ? "internal" : "external"));
            sendMode(DroneMenu.MODE_ONBOARD, rules.onboard);
        });
        flightPower.setHeight(14);
        flightPower.setTooltip(Tooltip.create(tr("reserve_tip")));
    }

    private void toggle(int y, String key, String label, int action) {
        var settings = menu.settings;
        var widget = button(213, y, 98, label, b -> {
            settings.putBoolean(key, !settings.getBoolean(key));
            sendMode(action, settings.getBoolean(key));
            b.setMessage(toggleLabel(label, settings.getBoolean(key)));
        });
        widget.setMessage(toggleLabel(label, settings.getBoolean(key)));
    }

    private Component toggleLabel(String label, boolean on) {
        return Component.literal(on ? "[+] " : "[ ] ").append(tr(label));
    }

    private void number(int y, String key, int action) {
        var field = addRenderableWidget(new EditBox(font, leftPos + 260, topPos + y, 50, 14, tr(key)));
        field.setMaxLength(action == -7 ? 4 : 10);
        field.setFilter(v -> v.isEmpty() || (action == -7 ? v.matches("-?[0-9]{0,3}")
                : v.matches("[0-9]+") && Long.parseLong(v) <= Integer.MAX_VALUE));
        field.setValue(Integer.toString(menu.settings.getInt(key)));
        field.setResponder(v -> {
            if (v.isEmpty() || v.equals("-")) return;
            var tag = new CompoundTag();
            menu.settings.putInt(key, Integer.parseInt(v));
            tag.putInt(key, Integer.parseInt(v));
            PacketDistributor.sendToServer(new DroneMenu.Edit(menu.containerId, action, tag));
        });
    }

    private void stationControls() {
        toggle(21, "Enabled", "automatic", -4);
        toggle(40, "Force", "force", -5);
        toggle(59, "AlwaysReturn", "always_return", -6);
        number(80, "Priority", -7);
        number(98, "MinFuel", -8);
        var docks = menu.settings.getList("Docks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        int last = Math.max(0, (docks.size() - 1) / 4);
        button(213, 115, 20, "previous", b -> { dockPage--; rebuildWidgets(); }).active = dockPage > 0;
        button(291, 115, 20, "next", b -> { dockPage++; rebuildWidgets(); }).active = dockPage < last;
        for (int i = 0; i < 4 && dockPage * 4 + i < docks.size(); i++) {
            var row = docks.getCompound(dockPage * 4 + i);
            String name = row.getString("Name");
            var widget = button(213, 134 + i * 19, 98, "dock", b -> {
                row.putBoolean("Selected", !row.getBoolean("Selected"));
                PacketDistributor.sendToServer(new DroneMenu.Edit(menu.containerId, -9, row));
                rebuildWidgets();
            });
            widget.setMessage(Component.literal((row.getBoolean("Selected") ? "[+] " : "[ ] ") + font.plainSubstrByWidth(name, 73)));
            widget.setTooltip(Tooltip.create(Component.literal(name + "  " + net.minecraft.core.BlockPos.of(row.getLong("Pos")).toShortString())));
        }
    }

    private void sendMode(int mode, boolean value) {
        var data = new CompoundTag();
        data.putBoolean("Enabled", value);
        PacketDistributor.sendToServer(new DroneMenu.Edit(menu.containerId, mode, data));
    }

    private void update(int slot, Rule rule) {
        if (Objects.equals(rules.slots[slot], rule)) return;
        rules.slots[slot] = rule;
        PacketDistributor.sendToServer(new DroneMenu.Edit(menu.containerId, unloading() ? slot + DispatchRules.SIZE : slot,
                rule == null ? new CompoundTag() : rule.save()));
    }

    private void edit(int index) {
        selected = index;
        menu.editing = index >= 0;
        var rule = menu.editing ? rules.slots[index] : null;
        fluids = rule != null && rule.resource().fluid();
        tags = rule != null && rule.resource().tag();
        if (!menu.editing) {
            catalog.clear();
            matches = List.of();
        }
        rebuildWidgets();
    }

    private void initEditor() {
        button(148, 6, 54, "back", b -> edit(-1));
        amount = addRenderableWidget(new EditBox(font, leftPos + 59, topPos + 50, 97, 16, tr("amount")));
        amount.setMaxLength(19);
        amount.setFilter(s -> {
            if (s.isEmpty()) return true;
            var rule = rules.slots[selected];
            try {
                return s.matches("[0-9]+") && Long.parseLong(s) <=
                        (rule != null && rule.resource().energy() ? Long.MAX_VALUE : Integer.MAX_VALUE);
            } catch (NumberFormatException overflow) { return false; }
        });
        amount.setResponder(s -> {
            if (changing || s.isEmpty() || Long.parseLong(s) == 0) return;
            var old = rules.slots[selected];
            if (old != null) update(selected, old.withAmount(Long.parseLong(s)));
        });
        erase = button(166, 26, 36, "clear", b -> choose(null));
        button(10, 71, 62, fluids ? "fluid" : "item", b -> {
            fluids = !fluids;
            b.setMessage(tr(fluids ? "fluid" : "item"));
            populate();
        });
        button(74, 71, 62, tags ? "tag" : "specific", b -> {
            tags = !tags;
            b.setMessage(tr(tags ? "tag" : "specific"));
            populate();
        });
        var energy = button(138, 71, 64, "energy", b -> choose(Resource.ENERGY));
        if (menu.settings == null) energy.setTooltip(Tooltip.create(tr("energy_tip")));
        early = button(10, 91, 105, "wait", b -> {
            var rule = rules.slots[selected];
            update(selected, new Rule(rule.resource(), rule.amount(), rule.remainder() == Remainder.WAIT ? Remainder.RETRY : Remainder.WAIT));
            showRule();
        });
        early.setTooltip(Tooltip.create(tr("early_tip")));
        remainder = button(117, 91, 85, "retry", b -> {
            var rule = rules.slots[selected];
            update(selected, new Rule(rule.resource(), rule.amount(), rule.remainder() == Remainder.RETRY ? Remainder.RETURN : Remainder.RETRY));
            showRule();
        });
        remainder.setTooltip(Tooltip.create(tr("return_tip")));
        search = addRenderableWidget(new EditBox(font, leftPos + 10, topPos + 114, 192, 16, tr("search")));
        search.setMaxLength(128);
        search.setHint(tr("search"));
        search.setResponder(this::filter);
        showRule();
        populate();
    }

    private void showRule() {
        var rule = rules.slots[selected];
        changing = true;
        amount.setValue(rule == null ? "1" : Long.toString(rule.amount()));
        changing = false;
        amount.setEditable(rule != null);
        erase.active = rule != null;
        early.active = rule != null;
        remainder.active = rule != null && rule.remainder() != Remainder.WAIT;
        if (menu.settings != null) {
            early.visible = remainder.visible = unloading();
            early.setTooltip(null);
            remainder.setTooltip(null);
            early.setMessage(tr(remainder.active ? "early_freight" : "wait"));
            remainder.setMessage(tr(rule != null && rule.remainder() == Remainder.RETURN ? "retain" : "attempt"));
            amount.visible = !unloading();
            return;
        }
        early.setMessage(tr(remainder.active ? "early" : "wait"));
        remainder.setMessage(tr(rule != null && rule.remainder() == Remainder.RETURN ? "return" : "retry"));
    }
    private void choose(Resource key) {
        var old = rules.slots[selected];
        long n = old != null && key != null && old.resource().fluid() == key.fluid() && old.resource().energy() == key.energy() ? old.amount()
                : key != null && key.fluid() ? 1000 : 1;
        update(selected, key == null ? null : new Rule(key, n, old == null ? Remainder.WAIT : old.remainder()));
        showRule();
    }

    private static Component name(Resource key) {
        if (key.energy()) return tr("energy");
        if (key.tag()) return Component.literal("#" + key.id());
        if (!key.valid()) return Component.literal(key.id().toString());
        return key.fluid() ? new FluidStack(BuiltInRegistries.FLUID.get(key.id()), 1000).getHoverName()
                : BuiltInRegistries.ITEM.get(key.id()).getDescription();
    }

    private void add(Resource key) {
        Component name = name(key);
        catalog.add(new Entry(key, name, (name.getString() + " " + key.id()).toLowerCase(Locale.ROOT)));
    }

    private void populate() {
        catalog.clear();
        if (tags) {
            var ids = fluids ? BuiltInRegistries.FLUID.getTagNames().map(t -> t.location())
                    : BuiltInRegistries.ITEM.getTagNames().map(t -> t.location());
            ids.sorted().forEach(id -> add(new Resource(fluids, id, true)));
            // Put tags of the current resource first, while keeping the full registry searchable.
            var rule = rules.slots[selected];
            if (rule != null && !rule.resource().energy() && !rule.resource().tag() && rule.resource().fluid() == fluids) {
                var id = rule.resource().id();
                var related = fluids ? BuiltInRegistries.FLUID.get(id).builtInRegistryHolder().tags().map(t -> t.location())
                        : BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().tags().map(t -> t.location());
                var first = related.collect(java.util.stream.Collectors.toSet());
                catalog.sort(Comparator.comparing(e -> !first.contains(e.key.id())));
            }
        } else if (fluids) {
            for (var fluid : BuiltInRegistries.FLUID)
                if (fluid != Fluids.EMPTY && (!(fluid instanceof FlowingFluid flow) || flow.getSource() == fluid))
                    add(new Resource(true, BuiltInRegistries.FLUID.getKey(fluid)));
        } else for (var item : BuiltInRegistries.ITEM)
            if (item != Items.AIR) add(new Resource(false, BuiltInRegistries.ITEM.getKey(item)));
        filter(search.getValue());
    }
    private void filter(String query) {
        scroll = 0;
        String q = query.strip().toLowerCase(Locale.ROOT);
        matches = q.isEmpty() ? catalog : catalog.stream().filter(e -> e.match.contains(q)).toList();
    }

    private int ruleAt(double mx, double my) {
        double x = mx - leftPos - GRID_X + 1, y = my - topPos - GRID_Y + 1;
        if (rules == null || menu.editing || x < 0 || x >= COLS * 18 || y < 0 || y >= DispatchRules.SIZE / COLS * 18)
            return -1;
        return (int)y / 18 * COLS + (int)x / 18;
    }

    private int indexAt(double mx, double my) {
        double x = mx - leftPos, y = my - topPos - LIST_Y;
        if (!menu.editing || x < 9 || x >= 197 || y < 0 || y >= ROWS * 18) return -1;
        int index = scroll + (int)y / 18;
        return index < matches.size() ? index : -1;
    }

    public boolean dropResource(Resource key, long count, int mx, int my) {
        int slot = ruleAt(mx, my);
        if (slot < 0 || !key.valid()) return false;
        update(slot, new Rule(key, Math.clamp(count, 1, Integer.MAX_VALUE)));
        return true;
    }

    private void registerHeld(int slot, ItemStack stack) {
        if (hasShiftDown()) {
            var fluid = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
            if (!fluid.isEmpty()) {
                update(slot, new Rule(new Resource(true, BuiltInRegistries.FLUID.getKey(fluid.getFluid())), fluid.getAmount()));
                return;
            }
        }
        update(slot, new Rule(new Resource(false, BuiltInRegistries.ITEM.getKey(stack.getItem())), stack.getCount()));
    }

    @Override protected void slotClicked(Slot slot, int slotId, int button, ClickType type) {
        if (menu.settings == null && slot != null && slot.index == DroneMenu.UPGRADE) {
            if (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, type == ClickType.QUICK_MOVE
                        ? DroneMenu.BATTERY_SHIFT : button == 1 ? DroneMenu.BATTERY_HALF : DroneMenu.BATTERY_CLICK);
            return;
        }
        super.slotClicked(slot, slotId, button, type);
    }

    private boolean ghostClick;
    @Override public boolean mouseClicked(double mx, double my, int button) {
        ghostClick = false;
        int slot = ruleAt(mx, my);
        if (slot >= 0 && (button == 0 || button == 1)) {
            // No real slot here. Let vanilla break the double-click chain before returning the held stack.
            super.mouseClicked(mx, my, button);
            ghostClick = true;
            if (hasAltDown()) edit(slot);
            else if (button == 1) update(slot, null);
            else if (!menu.getCarried().isEmpty()) registerHeld(slot, menu.getCarried());
            else edit(slot);
            return true;
        }
        if (menu.editing && getChildAt(mx, my).isEmpty()) {
            ghostClick = true;
            setFocused(null);
            int entry = indexAt(mx, my);
            if (button == 0 && entry >= 0) choose(matches.get(entry).key);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseReleased(double mx, double my, int button) {
        if (ghostClick) {
            ghostClick = false;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    private int maxScroll() { return Math.max(0, matches.size() - ROWS); }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int slot = ruleAt(x, y);
        if (!unloading() && slot >= 0 && dy != 0) {
            var rule = rules.slots[slot];
            if (rule != null) {
                int step = hasControlDown() ? (rule.resource().energy() ? 10000 : rule.resource().fluid() ? 1000 : 64) : hasShiftDown() ? 10 : 1;
                long ticks = (long)Math.copySign(Math.max(1, Math.floor(Math.abs(dy))), dy);
                long max = rule.resource().energy() ? Long.MAX_VALUE : Integer.MAX_VALUE;
                long delta = Math.clamp(ticks, -10000L, 10000L) * step;
                long n = delta > max - rule.amount() ? max : Math.max(1, rule.amount() + delta);
                update(slot, rule.withAmount(n));
            }
            return true;
        }
        if (menu.editing && x >= leftPos && x < leftPos + imageWidth && y >= topPos + LIST_Y
                && y < topPos + LIST_Y + ROWS * 18) {
            scroll = Math.clamp(scroll - (int)Math.signum(dy), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (menu.editing) {
            if (key == 256 || key == 257 && amount.visible && amount.isFocused()) {
                edit(-1);
                return true;
            }
            if (getFocused() instanceof EditBox field) {
                field.keyPressed(key, scan, mods);
                return true;
            }
        }
        if (menu.settings != null && key != 256 && getFocused() instanceof EditBox box && box.isFocused()) {
            box.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        if (rules == null) MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight, 182);
        else {
            ModGuiStyle.panel(g, leftPos, topPos, imageWidth, imageHeight);
            if (!menu.editing)
                for (var slot : menu.slots) ModGuiStyle.slot(g, leftPos + slot.x, topPos + slot.y);
        }
    }

    private void icon(GuiGraphics g, int x, int y, Resource key) {
        if (key == null) {
            ModGuiStyle.slot(g, x, y);
            return;
        }
        if (key.energy()) {
            ModGuiStyle.slot(g, x, y);
            g.renderItem(new ItemStack(dev.oriontech.neoforge.substation.Substation.lvBattery()), x, y);
        } else if (key.fluid()) {
            ModGuiStyle.fluidSlot(g, x, y);
            var fluid = key.tag() ? BuiltInRegistries.FLUID.getTag(key.fluidTag())
                    .filter(set -> set.size() > 0).map(set -> set.get(0).value()).orElse(Fluids.EMPTY)
                    : BuiltInRegistries.FLUID.get(key.id());
            if (fluid != Fluids.EMPTY) FluidTankScreen.drawFluid(g, new FluidStack(fluid, 1000), x, y, 16, 16, 1);
        } else {
            ModGuiStyle.slot(g, x, y);
            var item = key.tag() ? BuiltInRegistries.ITEM.getTag(key.itemTag())
                    .filter(set -> set.size() > 0).map(set -> set.get(0).value()).orElse(Items.AIR)
                    : BuiltInRegistries.ITEM.get(key.id());
            if (item != Items.AIR) g.renderItem(new ItemStack(item), x, y);
        }
        if (key.tag()) {
            g.pose().pushPose();
            g.pose().translate(x, y, 210);
            g.fill(0, 0, 7, 7, 0xB0000000);
            for (int i = 1; i <= 5; i++) {
                g.fill(i, i, i + 1, i + 1, 0xFFFFFFFF);
                g.fill(6 - i, i, 7 - i, i + 1, 0xFFFFFFFF);
            }
            g.pose().popPose();
        }
    }

    private static String countLabel(long count) {
        if (count < 100_000) return Long.toString(count);
        if (count >= 1_000_000_000_000L) return String.format(Locale.ROOT, "%.1e", (double)count);
        if (count < 1_000_000) return count / 1000 + "k";
        int unit = count < 1_000_000_000 ? 1_000_000 : 1_000_000_000;
        long whole = count / unit;
        long tenth = count % unit / (unit / 10);
        return whole + (whole < 100 && tenth != 0 ? "." + tenth : "") + (unit == 1_000_000 ? "M" : "G");
    }

    private void drawCount(GuiGraphics g, int x, int y, long count) {
        String text = countLabel(count);
        float scale = Math.min(0.75f, 16f / font.width(text));
        g.pose().pushPose();
        g.pose().translate(x + 16, y + 16, 220);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text), -font.lineHeight, 0xFFFFFFFF);
        g.pose().popPose();
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        MultiblockTerminal.title(g, font, menu.settings != null && menu.editing ? tr(unloading() ? "unloading" : "departure") : title);
        if (rules == null) {
            if (!(menu.host instanceof ApiMachineControllerBlockEntity host) || host.drone == null) return;
            var port = host.drone;
            var peer = port.destination();
            unlink.active = peer != null && !port.local.phase().away() && !port.incoming.phase().away()
                    && port.incoming.hold() != DronePort.Hold.OFFLINE;
            g.drawString(font, peer == null ? tr("none") : tr("route", peer.toShortString()), 14, 32, 0xFF8AD8FF, false);
            flight(g, 48, "own", port.local);
            if (peer != null && port.incoming.at() > 0) flight(g, 115, "visitor", port.incoming);
            else g.drawString(font, tr(peer == null ? "none" : "waiting"), 14, 110, MultiblockTerminal.TEXT, false);
            if (!host.isFormed()) g.drawString(font, tr("hold.structure"), 11, 193, 0xFF842C26, false);
            return;
        }
        if (menu.editing) {
            renderEditor(g, mx, my);
            return;
        }
        int hovered = ruleAt(mx, my);
        for (int i = 0; i < rules.slots.length; i++) {
            int x = GRID_X + i % COLS * 18, y = GRID_Y + i / COLS * 18;
            var rule = rules.slots[i];
            icon(g, x, y, rule == null ? null : rule.resource());
            if (rule != null && !unloading()) drawCount(g, x, y, rule.amount());
            if (i == hovered) g.fill(x, y, x + 16, y + 16, 230, 0x60FFFFFF);
        }
        if (menu.settings != null) {
            if (unloading()) g.drawString(font, tr("unloading"), 26, 26, 0xFF383838, false);
            g.drawString(font, tr("Priority"), 212, 83, 0xFF383838, false);
            g.drawString(font, tr("MinFuel"), 212, 101, 0xFF383838, false);
            g.drawString(font, tr("dock"), 237, 120, 0xFF383838, false);
            if (!menu.getSlot(DroneMenu.UPGRADE).hasItem()) g.drawString(font, "+", 195, 47, 0xFFE8E8E8, false);
            return;
        }
        boolean empty = !menu.getSlot(DroneMenu.UPGRADE).hasItem();
        flightPower.active = !empty;
        if (empty) g.drawString(font, "+", 195, 47, 0xFFE8E8E8, false);
        g.fill(189, 60, 207, 62, menu.locked() ? 0xFF9B4842 : menu.confirming() ? 0xFFFFAB26 : 0xFF419585);
    }

    private void renderEditor(GuiGraphics g, int mx, int my) {
        var rule = rules.slots[selected];
        icon(g, 10, 27, rule == null ? null : rule.resource());
        Component label = rule == null ? tr("empty") : name(rule.resource());
        g.drawString(font, font.plainSubstrByWidth(label.getString(), 130), 32, 31, 0xFF383838, false);
        if (!unloading()) g.drawString(font, tr("amount"), 10, 54, 0xFF303030, false);
        if (!unloading()) g.drawString(font, rule != null && rule.resource().energy() ? "FE" : rule != null && rule.resource().fluid() ? "mB" : tr("unit").getString(), 162, 54, 0xFF383838, false);
        int hovered = indexAt(mx, my);
        g.fill(9, LIST_Y, 197, LIST_Y + ROWS * 18, 0xFF343434);
        for (int i = 0; i < ROWS && scroll + i < matches.size(); i++) {
            var entry = matches.get(scroll + i);
            int y = LIST_Y + i * 18;
            boolean active = rule != null && rule.resource().equals(entry.key);
            g.fill(27, y, 197, y + 18, scroll + i == hovered ? 0xFF666E73 : active ? 0xFF29654E : 0xFF343434);
            icon(g, 10, y + 1, entry.key);
            g.drawString(font, font.plainSubstrByWidth(entry.name.getString(), 163), 31, y + 5, 0xFFE8E8E8, false);
        }
        g.fill(198, LIST_Y, 202, LIST_Y + ROWS * 18, 0xFF6A6A6A);
        int y = LIST_Y + (ROWS * 18 - 12) * scroll / Math.max(1, maxScroll());
        g.fill(198, y, 202, y + 12, 0xFFE8E8E8);
    }

    private void flight(GuiGraphics g, int y, String key, DronePort.View view) {
        String label = tr(key).getString() + "  " + tr("phase." + view.phase().name().toLowerCase(Locale.ROOT)).getString();
        int progress = (int)view.progress(minecraft.level.getGameTime(), 0);
        String info = view.hold() != DronePort.Hold.NONE ? tr("hold." + view.hold().name().toLowerCase(Locale.ROOT)).getString()
                : view.duration() > 0 ? MultiblockTerminal.seconds(view.duration() - progress) + " s" : "";
        g.drawString(font, label, 14, y, MultiblockTerminal.TEXT, false);
        g.drawString(font, info, 242 - font.width(info), y, view.hold() == DronePort.Hold.NONE ? 0xFF82E6BE : 0xFFFFBD73, false);
        MultiblockTerminal.progress(g, 14, y + 13, 228, progress, view.duration());
        g.drawString(font, tr("cargo", view.items(), view.fluid()), 14, y + 32, MultiblockTerminal.TEXT, false);
        if (view.capacity() > 0) {
            var text = tr("charge", countLabel(view.stored()), countLabel(view.capacity()), countLabel(view.shipment()));
            g.pose().pushPose();
            g.pose().translate(14, y + 45, 0);
            float scale = Math.min(1f, 228f / font.width(text));
            g.pose().scale(scale, scale, 1);
            g.drawString(font, text, 0, 0, 0xFFFFD783, false);
            g.pose().popPose();
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (rules == null) {
            if (menu.host instanceof ApiMachineControllerBlockEntity host && host.drone != null
                    && mx >= leftPos + 14 && mx < leftPos + 242) {
                int y = my - topPos;
                var view = y >= 92 && y <= 104 ? host.drone.local : y >= 159 && y <= 171 ? host.drone.incoming : null;
                if (view != null && view.capacity() > 0)
                    g.renderTooltip(font, tr("charge", view.stored(), view.capacity(), view.shipment()), mx, my);
            }
            return;
        }
        if (menu.editing) {
            int index = indexAt(mx, my);
            if (index >= 0) g.renderTooltip(font, matches.get(index).name, mx, my);
            else if (rules.slots[selected] != null && mx >= leftPos + 9 && mx < leftPos + 166
                    && my >= topPos + 26 && my < topPos + 44)
                g.renderTooltip(font, name(rules.slots[selected].resource()), mx, my);
            return;
        }
        if (menu.confirming()) {
            g.renderTooltip(font, font.split(tr("detach_warning"), 154), leftPos + 185, topPos + 58);
            return;
        }
        if (mx >= leftPos + 189 && mx < leftPos + 207 && my >= topPos + 42 && my < topPos + 60) {
            var stack = menu.getSlot(DroneMenu.UPGRADE).getItem();
            var tip = new ArrayList<Component>();
            if (!stack.isEmpty()) tip.add(stack.getHoverName());
            tip.add(tr(menu.settings != null ? "route_linker" : menu.locked() ? "locked" : "upgrade"));
            g.renderComponentTooltip(font, tip, mx, my);
            return;
        }
        int slot = ruleAt(mx, my);
        if (slot < 0) {
            renderTooltip(g, mx, my);
            return;
        }
        var lines = new ArrayList<Component>();
        var rule = rules.slots[slot];
        if (rule != null) {
            if (unloading()) {
                lines.add(name(rule.resource()));
                lines.add(tr(switch (rule.remainder()) { case WAIT -> "wait"; case RETRY -> "attempt"; case RETURN -> "retain"; }));
            } else {
                lines.add(name(rule.resource()).copy().append(" × " + rule.amount() + (rule.resource().energy() ? " FE" : rule.resource().fluid() ? " mB" : "")));
                if (menu.settings == null) lines.add(tr(switch (rule.remainder()) { case WAIT -> "wait"; case RETRY -> "retry"; case RETURN -> "return"; }));
                lines.add(tr("wheel"));
            }
            lines.add(tr("remove"));
        } else {
            lines.add(tr("place"));
            lines.add(tr("container"));
        }
        lines.add(tr("details"));
        g.renderComponentTooltip(font, lines, mx, my);
    }
}
