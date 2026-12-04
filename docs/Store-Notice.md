# 商店 / 公告 / 邮件系统

本模组接管了原先 GTQT Core 的更新检查、登录公告与自由交易商店，并补上了系统商店与邮件系统。
公告与商店共用同一套整屏外壳与配色（`meowmel.quantumhue.page.PageScreen` / `PageTheme`），
配色方案可以在界面里切换（标题栏关闭键左边的设置键），与 GuideQT 的强调色一致。
ESC 暂停菜单的「商店」「公告」磁贴现在直接打开本模组的界面，不再通过反射探测 GTQT Core。

远程内容统一放在整合包仓库的 `remote/` 目录。每个目录有一个 `index.json` 列出文件名，
模组先读索引，再按索引里的相对路径拉取文件；不再调用 GitHub Contents API。

```
remote/
  version/
    index.json                版本索引（列出 1.8.0.json、1.9.0.json ...）
    1.9.0.json                一个版本一个 JSON
  announcement/
    index.json                公告索引
    <announcement>.json       一条公告一个 JSON
  mail/
    index.json                邮件索引
    <mail>.json               一封邮件一个 JSON（正文 + 奖励）
  community.txt               社群服务文本
```

更新日志、公告、社群服务、邮件都在**游戏加载阶段**由后台线程预取到内存；进入游戏后页面只读内存，
除非执行 `/quantumhue refresh`，不会主动联网。**不写本地缓存文件。**

## 入口

| 入口 | 说明 |
| --- | --- |
| ESC → 商店 / 公告 | 打开 `GuiShop` / `GuiAnnouncement` |
| `/market` | 打开商店 |
| `/announcement` | 打开公告页（右侧含「公告」「签到」「邮件」页签） |
| `/sell <单价> [数量]` | 把手持物品上架到市场 |
| `/quantumhue reload` | 丢弃远程缓存，重新采用当前经 API 注册的配置 |
| `/quantumhue refresh` | 重读配置，并在客户端/服务端后台重新预取更新日志、公告、社群服务与邮件 |
| `/quantumhue shop` / `news` | 打开对应页面 |

## 配置来源

商店与整合包版本**不再读写本地 json 文件**，改为通过对外开放 API 注册：

- `meowmel.quantumhue.api.QuantumHuePageApi` 的 `addShopCategory` / `addShopItem` / `addMarketBuyPool` / `addMarketSellPool` —— 往商店里**增量添加**分类、商品与系统订单池条目；
- `QuantumHuePageApi#registerPackVersion(String)` —— 当前**整合包**版本号（与模组自身版本无关，公告页显示与更新比较都用它）。

商店是**增量注册**（不是一次性整棵替换），分三步：

1. QuantumHue 在加载初始阶段（`FMLPreInitializationEvent`）实例化一个**参数不变的默认商店**；
2. 各模组在各自的加载阶段（`preInit` / `init` / `postInit` 均可）调用 `addShop*` **添加**分类与商品——这一步只写进记录表，不实际改动生效配置；
3. 游戏加载完成阶段（`FMLLoadCompleteEvent`）由 QuantumHue 从记录表统一构建商店。

因为是「先记录、后构建」，所以多个模组往同一分类加东西时**不必关心彼此的加载顺序**：A 模组建分类 `ore` 并加铁矿、B 模组往 `ore` 加铜矿，无论 A、B 谁先加载，同名分类都会合并成一条。市场节奏参数、货币名等由 QuantumHue 侧的默认实例提供，注册方只填业务内容。

未注册时的默认状态：

- 商店是**空目录**（没有分类、没有订单池，系统不投放订单）；
- 整合包版本未注册时为内置的 `1.0.0`；`GTQTCore` 会主动把自己的 `VERSION` 经 API 注册进来。

公告的远程地址、超时、镜像与本机代理端口**只有一份**：`config/quantumhue.cfg` 的 `Notice` 段；
邮件参数只内置在 `MailConfig` 里。两者都没有 `notice.json` / `mail.json`，旧版本留下的
这两个文件会被忽略，可以直接删掉。同理，旧版本生成的 `shop.json` / `version.json` 现在也不再读取，可以直接删掉。
更新日志、公告、社群服务、邮件的正文全部来自远程。

