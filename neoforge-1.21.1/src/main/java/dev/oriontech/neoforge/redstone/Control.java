package dev.oriontech.neoforge.redstone;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import java.util.Locale;

public final class Control {
    public enum Condition {
        RUNNING, TIME, PROGRESS, IDLE, STOPPED, CONSUMPTION, INPUT, OUTPUT, STORED, STOCK;
        public boolean numeric(){return this==TIME || this==PROGRESS || power();}
        public boolean power(){return this==CONSUMPTION || this==INPUT || this==OUTPUT || this==STORED;}
        public Component label(){return Component.translatable("gui.orionstech.control."+name().toLowerCase(Locale.ROOT));}
    }
    public enum Reason {
        ANY, MANUAL, REDSTONE, ENERGY, OUTPUT_FULL, VOLTAGE, MELTING, CATALYST, FILTER,
        COIL, STEAM, DEPOSIT, DIMENSION, MISSING_ORE, ITEM_FULL, FLUID_FULL, OVER_CAPACITY;
        public Component label(){return Component.translatable("gui.orionstech.control.reason."+name().toLowerCase(Locale.ROOT));}
    }
    public record Settings(boolean input,Condition condition,Reason reason,long high,boolean latch,long low) {
        public static final Settings DEFAULT=new Settings(false,Condition.RUNNING,Reason.ANY,1,false,0);
        public boolean valid(){
            return high>=0 && low>=0 && (!condition.numeric() || ((!latch || high>low)
                    && (condition.power() || high>0) && (condition!=Condition.PROGRESS || high<=100)));
        }
        public void write(RegistryFriendlyByteBuf buf){
            buf.writeBoolean(input);buf.writeEnum(condition);buf.writeEnum(reason);
            buf.writeVarLong(high);buf.writeBoolean(latch);buf.writeVarLong(low);
        }
        public static Settings read(RegistryFriendlyByteBuf buf){
            return new Settings(buf.readBoolean(),buf.readEnum(Condition.class),buf.readEnum(Reason.class),
                    buf.readVarLong(),buf.readBoolean(),buf.readVarLong());
        }
    }
    public record Sample(boolean active,Reason stop,int percent,long consumed,long input,long output,long stored) {
        public static int percent(int progress,int duration){
            return duration<=0 ? 0 : (int)Math.min(100,100L*progress/duration);
        }
    }
    private Settings settings=Settings.DEFAULT;
    private StockRules stock;
    public StockRules stock(){if(stock==null)stock=new StockRules();return stock;}
    public boolean watchesStock(){return !settings.input && settings.condition==Condition.STOCK;}
    public boolean updateStock(net.minecraft.world.level.block.entity.BlockEntity host){
        if(!watchesStock())return false;
        boolean old=on;
        var rules=stock();
        int mask=rules.mask();
        on=rules.update(host);
        if(mask!=rules.mask())host.setChanged();
        return old!=on;
    }
    private long ticks;
    private boolean on;
    public Settings settings(){return settings;}
    public boolean emitting(){return on && !settings.input;}
    public void configure(Settings value){
        if(!value.valid() || value.equals(settings))return;
        settings=value;
        if(stock!=null)stock.reset();
        on=false;
    }
    public void reset(){on=false;ticks=0;if(stock!=null)stock.reset();}
    private boolean threshold(long value){
        if(settings.latch)return on ? value>settings.low : value>=settings.high;
        return settings.condition.power()?value>settings.high:value>=settings.high;
    }
    public boolean update(Sample state){
        if(!state.active)ticks=0;
        else if(ticks<Long.MAX_VALUE)ticks++;
        boolean old=on;
        on=!settings.input && switch(settings.condition){
            case RUNNING -> state.active;
            case IDLE -> !state.active && state.stop==null;
            case STOPPED -> state.stop!=null && (settings.reason==Reason.ANY || settings.reason==state.stop
                    || settings.reason==Reason.OUTPUT_FULL && (state.stop==Reason.ITEM_FULL || state.stop==Reason.FLUID_FULL));
            case TIME -> threshold(ticks);
            case PROGRESS -> threshold(state.percent);
            case CONSUMPTION -> threshold(state.consumed);
            case INPUT -> threshold(state.input);
            case OUTPUT -> threshold(state.output);
            case STORED -> threshold(state.stored);
            case STOCK -> on;
        };
        return old!=on;
    }
    public CompoundTag save(){
        var tag=new CompoundTag();
        tag.putBoolean("Input",settings.input);tag.putString("Condition",settings.condition.name());
        tag.putString("Reason",settings.reason.name());tag.putLong("High",settings.high);
        tag.putLong("Low",settings.low);tag.putBoolean("Latch",settings.latch);
        tag.putLong("Ticks",ticks);tag.putBoolean("On",on);
        if(stock!=null)tag.put("Stock",stock.save());
        return tag;
    }
    public static Control load(CompoundTag tag){
        var control=new Control();
        try {
            control.configure(new Settings(tag.getBoolean("Input"),Condition.valueOf(tag.getString("Condition")),
                    Reason.valueOf(tag.getString("Reason")),tag.getLong("High"),tag.getBoolean("Latch"),tag.getLong("Low")));
            control.ticks=Math.max(0,tag.getLong("Ticks"));
            control.on=tag.getBoolean("On") && !control.settings.input;
            if(tag.contains("Stock"))control.stock=StockRules.load(tag.getCompound("Stock"));
        } catch(IllegalArgumentException ignored){}
        return control;
    }
}
