package meowmel.quantumhue.page;

import meowmel.quantumhue.checkin.CheckinConfig;
import meowmel.quantumhue.checkin.CheckinPresets;
import meowmel.quantumhue.checkin.client.CheckinClientStore;
import meowmel.quantumhue.network.PacketHandler;
import meowmel.quantumhue.network.packet.MessageCheckinAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * “签到”页签。
 *
 * <p>上半部分是当月日历：点击“今天”签到，已签到的日期打勾；周六、周日用暖色标出。下半部分是
 * 每月累计奖励，每档一个领取按钮。奖励内容来自整合包通过 {@code QuantumHuePageApi} 注册的配置
 * （{@link CheckinPresets}），这里只负责画图和发请求——是否可签、能领多少全部由服务端判定。
 * 没有注册任何奖励时显示“奖励尚未配置”。
 *
 * <p>当天日历格与累计卡按钮在等待服务端回复时会短暂锁定，避免连点重复发包；数据没到时显示
 * “正在读取”，并每 4 秒自动重试一次。
 */
@SideOnly(Side.CLIENT)
public final class CheckinPanel {

    private static final int PAD = 6;
    private static final int CELL_GAP = 2;
    private static final int CARD_GAP = 4;
    private static final int CARD_H = 64;
    private static final int FOOTER_H = 14;
    private static final long ACTION_TIMEOUT_MS = 5000L;
    private static final long RETRY_INTERVAL_MS = 4000L;

    private static final int WEEKEND_TEXT = 0xFFFFC46B;
    private static final int CHECK_GREEN = 0xFF57D98A;

    private final GuiAnnouncement host;

    private int scroll;
    private int maxScroll;
    private int hoverDay = -1;
    private int hoverMilestone = -1;

    private long lastRequestAt;
    private boolean actionPending;
    private long actionSentAt;
    private int actionRevision;

    CheckinPanel(GuiAnnouncement host) {
        this.host = host;
    }

    // ================================================================ 生命周期

    void open() {
        scroll = 0;
        hoverDay = -1;
        hoverMilestone = -1;
        actionPending = false;
        requestStatus();
    }

    private void requestStatus() {
        lastRequestAt = System.currentTimeMillis();
        PacketHandler.sendToServer(MessageCheckinAction.status());
    }

    private void startAction(boolean checkIn, int days) {
        if (actionPending) {
            return;
        }
        actionPending = true;
        actionSentAt = System.currentTimeMillis();
        actionRevision = CheckinClientStore.revision();
        PacketHandler.sendToServer(checkIn
                ? MessageCheckinAction.checkIn()
                : MessageCheckinAction.claim(days));
    }

    // ================================================================ 绘制

    void draw(int mouseX, int mouseY) {
        hoverDay = -1;
        hoverMilestone = -1;
        settlePending();

        if (!CheckinClientStore.hasData()) {
            drawLoading(mouseX, mouseY);
            maybeRetry();
            return;
        }
        if (!CheckinClientStore.isEnabled()) {
            String text = "§c签到当前未启用";
            host.text(text, centeredX(text), host.contentY + 24, PageTheme.TEXT_DIM);
            return;
        }
        if (!CheckinPresets.configured()) {
            drawUnconfigured();
            return;
        }

        Layout layout = layout();
        int bodyHeight = host.contentHeight - FOOTER_H;
        maxScroll = Math.max(0, layout.totalHeight - bodyHeight);
        scroll = clampInt(0, maxScroll, scroll);
        // 绘制用滚动后的坐标；click() 用同一份未滚动布局 + 鼠标 y + scroll 做命中
        layout.gridY -= scroll;
        layout.milestoneY -= scroll;

        host.beginClip(host.contentX, host.contentY, host.contentWidth, bodyHeight);
        drawMonthTitle(host.contentY + PAD - scroll);
        drawCalendar(layout, mouseX, mouseY);
        drawMilestones(layout, mouseX, mouseY);
        host.endClip();

        if (maxScroll > 0) {
            host.drawScrollbar(host.contentX + host.contentWidth + 2, host.contentY,
                    PageTheme.SCROLL_W, bodyHeight, scroll, maxScroll, false, mouseX, mouseY);
        }

        drawFooter();
        drawTooltip(mouseX, mouseY);
    }

    private void drawLoading(int mouseX, int mouseY) {
        String first = "§7正在读取签到数据…";
        int y = host.contentY + host.contentHeight / 2 - 12;
        host.text(first, centeredX(first), y, PageTheme.TEXT_DIM);
        if (System.currentTimeMillis() - lastRequestAt > 5000L) {
            String second = "§c服务器没有响应，点击这里重试";
            host.text(second, centeredX(second), y + 14, PageTheme.TEXT_FAINT);
        }
    }

