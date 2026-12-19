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
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.network.PacketDistributor;

public final class DroneScreen extends AbstractContainerScreen<DroneMenu> {
    private record Entry(Resource key, Component name, String match) {}
    private final List<Entry> catalog = new ArrayList<>();
    private List<Entry> matches = List.of();
    private final DispatchRules rules;
    private static final int GRID_X = DroneMenu.INVENTORY_X, GRID_Y = 43, COLS = 9;
    private static final int LIST_Y = 117, ROWS = 5;
    private int selected = -1, scroll;
    private boolean fluids, tags, changing;
    private EditBox amount, search;
    private Button unlink, erase;

    public DroneScreen(DroneMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        rules = menu.rules;
        imageWidth = rules == null ? 256 : 212;
        imageHeight = rules == null ? 186 : 214;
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
            unlink = button(162, 160, 84, "unlink", b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0));
            return;
        }
        // Leave the bottom search bar clear at the minimum 240-pixel GUI height.
        topPos = Math.min(topPos, Math.max(0, height - imageHeight - 23));
        if (menu.editing) {
            initEditor();
            return;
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
    }

    private void sendMode(int mode, boolean value) {
        var data = new CompoundTag();
        data.putBoolean("Enabled", value);
        PacketDistributor.sendToServer(new DroneMenu.Edit(menu.containerId, mode, data));
    }

    private void update(int slot, Rule rule) {
        if (Objects.equals(rules.slots[slot], rule)) return;
        rules.slots[slot] = rule;
        PacketDistributor.sendToServer(new DroneMenu.Edit(menu.containerId, slot,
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
        amount = addRenderableWidget(new EditBox(font, leftPos + 62, topPos + 50, 70, 16, tr("amount")));
        amount.setMaxLength(10);
        amount.setFilter(s -> s.matches("[0-9]{0,10}") && (s.isEmpty() || Long.parseLong(s) <= Integer.MAX_VALUE));
        amount.setResponder(s -> {
            if (changing || s.isEmpty() || Integer.parseInt(s) == 0) return;
            var old = rules.slots[selected];
            if (old != null) update(selected, new Rule(old.resource(), Integer.parseInt(s)));
        });
        erase = button(158, 49, 44, "clear", b -> choose(null));
        button(10, 72, 95, fluids ? "fluid" : "item", b -> {
            fluids = !fluids;
            b.setMessage(tr(fluids ? "fluid" : "item"));
            populate();
        });
        button(107, 72, 95, tags ? "tag" : "specific", b -> {
            tags = !tags;
            b.setMessage(tr(tags ? "tag" : "specific"));
            populate();
        });
        search = addRenderableWidget(new EditBox(font, leftPos + 10, topPos + 96, 192, 16, tr("search")));
        search.setMaxLength(128);
        search.setHint(tr("search"));
        search.setResponder(this::filter);
        showRule();
        populate();
    }

    private void showRule() {
        var rule = rules.slots[selected];
        changing = true;
        amount.setValue(rule == null ? "1" : Integer.toString(rule.amount()));
        changing = false;
        amount.setEditable(rule != null);
        erase.active = rule != null;
    }
    private void choose(Resource key) {
        var old = rules.slots[selected];
        int n = old != null && key != null && old.resource().fluid() == key.fluid() ? old.amount()
                : key != null && key.fluid() ? 1000 : 1;
        update(selected, key == null ? null : new Rule(key, n));
        showRule();
    }

    private static Component name(Resource key) {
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
            if (rule != null && !rule.resource().tag() && rule.resource().fluid() == fluids) {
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
        if (slot >= 0 && dy != 0) {
            var rule = rules.slots[slot];
            if (rule != null) {
                int step = hasControlDown() ? (rule.resource().fluid() ? 1000 : 64) : hasShiftDown() ? 10 : 1;
                long ticks = (long)Math.copySign(Math.max(1, Math.floor(Math.abs(dy))), dy);
                int n = Math.clamp(rule.amount() + ticks * step, 1, Integer.MAX_VALUE);
                update(slot, new Rule(rule.resource(), n));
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
            if (key == 256 || key == 257 && amount.isFocused()) {
                edit(-1);
                return true;
            }
            if (getFocused() instanceof EditBox field) {
                field.keyPressed(key, scan, mods);
                return true;
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        if (rules == null) MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight, 154);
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
        if (key.fluid()) {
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

    private static String countLabel(int count) {
        if (count < 100_000) return Integer.toString(count);
        if (count < 1_000_000) return count / 1000 + "k";
        int unit = count < 1_000_000_000 ? 1_000_000 : 1_000_000_000;
        int whole = count / unit;
        int tenth = count % unit / (unit / 10);
        return whole + (whole < 100 && tenth != 0 ? "." + tenth : "") + (unit == 1_000_000 ? "M" : "G");
    }

    private void drawCount(GuiGraphics g, int x, int y, int count) {
        String text = countLabel(count);
        float scale = Math.min(0.75f, 16f / font.width(text));
        g.pose().pushPose();
        g.pose().translate(x + 16, y + 16, 220);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text), -font.lineHeight, 0xFFFFFFFF);
        g.pose().popPose();
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        MultiblockTerminal.title(g, font, title);
        if (rules == null) {
            if (!(menu.host instanceof ApiMachineControllerBlockEntity host) || host.drone == null) return;
            var port = host.drone;
            var peer = port.destination();
            unlink.active = peer != null && !port.local.phase().away() && !port.incoming.phase().away()
                    && port.incoming.hold() != DronePort.Hold.OFFLINE;
            g.drawString(font, peer == null ? tr("none") : tr("route", peer.toShortString()), 14, 32, 0xFF8AD8FF, false);
            flight(g, 48, "own", port.local);
            if (peer != null && port.incoming.at() > 0) flight(g, 102, "visitor", port.incoming);
            else g.drawString(font, tr(peer == null ? "none" : "waiting"), 14, 110, MultiblockTerminal.TEXT, false);
            if (!host.isFormed()) g.drawString(font, tr("hold.structure"), 11, 165, 0xFF842C26, false);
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
            if (rule != null) drawCount(g, x, y, rule.amount());
            if (i == hovered) g.fill(x, y, x + 16, y + 16, 230, 0x60FFFFFF);
        }
        var text = tr("controls");
        g.drawString(font, text, (imageWidth - font.width(text)) / 2, 119, 0xFF404040, false);
    }

    private void renderEditor(GuiGraphics g, int mx, int my) {
        var rule = rules.slots[selected];
        icon(g, 10, 27, rule == null ? null : rule.resource());
        Component label = rule == null ? tr("empty") : name(rule.resource());
        g.drawString(font, font.plainSubstrByWidth(label.getString(), 170), 32, 31, 0xFF383838, false);
        g.drawString(font, tr("amount"), 10, 54, 0xFF303030, false);
        g.drawString(font, rule != null && rule.resource().fluid() ? "mB" : tr("unit").getString(), 135, 54, 0xFF383838, false);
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
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (rules == null) return;
        if (menu.editing) {
            int index = indexAt(mx, my);
            if (index >= 0) g.renderTooltip(font, matches.get(index).name, mx, my);
            else if (rules.slots[selected] != null && mx >= leftPos + 9 && mx < leftPos + 202
                    && my >= topPos + 26 && my < topPos + 44)
                g.renderTooltip(font, name(rules.slots[selected].resource()), mx, my);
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
            lines.add(name(rule.resource()).copy().append(" × " + rule.amount() + (rule.resource().fluid() ? " mB" : "")));
            lines.add(tr("wheel"));
            lines.add(tr("remove"));
        } else {
            lines.add(tr("place"));
            lines.add(tr("container"));
        }
        lines.add(tr("details"));
        g.renderComponentTooltip(font, lines, mx, my);
    }
}
