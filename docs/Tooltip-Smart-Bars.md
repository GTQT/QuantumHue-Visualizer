# Tooltip 智能数值条

把 tooltip 正文里的「标签: 当前值 / 最大值」行自动换成进度条，并固定放到正文第一条。
只接受带冒号的完整格式，不猜无标签的裸比值：

```
能量: 1,024 / 10,000 EU
耐久：87 / 100
温度: 300 / 500 K
```

形如 `1,600,000/1,600,000 EU - HV级` 的裸比值不会识别，GT 侧的这类文案已经规范成
`电量：1,600,000 / 1,600,000 EU`，附加信息拆到独立行。

上述行会从正文中删除，改为在物品名、模组名和空行之后渲染数值条，条内左侧是标签、
右侧是「当前值 / 最大值 单位」。

**按住 Shift 时**不显示数值条，正文恢复为原始纯文字条目（原行按原顺序显示，不删除）。

## 识别规则

| 规则 | 说明 |
| --- | --- |
| 必须有冒号 | 半角 `:` 与全角 `：` 都接受，冒号前必须是标签 |
| 必须有比值斜杠 | 半角 `/` 与全角 `／` 都接受 |
| 标签 | 冒号前 1~24 个可见字符，且至少含一个字母（中文也算） |
| 数值 | 支持负号、小数、千位分隔符 `,` / `，`、下划线、数字内空格（含全角空格） |
| 最大值 | 必须大于 0 |
| 单位 | 斜杠后可选，最多 8 个非空白字符；不能含数字或括号 |

匹配前会先剥离 `§` 颜色码，所以颜色码写在标签、冒号或数字中间都不影响识别。

以下行**不会**被替换：

- `1,600,000/1,600,000 EU`（没有标签和冒号）
- `1,600,000/1,600,000 EU - HV级`（裸比值 + 尾注）
- `12:30 / 45`（标签是纯数字）
- `http://example.com:8080 / 90`（冒号后不是数字）
- `能量: 1,024 / 0`（最大值必须大于 0）
- `能量: 1,024 / 10,000 EU（可充能）`（尾注括号导致整行不匹配，保持原文）

## GregTech 文案规范

GT 的电力 tooltip 已从「`%,d/%,d EU - Tier %s`」改成标准写法，额外信息拆成独立行：

| 语言键 | en_us | zh_cn |
| --- | --- | --- |
| `metaitem.generic.electric_item.tooltip` | `Charge (%s§r): %,d / %,d EU` | `电量（%s级§r）：%,d / %,d EU` |
| `metaitem.battery.charge_detailed` | `Charge: %,d / %,d EU` | `电量：%,d / %,d EU` |
| `metaitem.battery.charge_remaining` | `§7(§%c%,d%s remaining§7)` | `§7（§%c剩余供能时长：%,d%s§7）` |
| `metaitem.generic.fluid_container.tooltip` | `%s§r: %,d / %,d L` | `%s§r：%,d / %,d L` |
| `behaviour.paintspray.uses` | `Remaining Uses: %,d / %,d` | `剩余次数：%,d / %,d` |

`metaitem.battery.charge_detailed` 现在只保留纯比值行，剩余供能时长由新键
`metaitem.battery.charge_remaining` 作为下一行输出。

流体单元、木桶等容器把流体名作为条内标签（空容器回退到 `fluid.empty`）；喷漆罐则把
「剩余次数」补成「剩余 / 上限」，这样都能被严格格式识别。

## AE2 兼容

AE2 的部分物品 tooltip 不是严格格式，且不修改它的 lang。QuantumHue 在内容解析前做一层
纯文本归一化，只依赖 AE2 的本地化键，不引用任何 AE2 类，因此不需要新增依赖：

| AE2 原始行 | 归一化后 |
| --- | --- |
| `Stored Energy: 1.5k/2.0k AE (75%)` | `Stored Energy: 1500 / 2000 AE` |
| `123 Bytes Used / 456` | `Bytes Used: 123 / 456` |
| `123 of 456 Types` | `Types: 123 / 456` |
| `123 / 456 类型` | `类型: 123 / 456` |

- 能量行的 `k/M/G/T/P/E` 缩写会展开成普通数字，百分比尾注会移除；
- 只在检测到 `ae2` 且 `Tooltip Smart Bars → AE2 兼容` 开启时生效；
- 归一化副本只用于检测；默认显示 bar，按住 Shift 时仍显示 AE2 原始纯文字。

## 位置与排版

- 数值条固定绘制在正文第一条的位置：物品名 → 模组名 → 空行 → **数值条** → 其余正文。
- 多条时按原出现顺序连续占据正文第 1~N 行，正文从第 N+1 行继续。
- 检测先于「模组名行」过滤：被 `§e` 黄色着色的比值行不会被误当成模组名删掉。
- 默认模式下原文字行在内容解析阶段就被移除，不会在下方重复出现；Shift 模式使用完整正文。
- 数值条不参与分页，翻页时始终可见；分页可用高度会扣除数值条占用的高度。
- 面板宽度取「正文最宽行」与「条内标签 + 数值所需宽度」的较大值，避免摘掉原行后面板收窄、
  条内文字溢出。
