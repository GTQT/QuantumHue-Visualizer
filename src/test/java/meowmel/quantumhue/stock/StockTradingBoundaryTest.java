package meowmel.quantumhue.stock;

import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockTradingBoundaryTest {

    private static final UUID TRADER = new UUID(901L, 902L);
    private static final StockService.SettlementApplier REJECT =
            (id, account, delta, clamp) -> WalletDatabase.SettlementOutcome.REJECTED;

    private final WalletDatabase wallet = new WalletDatabase();
    private final StockDatabase database = wallet.stockDatabase();
    private final StockAccount account = database.account(TRADER);

    @Test
    void acceptsOnlySupportedLeverageLevels() {
        List<Integer> supported = Arrays.asList(5, 10, 20, 50, 100);
        assertTrue(StockConfig.validLeverage(StockConfig.DEFAULT_LEVERAGE));
        for (int leverage = 0; leverage <= 101; leverage++) {
            assertEquals(supported.contains(leverage), StockConfig.validLeverage(leverage),
                    "leverage " + leverage);
        }
        assertFalse(StockConfig.validLeverage(-5));
        assertFalse(StockConfig.validLeverage(Integer.MIN_VALUE));
        assertFalse(StockConfig.validLeverage(Integer.MAX_VALUE));
    }

    @Test
    void acceptsOneThroughOneMillionContractsPerOrder() {
        assertFalse(StockConfig.validQuantity(Long.MIN_VALUE));
        assertFalse(StockConfig.validQuantity(-1L));
        assertFalse(StockConfig.validQuantity(0L));
        assertTrue(StockConfig.validQuantity(1L));
        assertTrue(StockConfig.validQuantity(999_999L));
        assertTrue(StockConfig.validQuantity(1_000_000L));
        assertFalse(StockConfig.validQuantity(1_000_001L));
        assertFalse(StockConfig.validQuantity(Long.MAX_VALUE));
    }

    @Test
    void countsPositionsTowardTheLimitByProductAndDirection() {
        account.open("ore", "Ore", 1, 999_999L, 100L, 4_999_995L);
        account.open("ore", "Ore", -1, 3L, 100L, 15L);
        account.open("energy", "Energy", 1, 4L, 100L, 20L);
        assertEquals(999_999L, account.totalQuantity("ore", 1));

        account.open("ore", "Ore", 1, 1L, 100L, 5L);
        assertEquals(StockConfig.MAX_POSITION, account.totalQuantity("ore", 1));
        assertEquals(3L, account.totalQuantity("ore", -1));
        assertEquals(4L, account.totalQuantity("energy", 1));
        assertEquals(0L, account.totalQuantity("energy", -1));
    }

    @Test
    void forceCloseOverflowPreservesWalletPositionsAndLedger() {
        assertTrue(wallet.setBalance(TRADER, 1_000L));
        StockPosition position = account.open("ore", "Ore", 1, 2L, 1_000L, 100L);
        NBTTagCompound before = wallet.writeToNBT(new NBTTagCompound());

        assertFalse(StockService.freezeAndSettleForceClose(database, account, position,
                Long.MAX_VALUE, StockTradeRecord.Type.STOP, null, wallet::applySettlement, wallet::isHealthy));

        assertSame(position, account.position(position.id));
        assertEquals(100L, account.escrow);
        assertTrue(account.pendingSettlements.isEmpty());
        assertTrue(account.records.isEmpty());
        assertEquals(before, wallet.writeToNBT(new NBTTagCompound()));
    }

    @Test
    void rejectedPartialCloseRetainsRoundingRemainderAndCreditsOnlyOnce() {
        assertTrue(wallet.setBalance(TRADER, 1_000L));
        StockPosition position = account.open("ore", "Ore", 1, 3L, 1_001L, 151L);
        long release = position.releaseMargin(1L);
        assertEquals(50L, release);
        long before = StockService.computeDisplayEquity(balance(), account, position.unrealized(1_021L));

        assertEquals(WalletDatabase.SettlementOutcome.REJECTED,
                StockService.settleVoluntaryWithApplier(database, account, position, 1L, 1_021L,
                        release, 1L, 19L, release + 19L, StockTradeRecord.Type.CLOSE, null, REJECT));

        assertEquals(1_000L, balance());
        assertEquals(1, account.pendingSettlements.size());
        assertEquals(69L, account.pendingSettlements.get(0).amount);
        assertPartialClose(position, before - 1L);

        assertTrue(StockService.settlePending(database, account, null, wallet::applySettlement));
        assertTrue(StockService.settlePending(database, account, null, wallet::applySettlement));
        assertTrue(account.pendingSettlements.isEmpty());
        assertEquals(1_069L, balance());
        assertPartialClose(position, before - 1L);
    }

    @Test
    void rejectedShortLiquidationRetainsDebtUntilExactlyOneDebit() {
        assertTrue(wallet.setBalance(TRADER, 1_000L));
        StockPosition position = account.open("ore", "Ore", -1, 4L, 1_000L, 40L);
        assertFalse(StockService.freezeAndSettleForceClose(database, account, position,
                1_015L, StockTradeRecord.Type.LIQUIDATE, null, REJECT, () -> false));
        assertTrue(account.positions.isEmpty());
        assertEquals(0L, account.escrow);
        assertEquals(1, account.records.size());
        assertEquals(3L, account.records.get(0).fee);
        assertEquals(-63L, account.records.get(0).pnl);
        assertEquals(1, account.pendingSettlements.size());
        UUID settlementId = account.pendingSettlements.get(0).id;
        assertEquals(-23L, account.pendingSettlements.get(0).amount);
        assertTrue(account.notices.isEmpty());
        assertEquals(1_000L, balance());
        assertEquals(977L, StockService.computeDisplayEquity(balance(), account, 0L));

        NBTTagCompound pending = wallet.writeToNBT(new NBTTagCompound());
        assertFalse(StockService.settlePending(database, account, null, REJECT));
        assertEquals(pending, wallet.writeToNBT(new NBTTagCompound()));
        assertTrue(StockService.settlePending(database, account, null, wallet::applySettlement));
        assertEquals(WalletDatabase.SettlementOutcome.ALREADY_APPLIED,
                wallet.applySettlement(settlementId, TRADER, -23L, true));
        assertEquals(977L, balance());
        assertTrue(account.pendingSettlements.isEmpty());
        assertEquals(1, account.records.size());
        assertEquals(1, account.notices.size());
    }

    private void assertPartialClose(StockPosition position, long expectedEquity) {
        assertEquals(1, account.positions.size());
        assertSame(position, account.position(position.id));
        assertEquals(2L, position.quantity);
        assertEquals(101L, position.margin);
        assertEquals(101L, account.escrow);
        assertEquals(1, account.records.size());
        assertEquals(1L, account.records.get(0).quantity);
        assertEquals(19L, account.records.get(0).pnl);
        assertEquals(expectedEquity,
                StockService.computeDisplayEquity(balance(), account, position.unrealized(1_021L)));
    }

    private long balance() {
        return wallet.tryGetBalance(TRADER).getAsLong();
    }
}
