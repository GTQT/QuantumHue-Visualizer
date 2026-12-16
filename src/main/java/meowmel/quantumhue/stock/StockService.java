package meowmel.quantumhue.stock;

import meowmel.quantumhue.QuantumHue;
import meowmel.quantumhue.market.EconomyBridge;
import meowmel.quantumhue.market.WalletDatabase;
import meowmel.quantumhue.stock.StockSnapshot.PositionView;
import meowmel.quantumhue.stock.StockSnapshot.ProductView;
import meowmel.quantumhue.stock.StockSnapshot.RecordView;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * 模拟交易的唯一权威入口。
 *
 * <p>所有下单、平仓、保护单都由服务端在这里校验并记账，客户端只能提议操作；
 * 行情每秒推进一次，保护单和强平也在同一处检查，因此离线玩家的持仓同样会被结算。
 *
 * <p>金额一律用“分”的长整型，手续费向上取整、盈亏向下取整，避免玩家靠四舍五入套利。
 */
public final class StockService {

    private static final BigInteger BIG_LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE);
    private static final BigInteger BIG_LONG_MIN = BigInteger.valueOf(Long.MIN_VALUE);

    /** 上次操作时间，用于 250ms 冷却。 */
    private static final Map<UUID, Long> LAST_ACTION = new HashMap<>();
    /** 每个玩家上次收到 K 线时的当前 K 线起点，用于判断是否需要补发整段 K 线。 */
    private static final Map<UUID, Long> LAST_BAR_SENT = new HashMap<>();

    private StockService() {}

    // ================================================================ 查询

    /** 打开页签：整包同步。 */
    public static StockSnapshot request(EntityPlayerMP player) {
        StockDatabase database = database(player);
        if (database == null) {
            return errorSnapshot("存档尚未就绪");
        }
        StockAccount account = database.account(player.getUniqueID());
        return build(player, database, account, true, true, "");
    }

    /** 每秒轮询：只带变化部分。 */
    public static StockSnapshot poll(EntityPlayerMP player) {
        StockDatabase database = database(player);
        if (database == null) {
            return errorSnapshot("存档尚未就绪");
        }
        StockAccount account = database.account(player.getUniqueID());
        return build(player, database, account, false, false, "");
    }

    // ================================================================ 交易

    public static StockSnapshot open(EntityPlayerMP player, String productId, int direction,
                                     long quantity, int leverage) {
        StockDatabase database = database(player);
        if (database == null) {
            return errorSnapshot("存档尚未就绪");
        }
        StockAccount account = database.account(player.getUniqueID());
        if (!checkCooldown(player)) {
            return build(player, database, account, false, true, "操作过于频繁，请稍后再试");
        }
        StockProduct product = StockConfig.product(productId);
        if (product == null) {
            return build(player, database, account, false, true, "未知品种");
        }
        if (direction != 1 && direction != -1) {
            return build(player, database, account, false, true, "方向无效");
        }
        if (!StockConfig.validQuantity(quantity)) {
            return build(player, database, account, false, true, "数量必须在 1 到 "
                    + StockConfig.MAX_POSITION + " 张之间");
        }
        if (!StockConfig.validLeverage(leverage)) {
            return build(player, database, account, false, true, "杠杆档位无效");
        }
        if (account.positions.size() >= StockConfig.MAX_POSITIONS) {
            return build(player, database, account, false, true, "持仓笔数已达上限 "
                    + StockConfig.MAX_POSITIONS + " 笔，请先平掉一部分");
        }
        OptionalLong walletOpt = EconomyBridge.tryGet(player);
        if (!walletOpt.isPresent()) {
            return build(player, database, account, false, true, "经济系统不可用，无法交易");
        }
        if (account.totalQuantity(productId, direction) + quantity > StockConfig.MAX_POSITION) {
            return build(player, database, account, false, true, "超出单品种限仓 "
                    + StockConfig.MAX_POSITION + " 张");
        }

        StockMarket market = database.market();
        long mark = market.markPrice(productId);
        long entry;
        long margin;
        long fee;
        long total;
        try {
            entry = applySlippage(mark, direction);
            long notional = Math.multiplyExact(entry, quantity);
            margin = ceilDivExact(notional, leverage);
            fee = fee(notional);
            total = Math.addExact(margin, fee);
        } catch (ArithmeticException overflow) {
            return build(player, database, account, false, true, "交易金额溢出");
        }

        long wallet = walletOpt.getAsLong();
        if (wallet < total) {
            return build(player, database, account, false, true, "可用余额不足，需要 "
                    + money(total) + "，当前 " + money(wallet));
        }
        if (!EconomyBridge.withdraw(player, total)) {
            return build(player, database, account, false, true, "扣款失败，请稍后再试");
        }

        account.open(productId, product.name, direction, quantity, entry, margin);
        account.addRecord(new StockTradeRecord(System.currentTimeMillis(), productId, product.name,
                direction, quantity, entry, fee, 0L, StockTradeRecord.Type.OPEN));
        database.markDirty();
        return build(player, database, account, false, true, "");
    }

    public static StockSnapshot close(EntityPlayerMP player, long positionId, long quantity) {
        StockDatabase database = database(player);
        if (database == null) {
            return errorSnapshot("存档尚未就绪");
        }
        StockAccount account = database.account(player.getUniqueID());
        if (!checkCooldown(player)) {
            return build(player, database, account, false, true, "操作过于频繁，请稍后再试");
        }
        StockPosition position = account.position(positionId);
        if (position == null) {
            return build(player, database, account, false, true, "持仓不存在");
        }
        if (quantity <= 0L || quantity > position.quantity) {
            quantity = position.quantity;
        }
        if (!settle(player, database, account, position, quantity, StockTradeRecord.Type.CLOSE)) {
            return build(player, database, account, false, true, "经济系统不可用，无法平仓");
        }
        return build(player, database, account, false, true, "");
    }

    public static StockSnapshot setProtection(EntityPlayerMP player, long positionId, int mode,
                                               long stopPrice, long takePrice,
                                               long stopAmount, long takeAmount) {
        StockDatabase database = database(player);
        if (database == null) {
            return errorSnapshot("存档尚未就绪");
        }
        StockAccount account = database.account(player.getUniqueID());
        if (!checkCooldown(player)) {
            return build(player, database, account, false, true, "操作过于频繁，请稍后再试");
        }
        StockPosition position = account.position(positionId);
        if (position == null) {
            return build(player, database, account, false, true, "持仓不存在");
        }
        long mark = database.market().markPrice(position.productId);

        if (mode == StockConfig.PROTECTION_PRICE) {
            if (stopPrice <= 0L && takePrice <= 0L) {
                return build(player, database, account, false, true, "请至少填写止损价或止盈价");
            }
            if (position.direction > 0) {
                if (stopPrice > 0L && stopPrice >= mark) {
                    return build(player, database, account, false, true, "多单止损价必须低于当前价");
                }
                if (takePrice > 0L && takePrice <= mark) {
                    return build(player, database, account, false, true, "多单止盈价必须高于当前价");
                }
            } else {
                if (stopPrice > 0L && stopPrice <= mark) {
                    return build(player, database, account, false, true, "空单止损价必须高于当前价");
                }
                if (takePrice > 0L && takePrice >= mark) {
                    return build(player, database, account, false, true, "空单止盈价必须低于当前价");
                }
            }
            position.protectionMode = StockConfig.PROTECTION_PRICE;
            position.stopPrice = Math.max(0L, stopPrice);
            position.takePrice = Math.max(0L, takePrice);
            position.stopAmount = 0L;
            position.takeAmount = 0L;
        } else if (mode == StockConfig.PROTECTION_PROFIT) {
            if (stopAmount <= 0L && takeAmount <= 0L) {
                return build(player, database, account, false, true, "请至少填写止损或止盈金额");
            }
            position.protectionMode = StockConfig.PROTECTION_PROFIT;
            position.stopPrice = 0L;
            position.takePrice = 0L;
            position.stopAmount = Math.max(0L, Math.min(stopAmount, position.margin));
            position.takeAmount = Math.max(0L, takeAmount);
        } else {
            return build(player, database, account, false, true, "保护模式无效");
        }

        database.markDirty();
        return build(player, database, account, false, true, "");
    }

    public static StockSnapshot clearProtection(EntityPlayerMP player, long positionId) {
        StockDatabase database = database(player);
        if (database == null) {
            return errorSnapshot("存档尚未就绪");
        }
        StockAccount account = database.account(player.getUniqueID());
        if (!checkCooldown(player)) {
            return build(player, database, account, false, true, "操作过于频繁，请稍后再试");
        }
        StockPosition position = account.position(positionId);
        if (position == null) {
            return build(player, database, account, false, true, "持仓不存在");
        }
        position.clearProtection();
        database.markDirty();
        return build(player, database, account, false, true, "");
    }

    // ================================================================ 结算

    /**
     * 平掉一笔持仓（可部分）。
     *
     * @return 经济系统写入是否成功；失败时不做任何修改
     */
    private static boolean settle(EntityPlayerMP player, StockDatabase database, StockAccount account,
                                  StockPosition position, long quantity, StockTradeRecord.Type type) {
        StockMarket market = database.market();
        long mark = market.markPrice(position.productId);
        long exit;
        long release = position.releaseMargin(quantity);
        long gross;
        long closeFee;
        long pnl;
        long proceeds;
        try {
            exit = applySlippage(mark, -position.direction);
            gross = Math.multiplyExact(Math.multiplyExact((long) position.direction,
                    Math.subtractExact(exit, position.entryPrice)), quantity);
            closeFee = fee(Math.multiplyExact(exit, quantity));
            pnl = Math.subtractExact(gross, closeFee);
            proceeds = Math.addExact(release, pnl);
        } catch (ArithmeticException overflow) {
            return false;
        }
        OptionalLong walletOpt = EconomyBridge.tryGet(player);
        if (!walletOpt.isPresent()) {
            return false;
        }
        if (proceeds > 0L && proceeds > Long.MAX_VALUE - walletOpt.getAsLong()) {
            return false;
        }

        settleVoluntaryWithApplier(database, account, position, quantity, exit, release, closeFee, pnl, proceeds,
                type, player,
                (id, acc, delta, clamp) -> EconomyBridge.applySettlement(player.world, id, acc, delta, clamp));
        return true;
    }

    static WalletDatabase.SettlementOutcome settleVoluntaryWithApplier(StockDatabase database, StockAccount account,
                                                                       StockPosition position, long quantity,
                                                                       long exit, long release, long closeFee,
                                                                       long pnl, long proceeds,
                                                                       StockTradeRecord.Type type,
                                                                       EntityPlayerMP player,
                                                                       SettlementApplier applier) {
        UUID settlementId = deterministicId("stock-close", account.player, position.id, database.nextSequence());
        account.escrow = Math.max(0L, account.escrow - release);
        if (quantity >= position.quantity) {
            account.positions.remove(position);
        } else {
            position.quantity -= quantity;
            position.margin -= release;
        }
        account.addRecord(new StockTradeRecord(System.currentTimeMillis(), position.productId,
                position.productName, position.direction, quantity, exit, closeFee,
                pnl, type));
        account.pendingSettlements.add(new StockAccount.PendingSettlement(settlementId, proceeds, ""));
        database.markDirty();

        WalletDatabase.SettlementOutcome outcome = settlePendingForTarget(
                database, account, player, applier, settlementId);
        if (player != null) {
            if (outcome == WalletDatabase.SettlementOutcome.CONFLICT) {
                player.sendMessage(new TextComponentString(TextFormatting.RED + "[交易终端] "
                        + TextFormatting.RESET + "平仓已完成，但结算检测到账本冲突，已保留待核查"));
            } else if (outcome != WalletDatabase.SettlementOutcome.APPLIED
                    && outcome != WalletDatabase.SettlementOutcome.ALREADY_APPLIED) {
                player.sendMessage(new TextComponentString(TextFormatting.YELLOW + "[交易终端] "
                        + TextFormatting.RESET + "平仓已完成，因余额上限或货币系统暂不可用，本次收益已暂存并将自动重试"));
            }
        }
        return outcome;
    }

    private static void forceClose(MinecraftServer server, StockDatabase database, StockAccount account,
                                   StockPosition position, StockTradeRecord.Type type) {
        EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(account.player);
        long mark = database.market().markPrice(position.productId);
        long exit;
        try {
            exit = online == null ? mark : applySlippage(mark, -position.direction);
        } catch (ArithmeticException overflow) {
            return;
        }
        World overworld = server.getWorld(0);
        freezeAndSettleForceClose(database, account, position, exit, type, online,
                (id, acc, delta, clamp) -> EconomyBridge.applySettlement(overworld, id, acc, delta, clamp),
                () -> EconomyBridge.available(overworld));
    }

    static boolean freezeAndSettleForceClose(StockDatabase database, StockAccount account, StockPosition position,
                                             long exit, StockTradeRecord.Type type, EntityPlayerMP online,
                                             SettlementApplier applier, BooleanSupplier walletAvailable) {
        long gross;
        long closeFee;
        long pnl;
        long proceeds;
        try {
            gross = Math.multiplyExact(Math.multiplyExact((long) position.direction,
                    Math.subtractExact(exit, position.entryPrice)), position.quantity);
            closeFee = fee(Math.multiplyExact(exit, position.quantity));
            pnl = Math.subtractExact(gross, closeFee);
            proceeds = Math.addExact(position.margin, pnl);
        } catch (ArithmeticException overflow) {
            return false;
        }
        UUID settlementId = deterministicId("stock-force-close", account.player, position.id, database.nextSequence());
        String summary = label(type) + "：" + position.productName + " "
                + (position.direction > 0 ? "多" : "空") + " " + position.quantity
                + " 张已按市价平仓，盈亏 " + money(pnl);

        account.escrow = Math.max(0L, account.escrow - position.margin);
        account.positions.remove(position);
        account.addRecord(new StockTradeRecord(System.currentTimeMillis(), position.productId,
                position.productName, position.direction, position.quantity, exit, closeFee, pnl, type));
        account.pendingSettlements.add(new StockAccount.PendingSettlement(settlementId, proceeds, summary));
        database.markDirty();

        WalletDatabase.SettlementOutcome outcome = settlePendingForTarget(
                database, account, online, applier, settlementId);
        if (outcome == WalletDatabase.SettlementOutcome.APPLIED
                || outcome == WalletDatabase.SettlementOutcome.ALREADY_APPLIED) {
            return true;
        }
        if (online != null) {
            if (outcome == WalletDatabase.SettlementOutcome.CONFLICT) {
                online.sendMessage(new TextComponentString(TextFormatting.RED + "[交易终端] "
                        + TextFormatting.RESET + "平仓结算检测到账本冲突，已保留待核查"));
            } else if (walletAvailable != null && walletAvailable.getAsBoolean()) {
                online.sendMessage(new TextComponentString(TextFormatting.YELLOW + "[交易终端] "
                        + TextFormatting.RESET + "余额已达上限，平仓结算已暂存并将自动重试"));
            } else {
                online.sendMessage(new TextComponentString(TextFormatting.RED + "[交易终端] "
                        + TextFormatting.RESET + "当前货币系统不可用，平仓结算已暂存并将自动重试"));
            }
        }
        return false;
    }

    static boolean settlePending(World world, StockDatabase database, StockAccount account, EntityPlayerMP online) {
        return settlePending(database, account, online,
                (id, acc, delta, clamp) -> EconomyBridge.applySettlement(world, id, acc, delta, clamp));
    }

    static boolean settlePending(StockDatabase database, StockAccount account,
                                 EntityPlayerMP online, SettlementApplier applier) {
        settlePendingForTarget(database, account, online, applier, null);
        return account.pendingSettlements.isEmpty();
    }

    static WalletDatabase.SettlementOutcome settlePendingForTarget(StockDatabase database, StockAccount account,
                                                                   EntityPlayerMP online, SettlementApplier applier,
                                                                   UUID targetSettlementId) {
        if (account.pendingSettlements.isEmpty()) {
            return null;
        }
        WalletDatabase.SettlementOutcome targetOutcome = null;
        Iterator<StockAccount.PendingSettlement> iterator = account.pendingSettlements.iterator();
        while (iterator.hasNext()) {
            StockAccount.PendingSettlement pending = iterator.next();
            WalletDatabase.SettlementOutcome outcome = applier.apply(pending.id, account.player, pending.amount, true);
            if (targetSettlementId != null && targetSettlementId.equals(pending.id)) {
                targetOutcome = outcome;
            }
            if (outcome == WalletDatabase.SettlementOutcome.APPLIED
                    || outcome == WalletDatabase.SettlementOutcome.ALREADY_APPLIED) {
                iterator.remove();
                database.markDirty();
                if (!pending.summary.isEmpty()) {
                    if (online != null) {
                        online.sendMessage(new TextComponentString(TextFormatting.GOLD + "[交易终端] "
                                + TextFormatting.RESET + pending.summary));
                    } else {
                        account.addNotice(pending.summary);
                        database.markDirty();
                    }
                }
            } else if (outcome == WalletDatabase.SettlementOutcome.CONFLICT) {
                QuantumHue.LOGGER.error("[Stock] Settlement receipt conflict for player={} settlementId={} amount={}",
                        account.player, pending.id, pending.amount);
            }
        }
        return targetOutcome;
    }

    static UUID deterministicId(String kind, UUID player, long first, long second) {
        String seed = kind + ":" + player + ":" + first + ":" + second;
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    @FunctionalInterface
    interface SettlementApplier {
        WalletDatabase.SettlementOutcome apply(UUID settlementId, UUID account, long delta, boolean clampDebitToZero);
    }

    // ================================================================ 服务端 tick

    /** 每 world tick 调用；内部只在该出价时推进。 */
    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        StockDatabase database = StockDatabase.get(server.getWorld(0));
        if (database == null) {
            return;
        }
        StockMarket market = database.market();
        if (!market.tick()) {
            return;
        }
        if (market.consumeBarClosed()) {
            database.markDirty();
        }

        World overworld = server.getWorld(0);
        for (StockAccount account : new ArrayList<>(accountsOf(database))) {
            if (!account.pendingSettlements.isEmpty()) {
                EntityPlayerMP online = server.getPlayerList().getPlayerByUUID(account.player);
                settlePending(overworld, database, account, online);
            }
            if (account.positions.isEmpty()) {
                continue;
            }
            for (StockPosition position : new ArrayList<>(account.positions)) {
                if (account.position(position.id) == null) {
                    continue;
                }
                long mark = market.markPrice(position.productId);
                long unrealized = position.unrealized(mark);
                StockTradeRecord.Type trigger = protectionTrigger(position, mark, unrealized);
                if (trigger != null) {
                    forceClose(server, database, account, position, trigger);
                    continue;
                }
                long maintenance = position.margin * StockConfig.MAINTENANCE_NUMERATOR
                        / StockConfig.MAINTENANCE_DENOMINATOR;
                if (position.margin + unrealized <= maintenance) {
                    forceClose(server, database, account, position, StockTradeRecord.Type.LIQUIDATE);
                }
            }
        }
    }

    /** 登录补发离线通知。 */
    public static void onLogin(EntityPlayerMP player) {
        StockDatabase database = database(player);
        if (database == null) {
            return;
        }
        StockAccount account = database.account(player.getUniqueID());
        if (account.pendingCash != 0L) {
            long legacyCash = account.pendingCash;
            UUID legacyId = deterministicId("stock-legacy-cash", account.player, legacyCash, 0L);
            WalletDatabase.SettlementOutcome outcome = EconomyBridge.applySettlement(
                    player.world, legacyId, player.getUniqueID(), legacyCash, true);
            if (outcome == WalletDatabase.SettlementOutcome.APPLIED
                    || outcome == WalletDatabase.SettlementOutcome.ALREADY_APPLIED) {
                account.pendingCash = 0L;
                database.markDirty();
                player.sendMessage(new TextComponentString(TextFormatting.GOLD + "[交易终端] "
                        + TextFormatting.RESET + "离线结算已入账：" + money(legacyCash)));
            } else if (outcome == WalletDatabase.SettlementOutcome.CONFLICT) {
                QuantumHue.LOGGER.error("[Stock] Legacy cash receipt conflict for player={} amount={}",
                        account.player, legacyCash);
            }
        }
        settlePending(player.world, database, account, player);
        if (account.notices.isEmpty()) {
            return;
        }
        for (String notice : account.notices) {
            player.sendMessage(new TextComponentString(TextFormatting.GOLD + "[交易终端] "
                    + TextFormatting.RESET + notice));
        }
        account.notices.clear();
        database.markDirty();
    }

    private static StockTradeRecord.Type protectionTrigger(StockPosition position, long mark, long unrealized) {
        if (position.protectionMode == StockConfig.PROTECTION_PRICE) {
            if (position.stopPrice > 0L) {
                boolean hit = position.direction > 0 ? mark <= position.stopPrice : mark >= position.stopPrice;
                if (hit) {
                    return StockTradeRecord.Type.STOP;
                }
            }
            if (position.takePrice > 0L) {
                boolean hit = position.direction > 0 ? mark >= position.takePrice : mark <= position.takePrice;
                if (hit) {
                    return StockTradeRecord.Type.TAKE;
                }
            }
        } else if (position.protectionMode == StockConfig.PROTECTION_PROFIT) {
            if (position.stopAmount > 0L && unrealized <= -position.stopAmount) {
                return StockTradeRecord.Type.STOP;
            }
            if (position.takeAmount > 0L && unrealized >= position.takeAmount) {
                return StockTradeRecord.Type.TAKE;
            }
        }
        return null;
    }

    // ================================================================ 快照

    private static StockSnapshot build(EntityPlayerMP player, StockDatabase database, StockAccount account,
                                       boolean full, boolean includeRecords, String error) {
        StockSnapshot snapshot = new StockSnapshot();
        snapshot.sequence = database.nextSequence();
        snapshot.full = full;
        snapshot.error = error == null ? "" : error;

        StockMarket market = database.market();
        Long lastBar = LAST_BAR_SENT.get(account.player);
        boolean includeBars = full || includeRecords || lastBar == null
                || lastBar.longValue() != market.currentBarStart();
        snapshot.bars = includeBars;
        if (includeBars) {
            LAST_BAR_SENT.put(account.player, market.currentBarStart());
        }

        long wallet = EconomyBridge.get(player);
        long unrealizedTotal = 0L;
        for (StockPosition position : account.positions) {
            unrealizedTotal += position.unrealized(market.markPrice(position.productId));
        }
        snapshot.wallet = wallet;
        snapshot.escrow = account.escrow;
        snapshot.equity = computeDisplayEquity(wallet, account, unrealizedTotal);
        snapshot.usedMargin = account.escrow;
        snapshot.available = wallet;

        for (StockProduct product : StockConfig.products()) {
            ProductView view = new ProductView();
            view.id = product.id;
            view.name = product.name;
            view.price = market.markPrice(product.id);
            view.change = market.changePct100(product.id);
            if (includeBars) {
                view.bars.addAll(market.viewBars(product.id, StockConfig.SYNC_BARS));
            }
            snapshot.products.add(view);
        }

        for (StockPosition position : account.positions) {
            PositionView view = new PositionView();
            view.id = position.id;
            view.productId = position.productId;
            view.productName = position.productName;
            view.direction = position.direction;
            view.quantity = position.quantity;
            view.entryPrice = position.entryPrice;
            view.markPrice = market.markPrice(position.productId);
            view.margin = position.margin;
            view.unrealized = position.unrealized(view.markPrice);
            view.openedAt = position.openedAt;
            view.protectionMode = position.protectionMode;
            view.stopPrice = position.stopPrice;
            view.takePrice = position.takePrice;
            view.stopAmount = position.stopAmount;
            view.takeAmount = position.takeAmount;
            snapshot.positions.add(view);
        }

        if (includeRecords) {
            for (StockTradeRecord record : account.records) {
                RecordView view = new RecordView();
                view.type = record.type.ordinal();
                view.time = record.time;
                view.productName = record.productName;
                view.direction = record.direction;
                view.quantity = record.quantity;
                view.price = record.price;
                view.fee = record.fee;
                view.pnl = record.pnl;
                snapshot.records.add(view);
            }
        }

        if (!account.notices.isEmpty()) {
            snapshot.notice = String.join("；", account.notices);
            account.notices.clear();
            database.markDirty();
        }
        return snapshot;
    }

    static long computeDisplayEquity(long wallet, StockAccount account, long unrealizedTotal) {
        BigInteger total = BigInteger.valueOf(wallet)
                .add(BigInteger.valueOf(account.escrow))
                .add(BigInteger.valueOf(account.pendingCash))
                .add(BigInteger.valueOf(unrealizedTotal));
        for (StockAccount.PendingSettlement settlement : account.pendingSettlements) {
            total = total.add(BigInteger.valueOf(settlement.amount));
        }
        if (total.compareTo(BIG_LONG_MAX) > 0) {
            return Long.MAX_VALUE;
        }
        if (total.compareTo(BIG_LONG_MIN) < 0) {
            return Long.MIN_VALUE;
        }
        return total.longValue();
    }

    private static StockSnapshot errorSnapshot(String error) {
        StockSnapshot snapshot = new StockSnapshot();
        snapshot.error = error == null ? "" : error;
        return snapshot;
    }

    // ================================================================ 工具

    private static StockDatabase database(EntityPlayerMP player) {
        if (player == null || player.getServer() == null) {
            return null;
        }
        return StockDatabase.get(player.getServer().getWorld(0));
    }

    private static List<StockAccount> accountsOf(StockDatabase database) {
        List<StockAccount> accounts = new ArrayList<>();
        for (StockAccount account : database.accounts()) {
            accounts.add(account);
        }
        return accounts;
    }

    private static boolean checkCooldown(EntityPlayerMP player) {
        long now = System.currentTimeMillis();
        Long last = LAST_ACTION.get(player.getUniqueID());
        if (last != null && now - last < StockConfig.COOLDOWN_MS) {
            return false;
        }
        LAST_ACTION.put(player.getUniqueID(), now);
        return true;
    }

    private static long applySlippage(long price, int side) {
        if (side > 0) {
            return ceilDivExact(Math.multiplyExact(price, StockConfig.SLIPPAGE_DENOMINATOR
                    + StockConfig.SLIPPAGE_NUMERATOR), StockConfig.SLIPPAGE_DENOMINATOR);
        }
        return Math.multiplyExact(price, StockConfig.SLIPPAGE_DENOMINATOR - StockConfig.SLIPPAGE_NUMERATOR)
                / StockConfig.SLIPPAGE_DENOMINATOR;
    }

    private static long fee(long notional) {
        return ceilDivExact(Math.multiplyExact(Math.max(0L, notional), StockConfig.FEE_NUMERATOR),
                StockConfig.FEE_DENOMINATOR);
    }

    private static long ceilDivExact(long value, long divisor) {
        if (value <= 0L) {
            return 0L;
        }
        return (value - 1L) / divisor + 1L;
    }

    private static String label(StockTradeRecord.Type type) {
        return type == StockTradeRecord.Type.LIQUIDATE ? "强制平仓" : type.label;
    }

    public static String money(long cents) {
        boolean negative = cents < 0L;
        long value = Math.abs(cents);
        return (negative ? "-" : "") + (value / 100L) + "." + String.format("%02d", value % 100L);
    }
}
