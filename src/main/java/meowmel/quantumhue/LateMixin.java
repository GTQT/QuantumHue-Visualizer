package meowmel.quantumhue;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import zone.rong.mixinbooter.ILateMixinLoader;

import java.util.ArrayList;
import java.util.List;

public class LateMixin implements ILateMixinLoader {

    @Override
    public List<String> getMixinConfigs() {
        List<String> configs = new ArrayList<>();
        if (Loader.isModLoaded("theoneprobe")) {
            configs.add("mixins.quantumhue_theoneprobe.json");
        }
        if (Loader.isModLoaded("thaumcraft")) {
            configs.add("mixins.quantumhue_thaumcraft.json");
        }
        if (FMLLaunchHandler.side().isClient() && Loader.isModLoaded("scalingguis")) {
            configs.add("mixins.quantumhue.scalingguis.json");
        }
        return configs;
    }
}