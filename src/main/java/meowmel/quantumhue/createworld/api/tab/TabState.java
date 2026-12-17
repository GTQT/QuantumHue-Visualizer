package meowmel.quantumhue.createworld.api.tab;

import meowmel.quantumhue.QuantumHueConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.FallbackResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 标签页按钮的四态外观。
 * <p>Four-state appearance of a tab button; u/v are texture coordinates into tabs.png.</p>
 * NORMAL(0,0) / HOVER(0,24) / SELECTED(0,48) / SELECTED_HOVER(0,72)，每态 130x24。
 */
public enum TabState {
    NORMAL(0, 0, 0xFFFFFF, false),
    HOVER(0, 24, 0xFFFF55, true),
    SELECTED(0, 48, 0xFFFFFF, false),
    SELECTED_HOVER(0, 72, 0xFFFF55, true);

    private static final Logger LOGGER = LogManager.getLogger("QuantumHue:TabState");
    private static final int YELLOW_COLOR = 0xFFFF55;
    private static final int WHITE_COLOR = 0xFFFFFF;
    private static final String SRG_DOMAIN_RESOURCE_MANAGERS = "field_110548_a";
    private static final String MCP_DOMAIN_RESOURCE_MANAGERS = "domainResourceManagers";
    private static final String SRG_RESOURCE_PACKS = "field_110540_a";
    private static final String MCP_RESOURCE_PACKS = "resourcePacks";

    private static boolean fieldsResolved;
    private static Field domainResourceManagersField;
    private static Field resourcePacksField;

    /** 纹理 u 坐标 / Texture u coordinate */
    public final int u;
    /** 纹理 v 坐标 / Texture v coordinate */
    public final int v;
    private final int baseTextColor;
    private final boolean isHighlight;

    TabState(int u, int v, int textColor, boolean isHighlight) {
        this.u = u;
        this.v = v;
        this.baseTextColor = textColor;
        this.isHighlight = isHighlight;
    }

    public int getTextColor() {
        if (!this.isHighlight) {
            return this.baseTextColor;
        }
        boolean configEnabled = QuantumHueConfig.createWorld != null && QuantumHueConfig.createWorld.topTabCharatorModernWhite;
        if (!configEnabled || !Loader.isModLoaded("vintagefix")) {
            return YELLOW_COLOR;
        }
        IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        if (hasModernTexturePack(getResourcePackList(manager))) {
            return WHITE_COLOR;
        }
        return YELLOW_COLOR;
    }

    static boolean hasModernTexturePack(List<IResourcePack> resourcePacks) {
        for (IResourcePack pack : resourcePacks) {
            if (pack == null || pack.getPackName() == null) {
                continue;
            }
            String lower = pack.getPackName().toLowerCase(Locale.ROOT);
            if (lower.contains("modernity") || lower.contains("mc-new-textures")) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    static List<IResourcePack> getResourcePackList(IResourceManager manager) {
        if (!(manager instanceof SimpleReloadableResourceManager)) {
            return Collections.emptyList();
        }
        ensureFieldsResolved();
        if (domainResourceManagersField == null || resourcePacksField == null) {
            return Collections.emptyList();
        }
        LinkedHashSet<IResourcePack> resourcePacks = new LinkedHashSet<>();
        try {
            Map<String, FallbackResourceManager> domainManagers =
                    (Map<String, FallbackResourceManager>) domainResourceManagersField.get(manager);
            if (domainManagers != null) {
                for (FallbackResourceManager fallback : domainManagers.values()) {
                    if (fallback == null) {
                        continue;
                    }
                    List<IResourcePack> fallbackPacks = (List<IResourcePack>) resourcePacksField.get(fallback);
                    if (fallbackPacks != null) {
                        resourcePacks.addAll(fallbackPacks);
                    }
                }
            }
        } catch (IllegalAccessException e) {
            LOGGER.warn("Failed to read resource packs from {}", manager.getClass().getName(), e);
        }
        return new ArrayList<>(resourcePacks);
    }

    private static void ensureFieldsResolved() {
        if (fieldsResolved) {
            return;
        }
        domainResourceManagersField = resolveField(
                SimpleReloadableResourceManager.class, SRG_DOMAIN_RESOURCE_MANAGERS, MCP_DOMAIN_RESOURCE_MANAGERS);
        resourcePacksField = resolveField(
                FallbackResourceManager.class, SRG_RESOURCE_PACKS, MCP_RESOURCE_PACKS);
        fieldsResolved = true;
    }

    static Field resolveField(Class<?> owner, String srgName, String mcpName) {
        try {
            return ObfuscationReflectionHelper.findField(owner, srgName);
        } catch (ReflectionHelper.UnableToFindFieldException ignored) {
            try {
                Field field = owner.getDeclaredField(mcpName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                LOGGER.warn("Unable to resolve field {}/{} on {}", srgName, mcpName, owner.getName(), e);
                return null;
            }
        }
    }
}
