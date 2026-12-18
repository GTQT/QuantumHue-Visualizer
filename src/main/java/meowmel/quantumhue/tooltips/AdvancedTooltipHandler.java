package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.QuantumHueConfig;
import meowmel.quantumhue.tooltips.applecore.AppleSkinIntegration;
import meowmel.quantumhue.tooltips.comparison.EquipmentCompareHandler;
import meowmel.quantumhue.tooltips.thaumcraft.ThaumcraftIntegration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

import java.util.List;

/**
 * tooltip 渲染入口：接管原版绘制，负责状态缓存、分页、动画、事件补发与装备对比。
 */
@SideOnly(Side.CLIENT)
public class AdvancedTooltipHandler {

    private static final Logger LOGGER = LogManager.getLogger("QuantumHue");
    private static final long ANIMATION_THRESHOLD_MS = 500;

    private final TooltipContentExtractor contentExtractor = new TooltipContentExtractor();
    private final TooltipLayoutManager layoutManager = new TooltipLayoutManager();
    private final TooltipRenderer tooltipRenderer = new TooltipRenderer();
    private final PaginationHandler paginationHandler = new PaginationHandler();
    private final ModInfoHelper modInfoHelper = new ModInfoHelper();
    private final TooltipAnimation tooltipAnimation = new TooltipAnimation();
    private final ItemIconAnimation itemIconAnimation = new ItemIconAnimation();
    private final EquipmentCompareHandler compareHandler = new EquipmentCompareHandler();

    private final TooltipHoverSessionManager sessionManager = new TooltipHoverSessionManager();
    private final TooltipState.VisualMetadataProvider visualMetadataProvider =
            new TooltipState.VisualMetadataProvider() {
                @Override
                public TooltipColors resolveColors(ItemStack stack) {
                    return TooltipColorHelper.getTooltipColors(stack);
                }

                @Override
                public Object resolveAspects(ItemStack stack) {
                    return ThaumcraftIntegration.isThaumcraftAvailable()
                            ? ThaumcraftIntegration.getAspects(stack)
                            : null;
                }

                @Override
                public Object resolveFoodInfo(ItemStack stack) {
                    return AppleSkinIntegration.isAppleSkinAvailable()
                            ? AppleSkinIntegration.getFoodInfo(stack, Minecraft.getMinecraft().player)
                            : null;
                }
            };

    private TooltipLayout lastRenderedLayout = null;
    private long lastRenderTime = 0;
    private boolean renderedItemTooltipThisFrame = false;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onGuiOpen(GuiOpenEvent event) {
        sessionManager.onScreenChanged(event.getGui());
        resetScreenAnimationState();
    }

