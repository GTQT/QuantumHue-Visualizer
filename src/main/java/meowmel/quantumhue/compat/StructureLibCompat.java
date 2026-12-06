package meowmel.quantumhue.compat;

import meowmel.quantumhue.QuantumHue;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Optional bridge to StructureLib's GuideQT / PlanQT. Reflection keeps QuantumHue compilable and runnable without
 * StructureLib installed; the pause menu only adds its two cards when the mod is actually present.
 */
@SideOnly(Side.CLIENT)
public final class StructureLibCompat {

    private static final String MODID = "structurelib";

    private StructureLibCompat() {}

    public static boolean isPresent() {
        return Loader.isModLoaded(MODID);
    }

    public static void openGuide() {
        invoke("meowmel.guideqt.GuideQT", "open", new Class<?>[] { String.class }, new Object[] { null });
    }

    public static void openPlan() {
        invoke("meowmel.planqt.PlanQt", "open", new Class<?>[] { String.class }, new Object[] { null });
    }

    private static void invoke(String className, String method, Class<?>[] types, Object[] args) {
        if (!isPresent()) return;
        try {
            Class.forName(className)
                    .getMethod(method, types)
                    .invoke(null, args);
        } catch (Throwable failure) {
            QuantumHue.LOGGER.warn("[Compat] StructureLib entry {}#{} failed", className, method, failure);
        }
    }
}
