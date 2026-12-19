package dev.oriontech.neoforge.compat.emi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.fml.loading.FMLPaths;

/** EMI persists the recipe ID. Keep only the selected layout and material IDs here. */
final class StructureBookmarks {
    private static final Path FILE=FMLPaths.CONFIGDIR.get().resolve("orionstech-structure-bookmarks.properties");
    private static final Properties choices=new Properties();
    private static final org.slf4j.Logger LOGGER=com.mojang.logging.LogUtils.getLogger();

    static {
        if(Files.isRegularFile(FILE)) {
            try(var reader=Files.newBufferedReader(FILE)){
                choices.load(reader);
            }catch(IOException | IllegalArgumentException e){
                LOGGER.warn("Could not read structure variants",e);
            }
        }
    }

    private StructureBookmarks(){}

    static int variant(StructureEmi recipe){
        var key=choices.getProperty(recipe.getId()+".layout");
        if(key!=null) for(int i=0;i<recipe.plans().size();i++)
            if(key.equals(recipe.plans().get(i).variant()))return i;
        return 0;
    }

    static int tier(StructureEmi recipe){
        var key=choices.getProperty(recipe.getId()+".tier");
        if(key!=null) for(int i=0;i<recipe.tiers().size();i++)
            if(key.equals(BuiltInRegistries.BLOCK.getKey(recipe.tiers().get(i)).toString()))return i;
        return 0;
    }

    static void save(StructureEmi recipe,int variant,int tier){
        if(recipe.plans().size()==1 && recipe.tiers().isEmpty())return;
        var id=recipe.getId();
        choices.setProperty(id+".layout",recipe.plans().get(variant).variant());
        if(!recipe.tiers().isEmpty())
            choices.setProperty(id+".tier",BuiltInRegistries.BLOCK.getKey(recipe.tiers().get(tier)).toString());
        try(var writer=Files.newBufferedWriter(FILE)){
            choices.store(writer,"Orion's Tech EMI structure variants");
        }catch(IOException e){
            LOGGER.warn("Could not save structure variants",e);
        }
    }
}
