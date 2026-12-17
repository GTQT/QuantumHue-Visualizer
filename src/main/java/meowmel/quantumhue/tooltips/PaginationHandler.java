package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.tooltips.bars.SmartBarRenderer;
import meowmel.quantumhue.tooltips.text.TooltipTextLine;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;

/**
 * 按屏幕可用高度把正文切成若干页，并把 Ctrl+C / Ctrl+Z 的按键边沿转成页码变化。
 */
@SideOnly(Side.CLIENT)
public class PaginationHandler {

    /**
     * 计算分页信息；内容放得下时视为单页。
     *
     * @param content      解析后的 tooltip 内容，结果写回其分页字段
     * @param screenHeight 当前 GUI 逻辑高度
     * @param keyState     翻页按键的跨帧状态
     */
    public void calculatePagination(TooltipContent content, int screenHeight, KeyState keyState) {
        boolean ctrlDown = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
        boolean cDown = Keyboard.isKeyDown(Keyboard.KEY_C);
        boolean zDown = Keyboard.isKeyDown(Keyboard.KEY_Z);
        calculatePagination(content, screenHeight, keyState, ctrlDown, cDown, zDown, System.currentTimeMillis());
    }

    void calculatePagination(TooltipContent content, int screenHeight, KeyState keyState,
                             boolean ctrlDown, boolean cDown, boolean zDown, long currentTime) {
        List<TooltipTextLine> sourceLines = content.activeLines();

        int fixedLineCount = 2;
        if (content.modName != null) fixedLineCount++;
        int fixedHeight = fixedLineCount * TooltipConstants.LINE_HEIGHT + TooltipConstants.TEXT_PADDING * 2;
        fixedHeight += 15;
        // 数值条固定在正文第一条，不参与翻页，但必须从可用高度里扣掉；
        // Shift 文本模式下没有数值条，这部分高度要还回正文。
        if (content.isSmartBarsActive()) {
            fixedHeight += SmartBarRenderer.totalHeight(content.smartBars.size());
        }

        int maxHeight = (int) (screenHeight * TooltipConstants.MAX_SCREEN_HEIGHT_RATIO);
        int availableHeight = maxHeight - fixedHeight;

        if (availableHeight < TooltipConstants.LINE_HEIGHT || sourceLines.isEmpty()) {
            resetPagination(content);
            return;
        }

        int maxLinesPerPage = Math.max(1, availableHeight / TooltipConstants.LINE_HEIGHT);
        content.maxLinesPerPage = maxLinesPerPage;

        if (sourceLines.size() <= maxLinesPerPage) {
            resetPagination(content);
            return;
        }

        setupPagination(content, maxLinesPerPage, keyState, sourceLines, ctrlDown, cDown, zDown, currentTime);
    }

    private void resetPagination(TooltipContent content) {
        content.currentPageLines = new ArrayList<>(content.activeLines());
        content.totalPages = 1;
        content.needsPagination = false;
        content.currentPage = 0;
    }

    private void setupPagination(TooltipContent content, int maxLinesPerPage, KeyState keyState,
                                 List<TooltipTextLine> sourceLines,
                                 boolean ctrlDown, boolean cDown, boolean zDown, long currentTime) {
        content.needsPagination = true;
        content.totalPages = (int) Math.ceil((double) sourceLines.size() / maxLinesPerPage);
        // 页码挂在 content 上，内容行数收缩时将越界页码钳回有效范围
        content.currentPage = Math.max(0, Math.min(content.currentPage, content.totalPages - 1));

        boolean cPressedThisFrame = cDown && !keyState.wasCPressed;
        boolean zPressedThisFrame = zDown && !keyState.wasZPressed;

        keyState.wasCtrlPressed = ctrlDown;
        keyState.wasCPressed = cDown;
        keyState.wasZPressed = zDown;

        boolean canSwitch = (currentTime - keyState.lastSwitchTime) > KeyState.MIN_SWITCH_INTERVAL;

        if (ctrlDown && canSwitch) {
            if (cPressedThisFrame && !zDown) {
                content.currentPage = Math.min(content.currentPage + 1, content.totalPages - 1);
                keyState.lastSwitchTime = currentTime;
            } else if (zPressedThisFrame && !cDown) {
                content.currentPage = Math.max(content.currentPage - 1, 0);
                keyState.lastSwitchTime = currentTime;
            }
        }

        int startLine = content.currentPage * maxLinesPerPage;
        int endLine = Math.min(startLine + maxLinesPerPage, sourceLines.size());
        content.currentPageLines = sourceLines.subList(startLine, endLine);
    }
}
