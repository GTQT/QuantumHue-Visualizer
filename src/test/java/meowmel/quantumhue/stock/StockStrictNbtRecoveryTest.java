package meowmel.quantumhue.stock;

import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.OptionalLong;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockStrictNbtRecoveryTest {

    private static final UUID TRADER = new UUID(901L, 902L);

    @ParameterizedTest
    @MethodSource("corruptedStockV2Payloads")
    void strictV2StockCorruptionFailsClosedAndPreservesRawSnapshot(NBTTagCompound corrupted) {
        NBTTagCompound expected = corrupted.copy();
        WalletDatabase loaded = new WalletDatabase(WalletDatabase.DATA_NAME);
        loaded.readFromNBT(corrupted);

        assertFalse(loaded.isHealthy());
        assertNull(loaded.stockDatabase());
        loaded.markDirty();
        assertFalse(loaded.isDirty());
        assertEquals(expected, loaded.writeToNBT(new NBTTagCompound()));
    }

    @Test
    void validEmptyPositionsAndPendingSettlementsLoadHealthy() {
        WalletDatabase source = new WalletDatabase();
        source.stockDatabase().account(TRADER);
        NBTTagCompound saved = source.writeToNBT(new NBTTagCompound());

        WalletDatabase loaded = new WalletDatabase(WalletDatabase.DATA_NAME);
        loaded.readFromNBT(saved);

        assertTrue(loaded.isHealthy());
        assertNotNull(loaded.stockDatabase());
        StockAccount account = loaded.stockDatabase().accountIfPresent(TRADER);
        assertNotNull(account);
        assertEquals(0L, account.escrow);
        assertTrue(account.positions.isEmpty());
        assertTrue(account.pendingSettlements.isEmpty());
    }

    @Test
    void voluntaryCloseReportsRejectedWhenOlderPendingConsumesWalletHeadroom() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(TRADER, Long.MAX_VALUE - 10L));
        StockDatabase stockDb = wallet.stockDatabase();
        StockAccount account = stockDb.account(TRADER);
        account.pendingSettlements.add(new StockAccount.PendingSettlement(new UUID(1L, 9L), 8L, "older"));
        StockPosition position = account.open("ore", "矿石指数", 1, 1L, 100L, 5L);

        WalletDatabase.SettlementOutcome outcome = StockService.settleVoluntaryWithApplier(
                stockDb, account, position, 1L, 100L, 5L, 0L, 0L, 5L,
                StockTradeRecord.Type.CLOSE, null, wallet::applySettlement);

        assertEquals(WalletDatabase.SettlementOutcome.REJECTED, outcome);
        assertTrue(account.positions.isEmpty());
        assertEquals(0L, account.escrow);
        assertEquals(OptionalLong.of(Long.MAX_VALUE - 2L), wallet.tryGetBalance(TRADER));
        assertEquals(1, account.pendingSettlements.size());
        assertEquals(5L, account.pendingSettlements.get(0).amount);
    }

    static Stream<NBTTagCompound> corruptedStockV2Payloads() {
        NBTTagCompound missingPendingKey = validWalletWithPosition();
        firstAccount(missingPendingKey).removeTag("pendingSettlements");

        NBTTagCompound missingPositionsKey = validWalletWithPosition();
        firstAccount(missingPositionsKey).removeTag("positions");

        NBTTagCompound wrongPositionsType = validWalletWithPosition();
        firstAccount(wrongPositionsType).setTag("positions", new NBTTagInt(7));

        NBTTagCompound nonPositiveQty = validWalletWithPosition();
        firstPosition(nonPositiveQty).setLong("q", 0L);

        NBTTagCompound unknownProduct = validWalletWithPosition();
        firstPosition(unknownProduct).setString("p", "nonexistent_index");

        NBTTagCompound escrowMismatch = validWalletWithPosition();
        firstAccount(escrowMismatch).setLong("esc", 999L);

        NBTTagCompound missingSeq = validWalletWithPosition();
        missingSeq.getCompoundTag("stock").removeTag("seq");

        return Stream.of(
                missingPendingKey,
                missingPositionsKey,
                wrongPositionsType,
                nonPositiveQty,
                unknownProduct,
                escrowMismatch,
                missingSeq);
    }

    private static NBTTagCompound validWalletWithPosition() {
        WalletDatabase source = new WalletDatabase();
        source.stockDatabase().account(TRADER).open("ore", "矿石指数", 1, 5L, 1_000L, 250L);
        return source.writeToNBT(new NBTTagCompound());
    }

    private static NBTTagCompound firstAccount(NBTTagCompound root) {
        return root.getCompoundTag("stock").getTagList("accounts", 10).getCompoundTagAt(0);
    }

    private static NBTTagCompound firstPosition(NBTTagCompound root) {
        return firstAccount(root).getTagList("positions", 10).getCompoundTagAt(0);
    }
}
