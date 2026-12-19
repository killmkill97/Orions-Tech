package dev.oriontech.neoforge.compat.jade;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.drill.MineralDrillRuntime;
import dev.oriontech.neoforge.generator.GeneratorBlock;
import dev.oriontech.neoforge.generator.GeneratorBlockEntity;
import dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.me.MeHatches;
import dev.oriontech.neoforge.me.MeNetworkBridge;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.ITooltip;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;

import java.util.ArrayList;
import java.util.List;

/** 선택 설치되는 Jade 패널에 OT 전력 기계의 상태를 전달한다. */
@WailaPlugin
public final class OrionTechJadePlugin implements IWailaPlugin {
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("orionstech", "machine_info");
    private static final JadeMachineInfoProvider PROVIDER = new JadeMachineInfoProvider();

    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(PROVIDER, SingleMachineBlockEntity.class);
        registration.registerBlockDataProvider(PROVIDER, GeneratorBlockEntity.class);
        registration.registerBlockDataProvider(PROVIDER, ApiMachineControllerBlockEntity.class);
        registration.registerBlockDataProvider(PROVIDER, MeDeviceEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(PROVIDER, SingleMachineBlock.class);
        registration.registerBlockComponent(PROVIDER, GeneratorBlock.class);
        registration.registerBlockComponent(PROVIDER, MachineControllerBlock.class);
        registration.registerBlockComponent(PROVIDER, MeHatches.MeBlock.class);
    }

    private static final class JadeMachineInfoProvider
            implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        private static final String HAS_ENERGY = "ot_has_energy";
        private static final String ENERGY = "ot_energy";
        private static final String CAPACITY = "ot_capacity";
        private static final String HAS_CAPACITY = "ot_has_capacity";
        private static final String PROGRESS = "ot_progress";
        private static final String DURATION = "ot_duration";
        private static final String OUTPUTS = "ot_output_count";
        private static final String ME_STATE = "ot_me_state";
        private static final int MAX_OUTPUTS = 16;