改了经 API 注册的配置需要**重新构建 / 重启模组**才会生效（配置写死在代码里）；`/quantumhue reload` 用于丢弃远程缓存、重新采用当前配置，`/quantumhue refresh` 会重新预取远程内容。在模组设置里改 `Notice` 段的话，关闭设置界面就立即生效，不需要重启。

### 注册示例

分类、商品、订单池都用增量 API 添加；`ShopConfig.PoolEntry` 与商品的字段含义与原 `shop.json` 一致：

```java
// 建分类（同 id 会合并；name/icon 只补空、不覆盖已有非空值）
QuantumHuePageApi.addShopCategory("building", "建筑方块", "minecraft:stone");
// 图标也可以直接给 ItemStack（完整保留 NBT，适合附魔书/自定义名物品）
QuantumHuePageApi.addShopCategory("industry", "工业材料", new ItemStack(Items.IRON_INGOT));
// 往分类加商品：物品注册名、meta、显示名覆盖（留空用物品自身名字）、每份数量、每份单价、库存（-1 无限）
QuantumHuePageApi.addShopItem("building", "minecraft:stone", 0, "", 64, 16, -1);
// 别的模组也能往同一个 building 分类里补货，不用管谁先加载
QuantumHuePageApi.addShopItem("building", "minecraft:planks", 0, "", 64, 16, -1);
// 嫌 item+meta 麻烦？直接丢一个 ItemStack：注册名/meta/每份数量都从堆栈里取，NBT 一并保留
ItemStack torch = new ItemStack(Blocks.TORCH, 64);
QuantumHuePageApi.addShopItem("utility", torch, 8, -1);
// 系统订单池：收购池（从玩家手里回收）与出售池（向玩家投放）
QuantumHuePageApi.addMarketBuyPool(new ShopConfig.PoolEntry("minecraft:cobblestone", 0, 16, 64, 1));
QuantumHuePageApi.addMarketSellPool(new ShopConfig.PoolEntry("minecraft:torch", 0, 16, 64, 1));
// 订单池也支持 ItemStack：保留 meta/NBT，适合 GT 这种按 meta 区分的物品
QuantumHuePageApi.addMarketBuyPool(new ItemStack(Blocks.NETHERRACK), 16, 64, 1);
QuantumHuePageApi.addMarketSellPool(new ItemStack(Items.DIAMOND), 4, 16, 50);
```

市场节奏参数（上架/订单存活小时、投放间隔与种类数）与货币名不在这里配置，保持 QuantumHue 默认商店实例里的值。

- 商品/分类 `id` 留空会在构建时自动生成（分类为 `category`、商品为 `物品注册名#meta`），越界值会被夹到合法区间；同一个分类 id 的多条 `addShopCategory` / `addShopItem` 会合并到一条货架；
- `Item` 构造参数依次为：物品注册名、meta、显示名覆盖（留空用物品自身名字）、每份数量、每份单价、库存份数（`-1` 为无限，有限库存会写进存档）；
- `ItemStack` 版本的分类图标/商品会保留完整 NBT（附魔、自定义名、模组数据），服务端按原型发放、客户端按原型展示；物品需在 `init` 或更晚阶段注册后再调用；
- 订单池的 `ItemStack` 重载语义与字符串版一致：`minCount`/`maxCount` 是每次订单的随机数量区间，`price` 是单件基础价（投放时再乘 `0.8~1.2`）；堆栈的注册名/meta/NBT 会原样带进订单；
- 系统商店的货架由**服务端**按配置 + 已售记录重建后同步给客户端，所以独立服务端上以服务端注册的配置为准。已售份数保存在 `quantumhue_shop_data`（`WorldSavedData`）里，重启不会补货。

### 整合包版本

```java
QuantumHuePageApi.registerPackVersion("1.9.0");   // 传空串表示版本未知
```

