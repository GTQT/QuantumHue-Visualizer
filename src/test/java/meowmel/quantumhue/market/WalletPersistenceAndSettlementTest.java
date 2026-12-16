package meowmel.quantumhue.market;

import meowmel.quantumhue.stock.StockAccount;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletPersistenceAndSettlementTest {

    private static final UUID ALICE = new UUID(101L, 202L);
    private static final UUID BOB = new UUID(203L, 204L);
    private static final UUID SETTLEMENT_1 = new UUID(303L, 404L);
    private static final UUID SETTLEMENT_2 = new UUID(505L, 606L);

    @Test
    void truncatedWalletDatStaysUnhealthyAndUntouchedOnSave() throws IOException {
        Path tempDir = Files.createTempDirectory("qh-wallet-trunc-");
        Path walletFile = tempDir.resolve(WalletDatabase.DATA_NAME + ".dat");
        tempDir.toFile().deleteOnExit();
        walletFile.toFile().deleteOnExit();
        byte[] truncatedGzip = new byte[]{0x1f, (byte) 0x8b, 0x08, 0x00, 0x01, 0x02};
        Files.write(walletFile, truncatedGzip);
        try {
            ISaveHandler handler = tempSaveHandler(tempDir);
            MapStorage storage = new MapStorage(handler);
            WalletDatabase loaded = WalletDatabase.resolve(storage, handler);

            assertNotNull(loaded);
            assertFalse(loaded.isHealthy());
            assertNull(loaded.stockDatabase());
            assertFalse(loaded.deposit(ALICE, 100L));
            assertFalse(loaded.isDirty());
            storage.saveAllData();
            assertArrayEquals(truncatedGzip, Files.readAllBytes(walletFile));
        } finally {
            tryDeleteQuietly(walletFile);
            tryDeleteQuietly(tempDir);
        }
    }

    @Test
    void corruptedSchemaWalletDatStaysUnhealthyAndUntouchedOnSave(@TempDir Path tempDir) throws IOException {
        File walletFile = tempDir.resolve(WalletDatabase.DATA_NAME + ".dat").toFile();
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound badData = new NBTTagCompound();
        badData.setInteger("schemaVersion", 99);
        badData.setTag("balances", new NBTTagList());
        root.setTag("data", badData);
        try (FileOutputStream out = new FileOutputStream(walletFile)) {
            CompressedStreamTools.writeCompressed(root, out);
        }
        byte[] originalBytes = Files.readAllBytes(walletFile.toPath());

        ISaveHandler handler = tempSaveHandler(tempDir);
        MapStorage storage = new MapStorage(handler);
        WalletDatabase loaded = WalletDatabase.resolve(storage, handler);

        assertNotNull(loaded);
        assertFalse(loaded.isHealthy());
        assertNull(loaded.stockDatabase());
        assertFalse(loaded.deposit(ALICE, 10L));
        storage.saveAllData();
        assertArrayEquals(originalBytes, Files.readAllBytes(walletFile.toPath()));
    }

    @Test
    void applySettlementIsIdempotentAndDetectsReceiptConflicts() {
        WalletDatabase wallet = new WalletDatabase();
        assertEquals(WalletDatabase.SettlementOutcome.APPLIED,
                wallet.applySettlement(SETTLEMENT_1, ALICE, 100L, true));
        assertEquals(WalletDatabase.SettlementOutcome.ALREADY_APPLIED,
                wallet.applySettlement(SETTLEMENT_1, ALICE, 100L, true));
        assertEquals(WalletDatabase.SettlementOutcome.CONFLICT,
                wallet.applySettlement(SETTLEMENT_1, ALICE, 500L, true));
        assertEquals(WalletDatabase.SettlementOutcome.CONFLICT,
                wallet.applySettlement(SETTLEMENT_1, BOB, 100L, true));
        assertEquals(WalletDatabase.SettlementOutcome.CONFLICT,
                wallet.applySettlement(SETTLEMENT_1, ALICE, 100L, false));
        assertEquals(OptionalLong.of(100L), wallet.tryGetBalance(ALICE));
        assertEquals(OptionalLong.of(0L), wallet.tryGetBalance(BOB));

        NBTTagCompound saved = wallet.writeToNBT(new NBTTagCompound());
        WalletDatabase reloaded = new WalletDatabase(WalletDatabase.DATA_NAME);
        reloaded.readFromNBT(saved);
        assertTrue(reloaded.isHealthy());
        assertEquals(WalletDatabase.SettlementOutcome.ALREADY_APPLIED,
                reloaded.applySettlement(SETTLEMENT_1, ALICE, 100L, true));
        assertEquals(WalletDatabase.SettlementOutcome.CONFLICT,
                reloaded.applySettlement(SETTLEMENT_1, ALICE, 500L, true));
    }

    @Test
    void applySettlementRejectsOverflowAndClampsDebitOnlyWhenRequested() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(ALICE, Long.MAX_VALUE - 5L));

        assertEquals(WalletDatabase.SettlementOutcome.REJECTED,
                wallet.applySettlement(SETTLEMENT_1, ALICE, 10L, true));
        assertTrue(wallet.withdraw(ALICE, 100L));
        assertEquals(WalletDatabase.SettlementOutcome.APPLIED,
                wallet.applySettlement(SETTLEMENT_1, ALICE, 10L, true));

        assertTrue(wallet.setBalance(ALICE, 20L));
        assertEquals(WalletDatabase.SettlementOutcome.REJECTED,
                wallet.applySettlement(SETTLEMENT_2, ALICE, -50L, false));
        assertEquals(WalletDatabase.SettlementOutcome.APPLIED,
                wallet.applySettlement(SETTLEMENT_2, ALICE, -50L, true));
        assertEquals(OptionalLong.of(0L), wallet.tryGetBalance(ALICE));
    }

    @Test
    void corruptedPendingSettlementInV2NbtLocksWalletAndPreservesRawSnapshot() {
        WalletDatabase source = new WalletDatabase();
        source.stockDatabase().account(ALICE).pendingSettlements.add(
                new StockAccount.PendingSettlement(SETTLEMENT_1, 50L, "ok"));
        NBTTagCompound missingAmountNbt = source.writeToNBT(new NBTTagCompound());
        missingAmountNbt.getCompoundTag("stock").getTagList("accounts", 10).getCompoundTagAt(0)
                .getTagList("pendingSettlements", 10).getCompoundTagAt(0).removeTag("amount");
        assertCorruptedPreserved(missingAmountNbt);

        NBTTagCompound dupIdNbt = source.writeToNBT(new NBTTagCompound());
        NBTTagList pendingList = dupIdNbt.getCompoundTag("stock").getTagList("accounts", 10)
                .getCompoundTagAt(0).getTagList("pendingSettlements", 10);
        pendingList.appendTag(pendingList.getCompoundTagAt(0).copy());
        assertCorruptedPreserved(dupIdNbt);
    }

    private static void assertCorruptedPreserved(NBTTagCompound badNbt) {
        NBTTagCompound expected = badNbt.copy();
        WalletDatabase loaded = new WalletDatabase(WalletDatabase.DATA_NAME);
        loaded.readFromNBT(badNbt);

        assertFalse(loaded.isHealthy());
        assertNull(loaded.stockDatabase());
        loaded.markDirty();
        assertFalse(loaded.isDirty());
        assertEquals(expected, loaded.writeToNBT(new NBTTagCompound()));
    }

    private static void tryDeleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            path.toFile().deleteOnExit();
        }
    }

    private static ISaveHandler tempSaveHandler(Path dir) {
        return (ISaveHandler) Proxy.newProxyInstance(
                ISaveHandler.class.getClassLoader(),
                new Class<?>[]{ISaveHandler.class},
                (proxy, method, args) -> {
                    if ("getMapFileFromName".equals(method.getName())) {
                        return dir.resolve(args[0] + ".dat").toFile();
                    }
                    return "getWorldDirectory".equals(method.getName()) ? dir.toFile() : null;
                });
    }
}
