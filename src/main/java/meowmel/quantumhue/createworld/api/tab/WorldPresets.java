package meowmel.quantumhue.createworld.api.tab;

import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraftforge.fml.common.Loader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.util.List;

final class WorldPresets {

    private static final Logger LOGGER = LogManager.getLogger("QuantumHue:WorldPresets");
    private static final String MOD_ID = "defaultworldgenerator-port";
    private static final String PACKAGE = "com.ezrol.terry.minecraft.defaultworldgenerator.";
    private static final String GENERATOR = PACKAGE + "DefaultWorldGenerator";
    private static final String CUSTOM_SCREEN = PACKAGE + "gui.GuiCreateCustomWorld";

    final boolean typeLocked;
    final boolean seedLocked;
    final boolean structuresLocked;
    final boolean bonusLocked;

    private WorldPresets(boolean typeLocked, boolean seedLocked, boolean structuresLocked, boolean bonusLocked) {
        this.typeLocked = typeLocked;
        this.seedLocked = seedLocked;
        this.structuresLocked = structuresLocked;
        this.bonusLocked = bonusLocked;
    }

    static WorldPresets forScreen(GuiCreateWorld screen) {
        Class<?> type = screen.getClass();
        if (!CUSTOM_SCREEN.equals(type.getName())) return new WorldPresets(false, false, false, false);
        try {
            Field lock = type.getDeclaredField("cfgLockWorldGenerator");
            Field data = type.getDeclaredField("presetData");
            lock.setAccessible(true);
            data.setAccessible(true);
            Object preset = data.get(screen);
            boolean typeLocked = lock.getBoolean(screen);
            boolean seedLocked = typeLocked && !((String) value(preset, "SEED")).isEmpty();
            return new WorldPresets(typeLocked, seedLocked,
                    fixed(value(preset, "STRUCTURE_STATE")), fixed(value(preset, "BONUS_CHEST_STATE")));
        } catch (ReflectiveOperationException | SecurityException e) {
            LOGGER.warn("Could not read the world preset constraints", e);
            return new WorldPresets(true, true, true, true);
        }
    }

    static String customization(String name) {
        if (!Loader.isModLoaded(MOD_ID)) return null;
        try {
            Object preset = find(Class.forName(GENERATOR), name);
            return preset == null ? null : (String) value(preset, "CUSTOMIZATION_STRING");
        } catch (ReflectiveOperationException | SecurityException e) {
            LOGGER.warn("Could not read the generator settings for {}", name, e);
            return null;
        }
    }

    static void select(String name) {
        if (!Loader.isModLoaded(MOD_ID)) return;
        try {
            Class<?> generator = Class.forName(GENERATOR);
            Field selected = generator.getField("selectedLevel");
            selected.set(null, null);
            if (name != null) selected.set(null, find(generator, name));
        } catch (ReflectiveOperationException | SecurityException e) {
            LOGGER.warn("Could not update the selected world preset", e);
        }
    }

    private static Object find(Class<?> generator, String name) throws ReflectiveOperationException {
        Object config = generator.getField("modConfig").get(null);
        if (config == null) return null;
        Object settings = config.getClass().getMethod("getSettings").invoke(config);
        if (settings == null) return null;
        List<?> presets = (List<?>) settings.getClass().getMethod("getWorldList").invoke(settings);
        for (Object preset : presets) {
            if (name.equalsIgnoreCase((String) value(preset, "WORLD_GENERATOR"))) return preset;
        }
        return null;
    }

    private static Object value(Object preset, String key) throws ReflectiveOperationException {
        Class<?> fields = Class.forName(PACKAGE + "config.WorldTypeNode$Fields");
        Object node = preset.getClass().getMethod("getField", fields).invoke(preset, fields.getField(key).get(null));
        return node.getClass().getMethod("getValue").invoke(node);
    }

    private static boolean fixed(Object state) {
        String name = ((Enum<?>) state).name();
        return "STATE_BLOCKED".equals(name) || "STATE_FORCED".equals(name);
    }
}
