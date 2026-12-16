package meowmel.quantumhue.market;

import meowmel.quantumhue.QuantumHue;
import meowmel.quantumhue.stock.StockDatabase;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

public class WalletDatabase extends WorldSavedData {

    public static final String DATA_NAME = "quantumhue_wallet";
    public static final int SCHEMA_VERSION = 2;

    private static final String KEY_SCHEMA_VERSION = "schemaVersion";
    private static final String KEY_BALANCES = "balances";
    private static final String KEY_APPLIED_SETTLEMENTS = "appliedSettlements";
    private static final String KEY_STOCK = "stock";
    private static final String KEY_UUID_MOST = "uuidMost";
    private static final String KEY_UUID_LEAST = "uuidLeast";
    private static final String KEY_ACCOUNT_MOST = "accountMost";
    private static final String KEY_ACCOUNT_LEAST = "accountLeast";
    private static final String KEY_DELTA = "delta";
    private static final String KEY_CLAMP_DEBIT = "clampDebit";
    private static final String KEY_BALANCE = "balance";

    enum State {
        UNINITIALIZED,
        HEALTHY,
        CORRUPTED
    }

    public enum SettlementOutcome {
        APPLIED,
        ALREADY_APPLIED,
        CONFLICT,
        REJECTED
    }

    public static final class SettlementReceipt {
        public final UUID account;
        public final long delta;
        public final boolean clampDebitToZero;

        public SettlementReceipt(UUID account, long delta, boolean clampDebitToZero) {
            this.account = account;
            this.delta = delta;
            this.clampDebitToZero = clampDebitToZero;
        }

        boolean matches(UUID otherAccount, long otherDelta, boolean otherClamp) {
            return account.equals(otherAccount) && delta == otherDelta && clampDebitToZero == otherClamp;
        }
    }

    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<UUID, SettlementReceipt> appliedSettlements = new LinkedHashMap<>();
    private final StockDatabase stockDatabase = new StockDatabase(this);
    private State state;
    private NBTTagCompound rawCorruptedSnapshot;

    public WalletDatabase() {
        super(DATA_NAME);
        this.state = State.HEALTHY;
    }

    public WalletDatabase(String name) {
        super(name);
        this.state = State.UNINITIALIZED;
    }

    public static WalletDatabase resolve(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        return resolve(world.getMinecraftServer());
    }

    public static WalletDatabase resolveCurrentServer() {
        return resolve(FMLCommonHandler.instance().getMinecraftServerInstance());
    }

    private static WalletDatabase resolve(MinecraftServer server) {
        if (server == null || server.worlds == null || server.worlds.length == 0) {
            return null;
        }
        World overworld = server.getWorld(0);
        if (overworld == null || overworld.isRemote) {
            return null;
        }
        return resolve(overworld.getMapStorage(), overworld.getSaveHandler());
    }

    static WalletDatabase resolve(MapStorage storage, ISaveHandler saveHandler) {
        if (storage == null) {
            return null;
        }
        WorldSavedData existing = storage.getOrLoadData(WalletDatabase.class, DATA_NAME);
        if (existing instanceof WalletDatabase) {
            return (WalletDatabase) existing;
        }
        if (existing != null) {
            QuantumHue.LOGGER.error("[Wallet] Unexpected WorldSavedData type for {}: {}",
                    DATA_NAME, existing.getClass().getName());
            return null;
        }
        File mapFile = saveHandler == null ? null : saveHandler.getMapFileFromName(DATA_NAME);
        if (mapFile != null && mapFile.exists()) {
            QuantumHue.LOGGER.error("[Wallet] Refusing to overwrite existing unreadable wallet file: {}",
                    mapFile.getAbsolutePath());
            return null;
        }
        WalletDatabase created = new WalletDatabase();
        storage.setData(DATA_NAME, created);
        return created;
    }

    public boolean isHealthy() {
        return state == State.HEALTHY;
    }

    public StockDatabase stockDatabase() {
        return state == State.HEALTHY ? stockDatabase : null;
    }

