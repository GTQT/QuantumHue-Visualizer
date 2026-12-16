package meowmel.quantumhue.stock;

import meowmel.quantumhue.market.WalletDatabase;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class StockDatabase extends WorldSavedData {

    public static final String DATA_NAME = "quantumhue_stock";

    private final WalletDatabase ownerWallet;
    private StockMarket market = new StockMarket();
    private final Map<UUID, StockAccount> accounts = new LinkedHashMap<>();
    private long sequence;

    public StockDatabase() {
        this((WalletDatabase) null);
    }

    public StockDatabase(String name) {
        super(name);
        this.ownerWallet = null;
    }

    public StockDatabase(WalletDatabase ownerWallet) {
        super(DATA_NAME);
        this.ownerWallet = ownerWallet;
    }

    public static StockDatabase get(World world) {
        WalletDatabase wallet = WalletDatabase.resolve(world);
        return wallet != null && wallet.isHealthy() ? wallet.stockDatabase() : null;
    }

    public StockMarket market() {
        return market;
    }

    public StockAccount account(UUID player) {
        return accounts.computeIfAbsent(player, StockAccount::new);
    }

    public StockAccount accountIfPresent(UUID player) {
        return accounts.get(player);
    }

    public Iterable<StockAccount> accounts() {
        return accounts.values();
    }

    public long nextSequence() {
        return ++sequence;
    }

    public void clearState() {
        sequence = 0L;
        accounts.clear();
        market = new StockMarket();
    }

    public NBTTagCompound writePayloadToNbt() {
        return writeToNBT(new NBTTagCompound());
    }

    public void replaceState(ParsedPayload parsed) {
        sequence = parsed.sequence;
        accounts.clear();
        market = new StockMarket();
        if (parsed.marketTag != null) {
            market.readFromNbt(parsed.marketTag);
        }
        accounts.putAll(parsed.accounts);
    }

    public static ParsedPayload parsePayloadStrict(NBTTagCompound nbt) {
        if (nbt == null) {
            return ParsedPayload.invalid("null stock compound");
        }
        if (!nbt.hasKey("seq", Constants.NBT.TAG_LONG)) {
            return ParsedPayload.invalid("missing or non-long stock seq");
        }
        long seq = nbt.getLong("seq");
        if (seq < 0L) {
            return ParsedPayload.invalid("negative stock seq: " + seq);
        }
        if (!nbt.hasKey("market", Constants.NBT.TAG_COMPOUND)) {
            return ParsedPayload.invalid("missing or non-compound stock market");
        }
        if (!nbt.hasKey("accounts", Constants.NBT.TAG_LIST)) {
            return ParsedPayload.invalid("missing or non-list stock accounts");
        }
        NBTBase rawAccounts = nbt.getTag("accounts");
        if (!(rawAccounts instanceof NBTTagList)) {
            return ParsedPayload.invalid("stock accounts tag is not NBTTagList");
        }
        NBTTagList accountList = (NBTTagList) rawAccounts;
        if (accountList.tagCount() > 0 && accountList.getTagType() != Constants.NBT.TAG_COMPOUND) {
            return ParsedPayload.invalid("stock accounts element type=" + accountList.getTagType());
        }

        Map<UUID, StockAccount> parsedAccounts = new LinkedHashMap<>();
        Set<UUID> seenPendingIds = new HashSet<>();
        for (int i = 0; i < accountList.tagCount(); i++) {
            NBTBase element = accountList.get(i);
            if (!(element instanceof NBTTagCompound)) {
                return ParsedPayload.invalid("non-compound stock account at index " + i);
            }
            StockAccount account = StockAccount.readFromNbtStrict((NBTTagCompound) element, seenPendingIds);
            if (account == null) {
                return ParsedPayload.invalid("invalid stock account or pending settlement at index " + i);
            }
            if (parsedAccounts.put(account.player, account) != null) {
                return ParsedPayload.invalid("duplicate stock account UUID at index " + i);
            }
        }

        return ParsedPayload.valid(seq, nbt.getCompoundTag("market").copy(), parsedAccounts);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        sequence = nbt.getLong("seq");
        accounts.clear();
        market = new StockMarket();
        if (nbt.hasKey("market")) {
            market.readFromNbt(nbt.getCompoundTag("market"));
        }
        NBTTagList list = nbt.getTagList("accounts", 10);
        for (NBTBase base : list) {
            StockAccount account = StockAccount.readFromNbt((NBTTagCompound) base);
            if (account != null) {
                accounts.put(account.player, account);
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setLong("seq", sequence);
        nbt.setTag("market", market.writeToNbt());
        NBTTagList list = new NBTTagList();
        for (StockAccount account : accounts.values()) {
            list.appendTag(account.writeToNbt());
        }
        nbt.setTag("accounts", list);
        return nbt;
    }

    @Override
    public void markDirty() {
        if (ownerWallet != null) {
            ownerWallet.markDirty();
        } else {
            super.markDirty();
        }
    }

    public static final class ParsedPayload {
        public final boolean valid;
        public final String error;
        final long sequence;
        final NBTTagCompound marketTag;
        final Map<UUID, StockAccount> accounts;

        private ParsedPayload(boolean valid, String error, long sequence,
                              NBTTagCompound marketTag, Map<UUID, StockAccount> accounts) {
            this.valid = valid;
            this.error = error;
            this.sequence = sequence;
            this.marketTag = marketTag;
            this.accounts = accounts;
        }

        static ParsedPayload valid(long sequence, NBTTagCompound marketTag, Map<UUID, StockAccount> accounts) {
            return new ParsedPayload(true, null, sequence, marketTag, accounts);
        }

        static ParsedPayload invalid(String error) {
            return new ParsedPayload(false, error, 0L, null, null);
        }
    }
}
