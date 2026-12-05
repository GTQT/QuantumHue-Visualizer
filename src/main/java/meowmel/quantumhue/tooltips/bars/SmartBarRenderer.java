package meowmel.quantumhue.tooltips.bars;

import meowmel.quantumhue.QuantumHueConfig;
import meowmel.quantumhue.tooltips.TooltipColors;
import meowmel.quantumhue.tooltips.TooltipConstants;
import meowmel.quantumhue.tooltips.TooltipLayout;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

import java.util.List;

/**
 * 数值条的几何计算与绘制。
 *
 * <p>布局管理器、分页器和绘制入口都从这里取同一份高度/宽度，避免「算高的人」
 * 与「画条的人」各用一套常量导致面板高度和内容对不上。</p>
 */
public final class SmartBarRenderer {

    private static final int DEFAULT_BAR_HEIGHT = 8;
    private static final int DEFAULT_BAR_SPACING = 4;
    private static final int MIN_BAR_HEIGHT = 8;
    private static final int MAX_BAR_HEIGHT = 16;
    private static final int MAX_BAR_SPACING = 8;

    private static final int BAR_BACKGROUND = 0xE0181818;
    private static final int LABEL_COLOR = 0xFFD6D6D6;
    private static final int VALUE_COLOR = 0xFFFFFFFF;
    /** 条内左右留白，也用于计算最小可读宽度。 */
    private static final int INNER_PADDING = 4;
    private static final int LABEL_VALUE_GAP = 8;

    private SmartBarRenderer() {
    }

    /** 单条高度（像素），配置越界时夹到可读范围内。 */
    public static int barHeight() {
        QuantumHueConfig.TooltipSmartBars cfg = QuantumHueConfig.tooltip_smart_bars;
        int height = cfg == null ? DEFAULT_BAR_HEIGHT : cfg.barHeight;
        return Math.max(MIN_BAR_HEIGHT, Math.min(MAX_BAR_HEIGHT, height));
    }

    /** 条与条、最后一条与正文之间的间距。 */
    public static int barSpacing() {
        QuantumHueConfig.TooltipSmartBars cfg = QuantumHueConfig.tooltip_smart_bars;
        int spacing = cfg == null ? DEFAULT_BAR_SPACING : cfg.barSpacing;
        return Math.max(0, Math.min(MAX_BAR_SPACING, spacing));
    }

    /** 若干条数值条占用的总高度；0 条时为 0。 */
    public static int totalHeight(int barCount) {
        if (barCount <= 0) return 0;
        return barCount * (barHeight() + barSpacing());
    }

    /**
     * 让数值条完整显示所需的最小正文宽度（不含面板内边距）。
     * 布局管理器把它和文本行宽取最大值，避免摘掉原行后面板变窄、条内文字溢出。
     */
    public static int minContentWidth(List<SmartBar> bars, FontRenderer font) {
        if (bars == null || bars.isEmpty()) return 0;

        QuantumHueConfig.TooltipSmartBars cfg = QuantumHueConfig.tooltip_smart_bars;
        boolean showLabel = cfg == null || cfg.showLabel;
        boolean showValues = cfg == null || cfg.showValues;

        int maxWidth = 0;
        for (SmartBar bar : bars) {
            // 标签为空时只显示数值，不预留标签位（当前检测器要求标签，保留为空值兜底）
            boolean hasLabel = showLabel && !bar.label.isEmpty();
            int width = INNER_PADDING * 2;
            if (hasLabel) width += font.getStringWidth(bar.label);
            if (showValues) {
                if (hasLabel) width += LABEL_VALUE_GAP;
                width += font.getStringWidth(bar.displayValue());
            }
            if (width > maxWidth) maxWidth = width;
        }
        return maxWidth;
    }