    @SubscribeEvent
    public void onDrawScreenPre(GuiScreenEvent.DrawScreenEvent.Pre event) {
        renderedItemTooltipThisFrame = false;
        if (sessionManager.syncScreen(event.getGui())) {
            resetScreenAnimationState();
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        GuiScreen currentScreen = Minecraft.getMinecraft().currentScreen;
        if (currentScreen == null) {
            if (sessionManager.syncScreen(null)) {
                resetScreenAnimationState();
            }
            renderedItemTooltipThisFrame = false;
            return;
        }
        if (!renderedItemTooltipThisFrame) {
            sessionManager.onLeaveHover();
        }
        renderedItemTooltipThisFrame = false;
    }

    private void resetScreenAnimationState() {
        renderedItemTooltipThisFrame = false;
        lastRenderedLayout = null;
        tooltipAnimation.stopAnimation();
        itemIconAnimation.stop();
        compareHandler.clearStates();
    }

    /** 在 tooltip 末尾补一行模组名，已存在时跳过。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        String modName = modInfoHelper.getModName(stack);

        if (modName != null && !modInfoHelper.isModNameAlreadyPresent(event.getToolTip(), modName)) {
            event.getToolTip().add(TextFormatting.YELLOW + modName);
        }
    }

    /**
     * 接管原版 tooltip 绘制。先取消原版绘制再自绘；若自绘抛异常，catch 中补一份
     * 朴素 tooltip，避免画面空白。
     */
    @SubscribeEvent
    public void onRenderTooltipPre(RenderTooltipEvent.Pre event) {
        if (shouldSkipCustomRender(event)) return;
        if (event.getLines().isEmpty()) return;

        event.setCanceled(true);
        try {
            if (event.getStack().isEmpty()) {
                sessionManager.onLeaveHover();
                tooltipAnimation.stopAnimation();
                itemIconAnimation.stop();
                renderSimpleTooltip(event);
            } else {
                renderedItemTooltipThisFrame = true;
                renderCustomItemTooltip(event);
            }
        } catch (Throwable t) {
            LOGGER.error("QuantumHue tooltip rendering failed; drawing fallback tooltip", t);
            renderFallbackTooltip(event);
        }
    }

    /** 无 GUI 或命中跳过列表时不接管绘制，交回原版。 */
    private boolean shouldSkipCustomRender(RenderTooltipEvent.Pre event) {
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        if (screen == null) {
            return true;
        }
        String screenName = screen.getClass().getName();
        for (String pattern : QuantumHueConfig.TooltipColor.skippedGuiPatterns) {
            if (screenName.contains(pattern.replace("*", ""))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按三层模型解析当前悬停会话：仅在屏幕/来源槽位/稳定子类型变化或重新进入悬停时
     * 新建会话并触发入场动画；动态 NBT 跳动仅刷新内容与视觉元数据缓存。
     */
    private TooltipState resolveHoverSession(RenderTooltipEvent.Pre event, ItemStack stack) {
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        HoverSourceKey hoverSource = HoverSourceResolver.resolve(screen, stack, event.getX(), event.getY());
        TooltipHoverSessionManager.SessionResult resolved = sessionManager.resolveHover(
                screen, hoverSource, stack, visualMetadataProvider);
        if (resolved.screenChanged) {
            lastRenderedLayout = null;
            tooltipAnimation.stopAnimation();
            itemIconAnimation.stop();
            compareHandler.clearStates();
        }
        if (resolved.newSession) {
            if (QuantumHueConfig.tooltip_animation.enabled && !resolved.screenChanged) {
                long timeSinceLastRender = System.currentTimeMillis() - lastRenderTime;
                if (timeSinceLastRender < ANIMATION_THRESHOLD_MS && lastRenderedLayout != null) {
                    tooltipAnimation.startAnimation(lastRenderedLayout);
                }
            }
            itemIconAnimation.trigger();
        }
        return resolved.state;
    }

    /** 物品 tooltip 主流程：解析会话 → 内容缓存 → 分页 → 布局 → 动画 → 绘制 → 装备对比。 */
    private void renderCustomItemTooltip(RenderTooltipEvent.Pre event) {
        ItemStack stack = event.getStack();
        TooltipState current = resolveHoverSession(event, stack);
        TooltipColors colors = current.getColors();
        if (colors == null) {
            colors = TooltipColorHelper.getTooltipColors(stack);
        }

        TooltipContent content = current.resolveContent(
                event.getLines(), stack, contentExtractor, event.getFontRenderer());
        // Shift 回退：不显示数值条，正文恢复成原始纯文字条目
        content.setSmartBarsActive(!isShiftDown());
        applyEnvironment(content, current);
        paginationHandler.calculatePagination(content, event.getScreenHeight(), current.keyState);
        current.notePage(content.currentPage);

        TooltipLayout layout = layoutManager.calculateLayout(content, event);
        if (QuantumHueConfig.tooltip_animation.enabled) {
            layout = tooltipAnimation.getAnimatedLayout(layout);
        }

        FontRenderer font = event.getFontRenderer();
        drawTooltipFrame(stack, content, colors, layout, event, font, current);

        // ── 装备对比 ──
        if (QuantumHueConfig.equipmentComparison.enabled && !stack.isEmpty()) {
            GlStateManager.pushMatrix();
            try {
                compareHandler.renderComparisons(
                        stack, content, layout, colors, event, font, sessionManager.currentScreenToken());
            } catch (Throwable t) {
                // 对比只是附加信息，失败了不应连累已经画好的主 tooltip
                LOGGER.error("QuantumHue equipment comparison rendering failed", t);
            } finally {
                GlStateManager.popMatrix();
            }
        }

        lastRenderedLayout = layout;
        lastRenderTime = System.currentTimeMillis();
    }

    private void applyEnvironment(TooltipContent content, TooltipState current) {
        boolean showAspects = ThaumcraftIntegration.isThaumcraftAvailable()
                && (isShiftDown() != ThaumcraftIntegration.shouldShowAspectsByDefault());
        boolean showFoodInfo = AppleSkinIntegration.isAppleSkinAvailable()
                && AppleSkinIntegration.shouldShowFoodInfo();
        current.applyVisualMetadata(content, showAspects, showFoodInfo);
    }

    /**
     * 绘制主 tooltip。matrix / depth / blend / scissor 全部在 finally 里还原，
     * 绘制中途抛异常也不会把 GL 状态留给后续 GUI。
     *
     * <p>Forge 的 RenderTooltipEvent.PostBackground / PostText 是其它模组
     * （WAILA 系、伤害显示等）在 tooltip 上叠加内容的唯一入口。自绘接管了原版
     * 管线，就必须按原版时机补发，否则这些模组的叠加会静默消失。</p>
     */
    private void drawTooltipFrame(ItemStack stack, TooltipContent content, TooltipColors colors,
                                  TooltipLayout layout, RenderTooltipEvent.Pre event, FontRenderer font,
                                  TooltipState state) {
        GlStateManager.pushMatrix();
        boolean scissorEnabled = false;
        try {
            GLStateHelper.setupGLState();

            tooltipRenderer.drawTooltipBackground(layout, colors, content,
                    state != null ? state.elapsedSeconds() : 0.0F,
                    state != null ? state.pageFlipPulse() : 1.0F);
            postTooltipBackground(event, layout);

            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO
            );

            float flipOffset = state != null ? state.pageFlipOffsetY() : 0.0F;
            if (tooltipAnimation.isAnimating() || flipOffset != 0.0F) {
                GLStateHelper.enableScissorClip(layout);
                scissorEnabled = true;
            }

            tooltipRenderer.drawItemIcon(stack, layout.iconX, layout.iconY, colors, itemIconAnimation.getScale());
            if (flipOffset != 0.0F) {
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.translate(0.0F, flipOffset, 0.0D);
                    tooltipRenderer.drawTooltipText(content, layout, font, colors);
                } finally {
                    GlStateManager.popMatrix();
                }
            } else {
                tooltipRenderer.drawTooltipText(content, layout, font, colors);
            }

            if (scissorEnabled) {
                GLStateHelper.disableScissorClip();
                scissorEnabled = false;
            }

            postTooltipText(event, layout);
        } finally {
            if (scissorEnabled) {
                GLStateHelper.disableScissorClip();
            }
            GLStateHelper.restoreGLState();
            GlStateManager.popMatrix();
        }
    }

    private static boolean isShiftDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
    }

    private void renderSimpleTooltip(RenderTooltipEvent.Pre event) {
        List<String> lines = event.getLines();
        if (lines.isEmpty()) return;

        FontRenderer font = event.getFontRenderer();
        List<String> wrappedLines = TooltipUtils.wrapSimpleTooltipText(lines, font, TooltipConstants.TOOLTIP_MAX_WIDTH);

        TooltipLayout layout = layoutManager.calculateSimpleLayout(wrappedLines, event);
        TooltipColors colors = TooltipColorHelper.getTooltipColors();

        GlStateManager.pushMatrix();
        try {
            GLStateHelper.setupGLState();

            tooltipRenderer.drawSimpleTooltipBackground(layout, colors);
            postTooltipBackground(event, layout);

            tooltipRenderer.drawSimpleTooltipText(wrappedLines, layout, font);

            postTooltipText(event, layout);
        } finally {
            GLStateHelper.restoreGLState();
            GlStateManager.popMatrix();
        }
    }

    /**
     * 自绘失败时改画一份不带特效的朴素 tooltip，保证信息可见。
     * 不再补发事件，避免与出错前已经发出的 PostBackground 重复叠加。
     */
    private void renderFallbackTooltip(RenderTooltipEvent.Pre event) {
        try {
            List<String> lines = event.getLines();
            if (lines.isEmpty()) return;

            FontRenderer font = event.getFontRenderer();
            List<String> wrappedLines = TooltipUtils.wrapSimpleTooltipText(lines, font, TooltipConstants.TOOLTIP_MAX_WIDTH);
            TooltipLayout layout = layoutManager.calculateSimpleLayout(wrappedLines, event);

            GlStateManager.pushMatrix();
            try {
                GLStateHelper.setupGLState();
                tooltipRenderer.drawSimpleTooltipBackground(layout, TooltipColorHelper.getTooltipColors());
                tooltipRenderer.drawSimpleTooltipText(wrappedLines, layout, font);
            } finally {
                GLStateHelper.restoreGLState();
                GlStateManager.popMatrix();
            }
        } catch (Throwable t) {
            LOGGER.error("QuantumHue fallback tooltip rendering also failed", t);
        }
    }

    private void postTooltipBackground(RenderTooltipEvent.Pre event, TooltipLayout layout) {
        MinecraftForge.EVENT_BUS.post(new RenderTooltipEvent.PostBackground(
                event.getStack(), event.getLines(),
                layout.x + TooltipConstants.TEXT_PADDING,
                layout.y + TooltipConstants.TEXT_PADDING,
                event.getFontRenderer(),
                Math.max(0, layout.width - TooltipConstants.TEXT_PADDING * 2),
                Math.max(0, layout.height - TooltipConstants.TEXT_PADDING * 2)));
    }

    private void postTooltipText(RenderTooltipEvent.Pre event, TooltipLayout layout) {
        RenderTooltipEvent.PostText postEvent = new RenderTooltipEvent.PostText(
                event.getStack(), event.getLines(),
                layout.x + TooltipConstants.TEXT_PADDING,
                layout.y + TooltipConstants.TEXT_PADDING,
                event.getFontRenderer(),
                Math.max(0, layout.width - TooltipConstants.TEXT_PADDING * 2),
                Math.max(0, layout.height - TooltipConstants.TEXT_PADDING * 2));
        // Guard the exact PostText instance so ScalingGUIs skips its unmatched popMatrix().
        TooltipEventDispatchGuard.dispatch(postEvent, () -> MinecraftForge.EVENT_BUS.post(postEvent));
    }
}
