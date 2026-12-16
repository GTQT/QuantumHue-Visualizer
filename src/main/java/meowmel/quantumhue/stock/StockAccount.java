package meowmel.quantumhue.stock;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 一个玩家的交易账户。
 *
 * <p>钱包余额不在这里：它始终以 {@code EconomyBridge} 读到的实时值为准，账户只保存
 * “已经冻结的保证金”、持仓、记录和离线通知。这样别的模组直接改钱也不会与账户对不上。
 */
public final class StockAccount {

    public final UUID player;
    /** 冻结的保证金合计（分）。 */
    public long escrow;
    /** 离线期间已经结算、尚未写回钱包的现金（分），登录时补记。 */
    public long pendingCash;
    public long nextPositionId = 1L;
    public final List<StockPosition> positions = new ArrayList<>();
    public final List<StockTradeRecord> records = new ArrayList<>();
    /** 玩家离线期间发生的强平/保护触发，登录时逐条补发。 */
    public final List<String> notices = new ArrayList<>();
    public final List<PendingSettlement> pendingSettlements = new ArrayList<>();

    public static final class PendingSettlement {
        public final UUID id;
        public final long amount;
        public final String summary;

        public PendingSettlement(UUID id, long amount, String summary) {
            this.id = id;
            this.amount = amount;
            this.summary = summary == null ? "" : summary;
        }

        public NBTTagCompound writeToNbt() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("idMost", id.getMostSignificantBits());
            tag.setLong("idLeast", id.getLeastSignificantBits());
            tag.setLong("amount", amount);
            if (!summary.isEmpty()) {
                tag.setString("summary", summary);
            }
            return tag;
        }

