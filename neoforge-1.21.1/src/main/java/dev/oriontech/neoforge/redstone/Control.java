package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.heat.ThermalBody;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import java.util.Locale;

public final class Control {
    public enum Condition {
        RUNNING, TIME, PROGRESS, IDLE, STOPPED, CONSUMPTION, INPUT, OUTPUT, STORED, STOCK, HEAT, PRESSURE, GENERATION, BASE_GENERATION;
        public boolean numeric(){return this==TIME || this==PROGRESS || this==HEAT || this==PRESSURE || power();}
        public boolean generation(){return this==GENERATION || this==BASE_GENERATION;}
        public boolean power(){return this==CONSUMPTION || this==INPUT || this==OUTPUT || this==STORED || generation();}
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
            if(condition.generation())return low>=0 && high>low;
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
    public record Sample(boolean active,Reason stop,int percent,long consumed,long input,long output,long stored,int generated,int baseGeneration) {
        public Sample(boolean active,Reason stop,int percent,long consumed,long input,long output,long stored,int generated){
            this(active,stop,percent,consumed,input,output,stored,generated,generated);
        }
        public Sample(boolean active,Reason stop,int percent,long consumed,long input,long output,long stored){
            this(active,stop,percent,consumed,input,output,stored,0);
        }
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
        int old=strength;
        var rules=stock();
        int mask=rules.mask();
        strength=rules.update(host)?15:0;
        if(mask!=rules.mask())host.setChanged();
        return old!=strength;
    }
    private long ticks;
    private int strength;
    public Settings settings(){return settings;}
    public int strength(){return settings.input?0:strength;}
    public boolean emitting(){return strength()>0;}
    public void configure(Settings value){
        if(!value.valid() || value.equals(settings))return;
        settings=value;
        if(stock!=null)stock.reset();
        strength=0;
    }
    public void reset(){strength=0;ticks=0;if(stock!=null)stock.reset();}
    private boolean threshold(long value){
        if(settings.latch)return emitting() ? value>settings.low : value>=settings.high;
        return settings.condition.power()?value>settings.high:value>=settings.high;
    }
    private boolean heat(long micro){
        long whole=micro/ThermalBody.UNIT;
        // The off threshold is inclusive. A fraction of one HU above it still holds the signal.
        if(settings.latch && emitting())return whole>settings.low || whole==settings.low && micro%ThermalBody.UNIT!=0;
        return whole>=settings.high;
    }
    public boolean update(Sample state){return update(state,ControlSensors.NONE);}
    boolean update(Sample state,ControlSensors sensors){
        if(!state.active)ticks=0;
        else if(ticks<Long.MAX_VALUE)ticks++;
        int old=strength;
        strength=settings.input?0:switch(settings.condition){
            case GENERATION, BASE_GENERATION -> {
                int watts=settings.condition==Condition.GENERATION?state.generated:state.baseGeneration;
                yield watts<=settings.low?0:watts>=settings.high?15:
                        (int)((watts-settings.low)*15L/(settings.high-settings.low));
            }
            case RUNNING -> state.active?15:0;
            case IDLE -> !state.active && state.stop==null?15:0;
            case STOPPED -> state.stop!=null && (settings.reason==Reason.ANY || settings.reason==state.stop
                    || settings.reason==Reason.OUTPUT_FULL && (state.stop==Reason.ITEM_FULL || state.stop==Reason.FLUID_FULL))?15:0;
            case TIME -> threshold(ticks)?15:0;
            case PROGRESS -> threshold(state.percent)?15:0;
            case CONSUMPTION -> threshold(state.consumed)?15:0;
            case INPUT -> threshold(state.input)?15:0;
            case OUTPUT -> threshold(state.output)?15:0;
            case STORED -> threshold(state.stored)?15:0;
            case HEAT -> sensors.microHu()!=null && heat(sensors.microHu().getAsLong())?15:0;
            case PRESSURE -> sensors.pu()!=null && threshold(sensors.pu().getAsInt())?15:0;
            case STOCK -> old;
        };
        return old!=strength;
    }
    public CompoundTag save(){
        var tag=new CompoundTag();
        tag.putBoolean("Input",settings.input);tag.putString("Condition",settings.condition.name());
        tag.putString("Reason",settings.reason.name());tag.putLong("High",settings.high);
        tag.putLong("Low",settings.low);tag.putBoolean("Latch",settings.latch);
        tag.putLong("Ticks",ticks);tag.putBoolean("On",emitting());
        if(stock!=null)tag.put("Stock",stock.save());
        return tag;
    }
    public static Control load(CompoundTag tag){
        var control=new Control();
        try {
            control.configure(new Settings(tag.getBoolean("Input"),Condition.valueOf(tag.getString("Condition")),
                    Reason.valueOf(tag.getString("Reason")),tag.getLong("High"),tag.getBoolean("Latch"),tag.getLong("Low")));
            control.ticks=Math.max(0,tag.getLong("Ticks"));
            // Generation is a live reading. Do not restore stale power before the first tick.
            control.strength=tag.getBoolean("On") && !control.settings.input && !control.settings.condition.generation()?15:0;
            if(tag.contains("Stock"))control.stock=StockRules.load(tag.getCompound("Stock"));
        } catch(IllegalArgumentException ignored){}
        return control;
    }
}