    public boolean hasAccount(UUID account) {
        return state == State.HEALTHY && account != null && balances.containsKey(account);
    }

    public OptionalLong tryGetBalance(UUID account) {
        if (state != State.HEALTHY || account == null) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(balances.getOrDefault(account, 0L));
    }

    public boolean setBalance(UUID account, long amount) {
        if (state != State.HEALTHY || account == null || amount < 0L) {
            return false;
        }
        long current = balances.getOrDefault(account, 0L);
        if (current == amount) {
            return true;
        }
        balances.put(account, amount);
        markDirty();
        return true;
    }

    public boolean deposit(UUID account, long delta) {
        if (state != State.HEALTHY || account == null || delta < 0L) {
            return false;
        }
        if (delta == 0L) {
            return true;
        }
        long current = balances.getOrDefault(account, 0L);
        if (delta > Long.MAX_VALUE - current) {
            return false;
        }
        balances.put(account, current + delta);
        markDirty();
        return true;
    }

    public boolean withdraw(UUID account, long delta) {
        if (state != State.HEALTHY || account == null || delta < 0L) {
            return false;
        }
        if (delta == 0L) {
            return true;
        }
        long current = balances.getOrDefault(account, 0L);
        if (delta > current) {
            return false;
        }
        balances.put(account, current - delta);
        markDirty();
        return true;
    }

    public boolean transfer(UUID from, UUID to, long amount) {
        if (state != State.HEALTHY || from == null || to == null || amount < 0L || from.equals(to)) {
            return false;
        }
        long fromBalance = balances.getOrDefault(from, 0L);
        if (fromBalance < amount) {
            return false;
        }
        long toBalance = balances.getOrDefault(to, 0L);
        if (amount > Long.MAX_VALUE - toBalance) {
            return false;
        }
        if (amount == 0L) {
            return true;
        }
        balances.put(from, fromBalance - amount);
        balances.put(to, toBalance + amount);
        markDirty();
        return true;
    }

    public SettlementOutcome applySettlement(UUID settlementId, UUID account, long delta, boolean clampDebitToZero) {
        if (state != State.HEALTHY || settlementId == null || account == null) {
            return SettlementOutcome.REJECTED;
        }
        SettlementReceipt existing = appliedSettlements.get(settlementId);
        if (existing != null) {
            if (existing.matches(account, delta, clampDebitToZero)) {
                return SettlementOutcome.ALREADY_APPLIED;
            }
            QuantumHue.LOGGER.error(
                    "[Wallet] Settlement receipt conflict for {}: existing=({}, {}, {}) requested=({}, {}, {})",
                    settlementId, existing.account, existing.delta, existing.clampDebitToZero,
                    account, delta, clampDebitToZero);
            return SettlementOutcome.CONFLICT;
        }
        long current = balances.getOrDefault(account, 0L);
        if (delta == 0L) {
            appliedSettlements.put(settlementId, new SettlementReceipt(account, delta, clampDebitToZero));
            markDirty();
            return SettlementOutcome.APPLIED;
        }
        if (delta > 0L) {
            if (delta > Long.MAX_VALUE - current) {
                return SettlementOutcome.REJECTED;
            }
            balances.put(account, current + delta);
            appliedSettlements.put(settlementId, new SettlementReceipt(account, delta, clampDebitToZero));
            markDirty();
            return SettlementOutcome.APPLIED;
        }
        long abs;
        try {
            abs = Math.negateExact(delta);
        } catch (ArithmeticException overflow) {
            return SettlementOutcome.REJECTED;
        }
        long debit;
        if (clampDebitToZero) {
            debit = Math.min(current, abs);
        } else {
            if (abs > current) {
                return SettlementOutcome.REJECTED;
            }
            debit = abs;
        }
        if (debit > 0L) {
            balances.put(account, current - debit);
        }
        appliedSettlements.put(settlementId, new SettlementReceipt(account, delta, clampDebitToZero));
        markDirty();
        return SettlementOutcome.APPLIED;
    }

