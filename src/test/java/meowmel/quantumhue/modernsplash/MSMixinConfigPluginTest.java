package meowmel.quantumhue.modernsplash;

import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MSMixinConfigPluginTest {
    private static final String SPLASH = "meowmel.quantumhue.modernsplash.";
    private static final String MIXIN = SPLASH + "mixin.";
    private static final String CLEANROOM = "com/cleanroommc/boot/Main.class";
    private static final String SMOOTH_FONT = "bre/smoothfont/mod_SmoothFont.class";
    private static final String CONFIG = "splash.mixins.json";
    private static final String EXTERNAL_PLUGIN = "gkappa/modernsplash/MSMixinConfigPlugin.class";

    @Test
    void forgeAndCleanroomGateOnlyTheFontHookOnSmoothFont() throws Exception {
        assertMixins(true, false);
        assertMixins(true, true, SMOOTH_FONT);
        assertMixins(true, false, CLEANROOM);
        assertMixins(true, true, CLEANROOM, SMOOTH_FONT);
    }

    @Test
    void externalModernSplashDisablesAllFourMixinsOnlyWithBothMarkers() throws Exception {
        assertMixins(true, true, CLEANROOM, CONFIG, SMOOTH_FONT);
        assertMixins(true, false, EXTERNAL_PLUGIN);
        assertMixins(false, false, CONFIG, EXTERNAL_PLUGIN);
        assertMixins(false, false, CONFIG, EXTERNAL_PLUGIN, SMOOTH_FONT);
        assertMixins(false, false, CLEANROOM, CONFIG, EXTERNAL_PLUGIN);
        assertMixins(false, false, CLEANROOM, CONFIG, EXTERNAL_PLUGIN, SMOOTH_FONT);
    }

    @Test
    void externalSplashSkipsFullscreenAndTimerInBothGuiCallbacks() throws Exception {
        try (SplashLoader loader = new SplashLoader(CLEANROOM, CONFIG, EXTERNAL_PLUGIN)) {
            IMixinConfigPlugin plugin = loader.plugin();
            assertFalse(plugin.shouldApplyMixin("net.minecraft.client.Minecraft", MIXIN + "MinecraftMixin"));

            Class<?> events = loader.loadClass(SPLASH + "ModernSplashEvents");
            Object listener = events.getConstructor().newInstance();
            events.getMethod("onGuiOpen", GuiOpenEvent.class).invoke(listener, new GuiOpenEvent(null));
            events.getMethod("onGuiDraw", GuiScreenEvent.DrawScreenEvent.class)
                    .invoke(listener, new GuiScreenEvent.DrawScreenEvent.Pre(null, 0, 0, 0F));
        }
    }

    private static void assertMixins(boolean core, boolean fontHook, String... resources) throws Exception {
        try (SplashLoader loader = new SplashLoader(resources)) {
            IMixinConfigPlugin plugin = loader.plugin();
            assertEquals(core, plugin.shouldApplyMixin("net.minecraftforge.fml.client.FMLClientHandler",
                    MIXIN + "FMLClientHandlerMixin"));
            assertEquals(core, plugin.shouldApplyMixin("net.minecraft.client.Minecraft", MIXIN + "MinecraftMixin"));
            assertEquals(core, plugin.shouldApplyMixin("net.minecraft.client.renderer.texture.TextureUtil",
                    MIXIN + "TextureUtilMixin"));
            assertEquals(fontHook, plugin.shouldApplyMixin("bre.smoothfont.FontRendererHook",
                    MIXIN + "FontRendererHookMixin"));
        }
    }

    private static final class SplashLoader extends URLClassLoader {
        private static final URL CLASSES = MSMixinConfigPlugin.class.getProtectionDomain().getCodeSource().getLocation();
        private final List<String> resources;

        SplashLoader(String... resources) {
            super(new URL[] { CLASSES }, MSMixinConfigPluginTest.class.getClassLoader());
            this.resources = Arrays.asList(resources);
        }

        IMixinConfigPlugin plugin() throws ReflectiveOperationException {
            return (IMixinConfigPlugin) loadClass(SPLASH + "MSMixinConfigPlugin").getConstructor().newInstance();
        }

        @Override
        public URL getResource(String name) {
            return resources.contains(name) ? CLASSES : null;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.equals("meowmel.quantumhue.QuantumHue") || name.startsWith("bre.smoothfont.")
                    || name.startsWith("gkappa.modernsplash.") || name.equals(SPLASH + "CustomSplash")
                    || name.equals(SPLASH + "TimeHistory")) {
                throw new AssertionError("Unexpected class load: " + name);
            }
            if (name.equals(SPLASH + "MSMixinConfigPlugin") || name.equals(SPLASH + "ModernSplashEvents")) {
                Class<?> type = findLoadedClass(name);
                if (type == null) type = findClass(name);
                if (resolve) resolveClass(type);
                return type;
            }
            return super.loadClass(name, resolve);
        }
    }
}
