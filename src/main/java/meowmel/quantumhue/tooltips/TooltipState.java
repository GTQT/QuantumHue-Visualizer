package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.api.utils.Easing;
import meowmel.quantumhue.tooltips.text.TooltipTextLine;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

public class TooltipState {

    public interface VisualMetadataProvider {
        TooltipColors resolveColors(ItemStack stack);

        Object resolveAspects(ItemStack stack);

        Object resolveFoodInfo(ItemStack stack);
    }

    public final String sessionId;
    public final TooltipSessionKey sessionKey;
    public final KeyState keyState = new KeyState();

    TooltipColors colors;
    Object aspects;
    Object foodInfo;

    private long visualMetadataFingerprint;
    private boolean visualMetadataInitialized;

    private List<String> cachedSourceLines;
    private Object cachedFontIdentity;
    private int cachedMaxWidth;
    private boolean cachedUnicodeFlag;
    private TooltipContent content;

    private final long openTimeMs = System.currentTimeMillis();
    private int lastSeenPage = -1;
    private long pageFlipStartMs = -1L;
    private int pageFlipDir = 1;

    public TooltipState(String sessionId, TooltipSessionKey sessionKey) {
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId");
        this.sessionKey = Objects.requireNonNull(sessionKey, "sessionKey");
    }

    public TooltipColors getColors() {
        return colors;
    }

    public Object getAspects() {
        return aspects;
    }

    public Object getFoodInfo() {
        return foodInfo;
    }

    public float elapsedSeconds() {
        return (System.currentTimeMillis() - openTimeMs) / 1000.0F;
    }

    /** 每帧在算完分页后调用：页码变了就记下方向与时刻。 */
    public void notePage(int page) {
        if (lastSeenPage >= 0 && page != lastSeenPage) {
            pageFlipDir = page > lastSeenPage ? 1 : -1;
            pageFlipStartMs = System.currentTimeMillis();
        }
        lastSeenPage = page;
    }

    /** 翻页过渡进度：1 表示已经落定。 */
    private float pageFlipPhase() {
        if (pageFlipStartMs < 0L) return 1.0F;
        float t = (System.currentTimeMillis() - pageFlipStartMs) / 150.0F;
        if (t >= 1.0F) return 1.0F;
        return Easing.outCubic(Math.max(0.0F, t));
    }

    /** 正文垂直偏移：新一页从下方/上方滑入。 */
    public float pageFlipOffsetY() {
        float phase = pageFlipPhase();
        if (phase >= 1.0F) return 0.0F;
        return pageFlipDir * 6.0F * (1.0F - phase);
    }

    /** 页码胶囊的缩放系数：翻页瞬间轻微放大再回弹。 */
    public float pageFlipPulse() {
        float phase = pageFlipPhase();
        if (phase >= 1.0F) return 1.0F;
        return 1.0F + 0.18F * (1.0F - phase);
    }

    public TooltipContent resolveContent(List<String> lines, ItemStack stack,
                                         TooltipContentExtractor extractor, FontRenderer font) {
        boolean unicodeFlag = font != null && font.getUnicodeFlag();
        BiFunction<String, Integer, List<String>> splitter = font != null
                ? font::listFormattedStringToWidth
                : (text, maxWidth) -> Collections.singletonList(text);
        return resolveContent(lines, stack, extractor, font,
                TooltipConstants.TOOLTIP_MAX_WIDTH, unicodeFlag, splitter);
    }

    TooltipContent resolveContent(List<String> lines, ItemStack stack,
                                  TooltipContentExtractor extractor,
                                  Object fontIdentity, int maxWidth, boolean unicodeFlag,
                                  BiFunction<String, Integer, List<String>> lineSplitter) {
        List<String> safeLines = lines == null ? Collections.emptyList() : lines;
        boolean cacheHit = content != null
                && cachedFontIdentity == fontIdentity
                && cachedMaxWidth == maxWidth
                && cachedUnicodeFlag == unicodeFlag
                && cachedSourceLines != null
                && cachedSourceLines.equals(safeLines);
        if (!cacheHit) {
            int keepPage = content == null ? 0 : Math.max(0, content.currentPage);
            int prevMaxLinesPerPage = content == null ? 0 : content.maxLinesPerPage;
            boolean prevSmartBarsActive = content == null || content.isSmartBarsActive();

            TooltipContent raw = extractor.extractTooltipContent(safeLines, stack);
            List<TooltipTextLine> wrapped = TooltipUtils.wrapTooltipText(
                    raw.remainingLines, maxWidth, lineSplitter);
            List<TooltipTextLine> wrappedPlain = TooltipUtils.wrapTooltipText(
                    raw.plainLines, maxWidth, lineSplitter);
            TooltipContent next = new TooltipContent(
                    raw.itemName, raw.modName, wrapped, wrappedPlain, raw.smartBars);
            next.setSmartBarsActive(prevSmartBarsActive);
            // 打字机时钟绑定在 sessionId + currentPage，动态文本变化不会重启打字机。
            next.cacheKey = sessionId;
            clampPreservedPage(next, keepPage, prevMaxLinesPerPage);

            content = next;
            cachedSourceLines = new ArrayList<>(safeLines);
            cachedFontIdentity = fontIdentity;
            cachedMaxWidth = maxWidth;
            cachedUnicodeFlag = unicodeFlag;
        }
        return content;
    }

    private static void clampPreservedPage(TooltipContent next, int keepPage, int prevMaxLinesPerPage) {
        int lineCount = next.activeLines().size();
        if (lineCount <= 0) {
            next.currentPage = 0;
            next.totalPages = 1;
            next.maxLinesPerPage = prevMaxLinesPerPage;
            next.needsPagination = false;
            return;
        }
        if (prevMaxLinesPerPage > 0) {
            int pages = Math.max(1, (int) Math.ceil((double) lineCount / prevMaxLinesPerPage));
            next.maxLinesPerPage = prevMaxLinesPerPage;
            next.totalPages = pages;
            next.needsPagination = pages > 1;
            next.currentPage = Math.max(0, Math.min(keepPage, pages - 1));
        } else {
            next.currentPage = Math.max(0, Math.min(keepPage, lineCount - 1));
        }
    }

    public boolean refreshVisualMetadata(ItemStack stack, VisualMetadataProvider provider) {
        long fingerprint = TooltipVisualFingerprint.of(stack);
        if (visualMetadataInitialized && fingerprint == visualMetadataFingerprint) {
            return false;
        }
        this.colors = provider.resolveColors(stack);
        this.aspects = provider.resolveAspects(stack);
        this.foodInfo = provider.resolveFoodInfo(stack);
        this.visualMetadataFingerprint = fingerprint;
        this.visualMetadataInitialized = true;
        return true;
    }

    public void applyVisualMetadata(TooltipContent target, boolean showAspects, boolean showFoodInfo) {
        if (target == null) {
            return;
        }
        if (this.aspects != null) {
            target.aspects = this.aspects;
            target.showAspects = showAspects;
        } else {
            target.aspects = null;
            target.showAspects = false;
        }
        if (this.foodInfo != null) {
            target.foodInfo = this.foodInfo;
            target.showFoodInfo = showFoodInfo;
        } else {
            target.foodInfo = null;
            target.showFoodInfo = false;
        }
    }
}
