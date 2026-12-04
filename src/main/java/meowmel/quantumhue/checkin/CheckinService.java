package meowmel.quantumhue.checkin;

import meowmel.quantumhue.QuantumHue;
import meowmel.quantumhue.market.EconomyBridge;
import meowmel.quantumhue.market.ShopDelivery;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * 每日签到的服务端逻辑：按真实日期校验、发放奖励、维护每月累计状态。
 *
 * <p>客户端只发送“签到 / 领取某个累计档次”，不发送日期也不发送奖励内容；日期与奖励都取自
 * 服务端自己的时钟和整合包注册的 {@link CheckinConfig}，客户端改本地时间或伪造包都拿不到更多收益。
 *
 * <p>状态保存在主世界的 {@link CheckinDatabase}（WorldSavedData）里；跨月时该月的签到与
 * 累计领取记录自动清零，不需要额外定时任务。
 */
public final class CheckinService {

    private CheckinService() {}

    // ================================================================ 查询

    /** 给客户端的当前状态快照。 */
    public static Snapshot snapshot(EntityPlayerMP player) {
        LocalDate today = today();
        Snapshot snapshot = new Snapshot();
        snapshot.enabled = CheckinPresets.config().enabled;
        snapshot.year = today.getYear();
        snapshot.month = today.getMonthValue();
        snapshot.dayOfMonth = today.getDayOfMonth();
        snapshot.weekday = today.getDayOfWeek().getValue();
        if (player == null) {
            return snapshot;
        }
        CheckinDatabase.PlayerRecord record = database(player)
                .record(player.getUniqueID(), snapshot.year, snapshot.month);
        snapshot.checkedMask = record.checkedMask;
        snapshot.claimedMask = record.claimedMask;
        snapshot.monthlyCount = record.monthlyCount();
        snapshot.checkedToday = record.isChecked(snapshot.dayOfMonth);
        return snapshot;
    }

    // ================================================================ 签到

    public static Result checkIn(EntityPlayerMP player) {
        if (player == null) {
            return Result.failure("玩家不存在");
        }
        if (!CheckinPresets.config().enabled) {
            return Result.failure("签到未启用");
        }
        LocalDate today = today();
        CheckinConfig.Reward reward = CheckinPresets.rewardFor(today);
        if (reward == null || reward.isEmpty()) {
            return Result.failure("今天没有配置签到奖励");
        }
        CheckinDatabase database = database(player);
        CheckinDatabase.PlayerRecord record = database
                .record(player.getUniqueID(), today.getYear(), today.getMonthValue());
        int day = today.getDayOfMonth();
        if (record.isChecked(day)) {
            return Result.failure("今天已经签到过了，明天再来吧");
        }

        Grant grant = grant(player, reward);
        if (!grant.anything()) {
            return Result.failure("奖励发放失败，请稍后再试");
        }

        record.markChecked(day);
        database.markDirty();

        StringBuilder message = new StringBuilder("§a✓ 签到成功 §7· ")
                .append(CheckinPresets.weekdayLabel(today.getDayOfWeek().getValue()))
                .append(" §f")
                .append(reward.summary());
        if (reward.money > 0L && !grant.moneyGiven) {
            message.append(" §8(货币系统不可用，货币未发放)");
        }
        return Result.success(message.toString());
    }

    // ================================================================ 每月累计

    public static Result claimMilestone(EntityPlayerMP player, int days) {
        if (player == null) {
            return Result.failure("玩家不存在");
        }
        if (!CheckinPresets.config().enabled) {
            return Result.failure("签到未启用");
        }
        CheckinConfig.Milestone milestone = CheckinPresets.milestone(days);
        if (milestone == null) {
            return Result.failure("该累计奖励未配置");
        }

        LocalDate today = today();
        CheckinDatabase database = database(player);
        CheckinDatabase.PlayerRecord record = database
                .record(player.getUniqueID(), today.getYear(), today.getMonthValue());
        if (record.monthlyCount() < days) {
            return Result.failure("本月累计签到不足 " + days + " 天");
        }
        if (record.isMilestoneClaimed(days)) {
            return Result.failure("该累计奖励已经领取过");
        }

        Grant grant = grant(player, milestone.reward);
        if (!grant.anything()) {
            return Result.failure("奖励发放失败，请稍后再试");
        }

        record.markMilestoneClaimed(days);
        database.markDirty();

        StringBuilder message = new StringBuilder("§a✓ 已领取累计 ")
                .append(days)
                .append(" 天奖励 §f")
                .append(milestone.summary());
        if (milestone.reward.money > 0L && !grant.moneyGiven) {
            message.append(" §8(货币系统不可用，货币未发放)");
        }
        return Result.success(message.toString());
    }

    // ================================================================ 发放

    /**
     * 发放一档奖励：货币走 FTB Money，物品走 {@link ShopDelivery}。
     *
     * <p>没有经济系统时只跳过货币部分，物品照常发放——签到不应该因为整合包没装 FTB Money 就完全不可用。
     */
    private static Grant grant(EntityPlayerMP player, CheckinConfig.Reward reward) {
        boolean moneyGiven = false;
        if (reward.money > 0L && EconomyBridge.available()) {
            long current = EconomyBridge.get(player);
            try {
                long next = Math.addExact(current, reward.money);
                moneyGiven = EconomyBridge.set(player, next);
            } catch (ArithmeticException overflow) {
                QuantumHue.LOGGER.warn("[Checkin] 货币溢出，跳过货币奖励：{}", player.getName());
            }
        }
        int itemKinds = 0;
        List<CheckinConfig.Item> items = reward.items;
        for (CheckinConfig.Item item : items) {
            ItemStack stack = item.resolve();
            if (stack.isEmpty()) {
                QuantumHue.LOGGER.warn("[Checkin] 奖励物品无效，已跳过：{}#{}", item.item, item.meta);
                continue;
            }
            ShopDelivery.give(player, stack, stack.getCount());
            itemKinds++;
        }
        return new Grant(moneyGiven, itemKinds);
    }

    // ================================================================ 工具

    /** 服务端本地日期；跨月/跨天以服务器时钟为准。 */
    private static LocalDate today() {
        return LocalDate.now(ZoneId.systemDefault());
    }

    /** 签到存档归主世界所有，玩家在别的维度时也读写同一份。 */
    private static CheckinDatabase database(EntityPlayerMP player) {
        MinecraftServer server = player.getServer();
        World world = server != null ? server.getWorld(0) : player.world;
        return CheckinDatabase.get(world);
    }

    /** 一档奖励的发放结果。 */
    private static final class Grant {
        final boolean moneyGiven;
        final int itemKinds;

        Grant(boolean moneyGiven, int itemKinds) {
            this.moneyGiven = moneyGiven;
            this.itemKinds = itemKinds;
        }

        boolean anything() {
            return moneyGiven || itemKinds > 0;
        }
    }

    /** 当前状态快照；网络包与客户端面板都只认这些字段。 */
    public static final class Snapshot {
        public boolean enabled;
        public int year;
        public int month;
        public int dayOfMonth;
        public int weekday;
        public int checkedMask;
        public int monthlyCount;
        public int claimedMask;
        public boolean checkedToday;
    }

    /** 一次签到/领取的结果；message 已带颜色码，可直接用于界面与聊天栏。 */
    public static final class Result {
        public final boolean success;
        public final String message;

        private Result(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public static Result success(String message) {
            return new Result(true, message);
        }

        public static Result failure(String message) {
            return new Result(false, "§c" + message);
        }
    }
}