- **只有一个来源**：这里经 API 注册的值。`GTQTCore` 不再被反射读取，而是主动调用 `registerPackVersion(meowmel.gtqtcore.GTQTCore.VERSION)` 把自己的版本注册进来；
- 只用于「当前版本」的显示与比较：公告页顶部、更新日志页头部、登录时的更新提示；
- 这里填的是**整合包**版本，不是模组 jar 的版本；未注册时默认使用内置的 `1.0.0`，也不会回退到模组版本；
- 版本为空串（显式注册了空值）时：页面显示「版本 未配置」，不做新旧比较，登录也不发更新提示；
- 改完需要重新预取才会按新版本过滤更新日志：`/quantumhue refresh`。

### theme.json

商店 / 公告页的**界面配色**，纯客户端，第一次在设置页改配色时才生成：

```jsonc
{
  "accentColor": "#00E5FF"   // 强调色，写法与 GuideQT 的 settings.json 相同
}
```

- 可选方案：量子青（默认）、鎏金、冰蓝、青翠、紫晶、珊瑚；后五个与 GuideQT 的强调色完全一致；
- 只影响客户端观感：整页的边框、外发光、标题栏分割线、页签、滚动条、输入框、主按钮都由它推导，
  深色底与红/橙/绿的语义色（关闭、出售、警告、成功）不跟着变；
- 也可以在标题栏关闭键左边的设置键里改，点色卡就生效并写盘，不需要重启。

### 公告参数

`config/quantumhue.cfg` 的 `Notice` 段（`QuantumHueConfig.notice`）是公告参数的**唯一来源**，
没有另一份内置默认值需要覆盖；代码里直接读它，所以改完 cfg 或模组设置界面就是生效路径：

| cfg 键 | 默认值 | 说明 |
| --- | --- | --- |
| `Check Version On Login` | `true` | 登录时在聊天栏提示版本 |
| `Show On Login` | `true` | 登录时自动打开公告页 |
| `Version Index Url` | GTQT 仓库 `remote/version/index.json` | 版本更新公告索引（raw JSON） |
| `Announcement Index Url` | GTQT 仓库 `remote/announcement/index.json` | 公告索引（raw JSON） |
| `Community Url` | GTQT 仓库 `remote/community.txt` | 社群服务文本（raw） |
| `Timeout Ms` | `10000` | 单次 HTTP 请求超时 |
| `Mirrors` | 空 | 直连失败后依次尝试的镜像模板，`{url}` 为占位符 |
| `Local Proxy Port` | `0` | 直连失败后尝试的本机代理端口，只允许填一个，`0` = 不启用 |

地址类字段留空就是「不拉取该项」；`Local Proxy Port` 超出 0~65535 时视为不启用。

### 固定页签

公告页（`GuiAnnouncement`）的页签写死在代码里，**没有任何可配置页签**，按顺序五个：

1. **更新日志**：读取内存中的更新日志；模组会先比较版本 JSON 文件名/内容里的版本号，
   只保留 **不低于本地版本** 的条目（包含当前版本，旧版本不会展示）；
2. **公告**：`AnnouncementPanel` 绘制，左侧列表、右侧正文，数据来自公告索引列出的 JSON；
3. **社群服务**：加载阶段拉取的远程 `community.txt`；
4. **签到**：`CheckinPanel` 绘制，月历签到 + 每月累计奖励，状态与发奖全部在服务端；
5. **邮件**：`MailPanel` 绘制，只来自服务端远程数据；`MailConfig.enabled` 为 `false` 时不显示。

远程地址只决定对应页签有没有数据；拉取失败时页签仍在，显示「尚未同步」的空状态。
文本支持 `&` 颜色码与 `#` 注释行。

### 拉取策略

启动阶段读取当前版本号后，由 `PageBootstrap`（更新日志/公告/社群服务）和
`MailService.preloadAsync`（邮件）在独立守护线程里预取。两边的启动窗口都是 **30 秒**：
单次请求最多 10 秒，失败后每 2 秒重试，直到 30 秒用完或对应来源成功。

