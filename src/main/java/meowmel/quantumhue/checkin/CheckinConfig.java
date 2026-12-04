package meowmel.quantumhue.checkin;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 签到奖励配置：周一到周日的每日奖励 + 每月累计奖励。
 *
 * <p>不再带任何内置奖品。内容全部由整合包通过
 * {@code meowmel.quantumhue.api.QuantumHuePageApi} 在加载阶段注册，加载完成时由
 * {@code PageConfigs} 统一校验后构建成这张表；没有注册时表就是空的，页面显示“奖励尚未配置”。
 *
 * <p>两侧读取同一份表：服务端按表发奖，客户端按表画图标与摘要。奖励只由货币和物品组成；
 * 物品既能用注册名描述，也能直接传 {@link ItemStack}——传堆栈时会保留完整的 NBT（附魔、名称、
 * 模组数据等），发奖与展示都用它的拷贝，因此不会有实例被两边共享修改的问题。
 */
public final class CheckinConfig {

    /** 签到系统总开关（服务端权威）；关闭后页面仍可打开，但签到与领取会被拒绝。 */
    public volatile boolean enabled = true;

    /** 周一至周日的每日奖励，key 为 1（周一）~7（周日）。 */
    public final Map<Integer, Reward> weekdays = new java.util.LinkedHashMap<>();

    /** 每月累计奖励，按门槛天数升序；天数由整合包决定，不写死。 */
    public final List<Milestone> milestones = new ArrayList<>();

    /** 取某一天的轮替奖励；未配置时返回 {@code null}。 */
    public Reward weekday(int dayOfWeek) {
        return weekdays.get(dayOfWeek);
    }

    /** 按日期的星期几取每日奖励；未配置时返回 {@code null}。 */
    public Reward rewardFor(LocalDate date) {
        return date == null ? null : weekday(date.getDayOfWeek().getValue());
    }

    /** 是否注册过任何奖励；为 false 时客户端显示“尚未配置”，服务端拒绝签到。 */
    public boolean configured() {
        return !weekdays.isEmpty() || !milestones.isEmpty();
    }

    // ================================================================ 构造工具

    /** 新的一档奖励；{@code money} 为 0 表示只发物品。 */
    public static Reward reward(long money) {
        return new Reward(money);
    }

    /** 单件奖励物品，{@code name} 留空时用注册名。 */
    public static Item item(String item, int meta, int count, String name) {
        return new Item(item, meta, count, name);
    }

    /** 单件奖励物品，显示名留空。 */
    public static Item item(String item, int meta, int count) {
        return new Item(item, meta, count, "");
    }

    /** 直接用一个堆栈做奖励物品，保留完整 NBT（附魔、名称、模组数据等）。 */
    public static Item item(ItemStack stack) {
        return new Item(stack);
    }

    // ================================================================ 数据类

    /** 一档奖励：货币 + 最多若干件物品。 */
    public static final class Reward {

        public long money;
        public final List<Item> items = new ArrayList<>();

        public Reward(long money) {
            this.money = Math.max(0L, money);
        }

        /** 追加一件物品，返回自身以便链式书写。 */
        public Reward withItem(String item, int meta, int count) {
            return withItem(item, meta, count, "");
        }

        /** 追加一件物品，{@code name} 留空时用注册名。 */
        public Reward withItem(String item, int meta, int count, String name) {
            if (item != null && !item.trim().isEmpty()) {
                items.add(new Item(item, meta, count, name));
            }
            return this;
        }

        /** 按堆栈追加物品，保留完整 NBT；堆栈会被拷贝，之后修改原堆栈不影响配置。 */
        public Reward withItem(ItemStack stack) {
            if (stack == null || stack.isEmpty() || stack.getItem() == null) {
                return this;
            }
            items.add(new Item(stack));
            return this;
        }

        public boolean isEmpty() {
            return money <= 0L && items.isEmpty();
        }

        /** 深拷贝；注册进 API 后外部继续修改原对象不会影响生效配置。 */
        public Reward copy() {
            Reward copy = new Reward(money);
            for (Item item : items) {
                if (item != null) {
                    copy.items.add(item.copy());
                }
            }
            return copy;
        }

        /** 文字摘要，例如“煤炭×8、铁锭×4、20 货币”。 */
        public String summary() {
            StringBuilder text = new StringBuilder();
            for (Item item : items) {
                if (text.length() > 0) {
                    text.append('、');
                }
                text.append(item.label()).append('×').append(item.count);
            }
            if (money > 0L) {
                if (text.length() > 0) {
                    text.append('、');
                }
                text.append(money).append(' ').append(CheckinPresets.currencyName());
            }
            return text.toString();
        }
    }

    /** 单件奖励物品：注册名 + meta/count，或一个保留 NBT 的堆栈原型。 */
    public static final class Item {

        public String item;
        public int meta;
        public int count;
        public String name;

        /** 可选的原型堆栈；来自 {@link #Item(ItemStack)}，解析时以它为准（含 NBT）。 */
        private ItemStack prototype;

        public Item(String item, int meta, int count, String name) {
            this.item = item == null ? "" : item.trim();
            this.meta = Math.max(0, meta);
            this.count = Math.max(1, count);
            this.name = name == null ? "" : name.trim();
        }

        /** 直接复制一个堆栈作为奖励；注册名缺失时退化为空物品（会被校验丢弃）。 */
        public Item(ItemStack stack) {
            ItemStack copy = stack == null ? ItemStack.EMPTY : stack.copy();
            ResourceLocation key = copy.isEmpty() || copy.getItem().getRegistryName() == null
                    ? null : copy.getItem().getRegistryName();
            this.item = key == null ? "" : key.toString();
            this.meta = copy.isEmpty() ? 0 : copy.getMetadata();
            this.count = copy.isEmpty() ? 1 : Math.max(1, copy.getCount());
            this.name = "";
            this.prototype = copy.isEmpty() ? null : copy;
        }

        /** 显示名；没写中文名时优先用堆栈的显示名（附魔/自定义名会带上），再退回注册名。 */
        public String label() {
            if (!name.isEmpty()) {
                return name;
            }
            if (prototype != null && !prototype.isEmpty()) {
                try {
                    return prototype.getDisplayName();
                } catch (Throwable ignored) {
                    // 退回注册名
                }
            }
            return item;
        }

        /** 解析成物品堆（拷贝）；原型无效且注册名也解析不到时返回 {@link ItemStack#EMPTY}。 */
        public ItemStack resolve() {
            if (prototype != null && !prototype.isEmpty()) {
                ItemStack stack = prototype.copy();
                stack.setCount(count);
                return stack;
            }
            try {
                net.minecraft.item.Item found = ForgeRegistries.ITEMS.getValue(
                        new ResourceLocation(item));
                if (found == null) {
                    return ItemStack.EMPTY;
                }
                return new ItemStack(found, count, meta);
            } catch (Throwable invalid) {
                return ItemStack.EMPTY;
            }
        }

        public Item copy() {
            Item copy = new Item(item, meta, count, name);
            copy.prototype = prototype == null ? null : prototype.copy();
            return copy;
        }
    }

    /** 每月累计签到的一档奖励。 */
    public static final class Milestone {

        public final int days;
        public final Reward reward;

        public Milestone(int days, Reward reward) {
            this.days = Math.max(1, Math.min(31, days));
            this.reward = (reward == null ? new Reward(0L) : reward).copy();
        }

        public String summary() {
            return reward.summary();
        }
    }
}
