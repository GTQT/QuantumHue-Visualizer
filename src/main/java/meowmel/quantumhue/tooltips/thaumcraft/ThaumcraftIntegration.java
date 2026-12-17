package meowmel.quantumhue.tooltips.thaumcraft;

import meowmel.quantumhue.QuantumHue;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;
import thaumcraft.api.aspects.AspectList;
import thaumcraft.common.config.ModConfig;
import thaumcraft.common.lib.crafting.ThaumcraftCraftingManager;

public class ThaumcraftIntegration {

    private static final boolean isThaumcraftLoaded;

    static {
        isThaumcraftLoaded = Loader.isModLoaded("thaumcraft");
    }

    /**
     * 检查Thaumcraft是否可用
     */
    public static boolean isThaumcraftAvailable() {
        return isThaumcraftLoaded;
    }

    /**
     * 获取物品的要素列表；若物品不含任何要素则显式归一化为 {@code null}，避免缓存残留旧要素。
     */
    public static AspectList getAspects(ItemStack stack) {
        if (!isThaumcraftLoaded || stack == null || stack.isEmpty()) {
            return null;
        }

        try {
            AspectList aspects = ThaumcraftCraftingManager.getObjectTags(stack);
            return aspects == null || aspects.size() == 0 ? null : aspects;
        } catch (NoClassDefFoundError | Exception e) {
            QuantumHue.LOGGER.warn("Thaumcraft aspect lookup failed", e);
            return null;
        }
    }

    /**
     * 获取是否应该在tooltip中默认显示要素
     */
    public static boolean shouldShowAspectsByDefault() {
        if (!isThaumcraftLoaded) {
            return false;
        }

        try {
            return ModConfig.CONFIG_GRAPHICS.showTags;
        } catch (NoClassDefFoundError | Exception e) {
            QuantumHue.LOGGER.warn("Thaumcraft config access failed", e);
            return false;
        }
    }
}