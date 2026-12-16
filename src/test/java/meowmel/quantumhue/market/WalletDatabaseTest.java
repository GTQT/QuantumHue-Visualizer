package meowmel.quantumhue.market;

import meowmel.quantumhue.stock.StockDatabase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.OptionalLong;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletDatabaseTest {

    private static final UUID ALICE = new UUID(1L, 2L);
    private static final UUID BOB = new UUID(3L, 4L);

    @Test
    void uninitializedNameConstructorRefusesAllOperationsAndDirtying() {
        WalletDatabase wallet = new WalletDatabase(WalletDatabase.DATA_NAME);

        assertFalse(wallet.isHealthy());
        assertFalse(wallet.hasAccount(ALICE));
        assertFalse(wallet.tryGetBalance(ALICE).isPresent());
        assertFalse(wallet.setBalance(ALICE, 100L));
        assertFalse(wallet.deposit(ALICE, 10L));
        assertFalse(wallet.withdraw(ALICE, 0L));
        assertFalse(wallet.transfer(ALICE, BOB, 0L));
        assertEquals(WalletDatabase.SettlementOutcome.REJECTED,
                wallet.applySettlement(new UUID(7L, 8L), ALICE, 10L, true));
        wallet.markDirty();
        assertFalse(wallet.isDirty());
        assertTrue(wallet.writeToNBT(new NBTTagCompound()).isEmpty());
    }

    @Test
    void newAccountStartsAtZeroAndNoOpDoesNotMarkDirty() {
        WalletDatabase wallet = new WalletDatabase();

        assertTrue(wallet.isHealthy());
        assertEquals(OptionalLong.of(0L), wallet.tryGetBalance(ALICE));
        assertTrue(wallet.setBalance(ALICE, 0L));
        assertTrue(wallet.deposit(ALICE, 0L));
        assertTrue(wallet.withdraw(ALICE, 0L));
        assertTrue(wallet.transfer(ALICE, BOB, 0L));
        assertFalse(wallet.isDirty());
    }

    @Test
    void rejectsNegativeAmountsAndNullAccounts() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(ALICE, 100L));
        wallet.setDirty(false);

        assertFalse(wallet.setBalance(ALICE, -1L));
        assertFalse(wallet.deposit(ALICE, -5L));
        assertFalse(wallet.deposit(ALICE, Long.MIN_VALUE));
        assertFalse(wallet.withdraw(ALICE, -1L));
        assertFalse(wallet.transfer(ALICE, BOB, -1L));
        assertFalse(wallet.tryGetBalance(null).isPresent());
        assertFalse(wallet.deposit(null, 10L));
        assertFalse(wallet.transfer(null, BOB, 10L));
        assertEquals(OptionalLong.of(100L), wallet.tryGetBalance(ALICE));
        assertFalse(wallet.isDirty());
    }

    @Test
    void rejectsDepositOverflowAndInsufficientWithdrawWithoutMutation() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(ALICE, Long.MAX_VALUE));
        assertTrue(wallet.setBalance(BOB, 50L));
        wallet.setDirty(false);

        assertFalse(wallet.deposit(ALICE, 1L));
        assertFalse(wallet.withdraw(BOB, 51L));
        assertEquals(OptionalLong.of(Long.MAX_VALUE), wallet.tryGetBalance(ALICE));
        assertEquals(OptionalLong.of(50L), wallet.tryGetBalance(BOB));
        assertFalse(wallet.isDirty());
    }

    @Test
    void transferIsAtomicAndRollsBackOnOverflowOrSelfTransfer() {
        WalletDatabase wallet = new WalletDatabase();
        assertTrue(wallet.setBalance(ALICE, 500L));
        assertTrue(wallet.setBalance(BOB, Long.MAX_VALUE - 10L));
        wallet.setDirty(false);

        assertFalse(wallet.transfer(ALICE, ALICE, 10L));
        assertFalse(wallet.transfer(ALICE, ALICE, 0L));
        assertFalse(wallet.transfer(ALICE, BOB, 11L));
        assertFalse(wallet.transfer(ALICE, BOB, 501L));
        assertEquals(OptionalLong.of(500L), wallet.tryGetBalance(ALICE));
        assertEquals(OptionalLong.of(Long.MAX_VALUE - 10L), wallet.tryGetBalance(BOB));
        assertFalse(wallet.isDirty());

        assertTrue(wallet.transfer(ALICE, BOB, 10L));
        assertEquals(OptionalLong.of(490L), wallet.tryGetBalance(ALICE));
        assertEquals(OptionalLong.of(Long.MAX_VALUE), wallet.tryGetBalance(BOB));
        assertTrue(wallet.isDirty());
    }

    @Test
    void nbtRoundTripPreservesHealthyBalances() {
        WalletDatabase source = new WalletDatabase();
        assertTrue(source.deposit(ALICE, 12_345L));
        assertTrue(source.setBalance(BOB, Long.MAX_VALUE));
        NBTTagCompound saved = source.writeToNBT(new NBTTagCompound());

        WalletDatabase loaded = new WalletDatabase();
        loaded.readFromNBT(saved);

        assertTrue(loaded.isHealthy());
        assertEquals(OptionalLong.of(12_345L), loaded.tryGetBalance(ALICE));
        assertEquals(OptionalLong.of(Long.MAX_VALUE), loaded.tryGetBalance(BOB));

        WalletDatabase emptyLoaded = new WalletDatabase();
        emptyLoaded.readFromNBT(new WalletDatabase().writeToNBT(new NBTTagCompound()));
        assertTrue(emptyLoaded.isHealthy());
        assertEquals(OptionalLong.of(0L), emptyLoaded.tryGetBalance(ALICE));
    }

    @ParameterizedTest
    @MethodSource("corruptedTags")
    void corruptedNbtEntersFaultStateAndRefusesOverwrite(NBTTagCompound badNbt) {
        NBTTagCompound originalCopy = badNbt.copy();
        WalletDatabase wallet = new WalletDatabase();
        wallet.readFromNBT(badNbt);

        assertFalse(wallet.isHealthy());
        assertFalse(wallet.tryGetBalance(ALICE).isPresent());
        assertFalse(wallet.setBalance(ALICE, 10L));
        assertFalse(wallet.deposit(ALICE, 0L));
        assertFalse(wallet.withdraw(ALICE, 0L));
        assertFalse(wallet.transfer(ALICE, BOB, 0L));
        wallet.markDirty();
        assertFalse(wallet.isDirty());
        assertEquals(originalCopy, wallet.writeToNBT(new NBTTagCompound()));
    }

    static Stream<NBTTagCompound> corruptedTags() {
        NBTTagCompound badSchema = new NBTTagCompound();
        badSchema.setInteger("schemaVersion", 99);
        badSchema.setTag("balances", new NBTTagList());

        NBTTagCompound negativeBalance = rootWithEntries(entry(ALICE, -1L));

        NBTTagCompound duplicateUuid = rootWithEntries(entry(ALICE, 10L), entry(ALICE, 20L));

        NBTTagCompound wrongFieldType = new NBTTagCompound();
        wrongFieldType.setLong("uuidMost", ALICE.getMostSignificantBits());
        wrongFieldType.setLong("uuidLeast", ALICE.getLeastSignificantBits());
        wrongFieldType.setTag("balance", new NBTTagInt(42));
        NBTTagCompound nonLongBalance = rootWithEntries(wrongFieldType);

        NBTTagCompound missingField = new NBTTagCompound();
        missingField.setLong("uuidMost", ALICE.getMostSignificantBits());
        missingField.setLong("balance", 5L);
        NBTTagCompound missingLeast = rootWithEntries(missingField);

        return Stream.of(badSchema, negativeBalance, duplicateUuid, nonLongBalance, missingLeast);
    }

    private static NBTTagCompound rootWithEntries(NBTTagCompound... entries) {
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("schemaVersion", WalletDatabase.SCHEMA_VERSION);
        NBTTagList list = new NBTTagList();
        for (NBTTagCompound entry : entries) {
            list.appendTag(entry);
        }
        root.setTag("balances", list);
        root.setTag("appliedSettlements", new NBTTagList());
        root.setTag("stock", new StockDatabase().writePayloadToNbt());
        return root;
    }

    private static NBTTagCompound entry(UUID id, long balance) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("uuidMost", id.getMostSignificantBits());
        tag.setLong("uuidLeast", id.getLeastSignificantBits());
        tag.setLong("balance", balance);
        return tag;
    }
}