- 结果只保存在内存（`UpdateFeedStore` / `CommunityStore` / `AnnouncementStore` / `MailService`）；
- **不写本地缓存文件**，进程重启后重新拉取；
- 版本更新公告按文件名/JSON 中的版本号比较，只下载不低于本地版本的文件（当前版本也会显示）；
- 索引漏了当前版本、或索引暂时不可用时，会直接补拉 `remote/version/<当前版本>.json`；
- 进入游戏后页面不联网；
- 只有 `/quantumhue refresh` 会重新预取（客户端会收到刷新包）。

## 版本更新公告

`remote/version/<version>.json`：

```jsonc
{
  "version": "1.9.0",
  "date": "2026-10-31",
  "title": "1.9.0 重构完成更新公告",
  "body": ["&6标题行", "&7更新内容"]
}
```

- 模组读取 `version/index.json` 得到文件名列表；
- 文件名是版本号时，比本地旧的版本文件**连下载都不会发**；
- 文件名不是版本号时才下载，并以 JSON 里的 `version` 为准；
- 最终只展示不低于本地版本的版本，最新版本号显示在更新日志页顶部。

## 公告系统

`remote/announcement/*.json`，每条公告一个文件：

```jsonc
{
  "id": "2025-refactor",
  "title": "关于项目重构的公告",
  "date": "2025-10-01",
  "author": "GTQT 运营组",
  "pinned": true,
  "body": ["&6标题行", "&7正文第一行"]
}
```

- 公告由 `announcement/index.json` 列出，按 `pinned` + `date` 排序；
- 新增公告：新增 JSON + 把文件名写进 `index.json`。

## 邮件系统

### 内容来源

邮件正文与奖励**只来自远程** `remote/mail/index.json` 及其列出的 JSON。服务端在加载阶段读取索引、
拉取全部邮件到内存，世界加载时直接使用；运行期不自动联网。

邮件参数（`meowmel.quantumhue.mail.MailConfig`）也是内置的，不读 `mail.json`：
`enabled` 总开关，`remote.url` 指向 GTQT 仓库的 `remote/mail/index.json`，`remote.timeoutMs` 为单请求超时。
因为不读本地文件，玩家改存档或配置文件都造不出邮件。

`remote/mail/<name>.json`：

```jsonc
{
  "id": "gtqt-1.9.0-refactor",   // 稳定 id；领取记录按它记
  "title": "1.9.0 重构纪念礼包",
  "sender": "GTQT 运营组",
  "date": "2026-10-31",
  "startsAt": 0,                 // epoch 毫秒，0 = 立即
  "expiresAt": 0,                // epoch 毫秒，0 = 不过期
  "money": 0,                    // 可选，FTB Money
  "body": ["&6标题", "&7正文"],
  "rewards": [
    { "item": "minecraft:diamond", "meta": 0, "count": 8 }
  ]
}
```

### 领取与存档

- 客户端只发送要领取的 `mailId`，不发送奖励内容；
- 服务端重新校验：邮件存在、已开始、未过期、未领取、奖励总量不超过单次上限；
- 物品通过 `ShopDelivery.give` 发放（按最大堆叠拆分，背包满时掉落在脚下），货币通过 `EconomyBridge`；
- 领取记录写入存档 `quantumhue_mail_data`：`{ player, mailId }` 集合；
- 存档里不保存邮件内容：邮件只来自远程实时拉取，重启后需要重新同步；
- 拉取失败保留旧列表，不会清空邮箱。

### 关于单机

独立服务端上，普通玩家无法修改内置的邮件地址与存档，上述约束成立。
单机或自己开房时玩家本人就是服务端，能改配置、能改存档、能开创造——这不由邮件系统负责防范；
它防的是多人服务器里客户端单方面伪造奖励。

## 签到

公告页新增「签到」页签，判定与发奖全部在服务端：

- 日历按周一开头排列，点击**今天**的日期签到；每个自然日只能签一次；
- **签到没有内置奖品**：周一到周日的每日奖励、每月累计奖励都由整合包在加载阶段通过
  `meowmel.quantumhue.api.QuantumHuePageApi` 注册，加载完成时统一构建；没有注册任何奖励时
  页签显示「奖励尚未配置」，服务端也会拒绝签到；
- 每日奖励按星期几轮替（1 = 周一 … 7 = 周日），周末给多少由整合包决定；累计档位与门槛
  同样由整合包注册，不写死具体天数；
