package meowmel.quantumhue.tooltips;

import net.minecraft.client.gui.FontRenderer;
import net.minecraftforge.client.event.RenderTooltipEvent;
import meowmel.quantumhue.tooltips.bars.SmartBarRenderer;
import meowmel.quantumhue.tooltips.text.TooltipTextLine;

import java.util.List;

public class TooltipLayoutManager {

    public TooltipLayout calculateLayout(TooltipContent content, RenderTooltipEvent.Pre event) {
        FontRenderer font = event.getFontRenderer();
        int screenWidth = event.getScreenWidth();
        int screenHeight = event.getScreenHeight();
        int mouseX = event.getX();
        int mouseY = event.getY();

        int leftWidth = calculateMaxWidthStyled(content.currentPageLines, font);
        // 数值条会从正文摘掉原行，宽度要用条内「标签 + 数值」兜底，否则面板会收窄到放不下条内文字；
        // Shift 文本模式下没有数值条，不需要这段兜底。
        if (content.isSmartBarsActive()) {
            leftWidth = Math.max(leftWidth, SmartBarRenderer.minContentWidth(content.smartBars, font));
        }
        leftWidth = Math.min(leftWidth, TooltipConstants.TOOLTIP_MAX_WIDTH);

        int rightWidth = calculateRightWidth(content, font);
        rightWidth += TooltipConstants.ICON_AREA_WIDTH;

        int textPadding = TooltipConstants.TEXT_PADDING;
        int borderPadding = TooltipConstants.BORDER_PADDING;
        int lineHeight = TooltipConstants.LINE_HEIGHT;

        int totalWidth = Math.max(leftWidth, rightWidth) + textPadding * 2;
        int totalHeight = calculateTotalHeight(content, lineHeight, textPadding);

        int x = calculateXPosition(mouseX, totalWidth, screenWidth, borderPadding);
        int y = calculateYPosition(mouseY, totalHeight, screenHeight, borderPadding);

        int separatorY = y + textPadding + (content.modName != null ? 2 : 1) * lineHeight;
        int iconX = x + textPadding;
        int iconY = y + textPadding;

        return new TooltipLayout(x, y, totalWidth, totalHeight, separatorY, iconX, iconY);
    }

    public TooltipLayout calculateSimpleLayout(List<String> wrappedLines, RenderTooltipEvent.Pre event) {
        FontRenderer font = event.getFontRenderer();
        int screenWidth = event.getScreenWidth();
        int screenHeight = event.getScreenHeight();
        int mouseX = event.getX();
        int mouseY = event.getY();

        int maxWidth = calculateMaxWidth(wrappedLines, font);
        int textPadding = TooltipConstants.TEXT_PADDING;
        int borderPadding = TooltipConstants.BORDER_PADDING;
        int lineHeight = TooltipConstants.LINE_HEIGHT;

        int totalWidth = maxWidth + textPadding * 2;
        int totalHeight = wrappedLines.size() * lineHeight + textPadding * 2;

        int x = adjustPosition(mouseX + TooltipConstants.MOUSE_OFFSET_X, totalWidth, screenWidth, borderPadding);
        int y = adjustPosition(mouseY + TooltipConstants.MOUSE_OFFSET_Y, totalHeight, screenHeight, borderPadding);

        return new TooltipLayout(x, y, totalWidth, totalHeight, 0, x + textPadding, y + textPadding);
    }

    private int calculateMaxWidthStyled(List<TooltipTextLine> lines, FontRenderer font) {
        int maxWidth = 0;
        for (TooltipTextLine line : lines) {
            int width = font.getStringWidth(line.text);
            if (width > maxWidth) maxWidth = width;
        }
        return maxWidth;
    }

    private int calculateMaxWidth(List<String> lines, FontRenderer font) {
        int maxWidth = 0;
        for (String line : lines) {
            int width = font.getStringWidth(line);
            if (width > maxWidth) maxWidth = width;
        }
        return maxWidth;
    }

    private int calculateRightWidth(TooltipContent content, FontRenderer font) {
        int rightWidth = font.getStringWidth(content.itemName);
        if (content.modName != null) {
            int modWidth = font.getStringWidth(content.modName);
            if (modWidth > rightWidth) rightWidth = modWidth;
        }
        return rightWidth;
    }

    private int calculateTotalHeight(TooltipContent content, int lineHeight, int textPadding) {
        int lineCount = 1;
        if (content.modName != null) lineCount++;
        lineCount++;
        lineCount += content.currentPageLines.size();
        if (content.needsPagination) lineCount++;
        if (content.showFoodInfo) lineCount += 2;

        int baseHeight = lineCount * lineHeight;
        int iconHeight = TooltipConstants.ICON_SIZE;
        int firstSectionHeight = (content.modName != null ? 2 : 1) * lineHeight;
        int heightAdjustment = Math.max(0, iconHeight - firstSectionHeight);
        int barsHeight = content.isSmartBarsActive()
                ? SmartBarRenderer.totalHeight(content.smartBars.size())
                : 0;

        return baseHeight + textPadding * 2 + heightAdjustment + barsHeight;
    }

    private int calculateXPosition(int mouseX, int totalWidth, int screenWidth, int borderPadding) {
        int spaceRight = screenWidth - mouseX;
        int spaceLeft = mouseX;
        int requiredSpace = totalWidth + TooltipConstants.MOUSE_OFFSET_X + borderPadding * 2;

        boolean preferRight = spaceRight >= requiredSpace || spaceLeft < requiredSpace;

        int x;
        if (preferRight) {
            x = mouseX + TooltipConstants.MOUSE_OFFSET_X;
            if (x + totalWidth + borderPadding > screenWidth) {
                x = screenWidth - totalWidth - borderPadding;
            }
        } else {
            x = mouseX - TooltipConstants.MOUSE_OFFSET_X - totalWidth;
            if (x < borderPadding) {
                x = borderPadding;
            }
        }
        return x;
    }

    private int calculateYPosition(int mouseY, int totalHeight, int screenHeight, int borderPadding) {
        int y = mouseY + TooltipConstants.MOUSE_OFFSET_Y;
        if (y + totalHeight + borderPadding > screenHeight) {
            y = mouseY - totalHeight - TooltipConstants.MOUSE_OFFSET_Y;
            if (y < borderPadding) {
                y = borderPadding;
            }
        }
        return y;
    }

    private int adjustPosition(int pos, int size, int screenLimit, int padding) {
        if (pos + size + padding > screenLimit) {
            pos = screenLimit - size - padding;
        }
        return Math.max(padding, pos);
    }
}