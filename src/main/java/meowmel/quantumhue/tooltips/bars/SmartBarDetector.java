package meowmel.quantumhue.tooltips.bars;

import meowmel.quantumhue.QuantumHueConfig;
import meowmel.quantumhue.tooltips.text.TooltipTextLine;
import net.minecraft.util.text.TextFormatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从 tooltip 正文里识别「标签: 当前值 / 最大值」行，并把这些行摘出来。
 *
 * <p>检测只依赖可见文本（先剥掉 {@code §} 格式码），因此颜色码写在标签、冒号或
 * 数字中间都不影响结果。识别成功的行会从正文中删除，改为在 tooltip 顶部渲染一条
 * 数值条；超出配置数量上限的行保持原样，避免一次性吞掉整页说明。</p>
 *
 * <p>匹配刻意收紧：必须有冒号、必须有斜杠、标签必须含字母（中英文均可）、
 * 最大值必须大于 0。这样 {@code 12:30 / 45}、{@code http://...} 这类行不会被误判。</p>
 */
public final class SmartBarDetector {

    /**
     * 标签（1~24 个可见字符）+ 冒号 + 当前值 + 斜杠 + 最大值 + 可选单位。
     * 只接受「XXX: 123 / 456」这种带标签的格式；数字允许千位分隔符、下划线与空格，
     * 单位不允许空格、数字与括号，附加说明（如「- HV级」）必须由上游模组整理成独立行。
     */
    private static final Pattern RATIO_PATTERN = Pattern.compile(
            "(?U)^\\s*([^:：]{1,24}?)\\s*[:：]\\s*(-?[0-9][0-9,，\\s._]*)\\s*[/／]\\s*(-?[0-9][0-9,，\\s._]*)\\s*([^\\s0-9()（）\\[\\]{}:：]{1,8})?\\s*$");

    private static final int MAX_LABEL_LENGTH = 24;

    /** 一次检测的结果：bar 列表 + 移除 bar 行之后剩余的正文行。 */
    public static final class Result {
        public final List<TooltipTextLine> lines;
        public final List<SmartBar> bars;
        /** 与输入行等长的标记，{@code true} 表示该行已被替换成数值条。 */
        public final boolean[] removed;

        Result(List<TooltipTextLine> lines, List<SmartBar> bars, boolean[] removed) {
            this.lines = lines;
            this.bars = bars;
            this.removed = removed;
        }
    }

    /**
     * 扫描正文行。未启用或上限为 0 时原样返回一份新的行列表，
     * 调用方可以安全替换原列表而不会影响缓存里的旧内容。
     */
    public Result detect(List<TooltipTextLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return new Result(new ArrayList<TooltipTextLine>(), new ArrayList<SmartBar>(), new boolean[0]);
        }

        QuantumHueConfig.TooltipSmartBars cfg = QuantumHueConfig.tooltip_smart_bars;
        int maxBars = cfg == null || !cfg.enabled ? 0 : Math.max(0, cfg.maxBars);

        List<TooltipTextLine> kept = new ArrayList<>(lines.size());
        List<SmartBar> bars = new ArrayList<>(Math.min(maxBars, 3));
        boolean[] removed = new boolean[lines.size()];

        for (int i = 0; i < lines.size(); i++) {
            TooltipTextLine line = lines.get(i);
            if (bars.size() >= maxBars) {
                kept.add(line);
                continue;
            }

            SmartBar bar = match(line.text, cfg);
            if (bar == null) {
                kept.add(line);
            } else {
                bars.add(bar);
                removed[i] = true;
            }
        }

        return new Result(kept, bars, removed);
    }

    /** 尝试把一行文本解析成数值条；不匹配时返回 null。 */
    private SmartBar match(String rawLine, QuantumHueConfig.TooltipSmartBars cfg) {
        if (rawLine == null || rawLine.isEmpty()) return null;

        String plain = TextFormatting.getTextWithoutFormattingCodes(rawLine);
        if (plain == null || plain.trim().isEmpty()) return null;

        Matcher matcher = RATIO_PATTERN.matcher(plain);
        if (!matcher.matches()) return null;

        String label = trimUnicodeSpace(matcher.group(1));
        if (!isValidLabel(label)) return null;

        Double value = parseNumber(matcher.group(2));
        Double max = parseNumber(matcher.group(3));
        if (value == null || max == null) return null;
        if (value < 0.0D || max <= 0.0D) return null;

        String valueText = cleanNumericText(matcher.group(2));
        String maxText = cleanNumericText(matcher.group(3));
        if (valueText.isEmpty() || maxText.isEmpty()) return null;

        String unit = matcher.group(4) == null ? "" : matcher.group(4).trim();
        int color = cfg == null || !cfg.semanticColors ? 0 : colorForLabel(label);

        return new SmartBar(label, valueText, maxText, unit, value, max, color);
    }

    /** 标签不能是纯数字，也不能超过长度上限。 */
    private static boolean isValidLabel(String label) {
        if (label.isEmpty() || label.length() > MAX_LABEL_LENGTH) return false;
        for (int i = 0; i < label.length(); i++) {
            if (Character.isLetter(label.charAt(i))) return true;
        }
        return false;
    }

    /** 去掉千位分隔符与空白后解析；尾部残缺（如 {@code 1.}）交给 Double 判定。 */
    private static Double parseNumber(String raw) {
        String cleaned = cleanNumericText(raw);
        if (cleaned.isEmpty() || "-".equals(cleaned) || ".".equals(cleaned) || "-.".equals(cleaned)) {
            return null;
        }
        try {
            double value = Double.parseDouble(cleaned);
            if (Double.isNaN(value) || Double.isInfinite(value)) return null;
            return value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String cleanNumericText(String raw) {
        if (raw == null) return "";
        return raw.replace(",", "")
                .replace("，", "")
                .replace("_", "")
                .replace(" ", "")
                .replace("\u00a0", "")
                .replace("\u202f", "")
                .replace("\u3000", "")
                .trim();
    }

    /** 去掉首尾的 Unicode 空白（全角空格不会被 String#trim 处理）。 */
    private static String trimUnicodeSpace(String raw) {
        if (raw == null) return "";
        int start = 0;
        int end = raw.length();
        while (start < end && Character.isWhitespace(raw.charAt(start))) start++;
        while (end > start && Character.isWhitespace(raw.charAt(end - 1))) end--;
        return raw.substring(start, end);
    }

    /**
     * 语义配色：按标签关键词选一个高辨识度的颜色；识别不到时返回 0，
     * 由面板强调色兜底，保证和稀有度配色不打架。
     */
    private static int colorForLabel(String label) {
        String key = label.toLowerCase(Locale.ROOT);

        // 能量类：GT 的 EU、FE、RF 与通用 energy/power/charge，AE 的「能源」
        if (containsAny(key, "能量", "能源", "电量", "电力", "焦耳", "energy", "power", "joule", "charge")
                || equalsAny(key, "eu", "eu/t", "fe", "fe/t", "rf", "rf/t")) {
            return 0xFF3FB6E8;
        }
        // 温度/热量：热学机器的「热量」「温度」
        if (containsAny(key, "温度", "热量", "热", "temperature", "heat", "temp")) {
            return 0xFFE8663C;
        }
        // 耐久：工具/盔甲的剩余耐久
        if (containsAny(key, "耐久", "durability", "durab")) {
            return 0xFF5FC85F;
        }
        // 生命：血量/生命值
        if (containsAny(key, "血量", "生命", "health") || equalsAny(key, "hp")) {
            return 0xFFD9564D;
        }
        // 流体/气体：储量、压力罐、蒸汽
        if (containsAny(key, "流体", "液体", "蒸汽", "fluid", "liquid", "steam")
                || equalsAny(key, "mb", "mb/t")) {
            return 0xFF3D7DDE;
        }
        // 燃料
        if (containsAny(key, "燃料", "fuel")) {
            return 0xFFE0A030;
        }
        // 氧气/空气
        if (containsAny(key, "氧气", "空气", "oxygen") || equalsAny(key, "air")) {
            return 0xFF7FD9F0;
        }
        // 进度/进度条
        if (containsAny(key, "进度", "progress")) {
            return 0xFF9C6ADE;
        }
        // 魔力/灵气
        if (containsAny(key, "魔力", "魔法", "灵气", "magic", "vis", "aura")) {
            return 0xFFB48CE8;
        }
        return 0;
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) return true;
        }
        return false;
    }

    private static boolean equalsAny(String text, String... candidates) {
        for (String candidate : candidates) {
            if (text.equals(candidate)) return true;
        }
        return false;
    }
}