- 奖励物品既可以写注册名 + meta，也可以**直接传 `ItemStack`**：堆栈会被拷贝，完整保留 NBT
  （附魔、自定义名称、模组数据），展示与发放都用拷贝，注册后修改原堆栈不影响生效配置；
  注册代码需要在客户端与服务端都会执行的加载阶段运行（一般放在 common 的 preInit）；
- 奖励发放走 `EconomyBridge`（FTB Money）与 `ShopDelivery.give`；没装经济系统时只发物品，并在结果里说明；
- 签到与领取记录写入 `quantumhue_checkin_data`（`WorldSavedData`）：每名玩家只保留当前月的
  `year / month / checkedMask / claimedMask` 位图，累计领取按门槛天数记位，跨月自动清零；
- 客户端只发动作（签到 / 领取某个门槛天数），不传奖励内容；服务端重新校验日期、累计门槛与是否已领；
- 日期取服务端系统时区的 `LocalDate.now()`，客户端改时钟不影响判定；
- `QuantumHuePageApi.setCheckinEnabled(false)` 时页签仍在，但显示「未启用」并拒绝签到。

注册示例（`weekday` 为 1~7，`days` 为累计门槛，1~31）：

```java
QuantumHuePageApi.setCheckinReward(1,
        CheckinConfig.reward(20).withItem("minecraft:coal", 0, 8, "煤炭"));

// 直接给 ItemStack：附魔、自定义名等 NBT 原样保留
ItemStack rewardSword = new ItemStack(Items.DIAMOND_SWORD);
rewardSword.addEnchantment(Enchantment.SHARPNESS, 3);
QuantumHuePageApi.setCheckinReward(6,
        CheckinConfig.reward(90).withItem(rewardSword));

QuantumHuePageApi.addCheckinMilestone(3,
        CheckinConfig.reward(150).withItem("minecraft:iron_ingot", 0, 8, "铁锭"));
```

奖励对象在注册时会被复制；`clearCheckinRewards()` 清空全部内容并回到「未配置」状态。

## 货币兼容

商店、邮件与签到奖励通过 `meowmel.quantumhue.market.EconomyBridge` 反射调用 FTB Money 的
`getMoney(EntityPlayer)` / `setMoney(EntityPlayer, long)`，不把 FTB Money 变成硬依赖：
没装时界面照常打开，余额为 0，购买/货币奖励会被服务端拒绝并提示。

## 抽奖（老虎机）

商店页右侧新增「幸运抽奖」页签。玩法是 5 列 × 最多 3 行的老虎机：界面提供「抽一行 / 抽两行 /
抽三行」三个按钮，**选几行就只结算几行**，默认选中「抽一行」。费用按本次选择的行数计算，为
`baseSpinCost × 行数`，基础价默认 `100`，即 1/2/3 行分别为 `100 / 200 / 300`。

抽奖支持多个可切换奖池：注册了额外奖池后，标题下方的「奖池」条会显示当前奖池名与
`(序号/总数)`，用左右箭头循环切换。每个奖池有自己的名称、图标、基础价与符号表，抽奖时按
**当前选中的奖池**计价和抽取；默认奖池的 id 固定为 `default`，没有额外奖池时不会显示切换箭头。

每一行独立结算：从最左侧开始数连续相同的符号，连续 **3 / 4 / 5** 个分别取该符号配置的
三档奖品；某一档留空会回退到更短的档位。货币奖励与抽奖费用一次性结算，物品奖励通过
`ShopDelivery.give` 发放（背包满时掉落在脚下）。

- 抽奖页只负责播放动画，**结果完全由服务端生成**，客户端不能决定中奖符号；
- 每个符号按 `weight` 加权抽取，单格概率 = `weight / 所有符号 weight 之和`；
- 中奖判定只看每行左起连续相同的个数；连续 4/5 个取更高档，三连后第 4 个不同仍按三连结算；
- 转轮逐列停止，中奖行有金色呼吸边框、扫光与碎屑，金额从 0 滚到最终值；等待服务端时按钮和状态文字会给出反馈；
- 服务端对抽奖有 350ms 冷却，余额从 FTB Money 实时读取，行数由本次请求决定；

