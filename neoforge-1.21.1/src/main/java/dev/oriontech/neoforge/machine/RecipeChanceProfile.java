package dev.oriontech.neoforge.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

/** Optional recipe yield probability: fixed, increasing by voltage step, or explicitly tiered. */
public record RecipeChanceProfile(double baseChance,double increasePerTier,List<TierChance> tierChances) {
    public record TierChance(PowerTier tier,double chance) {
        private static final Codec<PowerTier> TIER_CODEC=Codec.STRING.comapFlatMap(label->
                Arrays.stream(PowerTier.values()).filter(tier->tier.label().equalsIgnoreCase(label)).findFirst()
                        .<DataResult<PowerTier>>map(DataResult::success).orElseGet(()->DataResult.error(()->"Unknown power tier: "+label)),
                PowerTier::label);
        public static final Codec<TierChance> CODEC=RecordCodecBuilder.create(i->i.group(
                TIER_CODEC.fieldOf("tier").forGetter(TierChance::tier),
                Codec.doubleRange(0,1).fieldOf("chance").forGetter(TierChance::chance)
        ).apply(i,TierChance::new));
        public TierChance { Objects.requireNonNull(tier);validate(chance); }
    }

    public RecipeChanceProfile {
        validate(baseChance);validate(increasePerTier);
        tierChances=List.copyOf(tierChances);
        if(!tierChances.isEmpty()&&increasePerTier!=0)throw new IllegalArgumentException("Use either chance increase or tier chances");
        var seen=EnumSet.noneOf(PowerTier.class);
        for(var value:tierChances)if(!seen.add(value.tier()))throw new IllegalArgumentException("Duplicate tier chance: "+value.tier());
    }
    public static RecipeChanceProfile fixed(double chance){return new RecipeChanceProfile(chance,0,List.of());}
    public static RecipeChanceProfile increasing(double baseChance,double increasePerTier){return new RecipeChanceProfile(baseChance,increasePerTier,List.of());}
    public static RecipeChanceProfile byTier(double baseChance,List<TierChance> tierChances){return new RecipeChanceProfile(baseChance,0,tierChances);}
    public boolean tierAware(){return increasePerTier!=0||!tierChances.isEmpty();}
    /** Missing explicit tiers inherit the nearest lower tier, or baseChance below the first entry. */
    public double chanceAt(PowerTier tier){
        if(tierChances.isEmpty())return Math.clamp(baseChance+increasePerTier*tier.ordinal(),0,1);
        TierChance nearest = null;
        for (TierChance entry : tierChances) {
            if (entry.tier().compareTo(tier) <= 0 && (nearest == null || entry.tier().compareTo(nearest.tier()) > 0)) {
                nearest = entry;
            }
        }
        return nearest == null ? baseChance : nearest.chance();
    }
    private static void validate(double chance){if(!Double.isFinite(chance)||chance<0||chance>1)throw new IllegalArgumentException("chance must be from 0 to 1");}
}
