package meowmel.quantumhue.checkin.client;

/**
 * 客户端持有的签到状态。
 *
 * <p>数据全部来自 {@code MessageCheckinView}；这里不判断日期、不计算奖励，只保留服务端发来的
 * 年月、已签到日期位与累计领取位。写入都发生在客户端主线程（网络包调度回主线程之后），因此读取无需加锁。
 */
public final class CheckinClientStore {

    /** 操作结果在界面上停留的时间。 */
    private static final long MESSAGE_LIFETIME_MS = 8000L;

    private static volatile boolean loaded;
    private static volatile boolean enabled = true;
    private static volatile boolean lastSuccess = true;
    private static volatile int year;
    private static volatile int month;
    private static volatile int dayOfMonth;
    private static volatile int weekday;
    private static volatile int checkedMask;
    private static volatile int monthlyCount;
    private static volatile int claimedMask;
    private static volatile String message = "";
    private static volatile long messageAt;
    private static volatile int revision;

    private CheckinClientStore() {}

    // ================================================================ 写入

    public static synchronized void apply(boolean enabled, boolean success, int year, int month,
                                          int dayOfMonth, int weekday, int checkedMask,
                                          int monthlyCount, int claimedMask, String message) {
        CheckinClientStore.loaded = true;
        CheckinClientStore.enabled = enabled;
        CheckinClientStore.year = year;
        CheckinClientStore.month = month;
        CheckinClientStore.dayOfMonth = dayOfMonth;
        CheckinClientStore.weekday = weekday;
        CheckinClientStore.checkedMask = checkedMask;
        CheckinClientStore.monthlyCount = monthlyCount;
        CheckinClientStore.claimedMask = claimedMask;
        CheckinClientStore.revision++;
        if (message != null && !message.isEmpty()) {
            note(message, success);
        }
    }

    /** 本地提示（例如“今天已经签到过了”），不需要等服务器往返。 */
    public static synchronized void note(String text, boolean success) {
        message = text == null ? "" : text;
        messageAt = System.currentTimeMillis();
        lastSuccess = success;
    }

    public static synchronized void clearMessage() {
        message = "";
    }

    // ================================================================ 读取

    /** 是否已经收到过服务端数据。 */
    public static boolean hasData() {
        return loaded;
    }

    /** 每次收到服务端状态都会自增；面板用它判断“操作已被回复”。 */
    public static int revision() {
        return revision;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static int year() {
        return year;
    }

    public static int month() {
        return month;
    }

    public static int dayOfMonth() {
        return dayOfMonth;
    }

    public static int weekday() {
        return weekday;
    }

    public static int checkedMask() {
        return checkedMask;
    }

    public static int monthlyCount() {
        return monthlyCount;
    }

    public static int claimedMask() {
        return claimedMask;
    }

    public static boolean checkedToday() {
        return checked(dayOfMonth);
    }

    public static boolean checked(int day) {
        return day >= 1 && day <= 31 && (checkedMask & (1 << (day - 1))) != 0;
    }

    /** 某档累计奖励（按门槛天数）本月是否已领取。 */
    public static boolean claimed(int days) {
        return days >= 1 && days <= 31 && (claimedMask & (1 << (days - 1))) != 0;
    }

    /** 当前有效的提示文字；超过停留时间后返回空串。 */
    public static String message() {
        return System.currentTimeMillis() - messageAt <= MESSAGE_LIFETIME_MS ? message : "";
    }

    public static boolean messageSuccess() {
        return lastSuccess;
    }
}