### 奖池 API

奖池与价格和商店一样走增量注册：加载阶段只记录，`FMLLoadCompleteEvent` 时统一构建。
**没有任何模组注册符号或额外奖池时**会使用内置的演示奖池（煤炭/红石/铁/金/青金石/钻石/绿宝石/下界之星，
单行期望返还约 0.75 倍单行费用），方便开箱即玩；只要注册过至少一个符号或奖池，就完全使用注册内容。
调用 `clearLotterySymbols()` 会清空默认奖池的注册并停用演示奖池。

```java
// 完整对象：id、显示名、图标、权重、3/4/5 连奖品；奖品可同时含货币与物品
LotteryConfig.Symbol diamond = new LotteryConfig.Symbol(
        "diamond", "钻石", "minecraft:diamond", 0, 10,
        LotteryConfig.Payout.of(3000).withItem("minecraft:diamond", 0, 1),
        LotteryConfig.Payout.of(30000).withItem("minecraft:diamond", 0, 8),
        LotteryConfig.Payout.of(300000));
QuantumHuePageApi.addLotterySymbol(diamond);

// 便捷重载：只赔货币
QuantumHuePageApi.addLotterySymbol("coal", "煤炭", "minecraft:coal", 0, 30, 300, 3000, 30000);

// 图标也可以直接给 ItemStack（保留 NBT）
QuantumHuePageApi.addLotterySymbol("gem", "宝石", new ItemStack(Items.DIAMOND), 10, 300, 3000, 30000);
// 奖品同样支持 ItemStack：附魔、自定义名等 NBT 原样发放
LotteryConfig.Payout.of(5000).withItem(new ItemStack(Items.DIAMOND_SWORD));

// 每行基础价：抽 1/2/3 行分别扣 100/200/300
QuantumHuePageApi.setLotteryCosts(100);
QuantumHuePageApi.setLotteryEnabled(true);

// 额外奖池：id、显示名、图标、图标 meta、每行基础价
QuantumHuePageApi.addLotteryPool("vip", "VIP 奖池", "minecraft:diamond_block", 0, 500);
// 或者用 ItemStack 当奖池图标
QuantumHuePageApi.addLotteryPool("vip2", "VIP 奖池 2", new ItemStack(Blocks.DIAMOND_BLOCK), 1000);
QuantumHuePageApi.addLotterySymbol("vip", diamond); // 也可用带 poolId 的便捷重载
QuantumHuePageApi.addLotterySymbol("vip", "vip_coal", "煤炭", "minecraft:coal", 0, 30, 500, 5000, 50000);
QuantumHuePageApi.setLotteryCosts("vip", 500);       // 该池抽 1/2/3 行分别扣 500/1000/1500
QuantumHuePageApi.setLotteryPoolEnabled("vip", true); // 单独关闭某个奖池

// 需要时：清空某池符号 / 删除全部额外奖池（默认奖池不受影响）
// QuantumHuePageApi.clearLotterySymbols("vip");
// QuantumHuePageApi.clearLotteryPools();

LotteryConfig current = QuantumHuePageApi.getLotteryConfig();

// 如果需要“不注册任何符号且不使用演示奖池”，再调用：
// QuantumHuePageApi.clearLotterySymbols();
```

- `weight` 必须大于 0，构建时会夹到 `1..100000`；同一奖池内 `id` 重复会自动加后缀；
- 额外奖池 id 留空会自动生成 `pool_N`，`default` 保留给默认奖池；传 `default` 建额外奖池会被忽略并打警告；
  同一 id 重复注册时，名称、图标与价格以最后一次非空注册为准；最多 16 个额外奖池，每池最多 128 个符号；
- 空 poolId 与 `default` 都表示默认奖池；默认奖池没有符号时不会拿第一个额外奖池顶替，
  而是返回「默认奖池尚未配置」；
