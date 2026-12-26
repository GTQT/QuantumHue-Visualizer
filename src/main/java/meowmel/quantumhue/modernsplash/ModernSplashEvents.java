package meowmel.quantumhue.modernsplash;

import meowmel.quantumhue.menu.GtqtMainMenu;
import meowmel.quantumhue.menu.GtqtMenuChrome;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.awt.*;
import java.lang.management.ManagementFactory;

public class ModernSplashEvents {

    public static long doneTime = 0;

    boolean triggered = false;
    boolean trueFullscreen;

    long startupTime;
    boolean hasBeenMainMenu = false;

    public ModernSplashEvents() {
        if (!MSMixinConfigPlugin.BUILTIN_SPLASH_ENABLED) return;

        trueFullscreen = Minecraft.getMinecraft().gameSettings.fullScreen;
        Minecraft.getMinecraft().gameSettings.fullScreen = false;
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        // Take the title screen over by presenting our own screen, rather than mixing into vanilla's
        // drawing.  Everything on it — background, layout, widget style — is ours, so there is
        // nothing to suppress, cover or remap, and no mixin on Gui is needed at all.
        if (event.getGui() instanceof GuiMainMenu && !(event.getGui() instanceof GtqtMainMenu)
                && GtqtMenuChrome.enabled()) {
            event.setGui(new GtqtMainMenu());
        }

        if (!MSMixinConfigPlugin.BUILTIN_SPLASH_ENABLED) return;

        if (!triggered && CustomSplash.enableTimer && event.getGui() instanceof GuiMainMenu) {
            triggered = true;

            Minecraft.getMinecraft().gameSettings.fullScreen = trueFullscreen;
            if (Minecraft.getMinecraft().gameSettings.fullScreen && !Minecraft.getMinecraft().isFullScreen()) {
                Minecraft.getMinecraft().toggleFullscreen();
                Minecraft.getMinecraft().gameSettings.fullScreen = Minecraft.getMinecraft().isFullScreen();
            }

            startupTime = ManagementFactory.getRuntimeMXBean().getUptime();
            CustomSplash.LOGGER.info("Startup took {}ms.", startupTime);

            doneTime = startupTime;

            TimeHistory.saveHistory(doneTime);
        }
    }

    @SubscribeEvent
    public void onGuiDraw(GuiScreenEvent.DrawScreenEvent event) {
        if (!MSMixinConfigPlugin.BUILTIN_SPLASH_ENABLED) return;

        if(!hasBeenMainMenu && CustomSplash.enableTimer && event.getGui() instanceof GuiMainMenu mainMenu){
            hasBeenMainMenu = true;

            if(CustomSplash.displayStartupTimeOnMainMenu) {
                long minutes = (startupTime / 1000) / 60;
                long seconds = (startupTime / 1000) % 60;

                float guiScale = (float)Minecraft.getMinecraft().gameSettings.guiScale;
                if(guiScale <= 0) guiScale = 1; // failsafe to prevent divide by 0

                String txt = "Startup took " + minutes + "m " + seconds + "s.";
                Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(txt, (mainMenu.width - Minecraft.getMinecraft().fontRenderer.getStringWidth(txt))/2, 10, Color.YELLOW.getRGB());
            }

        }else if(hasBeenMainMenu){
            hasBeenMainMenu = false;
        }
    }
}
