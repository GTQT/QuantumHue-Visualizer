package meowmel.quantumhue.tooltips.bars;

/**
 * 一行被识别出来的「标签: 当前值 / 最大值」数值条。
 *
 * <p>只保存渲染需要的字段：检测阶段把原始数字串原样保留，避免
 * {@code 1,024} 被格式化成 {@code 1024} 后和原文不一致。</p>
 */
public final class SmartBar {

    /** 冒号前的标签，例如「能量」「耐久」。 */
    public final String label;

    /** 原始当前值文本（保留千位分隔符）。 */
    public final String valueText;

    /** 原始最大值文本（保留千位分隔符）。 */
    public final String maxText;

    /** 斜杠后的单位，例如 {@code EU}、{@code mB/t}；没有单位时为空串。 */
    public final String unit;

    /** 参与进度计算的当前值。 */
    public final double value;

    /** 参与进度计算的最大值，检测阶段保证大于 0。 */
    public final double max;

    /**
     * 语义配色。0 表示「由面板强调色决定」，渲染时再取 {@code TooltipColors.accent}。
     * 之所以不在检测阶段解析面板色，是因为检测结果按物品内容缓存，而面板色按物品稀有度变化。
     */
    public final int color;

    public SmartBar(String label, String valueText, String maxText, String unit,
                    double value, double max, int color) {
        this.label = label;
        this.valueText = valueText;
        this.maxText = maxText;
        this.unit = unit == null ? "" : unit;
        this.value = value;
        this.max = max;
        this.color = color;
    }

    /** 进度比例，始终落在 [0, 1]；超过上限时画满。 */
    public float ratio() {
        if (max <= 0.0D) return 0.0F;
        double r = value / max;
        if (r <= 0.0D) return 0.0F;
        return (float) Math.min(1.0D, r);
    }

    /** 条内右侧显示的数值文本，例如 {@code 1,024 / 10,000 EU}。 */
    public String displayValue() {
        String text = valueText + " / " + maxText;
        return unit.isEmpty() ? text : text + " " + unit;
    }
}