- 奖池缺少名称时自动补「奖池 N」，缺少图标时用箱子；负数价格会被夹到 0；
- `Payout` 的 `money` 为 0 且没有有效物品时视为该档无奖励；
- 物品注册名写错时只跳过该物品并打警告，不影响同档货币；直接给 `ItemStack` 的奖品保留 NBT；
- 客户端只收到解析好的图标、权重与赔率文本，结果完全由服务端抽取，客户端不参与结算。

### 默认奖池

| 符号 | 权重 | 3 连 | 4 连 | 5 连 |
| --- | ---: | ---: | ---: | ---: |
| 煤炭 | 30 | 300 | 3,000 | 30,000 |
| 红石 | 25 | 400 | 4,000 | 40,000 |
| 铁锭 | 25 | 500 | 5,000 | 50,000 |
| 金锭 | 20 | 800 | 8,000 | 80,000 |
| 青金石 | 18 | 1,000 | 10,000 | 100,000 |
| 钻石 | 10 | 3,000 | 30,000 | 300,000 |
| 绿宝石 | 8 | 5,000 | 50,000 | 500,000 |
| 下界之星 | 2 | 20,000 | 200,000 | 2,000,000 |

表中均为货币奖励。整合包应通过 `addLotterySymbol` 注册自己的奖池，内置表只用于演示。

## 服务端权威与网络包

| 包 | 方向 | 用途 |
| --- | --- | --- |
| `OpenPagePacket` | S→C | `/market`、`/announcement`、登录公告打开界面 |
| `RefreshPagesPacket` | S→C | 手动刷新时通知客户端重新预取 |
| `MessageShopAction` | C→S | 请求系统货架 / 浏览页 / 收购页 / 我的上架 |
| `MessageShopView` | S→C | 分页数据、单条增量、系统货架、余额 |
| `MessageBuyItem` | C→S | 购买玩家上架 |
| `MessageSellToOrder` | C→S | 卖给收购订单 |
| `MessageSystemBuy` | C→S | 购买系统商店商品（只传分类/商品 id/份数） |
| `MessageSellItem` / `MessageRemoveListing` | C→S | 上架 / 下架取回 |
| `MessageMailAction` | C→S | 请求邮件列表/详情、领取（只传 mailId） |
| `MessageMailView` | S→C | 邮件摘要、详情、奖励、错误提示 |
| `MessageCheckinAction` | C→S | 请求签到状态、签到、领取累计奖励（只传动作与门槛天数） |
| `MessageCheckinView` | S→C | 签到状态（月份、已签到位图、累计领取位图、今日是否已签）与操作结果 |
| `MessageLotteryAction` | C→S | 请求抽奖页、按所选奖池与行数抽奖（只传行动、奖池 id 与行数） |
| `MessageLotteryView` | S→C | 全部奖池快照、余额、抽奖结果、提示 |

## UI 统一

- 调色板与版式集中在 `PageTheme`：外发光、渐变底、四角括号、标题栏、页签、滚动条、
  输入框、按钮、文字颜色都只有一份定义；其中强调色相关的部分由 `PageTheme.apply(int)` 推导，
  不再硬编码；
- `PageScreen` 提供整屏外壳、裁剪（用 `ScaledResolution#getScaleFactor()`，避免全屏裁掉顶部）、
  滚动条、关闭键、配色设置键与滚轮/按键分发；
- 配色偏好存在 `PageThemeSettings`（`config/quantumhue/theme.json`），设置面板是页面内的
  `PageThemePanel` 浮层，点色卡即写盘，因此不需要关闭页面、也不会丢搜索词和滚动位置；
- 「公告」页签由 `AnnouncementPanel` 绘制，左侧公告列表、右侧正文预览；
- 「邮件」页签由 `MailPanel` 绘制，左侧邮件列表、右侧正文/奖励/领取按钮；
- 「签到」页签由 `CheckinPanel` 绘制，上半部分月历（今天格子点击签到、周末暖色）、
  下半部分累计奖励卡片与领取按钮（档位与内容由整合包注册，未注册时显示空状态）；
- 「幸运抽奖」页签由 `LotteryPanel` 绘制，5 列 × 最多 3 行的转轮、奖池切换条、三个抽奖按钮与可滚动奖池表；
- 这些面板共用同一套配色与滚动条，与商店页保持一致。