    @Override
    public void markDirty() {
        if (state == State.HEALTHY) {
            super.markDirty();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        state = State.CORRUPTED;
        balances.clear();
        appliedSettlements.clear();
        stockDatabase.clearState();
        rawCorruptedSnapshot = null;

        if (nbt == null) {
            failCorruption(null, "null root NBT");
            return;
        }
        if (!nbt.hasKey(KEY_SCHEMA_VERSION, Constants.NBT.TAG_INT)) {
            failCorruption(nbt, "missing or non-int schemaVersion");
            return;
        }
        int schemaVersion = nbt.getInteger(KEY_SCHEMA_VERSION);
        if (schemaVersion != SCHEMA_VERSION) {
            failCorruption(nbt, "unsupported schemaVersion=" + schemaVersion);
            return;
        }

        Map<UUID, Long> parsedBalances = parseBalances(nbt);
        if (parsedBalances == null) {
            return;
        }
        Map<UUID, SettlementReceipt> parsedSettlements = parseSettlements(nbt);
        if (parsedSettlements == null) {
            return;
        }
        if (!nbt.hasKey(KEY_STOCK, Constants.NBT.TAG_COMPOUND)) {
            failCorruption(nbt, "missing or non-compound stock");
            return;
        }
        StockDatabase.ParsedPayload parsedStock = StockDatabase.parsePayloadStrict(nbt.getCompoundTag(KEY_STOCK));
        if (!parsedStock.valid) {
            failCorruption(nbt, "invalid stock payload: " + parsedStock.error);
            return;
        }

        balances.putAll(parsedBalances);
        appliedSettlements.putAll(parsedSettlements);
        stockDatabase.replaceState(parsedStock);
        state = State.HEALTHY;
    }

    private Map<UUID, Long> parseBalances(NBTTagCompound nbt) {
        if (!nbt.hasKey(KEY_BALANCES, Constants.NBT.TAG_LIST)) {
            failCorruption(nbt, "missing or non-list balances");
            return null;
        }
        NBTBase rawList = nbt.getTag(KEY_BALANCES);
        if (!(rawList instanceof NBTTagList)) {
            failCorruption(nbt, "balances tag is not NBTTagList");
            return null;
        }
        NBTTagList list = (NBTTagList) rawList;
        if (list.tagCount() > 0 && list.getTagType() != Constants.NBT.TAG_COMPOUND) {
            failCorruption(nbt, "balances list element type=" + list.getTagType());
            return null;
        }
        Map<UUID, Long> parsed = new HashMap<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTBase element = list.get(i);
            if (!(element instanceof NBTTagCompound)) {
                failCorruption(nbt, "non-compound balance entry at index " + i);
                return null;
            }
            NBTTagCompound entry = (NBTTagCompound) element;
            if (!entry.hasKey(KEY_UUID_MOST, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_UUID_LEAST, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_BALANCE, Constants.NBT.TAG_LONG)) {
                failCorruption(nbt, "missing or non-long fields at index " + i);
                return null;
            }
            long balance = entry.getLong(KEY_BALANCE);
            if (balance < 0L) {
                failCorruption(nbt, "negative balance at index " + i + ": " + balance);
                return null;
            }
            UUID account = new UUID(entry.getLong(KEY_UUID_MOST), entry.getLong(KEY_UUID_LEAST));
            if (parsed.put(account, balance) != null) {
                failCorruption(nbt, "duplicate UUID at index " + i + ": " + account);
                return null;
            }
        }
        return parsed;
    }

