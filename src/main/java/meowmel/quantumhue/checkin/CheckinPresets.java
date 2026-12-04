package meowmel.quantumhue.checkin;

import meowmel.quantumhue.config.PageConfigs;

import java.time.LocalDate;
import java.util.List;

/**
 * 签到奖励配置的只读门面。
 *
 * <p>奖品不再写死在代码里：周一到周日与每月累计的内容都由整合包通过
 * {@code QuantumHuePageApi} 注册，这里只提供查表与格式化工具，供服务端发奖和客户端绘制共用。
 * 因此两侧看到的是同一份配置，网络包里仍然只传签到状态，不传奖励内容。
 */
public final class CheckinPresets {

    private static final String[] WEEKDAY_LABELS = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

    private CheckinPresets() {}

    /** 当前生效的签到配置；加载完成前是空配置。 */
    public static CheckinConfig config() {
        return PageConfigs.checkin();
    }

    public static boolean configured() {
        return config().configured();
    }

    public static String weekdayLabel(int dayOfWeek) {
        int index = dayOfWeek - 1;
        return index >= 0 && index < WEEKDAY_LABELS.length ? WEEKDAY_LABELS[index] : "未知";
    }

    /** 取某一天的轮替奖励；未注册时返回 {@code null}。 */
    public static CheckinConfig.Reward weekday(int dayOfWeek) {
        return config().weekday(dayOfWeek);
    }

    /** 按日期的星期几取每日奖励；未注册时返回 {@code null}。 */
    public static CheckinConfig.Reward rewardFor(LocalDate date) {
        return config().rewardFor(date);
    }

    /** 每月累计奖励，按门槛天数升序；未注册时为空表。 */
    public static List<CheckinConfig.Milestone> milestones() {
        return config().milestones;
    }

    /** 按门槛天数找累计奖励；未配置该档时返回 {@code null}。 */
    public static CheckinConfig.Milestone milestone(int days) {
        for (CheckinConfig.Milestone milestone : config().milestones) {
            if (milestone.days == days) {
                return milestone;
            }
        }
        return null;
    }

    public static boolean isWeekend(int dayOfWeek) {
        return dayOfWeek == 6 || dayOfWeek == 7;
    }

    /** 界面与提示里显示的货币名；未注册商店时回退到“货币”。 */
    public static String currencyName() {
        try {
            String name = PageConfigs.shop().currencyName;
            return name == null || name.trim().isEmpty() ? "货币" : name.trim();
        } catch (Throwable ignored) {
            return "货币";
        }
    }
}
