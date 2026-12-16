package meowmel.quantumhue.lottery;

import meowmel.quantumhue.QuantumHue;
import meowmel.quantumhue.market.EconomyBridge;
import meowmel.quantumhue.market.ShopDelivery;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 抽奖的服务端逻辑。
 *
 * <p>一次抽奖先按权重逐格生成最终符号，再按行结算：每行从最左侧开始数连续相同的符号，
 * 连续 3/4/5 个分别取该符号对应的赔率（某档未配置时回退到更短一档）。所有行的货币奖励合并后
 * 与“基础价 × 本次抽取行数”一次性结算，物品奖励随后按可堆叠数量交付。
 *
 * <p>这里是老虎机的唯一权威：客户端只负责播动画，绝不在本地决定结果。
 */
public final class LotteryService {

    private static final long SPIN_COOLDOWN_MS = 350L;
    private static final Map<UUID, Long> LAST_SPIN = new ConcurrentHashMap<>();

    private LotteryService() {}

    /** 打开/刷新抽奖页：只读奖池与余额。 */
    public static LotterySnapshot request(EntityPlayerMP player) {
        return new LotterySnapshot(LotteryCatalog.build(), EconomyBridge.get(player),
                null, "", "");
    }

    /**
     * 抽一次，{@code rows} 为本次抽取的行数（1..3）；使用默认奖池。
     *
     * <p>失败时返回带 {@code error} 的状态，不会扣钱。
     */
    public static LotterySnapshot spin(EntityPlayerMP player, int rows) {
        return spin(player, "", rows);
    }

    /**
     * 抽一次指定奖池，{@code rows} 为本次抽取的行数（1..3）；空 {@code poolId} 表示默认奖池。
     * 失败时返回带 {@code error} 的状态，不会扣钱。
     */
    public static LotterySnapshot spin(EntityPlayerMP player, String poolId, int rows) {
        LotteryCatalog catalog = LotteryCatalog.build();
        int safeRows = Math.max(1, Math.min(LotteryConfig.MAX_ROWS, rows));
        OptionalLong moneyOpt = EconomyBridge.tryGet(player);
        long money = moneyOpt.orElse(0L);

        if (!catalog.enabled()) {
            return new LotterySnapshot(catalog, money, null, "", "抽奖暂未开放");
        }
        if (!moneyOpt.isPresent()) {
            return new LotterySnapshot(catalog, money, null, "", "未检测到货币系统");
        }
        LotteryCatalog.Pool pool = catalog.pool(poolId);
        if (pool == null) {
            // 默认奖池为空时 catalog 里没有它，空 id / "default" 要明确报“尚未配置”，
            // 而不是含糊的“奖池不存在”，更不能去抽第一个额外奖池。
            boolean defaultRequested = poolId == null || poolId.trim().isEmpty()
                    || "default".equalsIgnoreCase(poolId.trim());
            return new LotterySnapshot(catalog, money, null, "",
                    defaultRequested ? "默认奖池尚未配置" : "奖池不存在");
        }
        if (!pool.enabled()) {
            return new LotterySnapshot(catalog, money, null, "", "该奖池暂未开放");
        }
        if (pool.symbols().isEmpty()) {
            return new LotterySnapshot(catalog, money, null, "", "该奖池尚未配置");
        }

        UUID playerId = player.getUniqueID();
        long now = System.currentTimeMillis();
        Long last = LAST_SPIN.get(playerId);
        if (last != null && now - last < SPIN_COOLDOWN_MS) {
            return new LotterySnapshot(catalog, money, null, "", "操作太快，请稍后再试");
        }

        if (pool.baseSpinCost < 0L) {
            return new LotterySnapshot(catalog, money, null, "", "价格无效");
        }
        long cost;
        try {
            cost = Math.multiplyExact(pool.baseSpinCost, (long) safeRows);
        } catch (ArithmeticException overflow) {
            return new LotterySnapshot(catalog, money, null, "", "价格溢出");
        }
        if (money < cost) {
            return new LotterySnapshot(catalog, money, null, "",
                    String.format("货币不足，本次需要 %s", format(cost)));
        }

        Draw draw;
        long balance;
        try {
            draw = draw(pool, safeRows);
            balance = Math.addExact(Math.subtractExact(money, cost), draw.result.wonMoney);
        } catch (ArithmeticException overflow) {
            return new LotterySnapshot(catalog, money, null, "", "货币数量溢出，本次抽奖未扣款");
        }
        boolean settled;
        if (draw.result.wonMoney < cost) {
            settled = EconomyBridge.withdraw(player, cost - draw.result.wonMoney);
        } else if (draw.result.wonMoney > cost) {
            settled = EconomyBridge.deposit(player, draw.result.wonMoney - cost);
        } else {
            settled = EconomyBridge.available(player);
        }
        if (!settled) {
            return new LotterySnapshot(catalog, money, null, "", "扣款失败，请稍后再试");
        }
        // 冷却只在真正结算成功后记录，余额不足/扣款失败不应白吃一次限流；同时顺手清掉过期记录。
        LAST_SPIN.put(playerId, now);
        pruneCooldowns(now);

        for (Award award : draw.awards) {
            ShopDelivery.give(player, award.prototype, award.count);
        }
        return new LotterySnapshot(catalog, balance, draw.result, "", "");
    }