    private Map<UUID, SettlementReceipt> parseSettlements(NBTTagCompound nbt) {
        if (!nbt.hasKey(KEY_APPLIED_SETTLEMENTS, Constants.NBT.TAG_LIST)) {
            failCorruption(nbt, "missing or non-list appliedSettlements");
            return null;
        }
        NBTBase rawList = nbt.getTag(KEY_APPLIED_SETTLEMENTS);
        if (!(rawList instanceof NBTTagList)) {
            failCorruption(nbt, "appliedSettlements tag is not NBTTagList");
            return null;
        }
        NBTTagList list = (NBTTagList) rawList;
        if (list.tagCount() > 0 && list.getTagType() != Constants.NBT.TAG_COMPOUND) {
            failCorruption(nbt, "appliedSettlements element type=" + list.getTagType());
            return null;
        }
        Map<UUID, SettlementReceipt> parsed = new LinkedHashMap<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTBase element = list.get(i);
            if (!(element instanceof NBTTagCompound)) {
                failCorruption(nbt, "non-compound settlement entry at index " + i);
                return null;
            }
            NBTTagCompound entry = (NBTTagCompound) element;
            if (!entry.hasKey(KEY_UUID_MOST, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_UUID_LEAST, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_ACCOUNT_MOST, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_ACCOUNT_LEAST, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_DELTA, Constants.NBT.TAG_LONG)
                    || !entry.hasKey(KEY_CLAMP_DEBIT, Constants.NBT.TAG_BYTE)) {
                failCorruption(nbt, "missing or invalid settlement fields at index " + i);
                return null;
            }
            byte clampByte = entry.getByte(KEY_CLAMP_DEBIT);
            if (clampByte != 0 && clampByte != 1) {
                failCorruption(nbt, "invalid clampDebit byte at index " + i + ": " + clampByte);
                return null;
            }
            UUID settlementId = new UUID(entry.getLong(KEY_UUID_MOST), entry.getLong(KEY_UUID_LEAST));
            UUID account = new UUID(entry.getLong(KEY_ACCOUNT_MOST), entry.getLong(KEY_ACCOUNT_LEAST));
            SettlementReceipt receipt = new SettlementReceipt(account, entry.getLong(KEY_DELTA), clampByte == 1);
            if (parsed.put(settlementId, receipt) != null) {
                failCorruption(nbt, "duplicate settlement UUID at index " + i + ": " + settlementId);
                return null;
            }
        }
        return parsed;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        if (state != State.HEALTHY) {
            if (rawCorruptedSnapshot != null) {
                for (String key : rawCorruptedSnapshot.getKeySet()) {
                    nbt.setTag(key, rawCorruptedSnapshot.getTag(key).copy());
                }
            }
            return nbt;
        }
        nbt.setInteger(KEY_SCHEMA_VERSION, SCHEMA_VERSION);
        NBTTagList balanceList = new NBTTagList();
        for (Map.Entry<UUID, Long> entry : balances.entrySet()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong(KEY_UUID_MOST, entry.getKey().getMostSignificantBits());
            tag.setLong(KEY_UUID_LEAST, entry.getKey().getLeastSignificantBits());
            tag.setLong(KEY_BALANCE, entry.getValue());
            balanceList.appendTag(tag);
        }
        nbt.setTag(KEY_BALANCES, balanceList);

        NBTTagList settlementList = new NBTTagList();
        for (Map.Entry<UUID, SettlementReceipt> entry : appliedSettlements.entrySet()) {
            SettlementReceipt receipt = entry.getValue();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong(KEY_UUID_MOST, entry.getKey().getMostSignificantBits());
            tag.setLong(KEY_UUID_LEAST, entry.getKey().getLeastSignificantBits());
            tag.setLong(KEY_ACCOUNT_MOST, receipt.account.getMostSignificantBits());
            tag.setLong(KEY_ACCOUNT_LEAST, receipt.account.getLeastSignificantBits());
            tag.setLong(KEY_DELTA, receipt.delta);
            tag.setByte(KEY_CLAMP_DEBIT, (byte) (receipt.clampDebitToZero ? 1 : 0));
            settlementList.appendTag(tag);
        }
        nbt.setTag(KEY_APPLIED_SETTLEMENTS, settlementList);
        nbt.setTag(KEY_STOCK, stockDatabase.writePayloadToNbt());
        return nbt;
    }

    private void failCorruption(NBTTagCompound nbt, String reason) {
        state = State.CORRUPTED;
        balances.clear();
        appliedSettlements.clear();
        stockDatabase.clearState();
        rawCorruptedSnapshot = nbt == null ? null : nbt.copy();
        QuantumHue.LOGGER.error("[Wallet] Refusing corrupted wallet NBT ({}): {}", DATA_NAME, reason);
    }
}
