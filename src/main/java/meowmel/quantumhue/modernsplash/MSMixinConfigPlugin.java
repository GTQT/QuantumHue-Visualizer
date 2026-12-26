package meowmel.quantumhue.modernsplash;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.Collections;
import java.util.List;
import java.util.Set;

public class MSMixinConfigPlugin implements IMixinConfigPlugin {

    private static final Logger LOGGER = LogManager.getLogger("ModernSplash");
    private static final String FONT_RENDERER_HOOK = "meowmel.quantumhue.modernsplash.mixin.FontRendererHookMixin";
    private static final boolean SMOOTH_FONT_PRESENT;
    static final boolean BUILTIN_SPLASH_ENABLED;

    static {
        ClassLoader loader = MSMixinConfigPlugin.class.getClassLoader();
        boolean externalSplash = loader.getResource("splash.mixins.json") != null
                && loader.getResource("gkappa/modernsplash/MSMixinConfigPlugin.class") != null;
        BUILTIN_SPLASH_ENABLED = !externalSplash;
        SMOOTH_FONT_PRESENT = loader.getResource("bre/smoothfont/mod_SmoothFont.class") != null;
        LOGGER.info("Built-in splash enabled: {}, SmoothFont detected: {}", BUILTIN_SPLASH_ENABLED, SMOOTH_FONT_PRESENT);
    }

    @Override
    public void onLoad(String s) {

    }

    @Override
    public String getRefMapperConfig() {
        return "";
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return BUILTIN_SPLASH_ENABLED && (SMOOTH_FONT_PRESENT || !FONT_RENDERER_HOOK.equals(mixinClassName));
    }

    @Override
    public void acceptTargets(Set<String> set, Set<String> set1) {

    }

    @Override
    public List<String> getMixins() {
        return Collections.emptyList();
    }

    @Override
    public void preApply(String s, ClassNode classNode, String s1, IMixinInfo iMixinInfo) {

    }

    @Override
    public void postApply(String s, ClassNode classNode, String s1, IMixinInfo iMixinInfo) {

    }
}
