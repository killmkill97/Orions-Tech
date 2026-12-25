package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.filter.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.oriontech.neoforge.hatch.HatchAutomation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class SlotFilterClient {
    private static AbstractContainerMenu owner;
    private static CompoundTag data=new CompoundTag();
    private static boolean editing;
    private static int consumedButtons;
    private SlotFilterClient(){}
    static CompoundTag filterData(){return data;}
    static boolean readOnly() {
        var player = Minecraft.getInstance().player;
        return player == null || player.isSpectator();
    }
    public static boolean editing(Screen screen){return supported(screen)&&editing&&!readOnly();}
    private static Component text(String key){return Component.translatable("gui.orionstech.slot_filter."+key);}
    public static void receive(FilterPackets.Sync packet) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.containerMenu.containerId != packet.menu()) return;
        if (owner != player.containerMenu) {
            owner = player.containerMenu;
            editing = false;
            consumedButtons = 0;
        }
        data = packet.data();
        for (var slot : owner.slots) {
            String key = Integer.toString(slot.index);
            var rule = data.contains(key) ? SlotRule.load(data.getCompound(key), player.registryAccess()) : null;
            ((SlotFilters.SyncedSlot)slot).orionstech$setSlotRule(rule);
        }
    }

    @org.jetbrains.annotations.Nullable
    public static ClickType filterClick(AbstractContainerMenu menu, Inventory inventory, int slot, int button, ClickType type) {
        // Skip client prediction of clicks the server will reject in spectator mode.
        if (inventory.player.isSpectator() && (owner == menu && !data.isEmpty() || menu instanceof dev.oriontech.neoforge.trash.TrashMenu
                || menu instanceof dev.oriontech.neoforge.me.MeDeviceMenu)) return null;
        if (!editing || owner != menu) return type;
        // Vanilla brackets a drag with two outside clicks, even for a one-slot placement.
        if (type == ClickType.QUICK_CRAFT && slot == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE) {
            int header = AbstractContainerMenu.getQuickcraftHeader(button);
            return header == AbstractContainerMenu.QUICKCRAFT_HEADER_START
                    || header == AbstractContainerMenu.QUICKCRAFT_HEADER_END ? type : null;
        }
        if (slot < 0 || slot >= menu.slots.size() || menu.getSlot(slot).container != inventory) return null;
        // Shift transfers and collecting matching stacks can reach the machine from a player slot.
        return switch (type) {
            case QUICK_MOVE -> null;
            case PICKUP_ALL -> ClickType.PICKUP;
            default -> type;
        };
    }

    static boolean supported(Screen screen){return screen instanceof AbstractContainerScreen<?> s&&s.getMenu()==owner&&!data.isEmpty();}
    private static SlotRule rule(Slot slot){return ((SlotFilters.SyncedSlot)slot).orionstech$getSlotRule();}
    static boolean showsEmptyTooltip(AbstractContainerScreen<?> screen, Slot slot) {
        var filter = rule(slot);
        return supported(screen) && filter != null && !slot.hasItem() && (editing || filter.mode() != 0);
    }
    static int buttonY(AbstractContainerScreen<?> s) {
        return s instanceof VoltageMachineScreen<?> ? Math.max(2, s.getGuiTop() + 2) : s.getGuiTop() + 24;
    }
    public static net.minecraft.client.gui.navigation.ScreenRectangle filterBounds(Screen screen) {
        if (readOnly()) return null;
        if (!(screen instanceof AbstractContainerScreen<?> s) || !supported(s) && !(s.getMenu() instanceof HatchAutomation.Menu)) return null;
        return new net.minecraft.client.gui.navigation.ScreenRectangle(s.getGuiLeft() - 28, buttonY(s), 24, s.getMenu() instanceof HatchAutomation.Menu ? 50 : 24);
    }
    public static net.minecraft.client.gui.navigation.ScreenRectangle clearBounds(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> s ? FilterClearButton.bounds(s) : null;
    }
    private static boolean button(AbstractContainerScreen<?> s,double x,double y){return x>=s.getGuiLeft()-28&&x<s.getGuiLeft()-4&&y>=buttonY(s)&&y<buttonY(s)+24;}
    private static Slot hit(AbstractContainerScreen<?> s, double x, double y) {
        x -= s.getGuiLeft();
        y -= s.getGuiTop();
        for (var slot : s.getMenu().slots) {
            if (slot.isActive() && rule(slot) != null && x >= slot.x-1 && x < slot.x+17
                    && y >= slot.y-1 && y < slot.y+17) return slot;
        }
        return null;
    }
    private static void send(AbstractContainerScreen<?> screen,int slot,SlotRule rule){
        if (editing(screen)) PacketDistributor.sendToServer(new FilterPackets.Edit(screen.getMenu().containerId,slot,rule.save(Minecraft.getInstance().level.registryAccess())));
    }
    public static boolean drop(AbstractContainerScreen<?> screen,ItemStack ghost,int x,int y){if(!editing(screen))return false;var slot=hit(screen,x,y);if(slot==null)return false;send(screen,slot.index,new SlotRule(2,ghost,true,false,""));return true;}
    static void consume(ScreenEvent.MouseButtonPressed.Pre event) {
        consumedButtons |= 1 << event.getButton();
        event.setCanceled(true);
    }

    @SubscribeEvent public static void drag(ScreenEvent.MouseDragged.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || !editing(screen)
                || screen.getMenu().getCarried().isEmpty()) return;
        // Exclude machine slots from the distribution preview as well as the actual transfer.
        if (hit(screen, event.getMouseX(), event.getMouseY()) != null) event.setCanceled(true);
    }

    @SubscribeEvent public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        int mask = 1 << event.getButton();
        if ((consumedButtons & mask) == 0) return;
        consumedButtons &= ~mask;
        // In particular, releasing the lock button with a sample on the cursor must not drop it outside.
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            FilterClearButton.hover(screen, event.getMouseX(), event.getMouseY());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent public static void close(ScreenEvent.Closing event) {
        FilterClearButton.cancel();
        consumedButtons = 0;
    }

    @SubscribeEvent public static void init(ScreenEvent.Init.Pre event) {
        FilterClearButton.cancel();
    }

    @SubscribeEvent public static void click(ScreenEvent.MouseButtonPressed.Pre event){
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> s) || readOnly()) return;
        consumedButtons &= ~(1 << event.getButton());
        if (FilterClearButton.hover(s, event.getMouseX(), event.getMouseY())) {
            consume(event);
            if (event.getButton() == 0) FilterClearButton.press(s);
            return;
        }
        if (event.getButton() == 0 && automation(s) != null && transferButton(s, event.getMouseX(), event.getMouseY())) {
            consume(event);
            var game = Minecraft.getInstance().gameMode;
            if (game != null) game.handleInventoryButtonClick(s.getMenu().containerId, HatchAutomation.BUTTON);
            return;
        }
        if(!supported(s))return;
        if(event.getButton()>1)return;
        if(button(s,event.getMouseX(),event.getMouseY())){editing=!editing;consume(event);return;}
        if(!editing)return;var slot=hit(s,event.getMouseX(),event.getMouseY());if(slot==null)return;consume(event);
        if(Screen.hasShiftDown()){send(s,slot.index,SlotRule.NONE);return;}
        var old=rule(slot);var held=s.getMenu().getCarried();
        if(Screen.hasControlDown()){
            var exemplar=!held.isEmpty()?held:!slot.getItem().isEmpty()?slot.getItem():old.exemplar();
            if(exemplar.isEmpty())return;
            var sample = exemplar.copyWithCount(1);
            Minecraft.getInstance().pushGuiLayer(new FilterComparisonScreen("match_item", old.mode()!=2 || old.item(),
                    old.components(), old.keys(), (item, components, keys) ->
                    send(s, slot.index, new SlotRule(2, sample, item, components, keys))));
            return;
        }
        if(old.mode()!=0)return;
        var exemplar=!held.isEmpty()?held:slot.getItem();send(s,slot.index,exemplar.isEmpty()?new SlotRule(1,ItemStack.EMPTY,true,false,""):new SlotRule(2,exemplar,true,false,""));
    }
    private static final int EDIT_COLOR = 0xFFFFDA38;
    private static final int FILTER_COLOR = 0xFF50DC83;
    private static final ResourceLocation LOCK = icon("lock");
    private static final ResourceLocation LOCK_ON = icon("lock_on");
    private static final ResourceLocation CLEAR = icon("filter_clear");
    private static final ResourceLocation INPUT_ON = icon("auto_input_on");
    private static final ResourceLocation INPUT_OFF = icon("auto_input_off");
    private static final ResourceLocation OUTPUT_ON = icon("auto_output_on");
    private static final ResourceLocation OUTPUT_OFF = icon("auto_output_off");

    private static ResourceLocation icon(String name) {
        return ResourceLocation.fromNamespaceAndPath("orionstech", "textures/ui/" + name + ".png");
    }

    private static HatchAutomation automation(AbstractContainerScreen<?> screen) {
        if (readOnly()) return null;
        if (screen.getMenu() instanceof HatchAutomation.Menu menu && menu.automation().available())
            return menu.automation();
        return null;
    }

    private static int transferY(AbstractContainerScreen<?> screen) {
        return buttonY(screen) + 26;
    }

    private static boolean transferButton(AbstractContainerScreen<?> screen, double x, double y) {
        return x >= screen.getGuiLeft() - 28 && x < screen.getGuiLeft() - 4
                && y >= transferY(screen) && y < transferY(screen) + 24;
    }

    private static void drawButton(GuiGraphics g, int x, int y, ResourceLocation texture) {
        ModGuiStyle.panel(g, x, y, 24, 24);
        g.blit(texture, x + 4, y + 4, 0, 0, 16, 16, 16, 16);
    }

    public static void ghostItem(GuiGraphics g, ItemStack stack, int x, int y) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1, 1, 1, 0.48F);
        try {
            g.renderFakeItem(stack, x, y);
        } finally {
            g.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }

    public static void outline(GuiGraphics g, int x, int y, int mode, boolean editing) {
        if (editing || mode != 0)
            g.renderOutline(x - 1, y - 1, 18, 18, editing ? EDIT_COLOR : mode == 1 ? 0xFFE05555 : FILTER_COLOR);
    }

    @SubscribeEvent public static void foreground(ContainerScreenEvent.Render.Foreground event) {
        var screen = event.getContainerScreen();
        var g = event.getGuiGraphics();
        int y = buttonY(screen) - screen.getGuiTop();
        var clear = FilterClearButton.bounds(screen);
        if (clear != null) {
            int cx = clear.left() - screen.getGuiLeft(), cy = clear.top() - screen.getGuiTop();
            drawButton(g, cx, cy, CLEAR);
            if (FilterClearButton.confirming(screen)) g.renderOutline(cx, cy, 24, 24, 0xFFE05555);
        }
        var transfer = automation(screen);
        if (transfer != null) {
            var texture = transfer.output() ? (transfer.enabled() ? OUTPUT_ON : OUTPUT_OFF)
                    : (transfer.enabled() ? INPUT_ON : INPUT_OFF);
            drawButton(g, -28, y + 26, texture);
        }
        if (!supported(screen)) return;
        if (readOnly()) editing = false;
        else drawButton(g, -28, y, editing ? LOCK_ON : LOCK);
        if (editing) g.renderOutline(-28, y, 24, 24, EDIT_COLOR);
        for (var slot : screen.getMenu().slots) {
            var r = rule(slot);
            if (!slot.isActive() || r == null) continue;
            if (r.mode() == 2 && !slot.hasItem()) ghostItem(g, r.exemplar(), slot.x, slot.y);
            outline(g, slot.x, slot.y, r.mode(), editing);
        }
        FluidSlotFilterClient.draw(screen, g);
    }

    @SubscribeEvent public static void tooltip(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        var font = Minecraft.getInstance().font;
        var g = event.getGuiGraphics();
        int x = event.getMouseX(), y = event.getMouseY();
        if (FilterClearButton.hover(screen, x, y)) {
            if (FilterClearButton.confirming(screen)) {
                var question = text("clear_confirm").copy().withStyle(net.minecraft.ChatFormatting.RED);
                var hint = text(screen instanceof CausalIsolatorScreen ? "clear_mobs" : "clear_hint");
                g.renderComponentTooltip(font, List.of(question, hint), x, y);
            } else g.renderTooltip(font, text("clear_all"), x, y);
            return;
        }
        var transfer = automation(screen);
        if (transfer != null && transferButton(screen, x, y)) {
            g.renderTooltip(font, text(transfer.output() ? "auto_output" : "auto_input")
                    .copy().append(": ").append(text(transfer.enabled() ? "on" : "off")), x, y);
            return;
        }
        if (!supported(screen)) return;
        if (!readOnly() && button(screen, x, y)) {
            g.renderComponentTooltip(font, List.of(text(editing ? "editing" : "button"), text("help")), x, y);
            return;
        }
        var slot = hit(screen, x, y);
        if (slot == null || !showsEmptyTooltip(screen, slot)) return;
        var r = rule(slot);
        var name = r.mode() == 2 ? r.exemplar().getHoverName() : text(r.mode() == 1 ? "blocked" : "none");
        if (readOnly()) g.renderTooltip(font, name, x, y);
        else g.renderComponentTooltip(font, List.of(name, text("help")), x, y);
    }
}
