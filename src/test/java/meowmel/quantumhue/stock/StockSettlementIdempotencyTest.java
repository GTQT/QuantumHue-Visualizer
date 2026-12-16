package meowmel.quantumhue.stock;

import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockSettlementIdempotencyTest {

    private static final UUID TRADER = new UUID(707L, 808L);

    @Test
    void unifiedV2RoundTripPreservesPendingSettlementAndRecoversOnce() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(TRADER, Long.MAX_VALUE - 50L));
        StockDatabase stockDb = wallet.stockDatabase();
        StockAccount account = stockDb.account(TRADER);
        StockPosition position = account.open("ore", "矿石指数", 1, 10L, 1_000L, 500L);

        boolean settled = StockService.freezeAndSettleForceClose(
                stockDb, account, position, 1_000L, StockTradeRecord.Type.STOP, null,
                wallet::applySettlement, wallet::isHealthy);
        assertFalse(settled);
        assertTrue(account.positions.isEmpty());
        assertEquals(1, account.pendingSettlements.size());
        long expectedProceeds = account.pendingSettlements.get(0).amount;
        UUID settlementId = account.pendingSettlements.get(0).id;

        NBTTagCompound unifiedSaved = wallet.writeToNBT(new NBTTagCompound());
        WalletDatabase reloadedWallet = new WalletDatabase(WalletDatabase.DATA_NAME);
        reloadedWallet.readFromNBT(unifiedSaved);
        assertTrue(reloadedWallet.isHealthy());
        StockDatabase reloadedStock = reloadedWallet.stockDatabase();
        StockAccount reloadedAccount = reloadedStock.account(TRADER);
        assertEquals(1, reloadedAccount.pendingSettlements.size());
        assertEquals(settlementId, reloadedAccount.pendingSettlements.get(0).id);

        assertTrue(reloadedWallet.withdraw(TRADER, 10_000L));
        assertTrue(StockService.settlePending(
                reloadedStock, reloadedAccount, null, reloadedWallet::applySettlement));
        assertTrue(reloadedAccount.pendingSettlements.isEmpty());
        assertEquals(1, reloadedAccount.notices.size());
        long afterSettle = reloadedWallet.tryGetBalance(TRADER).getAsLong();
        assertEquals(Long.MAX_VALUE - 10_050L + expectedProceeds, afterSettle);

        NBTTagCompound afterSave = reloadedWallet.writeToNBT(new NBTTagCompound());
        WalletDatabase finalWallet = new WalletDatabase(WalletDatabase.DATA_NAME);
        finalWallet.readFromNBT(afterSave);
        assertTrue(finalWallet.stockDatabase().account(TRADER).pendingSettlements.isEmpty());
        assertEquals(WalletDatabase.SettlementOutcome.ALREADY_APPLIED,
                finalWallet.applySettlement(settlementId, TRADER, expectedProceeds, true));
        assertEquals(OptionalLong.of(afterSettle), finalWallet.tryGetBalance(TRADER));
    }

    @Test
    void settlePendingPreservesConflictingEntryWithoutMutatingBalance() {
        WalletDatabase wallet = new WalletDatabase();
        UUID id = new UUID(11L, 22L);
        assertEquals(WalletDatabase.SettlementOutcome.APPLIED,
                wallet.applySettlement(id, TRADER, 100L, true));

        StockDatabase stockDb = wallet.stockDatabase();
        StockAccount account = stockDb.account(TRADER);
        account.pendingSettlements.add(new StockAccount.PendingSettlement(id, 500L, "conflict"));

        assertFalse(StockService.settlePending(stockDb, account, null, wallet::applySettlement));
        assertEquals(1, account.pendingSettlements.size());
        assertEquals(OptionalLong.of(100L), wallet.tryGetBalance(TRADER));
    }

    @Test
    void computeDisplayEquityClampsAtLongBoundsWithoutWrapping() {
        StockAccount account = new StockAccount(TRADER);
        account.pendingSettlements.add(new StockAccount.PendingSettlement(new UUID(1L, 2L), 1L, ""));

        assertEquals(Long.MAX_VALUE, StockService.computeDisplayEquity(Long.MAX_VALUE, account, 0L));
        assertEquals(Long.MIN_VALUE, StockService.computeDisplayEquity(0L, new StockAccount(TRADER), Long.MIN_VALUE));
    }

    @Test
    void forceCloseReportsOwnSuccessWhenUnrelatedOlderPendingFailsCap() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(TRADER, Long.MAX_VALUE - 50L));
        StockDatabase stockDb = wallet.stockDatabase();
        StockAccount account = stockDb.account(TRADER);
        UUID olderId = new UUID(88L, 99L);
        account.pendingSettlements.add(new StockAccount.PendingSettlement(olderId, 100L, "older-capped"));

        StockPosition position = account.open("ore", "矿石指数", 1, 1L, 100L, 10L);
        boolean thisSettled = StockService.freezeAndSettleForceClose(
                stockDb, account, position, 100L, StockTradeRecord.Type.STOP, null,
                wallet::applySettlement, wallet::isHealthy);

        assertTrue(thisSettled);
        assertEquals(1, account.pendingSettlements.size());
        assertEquals(olderId, account.pendingSettlements.get(0).id);
        assertEquals(1, account.notices.size());
        assertTrue(wallet.tryGetBalance(TRADER).getAsLong() > Long.MAX_VALUE - 50L);
    }
}