    /** 整合包还没有注册任何签到奖励时的空状态。 */
    private void drawUnconfigured() {
        String first = "§7签到奖励尚未配置";
        int y = host.contentY + host.contentHeight / 2 - 14;
        host.text(first, centeredX(first), y, PageTheme.TEXT_DIM);
        String hint = "§8由整合包通过 QuantumHuePageApi 注册每日与累计奖励";
        hint = host.font().trimStringToWidth(hint, host.contentWidth - 16);
        host.text(hint, centeredX(hint), y + 14, PageTheme.TEXT_FAINT);
    }

    private void maybeRetry() {
        if (System.currentTimeMillis() - lastRequestAt >= RETRY_INTERVAL_MS) {
            requestStatus();
        }
    }

    private void drawMonthTitle(int y) {
        String title = String.format("§l%d 年 %d 月", CheckinClientStore.year(), CheckinClientStore.month());
        host.text(title, host.contentX + PAD, y, PageTheme.TITLE);
        String count = "本月已签到 §a" + CheckinClientStore.monthlyCount() + " §7天";
        host.text(count, host.contentX + host.contentWidth - PAD - width(count), y + 1, PageTheme.TEXT_DIM);
    }

    private void drawCalendar(Layout layout, int mouseX, int mouseY) {
        int weekdayY = layout.gridY - 12;
        for (int col = 0; col < 7; col++) {
            String label = weekdayLabel(col + 1);
            int color = col >= 5 ? WEEKEND_TEXT : PageTheme.TEXT_FAINT;
            host.text(label, layout.gridX + col * (layout.cell + CELL_GAP)
                    + (layout.cell - host.font().getStringWidth(label)) / 2, weekdayY, color);
        }

        int year = CheckinClientStore.year();
        int month = CheckinClientStore.month();
        int offset = LocalDate.of(year, month, 1).getDayOfWeek().getValue() - 1;
        int days = YearMonth.of(year, month).lengthOfMonth();

        for (int day = 1; day <= days; day++) {
            int slot = offset + day - 1;
            int x = layout.gridX + (slot % 7) * (layout.cell + CELL_GAP);
            int y = layout.gridY + (slot / 7) * (layout.cell + CELL_GAP);
            boolean weekend = (slot % 7) >= 5;
            boolean today = day == CheckinClientStore.dayOfMonth();
            boolean checked = CheckinClientStore.checked(day);
            boolean hovered = inside(mouseX, mouseY, x, y, layout.cell, layout.cell);
            if (hovered) {
                hoverDay = day;
            }

            int background = weekend ? 0x22FFB74D : 0x2A0A1017;
            if (checked) {
                background = 0x3322AA55;
            }
            if (hovered && !today) {
                background = PageTheme.ITEM_HOVER;
            }
            host.fill(x, y, layout.cell, layout.cell, background);

            if (today) {
                host.fill(x, y, layout.cell, 1, PageTheme.ACCENT);
                host.fill(x, y + layout.cell - 1, layout.cell, 1, PageTheme.ACCENT);
                host.fill(x, y, 1, layout.cell, PageTheme.ACCENT);
                host.fill(x + layout.cell - 1, y, 1, layout.cell, PageTheme.ACCENT);
            }

            int numberColor = today ? PageTheme.TITLE : (weekend ? WEEKEND_TEXT : PageTheme.TEXT_DIM);
            host.text(Integer.toString(day), x + 2, y + 1, numberColor);

            if (checked) {
                int checkY = layout.cell >= 26 ? y + 2 : y + layout.cell - 9;
                drawCheck(x + layout.cell - 8, checkY);
            }

            // 格子够大时放第一个奖励物品的图标；太小时只靠 tooltip，避免盖住日期
            if (layout.cell >= 26) {
                CheckinConfig.Reward reward = CheckinPresets.rewardFor(LocalDate.of(year, month, day));
                if (reward != null && !reward.items.isEmpty()) {
                    ItemStack stack = reward.items.get(0).resolve();
                    if (!stack.isEmpty()) {
                        host.drawItem(stack, x + layout.cell - 17, y + layout.cell - 17);
                    }
                }
            }
        }
    }

