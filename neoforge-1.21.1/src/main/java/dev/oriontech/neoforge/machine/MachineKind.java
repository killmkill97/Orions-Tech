package dev.oriontech.neoforge.machine;

public enum MachineKind {
    BENDER("bender"), COMPRESSOR("compressor",1,0,2,0), WIREMILL("wiremill"),
    ELECTROLYZER("electrolyzer",1,1,4,2), CHEMICAL_REACTOR("chemical_reactor",3,3,3,3), MIXER("mixer",6,2,1,1),
    ALLOY_SMELTER("alloy_smelter",2,1,1,0), ASSEMBLER("assembler",9,1,1,0), CRUSHER("crusher",1,0,5,0), LATHE("lathe"), EXTRUDER("extruder",2,0,1,0), EXTRACTOR("extractor",1,0,2,1), FLUID_SOLIDIFIER("fluid_solidifier",1,1,1,0), CIRCUIT_ASSEMBLER("circuit_assembler",6,1,1,0),
    ORE_WASHER("ore_washer",1,1,3,0), ORE_CONCENTRATOR("ore_concentrator",1,0,4,0),
    DISASSEMBLER("disassembler",1,0,9,3), ROCK_GENERATOR("rock_generator",0,0,1,0);
    private final String id;
    private final int itemInputs,fluidInputs,itemOutputs,fluidOutputs;
    MachineKind(String id) { this(id,1,0,1,0); }
    MachineKind(String id,int itemInputs,int fluidInputs,int itemOutputs,int fluidOutputs) {
        this.id=id;this.itemInputs=itemInputs;this.fluidInputs=fluidInputs;this.itemOutputs=itemOutputs;this.fluidOutputs=fluidOutputs;
    }
    public String id() { return id; }
    public int itemInputs(){return itemInputs;}public int itemOutputs(){return itemOutputs;}
    public int fluidInputs(){return fluidInputs;}public int fluidOutputs(){return fluidOutputs;}
    public int itemSlots(){return itemInputs+itemOutputs;}public int fluidSlots(){return fluidInputs+fluidOutputs;}
    // Adjacent blocks and sources appear in recipes but are never machine inventory slots.
    public int recipeItemInputs() { return this == ROCK_GENERATOR ? 3 : itemInputs; }
    public int recipeFluidInputs() { return this == ROCK_GENERATOR ? 2 : fluidInputs; }
    public int moldSlot(){return this==EXTRUDER?1:this==FLUID_SOLIDIFIER?0:-1;}
    public boolean acceptsUnassignedItems(){return this==ELECTROLYZER||this==CHEMICAL_REACTOR||this==MIXER||this==ALLOY_SMELTER||this==ASSEMBLER||this==CRUSHER;}
}





