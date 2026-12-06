# QH 页面 PlanQT 化

## 共享组件

`meowmel.quantumhue.ui.QhUi` 是唯一绘制入口：

- `card` / `tile` / `surface` / `head`：1px 边、顶部高光、底部阴影；
- `chip` / `field` / `keycap` / `keycapBorder`：输入框与键帽状态；
- `accentBar`：选中 2px 金色左条、悬停 1px；
- `scrollbar`：3px 轨道 + 4px 金色滑块；
- `text` / `textRight` / `textCentered` / `keycapLabel`。

## 公告页

- 列表行 44px，选中/悬停 `tile` + 左金条；
- 选中标题高亮，日期/作者单独一行；
- 正文放进 `tile` 卡片，标题左侧 2px 金条，正文最大宽度 720 居中。

## 商店页

- 商品行 56px：物品格 `field` + 名称/分类双行 + 右侧金色价格；
- 选中/悬停 `tile` + 左金条，行间 hairline；
- 出售卡、操作面板改为 `tile`，确认按钮 `keycap`（金色主按钮 / 锈红出售）；
- 输入框统一 `QhUi.field`，聚焦金边。

## 聊天页

- 面板改为 `QhUi.card` 风格（1px 边 + 顶部高光）；
- 侧栏标题 `head`，分隔线 hairline；
- 消息气泡改为矩形消息卡：`tile` 彩色底 + 2px 身份条（自己金、对方青）；
- 输入框 `field`，发送键帽金色，右键菜单 `tile`；
- 聊天设置：卡片 + 头部、页签 `tile` + 左金条。

## 验证

QH `build`（Gradle 8.5 / Java 16 toolchain，`-x downloadFernflower`）通过。