    private void drawMilestones(Layout layout, int mouseX, int mouseY) {
        List<CheckinConfig.Milestone> milestones = CheckinPresets.milestones();
        if (milestones.isEmpty()) {
            return;
        }
        int headerY = layout.milestoneY - 13;
        host.text("每月累计奖励", host.contentX + PAD, headerY, PageTheme.TEXT);
        String progress = "§8本月累计 " + CheckinClientStore.monthlyCount() + " 天";
        host.text(progress, host.contentX + host.contentWidth - PAD - width(progress),
                headerY, PageTheme.TEXT_FAINT);

        for (int i = 0; i < milestones.size(); i++) {
            CheckinConfig.Milestone milestone = milestones.get(i);
            int col = i % layout.cardCols;
            int row = i / layout.cardCols;
            int x = host.contentX + PAD + col * (layout.cardW + CARD_GAP);
            int y = layout.milestoneY + row * (CARD_H + CARD_GAP);
            boolean claimed = CheckinClientStore.claimed(milestone.days);
            boolean ready = CheckinClientStore.monthlyCount() >= milestone.days && !claimed;
            boolean hovered = inside(mouseX, mouseY, x, y, layout.cardW, CARD_H);
            if (hovered) {
                hoverMilestone = i;
            }

            host.fill(x, y, layout.cardW, CARD_H, hovered ? PageTheme.ITEM_HOVER : PageTheme.ITEM_BG);
            int border = ready ? PageTheme.BTN_GOOD : (claimed ? 0x5522AA55 : 0x332F4A5A);
            host.fill(x, y, layout.cardW, 1, border);
            host.fill(x, y + CARD_H - 1, layout.cardW, 1, border);
            host.fill(x, y, 1, CARD_H, border);
            host.fill(x + layout.cardW - 1, y, 1, CARD_H, border);

            host.text("累计 " + milestone.days + " 天", x + 4, y + 4, PageTheme.TEXT);

            if (milestone.reward.money > 0L) {
                String money = milestone.reward.money + " " + CheckinPresets.currencyName();
                host.text(host.font().trimStringToWidth(money, layout.cardW - 8),
                        x + 4, y + 15, PageTheme.TEXT_DIM);
            }

            int iconX = x + 4;
            for (CheckinConfig.Item item : milestone.reward.items) {
                if (iconX + 16 > x + layout.cardW - 2) {
                    break;
                }
                ItemStack stack = item.resolve();
                if (!stack.isEmpty()) {
                    host.drawItem(stack, iconX, y + 27);
                    iconX += 18;
                }
            }

            drawMilestoneButton(x, y, layout.cardW, milestone, claimed, ready, mouseX, mouseY);
        }
    }

    private void drawMilestoneButton(int x, int y, int cardW, CheckinConfig.Milestone milestone,
                                     boolean claimed, boolean ready, int mouseX, int mouseY) {
        int buttonX = x + 4;
        int buttonY = y + CARD_H - 20;
        int buttonW = cardW - 8;
        int buttonH = 16;
        boolean hovered = inside(mouseX, mouseY, buttonX, buttonY, buttonW, buttonH);

        int background;
        int textColor;
        String label;
        if (claimed) {
            background = 0x40000000;
            textColor = PageTheme.TEXT_FAINT;
            label = "已领取";
        } else if (ready) {
            background = hovered ? PageTheme.BTN_GOOD_HOVER : PageTheme.BTN_GOOD;
            textColor = 0xFFEFFFFF;
            label = actionPending ? "处理中…" : "领取";
        } else {
            background = 0x40000000;
            textColor = PageTheme.TEXT_FAINT;
            label = "还差 " + Math.max(0, milestone.days - CheckinClientStore.monthlyCount()) + " 天";
        }
        host.fill(buttonX, buttonY, buttonW, buttonH, background);
        host.text(host.font().trimStringToWidth(label, buttonW - 4),
                buttonX + (buttonW - host.font().getStringWidth(label)) / 2,
                buttonY + 4, textColor);
    }

    private void drawFooter() {
        int y = host.contentY + host.contentHeight - FOOTER_H;
        host.fill(host.contentX, y, host.contentWidth, FOOTER_H, 0x900A1017);

        String footer;
        if (!CheckinClientStore.message().isEmpty()) {
            footer = CheckinClientStore.message();
        } else if (CheckinClientStore.checkedToday()) {
            footer = "§a今天已签到，明天记得再来";
        } else if (CheckinPresets.rewardFor(LocalDate.of(CheckinClientStore.year(),
                CheckinClientStore.month(), CheckinClientStore.dayOfMonth())) == null) {
            footer = "§7今天没有配置签到奖励";
        } else {
            footer = "§7点击今天的日期签到 §8· §7周末奖励更高";
        }
        host.text(host.font().trimStringToWidth(footer, host.contentWidth - 8),
                host.contentX + 4, y + 3, PageTheme.TEXT);
    }