    /**
     * 从 {@code startY} 开始自上而下画完所有数值条。
     * 调用方负责用 {@link #totalHeight(int)} 推进正文的起始 Y。
     */
    public static void render(List<SmartBar> bars, TooltipLayout layout, int startY,
                              FontRenderer font, TooltipColors colors) {
        if (bars == null || bars.isEmpty()) return;

        QuantumHueConfig.TooltipSmartBars cfg = QuantumHueConfig.tooltip_smart_bars;
        boolean showLabel = cfg == null || cfg.showLabel;
        boolean showValues = cfg == null || cfg.showValues;

        int height = barHeight();
        int step = height + barSpacing();
        int x = layout.x + TooltipConstants.TEXT_PADDING;
        int width = Math.max(INNER_PADDING * 2 + 4, layout.width - TooltipConstants.TEXT_PADDING * 2);

        int y = startY;
        for (SmartBar bar : bars) {
            drawBar(bar, x, y, width, height, font, colors, showLabel, showValues);
            y += step;
        }
    }

    private static void drawBar(SmartBar bar, int x, int y, int width, int height,
                                FontRenderer font, TooltipColors colors,
                                boolean showLabel, boolean showValues) {
        int accent = colors == null ? 0xFFFFFFFF : colors.accent;
        int fillColor = bar.color != 0 ? bar.color : (accent | 0xFF000000);
        int borderColor = TooltipColors.withAlpha(accent, 0xC0);

        // 1px 边框 + 深色底槽，和面板的描边/底色保持同一套语言
        Gui.drawRect(x - 1, y - 1, x + width + 1, y + height + 1, borderColor);
        Gui.drawRect(x, y, x + width, y + height, BAR_BACKGROUND);

        // 填充：顶部提亮、底部压暗，做出很轻的厚度感
        int filled = Math.round(width * bar.ratio());
        if (filled > 0) {
            Gui.drawRect(x, y, x + filled, y + height, fillColor);
            Gui.drawRect(x, y, x + filled, y + 1, TooltipColors.mix(fillColor, 0xFFFFFFFF, 0.30F));
            Gui.drawRect(x, y + height - 1, x + filled, y + height,
                    TooltipColors.mix(fillColor, 0xFF000000, 0.28F));
        }

        // 原版字体可见高度为 8px；条高默认也是 8，文本正好居中
        int textY = y + (height - 8) / 2;
        int rightEdge = x + width - INNER_PADDING;
        // 标签为空时数值居中，像 AppleSkin 的数值条
        boolean hasLabel = showLabel && !bar.label.isEmpty();

        int valueWidth = 0;
        String value = bar.displayValue();
        if (showValues) {
            valueWidth = font.getStringWidth(value);
            int maxValueWidth = width - INNER_PADDING * 2;
            if (valueWidth > maxValueWidth) {
                value = fit(font, value, maxValueWidth);
                valueWidth = font.getStringWidth(value);
            }
            int valueX = hasLabel
                    ? rightEdge - valueWidth
                    : x + (width - valueWidth) / 2;
            valueX = Math.max(x + INNER_PADDING, valueX);
            font.drawStringWithShadow(value, valueX, textY, VALUE_COLOR);
        }

        if (hasLabel) {
            int labelRight = showValues ? rightEdge - valueWidth - LABEL_VALUE_GAP : rightEdge;
            int maxLabelWidth = labelRight - (x + INNER_PADDING);
            if (maxLabelWidth > 0) {
                font.drawStringWithShadow(fit(font, bar.label, maxLabelWidth),
                        x + INNER_PADDING, textY, LABEL_COLOR);
            }
        }
    }

    /** 超宽时截断并补省略号；返回的文本一定不超过 {@code maxWidth}。 */
    private static String fit(FontRenderer font, String text, int maxWidth) {
        if (maxWidth <= 0 || text.isEmpty()) return "";
        if (font.getStringWidth(text) <= maxWidth) return text;

        String ellipsis = "...";
        int ellipsisWidth = font.getStringWidth(ellipsis);
        if (maxWidth <= ellipsisWidth) return "";
        return font.trimStringToWidth(text, maxWidth - ellipsisWidth) + ellipsis;
    }
}