- 最多替换 `maxBars` 条，超出的比值行保持原文，避免一整页说明被全部吞掉。

## Shift 回退

`TooltipContent` 同时保留两份正文：

- `remainingLines`：剔除数值条行后的正文，默认使用；
- `plainLines`：完整正文（含被替换掉的行，已剔除模组名行），按住 Shift 时使用。

渲染入口每帧根据 Shift 状态调用 `setSmartBarsActive`：

| 状态 | 行为 |
| --- | --- |
| 默认 / 松开 Shift | 显示数值条，删除原文字行，分页只统计剩余正文 |
| 按住 Shift | 不显示数值条，正文按原顺序完整显示，分页重新按完整正文计算 |

两条路径共用同一份缓存内容，切换 Shift 不会重新解析文本或重新换行。

## 语义配色

`语义配色=true` 时按标签关键词选色，识别不到时回退到面板强调色（随稀有度变化）：

| 标签关键词 | 颜色 |
| --- | --- |
| 能量 / 能源 / 电量 / EU / FE / RF / energy / power / charge | 青蓝 `#3FB6E8` |
| 温度 / 热量 / heat / temp | 橙 `#E8663C` |
| 耐久 / durability | 绿 `#5FC85F` |
| 血量 / 生命 / health / hp | 红 `#D9564D` |
| 流体 / 液体 / 蒸汽 / mB / fluid | 蓝 `#3D7DDE` |
| 燃料 / fuel | 琥珀 `#E0A030` |
| 氧气 / 空气 / oxygen / air | 浅蓝 `#7FD9F0` |
| 进度 / progress | 紫 `#9C6ADE` |
| 魔力 / 魔法 / 灵气 / magic / vis | 淡紫 `#B48CE8` |

## 配置

分组：`Tooltip Smart Bars`（字段 `tooltip_smart_bars`）。

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| 启用 | `true` | 总开关；关闭后所有行保持原文字 |
| AE2 兼容 | `true` | 归一化 AE2 的 Stored Energy / Bytes Used / Types 等非标准数值行 |
| 最大数量 | `4` | 单次最多替换几条（1~8）；AE 便携元件同时有能源/字节/类型/耐久 4 条 |
| 条高 | `8` | 像素（8~12） |
| 条间距 | `4` | 像素（0~8），同时作为最后一条与正文的留白 |
| 显示数值 | `true` | 条内「当前值 / 最大值 单位」 |
| 显示标签 | `true` | 条内左侧标签 |
| 语义配色 | `true` | 关闭后统一使用面板强调色 |

## 类结构

| 类 | 职责 |
| --- | --- |
| `meowmel.quantumhue.tooltips.bars.SmartBar` | 单条数据：标签、原始数值文本、单位、比例、语义色 |
| `meowmel.quantumhue.tooltips.bars.SmartBarDetector` | 正则识别、数值解析、上限控制、关键词配色；返回“剩余正文行 + 数值条列表” |
| `meowmel.quantumhue.tooltips.bars.SmartBarRenderer` | 统一提供条高/间距/最小宽度，并负责边框、底槽、填充与条内文字绘制 |
| `meowmel.quantumhue.tooltips.compat.Ae2TooltipNormalizer` | 把 AE2 的非标准数值行转成「标签: 当前值 / 最大值」，不依赖 AE2 类 |
| `TooltipContentExtractor` | 在换行之前调用检测器，把结果写进 `TooltipContent` |
| `TooltipContent` | 持有 `smartBars`、默认正文 `remainingLines`、Shift 完整正文 `plainLines` 与当前模式 |
| `TooltipLayoutManager` | 宽度兜底与高度累加；Shift 模式下不累加条高 |
| `PaginationHandler` | 默认模式扣除数值条高度；Shift 模式按完整正文重新分页 |
| `TooltipRenderer#drawTooltipText` | 在空行之后、正文之前绘制数值条，并推进正文起始 Y |

## 回退与验收

- 关闭 `Tooltip Smart Bars → 启用` 后，行为与未加入本功能时一致：不检测、不删除行、不占高度。
- 检查普通物品（无比值行）时不应出现空条，面板高度不应变化。
- 检查一条比值行时：原文字消失，条出现在正文第一条，条内文字不溢出、不压住正文。
- 检查多条比值行时：按原出现顺序排列，超过上限的行保留原文。
- 安装 AE2 后检查能量物品与存储元件：Stored Energy、Bytes Used、Types 应变成 bar；关闭
  `AE2 兼容` 后恢复 AE2 原始文案。
- 按住 Shift 时：数值条消失，原比值行按原顺序以纯文字显示；松开 Shift 后条恢复。
- 内容超长触发分页时：默认模式数值条始终显示在第一页顶部，翻页只切换正文；Shift 模式下
  按完整正文分页，不占条高。