        public static PendingSettlement readFromNbt(NBTTagCompound tag) {
            if (!tag.hasKey("idMost", Constants.NBT.TAG_LONG)
                    || !tag.hasKey("idLeast", Constants.NBT.TAG_LONG)
                    || !tag.hasKey("amount", Constants.NBT.TAG_LONG)) {
                return null;
            }
            if (tag.hasKey("summary") && !tag.hasKey("summary", Constants.NBT.TAG_STRING)) {
                return null;
            }
            UUID id = new UUID(tag.getLong("idMost"), tag.getLong("idLeast"));
            String summary = tag.hasKey("summary") ? tag.getString("summary") : "";
            return new PendingSettlement(id, tag.getLong("amount"), summary);
        }
    }

    public StockAccount(UUID player) {
        this.player = player;
    }

    public StockPosition position(long id) {
        for (StockPosition position : positions) {
            if (position.id == id) {
                return position;
            }
        }
        return null;
    }

    /** 某品种某方向的持仓张数合计，用于限仓检查。 */
    public long totalQuantity(String productId, int direction) {
        long total = 0L;
        for (StockPosition position : positions) {
            if (position.productId.equals(productId) && position.direction == direction) {
                total += position.quantity;
            }
        }
        return total;
    }

    public StockPosition open(String productId, String productName, int direction, long quantity,
                              long entryPrice, long margin) {
        StockPosition position = new StockPosition();
        position.id = nextPositionId++;
        position.productId = productId;
        position.productName = productName;
        position.direction = direction;
        position.quantity = quantity;
        position.entryPrice = entryPrice;
        position.margin = margin;
        position.openedAt = System.currentTimeMillis();
        positions.add(position);
        escrow += margin;
        return position;
    }

    public void addRecord(StockTradeRecord record) {
        records.add(0, record);
        while (records.size() > StockConfig.MAX_RECORDS) {
            records.remove(records.size() - 1);
        }
    }

    public void addNotice(String notice) {
        if (notice == null || notice.isEmpty()) {
            return;
        }
        notices.add(notice);
        while (notices.size() > StockConfig.MAX_NOTICES) {
            notices.remove(0);
        }
    }

    public NBTTagCompound writeToNbt() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("u", player.toString());
        tag.setLong("esc", escrow);
        tag.setLong("cash", pendingCash);
        tag.setLong("next", nextPositionId);

        NBTTagList positionList = new NBTTagList();
        for (StockPosition position : positions) {
            positionList.appendTag(position.writeToNbt());
        }
        tag.setTag("positions", positionList);

        NBTTagList recordList = new NBTTagList();
        for (StockTradeRecord record : records) {
            recordList.appendTag(record.writeToNbt());
        }
        tag.setTag("records", recordList);

        NBTTagList noticeList = new NBTTagList();
        for (String notice : notices) {
            noticeList.appendTag(new NBTTagString(notice));
        }
        tag.setTag("notices", noticeList);

        NBTTagList settlementList = new NBTTagList();
        for (PendingSettlement settlement : pendingSettlements) {
            settlementList.appendTag(settlement.writeToNbt());
        }
        tag.setTag("pendingSettlements", settlementList);
        return tag;
    }

    public static StockAccount readFromNbt(NBTTagCompound tag) {
        UUID player;
        try {
            player = UUID.fromString(tag.getString("u"));
        } catch (Throwable invalid) {
            player = new UUID(0L, 0L);
        }
        StockAccount account = new StockAccount(player);
        account.escrow = Math.max(0L, tag.getLong("esc"));
        account.pendingCash = tag.getLong("cash");
        account.nextPositionId = Math.max(1L, tag.getLong("next"));

        NBTTagList positionList = tag.getTagList("positions", 10);
        for (NBTBase base : positionList) {
            StockPosition position = StockPosition.readFromNbt((NBTTagCompound) base);
            if (position.quantity > 0L && StockConfig.product(position.productId) != null) {
                account.positions.add(position);
            }
        }

        NBTTagList recordList = tag.getTagList("records", 10);
        for (NBTBase base : recordList) {
            account.records.add(StockTradeRecord.readFromNbt((NBTTagCompound) base));
        }
        while (account.records.size() > StockConfig.MAX_RECORDS) {
            account.records.remove(account.records.size() - 1);
        }

        // 以持仓保证金为准重算冻结额，顺便修复旧存档中已被移除品种留下的残值。
        long totalMargin = 0L;
        for (StockPosition position : account.positions) {
            totalMargin += Math.max(0L, position.margin);
        }
        account.escrow = totalMargin;

        NBTTagList noticeList = tag.getTagList("notices", 8);
        for (NBTBase base : noticeList) {
            account.notices.add(((NBTTagString) base).getString());
        }

        NBTTagList settlementList = tag.getTagList("pendingSettlements", 10);
        for (NBTBase base : settlementList) {
            PendingSettlement settlement = PendingSettlement.readFromNbt((NBTTagCompound) base);
            if (settlement != null) {
                account.pendingSettlements.add(settlement);
            }
        }
        return account;
    }

    public static StockAccount readFromNbtStrict(NBTTagCompound tag, Set<UUID> seenPendingIds) {
        if (tag == null
                || !tag.hasKey("u", Constants.NBT.TAG_STRING)
                || !tag.hasKey("esc", Constants.NBT.TAG_LONG)
                || !tag.hasKey("cash", Constants.NBT.TAG_LONG)
                || !tag.hasKey("next", Constants.NBT.TAG_LONG)
                || !tag.hasKey("positions", Constants.NBT.TAG_LIST)
                || !tag.hasKey("pendingSettlements", Constants.NBT.TAG_LIST)) {
            return null;
        }
        UUID player;
        try {
            player = UUID.fromString(tag.getString("u"));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
        long savedEscrow = tag.getLong("esc");
        long nextPositionId = tag.getLong("next");
        if (savedEscrow < 0L || nextPositionId < 1L) {
            return null;
        }

        StockAccount account = new StockAccount(player);
        account.pendingCash = tag.getLong("cash");
        account.nextPositionId = nextPositionId;

        NBTBase rawPositions = tag.getTag("positions");
        if (!(rawPositions instanceof NBTTagList)) {
            return null;
        }
        NBTTagList positionList = (NBTTagList) rawPositions;
        if (positionList.tagCount() > 0 && positionList.getTagType() != Constants.NBT.TAG_COMPOUND) {
            return null;
        }
        Set<Long> seenPositionIds = new HashSet<>();
        long totalMargin = 0L;
        for (int i = 0; i < positionList.tagCount(); i++) {
            NBTBase element = positionList.get(i);
            if (!(element instanceof NBTTagCompound)) {
                return null;
            }
            StockPosition position = StockPosition.readFromNbtStrict((NBTTagCompound) element);
            if (position == null || position.id >= nextPositionId || !seenPositionIds.add(position.id)) {
                return null;
            }
            try {
                totalMargin = Math.addExact(totalMargin, position.margin);
            } catch (ArithmeticException overflow) {
                return null;
            }
            account.positions.add(position);
        }
        if (totalMargin != savedEscrow) {
            return null;
        }
        account.escrow = totalMargin;

        if (tag.hasKey("records")) {
            if (!tag.hasKey("records", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTBase rawRecords = tag.getTag("records");
            if (!(rawRecords instanceof NBTTagList)) {
                return null;
            }
            NBTTagList recordList = (NBTTagList) rawRecords;
            if (recordList.tagCount() > 0 && recordList.getTagType() != Constants.NBT.TAG_COMPOUND) {
                return null;
            }
            for (int i = 0; i < recordList.tagCount(); i++) {
                NBTBase element = recordList.get(i);
                if (!(element instanceof NBTTagCompound)) {
                    return null;
                }
                account.records.add(StockTradeRecord.readFromNbt((NBTTagCompound) element));
            }
            while (account.records.size() > StockConfig.MAX_RECORDS) {
                account.records.remove(account.records.size() - 1);
            }
        }

        if (tag.hasKey("notices")) {
            if (!tag.hasKey("notices", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTBase rawNotices = tag.getTag("notices");
            if (!(rawNotices instanceof NBTTagList)) {
                return null;
            }
            NBTTagList noticeList = (NBTTagList) rawNotices;
            if (noticeList.tagCount() > 0 && noticeList.getTagType() != Constants.NBT.TAG_STRING) {
                return null;
            }
            for (int i = 0; i < noticeList.tagCount(); i++) {
                NBTBase element = noticeList.get(i);
                if (!(element instanceof NBTTagString)) {
                    return null;
                }
                account.notices.add(((NBTTagString) element).getString());
            }
        }

        NBTBase rawPending = tag.getTag("pendingSettlements");
        if (!(rawPending instanceof NBTTagList)) {
            return null;
        }
        NBTTagList settlementList = (NBTTagList) rawPending;
        if (settlementList.tagCount() > 0 && settlementList.getTagType() != Constants.NBT.TAG_COMPOUND) {
            return null;
        }
        for (int i = 0; i < settlementList.tagCount(); i++) {
            NBTBase element = settlementList.get(i);
            if (!(element instanceof NBTTagCompound)) {
                return null;
            }
            PendingSettlement settlement = PendingSettlement.readFromNbt((NBTTagCompound) element);
            if (settlement == null || !seenPendingIds.add(settlement.id)) {
                return null;
            }
            account.pendingSettlements.add(settlement);
        }
        return account;
    }
}