    private void drawTooltip(int mouseX, int mouseY) {
        if (!CheckinClientStore.hasData()) {
            return;
        }
        if (hoverDay > 0) {
            host.tooltip(dayTooltip(hoverDay), mouseX, mouseY);
            return;
        }
        if (hoverMilestone >= 0) {
            host.tooltip(milestoneTooltip(hoverMilestone), mouseX, mouseY);
        }
    }

    // ================================================================ 输入

    boolean click(int mouseX, int mouseY, int button) {
        int bodyHeight = host.contentHeight - FOOTER_H;
        if (button != 0 || !inside(mouseX, mouseY, host.contentX, host.contentY,
                host.contentWidth, bodyHeight)) {
            return false;
        }
        if (!CheckinClientStore.hasData()) {
            requestStatus();
            return true;
        }

        Layout layout = layout();
        int my = mouseY + scroll;

        int year = CheckinClientStore.year();
        int month = CheckinClientStore.month();
        int offset = LocalDate.of(year, month, 1).getDayOfWeek().getValue() - 1;
        int days = YearMonth.of(year, month).lengthOfMonth();
        for (int day = 1; day <= days; day++) {
            int slot = offset + day - 1;
            int x = layout.gridX + (slot % 7) * (layout.cell + CELL_GAP);
            int y = layout.gridY + (slot / 7) * (layout.cell + CELL_GAP);
            if (!inside(mouseX, my, x, y, layout.cell, layout.cell)) {
                continue;
            }
            if (day != CheckinClientStore.dayOfMonth()) {
                CheckinClientStore.note("§7只能签到今天的日期", false);
                return true;
            }
            if (CheckinClientStore.checkedToday()) {
                CheckinClientStore.note("§c今天已经签到过了，明天再来吧", false);
                return true;
            }
            if (CheckinPresets.rewardFor(LocalDate.of(CheckinClientStore.year(),
                    CheckinClientStore.month(), CheckinClientStore.dayOfMonth())) == null) {
                CheckinClientStore.note("§7今天没有配置签到奖励", false);
                return true;
            }
            startAction(true, 0);
            return true;
        }

        List<CheckinConfig.Milestone> milestones = CheckinPresets.milestones();
        for (int i = 0; i < milestones.size(); i++) {
            CheckinConfig.Milestone milestone = milestones.get(i);
            int col = i % layout.cardCols;
            int row = i / layout.cardCols;
            int x = host.contentX + PAD + col * (layout.cardW + CARD_GAP);
            int y = layout.milestoneY + row * (CARD_H + CARD_GAP);
            int buttonX = x + 4;
            int buttonY = y + CARD_H - 20;
            if (!inside(mouseX, my, buttonX, buttonY, layout.cardW - 8, 16)) {
                continue;
            }
            if (CheckinClientStore.claimed(milestone.days)) {
                CheckinClientStore.note("§7该累计奖励已经领取过", false);
                return true;
            }
            int missing = milestone.days - CheckinClientStore.monthlyCount();
            if (missing > 0) {
                CheckinClientStore.note("§c本月累计签到还差 " + missing + " 天", false);
                return true;
            }
            startAction(false, milestone.days);
            return true;
        }
        return false;
    }

    boolean wheel(int mouseX, int mouseY, int wheel) {
        int bodyHeight = host.contentHeight - FOOTER_H;
        if (!inside(mouseX, mouseY, host.contentX, host.contentY, host.contentWidth, bodyHeight)) {
            return false;
        }
        if (maxScroll > 0) {
            scroll = clampInt(0, maxScroll, scroll - Integer.signum(wheel) * 18);
        }
        return true;
    }

    // ================================================================ 布局

