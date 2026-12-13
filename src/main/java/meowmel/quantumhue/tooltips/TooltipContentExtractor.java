package meowmel.quantumhue.tooltips;

import meowmel.quantumhue.tooltips.bars.SmartBarDetector;
import meowmel.quantumhue.tooltips.compat.Ae2TooltipNormalizer;
import meowmel.quantumhue.tooltips.text.TooltipTextLine;
import meowmel.quantumhue.tooltips.text.TooltipTextMarkup;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

import java.util.ArrayList;
import java.util.List;

public class TooltipContentExtractor {

    private final ModInfoHelper modInfoHelper = new ModInfoHelper();
    private final SmartBarDetector smartBarDetector = new SmartBarDetector();

    public TooltipContent extractTooltipContent(List<String> originalLines, ItemStack stack) {
        String itemName = originalLines.isEmpty() ? "" : originalLines.get(0);
        String detectedModName = modInfoHelper.getModName(stack);

        // 先解析正文，再识别数值条，最后才剔除模组名行。
        // 旧顺序里任何 §e（黄色）开头的行都会被当成模组名整行丢掉，而 GT 等模组的
        // 比值行经常是黄色；先摘条后过滤，黄色比值行才能正常变成 bar。
        List<TooltipTextLine> bodyLines = new ArrayList<>(Math.max(0, originalLines.size() - 1));
        List<TooltipTextLine> rawLines = new ArrayList<>(Math.max(0, originalLines.size() - 1));
        for (int i = 1; i < originalLines.size(); i++) {
            String raw = originalLines.get(i);
            TooltipTextLine parsed = TooltipTextMarkup.parse(raw);
            rawLines.add(parsed);

            // AE2 等无法改 lang 的模组：只把归一化副本交给检测器，正文/Shift 仍保留原始文本
            String normalized = Ae2TooltipNormalizer.normalize(raw);
            bodyLines.add(raw != null && raw.equals(normalized) ? parsed : TooltipTextMarkup.parse(normalized));
        }

        // 在换行之前做检测：原始行还没被拆成多段，「标签: 值 / 上限」不会断开。
        SmartBarDetector.Result barResult = smartBarDetector.detect(bodyLines);

        List<TooltipTextLine> remainingLines = new ArrayList<>(barResult.lines.size());
        List<TooltipTextLine> plainLines = new ArrayList<>(bodyLines.size());
        boolean modNameFound = false;

        for (int i = 0; i < bodyLines.size(); i++) {
            // 已成为数值条的行：默认不进入正文，但 Shift 回退纯文字时仍要原样显示
            if (barResult.removed[i]) {
                plainLines.add(rawLines.get(i));
                continue;
            }

            String line = originalLines.get(i + 1);
            String unformatted = TextFormatting.getTextWithoutFormattingCodes(line);

            if (line.startsWith(TextFormatting.YELLOW.toString()) ||
                    (detectedModName != null && detectedModName.equals(unformatted))) {
                modNameFound = true;
                continue;
            }
            remainingLines.add(rawLines.get(i));
            plainLines.add(rawLines.get(i));
        }

        String modName = modNameFound ? detectedModName : null;
        if (modName == null) modName = detectedModName;

        return new TooltipContent(itemName, modName, remainingLines, plainLines, barResult.bars);
    }
}
