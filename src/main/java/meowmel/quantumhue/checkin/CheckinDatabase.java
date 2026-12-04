package meowmel.quantumhue.checkin;

import meowmel.quantumhue.QuantumHue;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每日签到的服务端存档。
 *
 * <p>每名玩家只保留<b>当前月</b>的记录：
 * <ul>
 *   <li>{@code year}/{@code month}：记录所属月份，跨月时自动清零；</li>
 *   <li>{@code checkedMask}：本月已签到的日期，第 {@code day-1} 位对应 {@code day} 号；</li>
 *   <li>{@code claimedMask}：本月已领取的累计奖励，第 {@code days-1} 位对应门槛为
 *       {@code days} 天的那一档（档位由整合包注册，因此按天数记位而不是按档位下标）。</li>
 * </ul>
 *
 * <p>不保存奖励内容与历史月份：每天能领什么来自整合包注册的配置，历史签到没有查询需求，
 * 存档因此只随玩家数增长。
 */
public class CheckinDatabase extends WorldSavedData {

    private static final String DATA_NAME = "quantumhue_checkin_data";
    /** 月份位：1~12 月。 */
    private static final int MONTH_MASK = 0xF;
    /** checkedMask 只保留 1~31 号。 */
    private static final int DAY_MASK = (1 << 31) - 1;
    /** claimedMask 只保留 1~31 天的档位。 */
    private static final int CLAIM_MASK = 0x7FFFFFFF;

    private final Map<UUID, PlayerRecord> players = new ConcurrentHashMap<>();

    public CheckinDatabase() {
        super(DATA_NAME);
    }

    public CheckinDatabase(String name) {
        super(name);
    }

    public static CheckinDatabase get(World world) {
        MapStorage storage = world.getMapStorage();
        CheckinDatabase instance = null;
        if (storage != null) {
            instance = (CheckinDatabase) storage.getOrLoadData(CheckinDatabase.class, DATA_NAME);
        }
        if (instance == null) {
            instance = new CheckinDatabase();
            if (storage != null) {
                storage.setData(DATA_NAME, instance);
            }
        }
        return instance;
    }

    /**
     * 取玩家在指定月份下的记录；记录不存在就新建，月份变化就清零。
     *
     * <p>月份变化时顺带 {@link #markDirty()}，即使玩家只看不签到也会把清零后的状态落盘。
     */
    public PlayerRecord record(UUID player, int year, int month) {
        PlayerRecord record = players.get(player);
        if (record == null) {
            record = new PlayerRecord(year, month);
            players.put(player, record);
            markDirty();
            return record;
        }
        if (record.year != year || record.month != month) {
            record.reset(year, month);
            markDirty();
        }
        return record;
    }

    // ================================================================ 持久化

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        players.clear();
        NBTTagList list = nbt.getTagList("players", 10);
        for (NBTBase base : list) {
            NBTTagCompound entry = (NBTTagCompound) base;
            try {
                UUID player = UUID.fromString(entry.getString("player"));
                PlayerRecord record = new PlayerRecord(entry.getInteger("year"), entry.getInteger("month"));
                record.checkedMask = entry.getInteger("checked") & DAY_MASK;
                record.claimedMask = entry.getInteger("claimed") & CLAIM_MASK;
                players.put(player, record);
            } catch (Throwable invalid) {
                QuantumHue.LOGGER.warn("[Checkin] 忽略损坏的签到记录");
            }
        }
        QuantumHue.LOGGER.info("[Checkin] 加载签到数据：{} 名玩家", players.size());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<UUID, PlayerRecord> entry : players.entrySet()) {
            PlayerRecord record = entry.getValue();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("player", entry.getKey().toString());
            tag.setInteger("year", record.year);
            tag.setInteger("month", record.month);
            tag.setInteger("checked", record.checkedMask);
            tag.setInteger("claimed", record.claimedMask);
            list.appendTag(tag);
        }
        nbt.setTag("players", list);
        return nbt;
    }

    @Override
    public void markDirty() {
        if (FMLCommonHandler.instance().getEffectiveSide().isServer()
                && FMLCommonHandler.instance().getMinecraftServerInstance() != null) {
            super.markDirty();
        }
    }

    // ================================================================ 玩家记录

    /** 单名玩家当前月的签到状态。 */
    public static final class PlayerRecord {

        public int year;
        public int month;
        public int checkedMask;
        public int claimedMask;

        PlayerRecord(int year, int month) {
            this.year = year;
            this.month = month & MONTH_MASK;
        }

        public boolean isChecked(int day) {
            return day >= 1 && day <= 31 && (checkedMask & (1 << (day - 1))) != 0;
        }

        public void markChecked(int day) {
            if (day >= 1 && day <= 31) {
                checkedMask = (checkedMask | (1 << (day - 1))) & DAY_MASK;
            }
        }

        public int monthlyCount() {
            return Integer.bitCount(checkedMask & DAY_MASK);
        }

        public boolean isMilestoneClaimed(int days) {
            return days >= 1 && days <= 31 && (claimedMask & (1 << (days - 1))) != 0;
        }

        public void markMilestoneClaimed(int days) {
            if (days >= 1 && days <= 31) {
                claimedMask = (claimedMask | (1 << (days - 1))) & CLAIM_MASK;
            }
        }

        void reset(int year, int month) {
            this.year = year;
            this.month = month & MONTH_MASK;
            this.checkedMask = 0;
            this.claimedMask = 0;
        }
    }
}