    private Layout layout() {
        Layout layout = new Layout();
        int year = CheckinClientStore.year();
        int month = CheckinClientStore.month();
        int offset = LocalDate.of(year, month, 1).getDayOfWeek().getValue() - 1;
        int days = YearMonth.of(year, month).lengthOfMonth();
        layout.rows = (offset + days + 6) / 7;

        int availableWidth = host.contentWidth - PAD * 2;
        int bodyHeight = host.contentHeight - FOOTER_H;
        int widthCell = (availableWidth - CELL_GAP * 6) / 7;
        int heightCell = (bodyHeight - 110) / layout.rows;
        layout.cell = clampInt(18, 34, Math.min(widthCell, Math.max(18, heightCell)));
        layout.gridW = layout.cell * 7 + CELL_GAP * 6;
        layout.gridX = host.contentX + (host.contentWidth - layout.gridW) / 2;
        layout.gridY = host.contentY + PAD + 20;
        layout.gridH = layout.rows * layout.cell + (layout.rows - 1) * CELL_GAP;

        layout.milestoneY = layout.gridY + layout.gridH + 22;
        layout.cardCols = host.contentWidth >= 400 ? 5 : (host.contentWidth >= 280 ? 3 : 2);
        int milestoneCount = CheckinPresets.milestones().size();
        layout.cardRows = (milestoneCount + layout.cardCols - 1) / layout.cardCols;
        layout.cardW = (availableWidth - (layout.cardCols - 1) * CARD_GAP) / layout.cardCols;
        layout.totalHeight = layout.milestoneY + layout.cardRows * CARD_H
                + Math.max(0, layout.cardRows - 1) * CARD_GAP - host.contentY;
        return layout;
    }

    private void settlePending() {
        if (!actionPending) {
            return;
        }
        // 服务端回复（任何状态更新）或超时后解锁按钮，避免“处理中”一直挂着
        if (CheckinClientStore.revision() != actionRevision
                || System.currentTimeMillis() - actionSentAt > ACTION_TIMEOUT_MS) {
            actionPending = false;
        }
    }

    private List<String> dayTooltip(int day) {
        List<String> lines = new ArrayList<>();
        int year = CheckinClientStore.year();
        int month = CheckinClientStore.month();
        LocalDate date = LocalDate.of(year, month, day);
        lines.add("§e" + month + " 月 " + day + " 日 §7" + CheckinPresets.weekdayLabel(date.getDayOfWeek().getValue()));
        if (day == CheckinClientStore.dayOfMonth()) {
            lines.add(CheckinClientStore.checked(day) ? "§a今天已签到" : "§a点击签到");
        } else {
            lines.add(CheckinClientStore.checked(day) ? "§7已签到" : "§8未签到");
        }
        if (CheckinPresets.isWeekend(date.getDayOfWeek().getValue())) {
            lines.add("§6周末奖励加成");
        }
        CheckinConfig.Reward reward = CheckinPresets.rewardFor(date);
        lines.add("§7奖励: " + (reward == null ? "§8未配置" : "§f" + reward.summary()));
        return lines;
    }

    private List<String> milestoneTooltip(int index) {
        CheckinConfig.Milestone milestone = CheckinPresets.milestones().get(index);
        List<String> lines = new ArrayList<>();
        lines.add("§e累计 " + milestone.days + " 天");
        lines.add("§7奖励: §f" + milestone.summary());
        if (CheckinClientStore.claimed(milestone.days)) {
            lines.add("§a本月已领取");
        } else if (CheckinClientStore.monthlyCount() >= milestone.days) {
            lines.add("§a可以领取");
        } else {
            lines.add("§8还差 " + (milestone.days - CheckinClientStore.monthlyCount()) + " 天");
        }
        return lines;
    }

    // ================================================================ 工具

    private int centeredX(String text) {
        return host.contentX + (host.contentWidth - width(text)) / 2;
    }

    /** 去掉颜色码后的像素宽度，用于右对齐。 */
    private int width(String text) {
        String plain = TextFormatting.getTextWithoutFormattingCodes(text);
        return host.font().getStringWidth(plain == null ? "" : plain);
    }

    private void drawCheck(int x, int y) {
        host.fill(x, y + 3, 1, 2, CHECK_GREEN);
        host.fill(x + 1, y + 4, 1, 2, CHECK_GREEN);
        host.fill(x + 2, y + 5, 1, 2, CHECK_GREEN);
        host.fill(x + 3, y + 4, 1, 2, CHECK_GREEN);
        host.fill(x + 4, y + 2, 1, 3, CHECK_GREEN);
        host.fill(x + 5, y, 1, 3, CHECK_GREEN);
    }

    private static String weekdayLabel(int dayOfWeek) {
        return CheckinPresets.weekdayLabel(dayOfWeek);
    }

    private static boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static int clampInt(int min, int max, int value) {
        return value < min ? min : (value > max ? max : value);
    }

    /** 一帧内的布局结果；draw 与 click 用同一套计算，保证命中区域与看到的格子一致。 */
    private static final class Layout {
        int rows;
        int cell;
        int gridX;
        int gridY;
        int gridW;
        int gridH;
        int milestoneY;
        int cardCols;
        int cardW;
        int cardRows;
        int totalHeight;
    }
}
