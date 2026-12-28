package meowmel.quantumhue.biomeInfo;

import meowmel.quantumhue.QuantumHueConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class BiomeInfoEventHandler {
    private final BiomeInfoState state = new BiomeInfoState();

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            state.reset();
            return;
        }

        BlockPos pos = visiblePosition(mc);
        String biome = pos == null ? null : mc.world.getBiome(pos).getBiomeName();
        QuantumHueConfig.BiomeInfo config = QuantumHueConfig.biome_info;
        state.tick(biome, config.CHANGE_DELAY_TICKS, config.DISPLAY_TIME, config.FADE_OUT, config.FADE_SPEED);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote && event.getWorld() == Minecraft.getMinecraft().world) {
            state.reset();
        }
    }

    @SubscribeEvent
    public void onRenderGameOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        if (state.displayedBiome() == null || state.alpha() <= 0) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || visiblePosition(mc) == null) return;
        renderBiomeInfo(event, state.displayedBiome(), state.alpha());
    }

    private static BlockPos visiblePosition(Minecraft mc) {
        if (!QuantumHueConfig.biome_info.ENABLED || mc.gameSettings.showDebugInfo) return null;
        BlockPos pos = new BlockPos(mc.player.posX, mc.player.getEntityBoundingBox().minY, mc.player.posZ);
        return pos.getY() >= 0 && pos.getY() < 256 && mc.world.isBlockLoaded(pos, false) ? pos : null;
    }

    private void renderBiomeInfo(RenderGameOverlayEvent event, String biomeName, int alpha) {
        Minecraft mc = Minecraft.getMinecraft();
        double scale = QuantumHueConfig.biome_info.SCALE;

        // 保存OpenGL状态
        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO
        );
        GlStateManager.scale(scale, scale, scale);

        // 计算文本尺寸
        int textWidth = mc.fontRenderer.getStringWidth(biomeName);
        int textHeight = mc.fontRenderer.FONT_HEIGHT;

        // 计算缩放后的屏幕尺寸
        int scaledWidth = (int)(event.getResolution().getScaledWidth() / scale);
        int scaledHeight = (int)(event.getResolution().getScaledHeight() / scale);

        // 计算在宽度0.5、高度0.75处居中显示的位置
        // 文本渲染的原点是文本左上角，所以要减去一半的文本尺寸来居中
        int centerX = scaledWidth / 2;  // 宽度0.5处
        int centerY = (int)(scaledHeight * 0.25);  // 高度0.75处

        // 计算文本渲染位置（使文本中心对齐到指定位置）
        int textX = centerX - (textWidth / 2);
        int textY = centerY - (textHeight / 2);

        // 渲染文本
        int textColor = Configuration.getTextColor() | (alpha << 24);
        mc.fontRenderer.drawString(biomeName, textX, textY, textColor, QuantumHueConfig.biome_info.TEXT_SHADOW);

        // 恢复OpenGL状态
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }
}