    /** 玩家登出时清理其冷却记录，避免按 UUID 的表随开服时间无界增长。 */
    public static void forget(UUID playerId) {
        if (playerId != null) {
            LAST_SPIN.remove(playerId);
        }
    }

    /** 冷却只有 350ms，超过一分钟的记录一定是离线玩家残留；表过大时才扫描，平时零开销。 */
    private static void pruneCooldowns(long now) {
        if (LAST_SPIN.size() <= 512) {
            return;
        }
        LAST_SPIN.entrySet().removeIf(entry -> now - entry.getValue() > 60_000L);
    }

    // ================================================================ 抽奖与结算

    private static Draw draw(LotteryCatalog.Pool pool, int rows) {
        List<LotteryCatalog.Symbol> symbols = pool.symbols();
        long totalWeight = 0L;
        for (LotteryCatalog.Symbol symbol : symbols) {
            totalWeight += Math.max(1, symbol.weight);
        }

        int[] grid = new int[rows * LotteryConfig.COLUMNS];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = pickSymbol(symbols, totalWeight);
        }

        boolean[] wins = new boolean[rows];
        long wonMoney = 0L;
        List<String> rewardLines = new ArrayList<>();
        List<Award> awards = new ArrayList<>();

        for (int row = 0; row < rows; row++) {
            int first = grid[row * LotteryConfig.COLUMNS];
            int run = 1;
            while (run < LotteryConfig.COLUMNS
                    && grid[row * LotteryConfig.COLUMNS + run] == first) {
                run++;
            }
            if (run < 3) {
                continue;
            }
            LotteryConfig.Symbol symbol = symbols.get(first).config;
            LotteryConfig.Payout payout = symbol == null ? null : symbol.payoutFor(run);
            if (payout == null || payout.isEmpty()) {
                continue;
            }

            boolean rowWin = payout.money > 0L;
            wonMoney = Math.addExact(wonMoney, Math.max(0L, payout.money));
            if (payout.items != null) {
                for (LotteryConfig.Reward reward : payout.items) {
                    ItemStack prototype = resolveItem(reward);
                    if (prototype.isEmpty()) {
                        QuantumHue.LOGGER.warn("[Lottery] 奖品物品不存在，已跳过: {}:{}",
                                reward.item, reward.meta);
                        continue;
                    }
                    int count = Math.max(1, reward.count);
                    awards.add(new Award(prototype, count));
                    rewardLines.add("§b" + prototype.getDisplayName() + " §7×" + count);
                    rowWin = true;
                }
            }
            wins[row] = rowWin;
        }

        return new Draw(new LotteryResult(rows, grid, wins, wonMoney, rewardLines), awards);
    }

    private static int pickSymbol(List<LotteryCatalog.Symbol> symbols, long totalWeight) {
        long roll = ThreadLocalRandom.current().nextLong(Math.max(1L, totalWeight));
        long cursor = 0L;
        for (int i = 0; i < symbols.size(); i++) {
            cursor += Math.max(1, symbols.get(i).weight);
            if (roll < cursor) {
                return i;
            }
        }
        return symbols.size() - 1;
    }

    private static ItemStack resolveItem(LotteryConfig.Reward reward) {
        if (reward == null) {
            return ItemStack.EMPTY;
        }
        // 原型优先：直接复制，完整保留 NBT（附魔、自定义名、模组数据）
        return reward.resolve();
    }

    private static String format(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    private static final class Draw {
        final LotteryResult result;
        final List<Award> awards;

        Draw(LotteryResult result, List<Award> awards) {
            this.result = result;
            this.awards = awards;
        }
    }

    private static final class Award {
        final ItemStack prototype;
        final int count;

        Award(ItemStack prototype, int count) {
            this.prototype = prototype;
            this.count = count;
        }
    }
}
