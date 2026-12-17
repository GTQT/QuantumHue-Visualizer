package meowmel.quantumhue.tooltips.compat;

import meowmel.quantumhue.QuantumHueConfig;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.LoaderState;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Applied Energistics 2 的 tooltip 格式兼容层。
 *
 * <p>AE2 的若干物品 tooltip 不是「标签: 当前值 / 最大值」：
 * <ul>
 *   <li>{@code Stored Energy: 1.5k/2.0k AE (75%)} —— 带千位缩写与百分比</li>
 *   <li>{@code 123 Bytes Used / 456} —— 标签夹在数值中间</li>
 *   <li>{@code 123 of 456 Types} / {@code 123 / 456 类型} —— 标签在末尾</li>
 * </ul>
 * 这里在显示前把它们整理成 QuantumHue 的严格格式。实现只依赖本地化键与文本，
 * 不引用任何 AE2 类，因此不会给本模组增加 AE2 编译/运行依赖；AE2 不在时整层跳过。</p>
 */
@SideOnly(Side.CLIENT)
public final class Ae2TooltipNormalizer {

    private static final boolean AE2_LOADED =
            Loader.instance().getLoaderState() != LoaderState.NOINIT
                    && !Loader.instance().getIndexedModList().isEmpty()
                    && Loader.isModLoaded("ae2");
    private static final String[] MAGNITUDES = { "k", "M", "G", "T", "P", "E" };

    /**
     * 能量行：标签 + 冒号 + 当前值 + 斜杠 + 最大值 + 可选单位 + 可选百分比。
     * 数值允许 AE 的 k/M/G/T/P/E 缩写。
     */
    private static final Pattern ENERGY_PATTERN = Pattern.compile(
            "^(.+?)\\s*[:：]\\s*([0-9][0-9,]*(?:\\.[0-9]+)?[kMGTPE]?)\\s*/\\s*([0-9][0-9,]*(?:\\.[0-9]+)?[kMGTPE]?)\\s*([A-Za-z]+)?\\s*(?:\\(\\s*[0-9.]+\\s*%\\s*\\))?\\s*$");

    /** 字节行：当前值 + 标签 + 斜杠 + 最大值。 */
    private static final Pattern BYTES_PATTERN = Pattern.compile(
            "^([0-9][0-9,]*)\\s+(.+?)\\s*/\\s*([0-9][0-9,]*)$");

    /** 类型行：当前值 + of（或 /）+ 最大值 + 标签。 */
    private static final Pattern TYPES_PATTERN = Pattern.compile(
            "^([0-9][0-9,]*)\\s+(?:of|/)\\s+([0-9][0-9,]*)\\s+(.+?)$");

    private Ae2TooltipNormalizer() {
    }

    /**
     * 尝试把一行 AE2 数值 tooltip 转成严格格式；不是 AE2 数值行时原样返回。
     */
    public static String normalize(String rawLine) {
        if (!isEnabled() || rawLine == null || rawLine.isEmpty()) {
            return rawLine;
        }

        String plain = TextFormatting.getTextWithoutFormattingCodes(rawLine);
        if (plain == null || plain.trim().isEmpty()) {
            return rawLine;
        }

        String line = plain.trim();
        String normalized = normalizeEnergy(line);
        if (normalized == null) normalized = normalizeBytes(line);
        if (normalized == null) normalized = normalizeTypes(line);
        return normalized == null ? rawLine : normalized;
    }

    private static boolean isEnabled() {
        if (!AE2_LOADED) return false;
        QuantumHueConfig.TooltipSmartBars cfg = QuantumHueConfig.tooltip_smart_bars;
        return cfg != null && cfg.enabled && cfg.ae2Compat;
    }

    private static String normalizeEnergy(String line) {
        Matcher matcher = ENERGY_PATTERN.matcher(line);
        if (!matcher.matches()) return null;

        String label = matcher.group(1).trim();
        if (!label.equals(localized("gui.ae2.StoredEnergy"))) return null;

        String value = expandNumber(matcher.group(2));
        String max = expandNumber(matcher.group(3));
        if (value == null || max == null) return null;

        String unit = matcher.group(4);
        return label + ": " + value + " / " + max
                + (unit == null || unit.isEmpty() ? "" : " " + unit);
    }

    private static String normalizeBytes(String line) {
        Matcher matcher = BYTES_PATTERN.matcher(line);
        if (!matcher.matches()) return null;

        String label = matcher.group(2).trim();
        // gui.ae2.BytesUsed 的模板是「%s Bytes Used」/「%s 字节已使用」，去掉占位符后就是标签
        String expectedLabel = localized("gui.ae2.BytesUsed", "\u0000").replace("\u0000", "").trim();
        if (!label.equals(expectedLabel)) return null;

        return label + ": " + matcher.group(1) + " / " + matcher.group(3);
    }

    private static String normalizeTypes(String line) {
        Matcher matcher = TYPES_PATTERN.matcher(line);
        if (!matcher.matches()) return null;

        String label = matcher.group(3).trim();
        if (!label.equals(localized("gui.ae2.Types"))) return null;

        return label + ": " + matcher.group(1) + " / " + matcher.group(2);
    }

    private static String localized(String key, Object... args) {
        String value = I18n.format(key, args);
        return value == null ? key : TextFormatting.getTextWithoutFormattingCodes(value).trim();
    }

    /** 把 AE 的 {@code 1.5k} / {@code 2M} 展开成普通数字，供严格检测器解析。 */
    private static String expandNumber(String raw) {
        if (raw == null || raw.isEmpty()) return null;

        String token = raw.replace(",", "");
        int magnitude = -1;
        for (int i = 0; i < MAGNITUDES.length; i++) {
            if (token.endsWith(MAGNITUDES[i])) {
                magnitude = i;
                token = token.substring(0, token.length() - 1);
                break;
            }
        }

        try {
            BigDecimal value = new BigDecimal(token);
            if (magnitude >= 0) {
                value = value.multiply(BigDecimal.valueOf(1000L).pow(magnitude + 1));
            }
            value = value.stripTrailingZeros();
            if (value.scale() < 0) value = value.setScale(0);
            return value.toPlainString();
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