        @Override
        public ResourceLocation getUid() {
            return UID;
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            BlockEntity blockEntity = accessor.getBlockEntity();
            if (blockEntity instanceof SingleMachineBlockEntity machine) {
                setEnergy(data, machine.energy(), machine.capacity());
                setProgress(data, machine.progress(), machine.effectiveDuration());
                setOutputs(data, machine.jadeOutputItems());
                return;
            }
            if (blockEntity instanceof GeneratorBlockEntity generator) {
                setEnergy(data, generator.buffer().energy(), generator.capacity());
                return;
            }
            if (blockEntity instanceof MeDeviceEntity device) {
                MeNetworkBridge.Status status=device.network().status();
                if(status!=null){int state=!status.powered()?0:!status.booted()?1:!status.meetsChannelRequirements()?2:3;data.putByte(ME_STATE,(byte)state);}
                return;
            }
            if (blockEntity instanceof ApiMachineControllerBlockEntity controller) {
                if (EbfRuntime.owns(controller)) {
                    List<ItemStack> outputs = new ArrayList<>();
                    MultiblockRecipe recipe = EbfRuntime.current(controller);
                    if (recipe != null) {
                        for (MultiblockRecipe.ItemOutput output : recipe.itemOutputs()) {
                            Item item = BuiltInRegistries.ITEM.get(output.itemId());
                            if (item != Items.AIR && output.count() > 0) outputs.add(new ItemStack(item, output.count()));
                        }
                        var cycle = EbfRuntime.cycle(controller, recipe, EbfRuntime.selected(controller));
                        setProgress(data, cycle.elapsed(controller.processProgress()), cycle.duration());
                    }
                    long stored = 0;
                    for (var hatch : EbfRuntime.energyHatches(controller)) {
                        stored = saturatedAdd(stored, hatch.storedEnergy());
                    }
                    setEnergy(data, stored, -1);
                    setOutputs(data, outputs);
                    return;
                }
                if (LargeFurnaceRuntime.owns(controller)) {
                    int[] view = LargeFurnaceRuntime.view(controller);
                    setEnergy(data, LargeFurnaceRuntime.storedEnergy(controller), -1);
                    setProgress(data, view[1], view[2]);
                    ItemStack output = LargeFurnaceRuntime.displayOutput(controller);
                    setOutputs(data, output.isEmpty() ? List.of() : List.of(output));
                    return;
                }
                if (dev.oriontech.neoforge.drill.FluidDrillRuntime.owns(controller)) {
                    int[] view = dev.oriontech.neoforge.drill.FluidDrillRuntime.view(controller);
                    setEnergy(data, dev.oriontech.neoforge.drill.FluidDrillRuntime.storedEnergy(controller), -1);
                    setProgress(data, view[1], view[2]); return;
                }
                if (MineralDrillRuntime.owns(controller)) {
                    int[] view = MineralDrillRuntime.view(controller);
                    setEnergy(data, MineralDrillRuntime.storedEnergy(controller), -1);
                    if (view[8] > 0) setProgress(data, view[1], view[2]);
                    ItemStack output = MineralDrillRuntime.displayOutput(controller);
                    setOutputs(data, output.isEmpty() ? List.of() : List.of(output));
                }
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (data.getBoolean(HAS_ENERGY)) {
                long stored = data.getLong(ENERGY);
                if (data.getBoolean(HAS_CAPACITY)) {
                    tooltip.add(Component.translatable("jade.orionstech.energy_capacity", format(stored), format(data.getLong(CAPACITY))));
                } else {
                    tooltip.add(Component.translatable("jade.orionstech.energy", format(stored)));
                }
            }

            if(data.contains(ME_STATE,net.minecraft.nbt.Tag.TAG_BYTE)){
                String key=switch(data.getByte(ME_STATE)){case 1->"jade.orionstech.me_network_booting";case 2->"jade.orionstech.me_missing_channel";case 3->"jade.orionstech.me_online";default->"jade.orionstech.me_offline";};
                tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
            }

            int outputCount = Math.min(MAX_OUTPUTS, Math.max(0, data.getInt(OUTPUTS)));
            if (outputCount > 0) {
                tooltip.add(Component.translatable("jade.orionstech.output"));
                for (int i = 0; i < outputCount; i++) {
                    ResourceLocation id = ResourceLocation.tryParse(data.getString("ot_output_id_" + i));
                    if (id == null) continue;
                    Item item = BuiltInRegistries.ITEM.get(id);
                    if (item == Items.AIR) continue;
                    ItemStack stack = new ItemStack(item, Math.max(1, data.getInt("ot_output_amount_" + i)));
                    IElement icon = IElementHelper.get().item(stack);
                    tooltip.add(icon);
                    tooltip.append(Component.literal(" " + stack.getHoverName().getString() + " ×" + stack.getCount()));
                }
            }

            int duration = data.getInt(DURATION);
            if (duration > 0) {
                int progress = Math.clamp(data.getInt(PROGRESS), 0, duration);
                int percent = (int) Math.round(progress * 100.0 / duration);
                tooltip.add(Component.translatable("jade.orionstech.progress", progress, duration, percent));
            }
        }

        private static void setEnergy(CompoundTag data, long stored, long capacity) {
            data.putBoolean(HAS_ENERGY, true);
            data.putLong(ENERGY, Math.max(0, stored));
            if (capacity >= 0) {
                data.putBoolean(HAS_CAPACITY, true);
                data.putLong(CAPACITY, capacity);
            }
        }

        private static void setProgress(CompoundTag data, int progress, int duration) {
            if (duration <= 0) return;
            data.putInt(PROGRESS, Math.max(0, progress));
            data.putInt(DURATION, duration);
        }

        private static void setOutputs(CompoundTag data, List<ItemStack> stacks) {
            int count = Math.min(MAX_OUTPUTS, stacks.size());
            data.putInt(OUTPUTS, count);
            for (int i = 0; i < count; i++) {
                ItemStack stack = stacks.get(i);
                if (stack.isEmpty()) continue;
                data.putString("ot_output_id_" + i, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                data.putInt("ot_output_amount_" + i, stack.getCount());
            }
        }

        private static long saturatedAdd(long left, long right) {
            if (right > 0 && left > Long.MAX_VALUE - right) return Long.MAX_VALUE;
            return left + right;
        }

        private static String format(long value) {
            return String.format(java.util.Locale.ROOT, "%,d", value);
        }
    }
}

