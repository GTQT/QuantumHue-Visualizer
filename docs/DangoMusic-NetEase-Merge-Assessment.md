# 网易云音乐模块并入 QuantumHue：可行性与工作量评估（v2）

> 评估日期：2026-12-13（v2，按 2026-12-13 的范围决策重算）
>
> 评估对象：`E:\模组开发\资料库\DangoMusic-CommunityEdition`（参照上游 `refactor/shared-mc-adapters`）与 `QuantumHue-Visualizer`（MC 1.12.2 / Forge / Java 8）。
>
> v2 范围：**仅网易云**；**纯 Java 8，不引入 Kotlin**；UI 只做简易 GL 占位、保留必要功能，后续用自研 UI lib 重写，因此**先冻结公共 API**；**世界歌词与灵动岛是重点，必须写好**；不做 B 站直播点歌、听歌房、附近共享、Apple Music、QQ 音乐；许可证暂不考虑，允许直接照抄/翻译。
>
> 方法：静态代码审阅（文件、LOC、接口面、Minecraft 耦合度、算法归属）。**未执行构建，也未做实机联调**；工时为单人估算，含自测，不含真实账号长跑与发布运营。

---

## 1. 结论

1. **可行，且比“完整合并”清晰得多。** 砍掉 Apple/QQ、B 站点歌、听歌房之后，真正要写的是一条“网易云后端 + 歌词引擎 + 灵动岛 + 简易播放器页”的纵切面，代码量约 **1.4 万–1.6 万行 Java**。
2. **工作量约 55–70 人日**（单人 11–14 周；AI 辅助 6–8 周）。其中**歌词引擎约占一半**，是绝对关键路径；协议和播放反而相对简单。
3. **“UI 占位 + API 先行”是正确的省钱做法。** 建议把代码分成 `core`（纯 Java，无 Minecraft）、`api`（稳定公共契约）、`mc`（GL/事件/配置薄适配）三层。占位 UI 和未来的自研 lib 都只依赖 `api`，这样重写 UI 时不必碰后端。
4. **最大技术风险不是网易云接口，而是歌词渲染与中文字体。** 墙面寻墙/折面、重力雨落点、3D 排版、CJK 字形图集、GL 状态与 OptiFine 的兼容，这些无法靠“照抄”直接过关，必须在实机上调。
5. **本会话无法访问 music.163.com**（已实测直连和代理都不通），所以真实接口验证只能在你本机做；建议第一步就是 3–5 天的协议 spike，而不是先写 UI。

---

## 2. 范围定义

| 纳入 | 说明 |
|---|---|
| 扫码登录 | `weapi` 二维码 unikey + 轮询；Cookie 持久化；账号资料 |
| 曲库 | 用户歌单、歌单详情、我喜欢、每日推荐、私人 FM、排行榜、搜索、专辑、歌手 |
| 播放 | 取流（音质回退/试听识别）、下载、磁盘缓存、封面缓存、队列、暂停/切歌/seek、预取、续播 |
| 解码/输出 | MP3、FLAC、Ogg Vorbis；Java Sound（`SourceDataLine`）；淡入淡出、软限幅 |
| 歌词 | LRC/YRC 解析、翻译/音译、行级/字级时序、驾驶舱歌词 |
| **世界歌词** | **3D 世界歌词（诗节/散落）、墙面歌词、重力雨**——本次重点 |
| **灵动岛** | 顶部 HUD：曲目/进度/封面/歌词胶囊，展开/收起、拖动、F1 联动 |
| 简易 UI | 播放器页、登录弹窗、歌单/搜索列表、底部播放条——能操作即可，不做视觉打磨 |
| API 文档 | 公共接口、数据模型、线程/生命周期契约，供后续自研 UI lib 接入 |

| 排除 | 原因 |
|---|---|
| Apple Music / QQ 音乐 | 只做网易云 |
| B 站直播点歌 | 需求明确不要；且依赖 .NET 助手 |
| 听歌房 / 附近共享 | 需求明确不要；省掉封包、服务端、协议与状态机 |
| 液态玻璃/发光/反色等重特效 | 占位 UI 阶段用纯 GL 文字；后续 UI lib 再补 |
| Kotlin 运行时 | 必须 Java 8 |

---

## 3. 为什么是 55–70 人日

### 3.1 需要翻译的代码面

以 `refactor/shared-mc-adapters` 的结构看，`core` 对 Minecraft 零依赖，`common` 的 UI/歌词走 `Gfx`/`Platform` 接口；本地 1.7.10 分支 115 个文件里只有 35 个（约 1.16 万行）直接依赖 Minecraft，其余 80 个（约 2.04 万行）是纯逻辑。按本次范围筛出的相关代码：

| 部分 | 参照实现（Kotlin） | 行数 | 转 Java 估计 |
|---|---|---:|---:|
| 网易云协议/账号/取流 | `NeteaseApi`、`NeteaseLogin`、`NeteasePlayback`、`NeteaseTrack`、`NeteaseDiskCache`、`SourceHttp`、`SessionFiles` | ~1.7k | ~2.0k |
| 音频/播放器 | `AudioDecoder`、`FlacReader`(Java)、`DangoVorbis`(Java)、`AudioOutput`、`FadingAudioOutput`、`SoftLimiter`、`Mp3Probe`、`MusicPlayer`、`ResumeStore` | ~2.2k | ~2.3k（播放器重写可更短） |
| 歌词解析/时序 | `LyricsProvider`、`WallLyricTiming`、`PlaybackView` | ~0.8k | ~0.9k |
| 歌词渲染/布局 | `LyricsModule`、`WallLyricPlacer`、`WallSurfaceFold`、`WallSearchBackoff`、`GravityRainLayout`、`StanzaBlockLayout`、`SideLyrics`、`WorldLyricCamera` | ~7.3k | ~7.0k（特效降级后） |
| 字体 | `CjkFont`、`UiFont`、`MixedText`、`FontManager` | ~0.7k | ~0.8k |
| 灵动岛 | `DynamicIslandModule`、`IslandPlayerCard`、`HudBackdrop` | ~1.1k | ~1.1k |
| 封面 | `CoverArt`、`CoverCache` | ~0.6k | ~0.6k |
| 占位 UI | 参照 `musicui` 的交互，重写为简易页 | — | ~1.2k |
| 集成/配置/API | `Platform`、键位、事件、设置 | — | ~0.8k |
| **合计** | | **~14.4k** | **~15.7k** |

按每天 300–400 行“翻译 + 调试”的有效产出，约 40–52 人日；再加实机渲染调优与回归，约 55–70 人日。

### 3.2 为什么不能更快

- Kotlin 惯用法转 Java 会膨胀：`object` 单例、`data class`、默认参数、扩展函数、可空类型、`Sequence`、属性委托都要展开；`MusicPlayer` 还是全局单例 + 多音源分支，必须先拆。
- 歌词不是“画几行字”：墙面要射线寻墙、判断可投影面、处理凹凸折面、遮挡与裁剪；重力雨要三维落点、避让、落地涟漪；3D 要诗节/散落两套排版与距离缩放。这些算法有 7k 行，且没有单元测试。
- 中文字体要自己做 TTF 光栅化 + 字形图集 + 缺字回退，`FontRenderer` 只适合占位，不能直接用于 3D 世界文字。
- 渲染只能在实机验证，GL 状态、OptiFine、SmoothFont、GUI 缩放都会带来返工。

### 3.3 为什么也不该更慢

- “允许照抄”意味着不需要重新逆向网易云协议，也不需要重新设计歌词算法，主要是**逐类翻译**。
- 砍掉了 Apple/QQ/B 站/听歌房，省掉至少 1.5 万行和整套网络/服务端代码。
- UI 只做占位，省掉 5–8k 行视觉打磨；后续自研 lib 会替换它。

---

## 4. 建议架构（为自研 UI lib 预留）

三层，依赖方向单向：

```
mc   (GL 渲染、Forge 事件、键位、配置、HUD 挂载)
 │   依赖 api + core
api  (稳定公共契约：数据模型、MusicService、渲染接口)
 │   不依赖 Minecraft
core (网易云协议、音频、播放器、歌词算法、灵动岛状态机)
     纯 Java 8，可单测
```

### 4.1 `api` 层要冻结的东西

**数据模型（不可变）**

| 类型 | 关键字段 |
|---|---|
| `MusicTrack` | `id`、`name`、`artists`、`album`、`durationMs`、`coverUrl`、`source`、`nativeId` |
| `MusicPlaylist` | `id`、`name`、`trackCount`、`coverUrl`、`owned`、`kind`（用户/日推/FM/榜单/专辑/歌手） |
| `LyricDocument` | `lines`、`translated`、`romanized`、`source` |
| `LyricLine` | `startMs`、`endMs`、`text`、`translation`、`romanization`、`words` |
| `LyricWord` | `startMs`、`endMs`、`text` |
| `PlaybackSnapshot` | `track`、`state`、`positionMs`、`durationMs`、`volume`、`queueIndex` |
| `IslandSnapshot` | `track`、`positionMs`、`expanded`、`lyricLine`、`coverTexture` |
| `LoginSnapshot` | `state`（IDLE/LOADING/WAITING/SCANNED/SUCCESS/EXPIRED/ERROR）、`qrVersion`、`nickname`、`avatarUrl` |

**服务接口**

| 接口 | 职责 |
|---|---|
| `MusicService` | 登录/登出、搜索、歌单/日推/FM、播放控制、队列、音量、当前快照 |
| `LyricsService` | 取歌词、当前歌词帧、模式开关（3D/墙面/重力雨/驾驶舱） |
| `IslandService` | 展开/收起、拖动位置、歌词胶囊开关 |

**渲染 seam（未来 UI lib 实现这些）**

| 接口 | 说明 |
|---|---|
| `LyricsCanvas` | `begin/end`、`drawText(run)`、`drawImage`、`drawRect`、`worldToScreen`、`clip` |
| `IslandCanvas` | `begin/end`、`drawBackdrop`、`drawCover`、`drawText`、`drawProgress` |
| `TextureHandle` | 不透明句柄，由渲染层创建/销毁；`core` 不碰 GL |
| `WorldQuery` | 方块/碰撞/光照查询，由 `mc` 层实现，`core` 只拿结果 |

**线程/生命周期契约**

- 所有 `MusicService` 的变更方法只在客户端主线程调用；IO 在守护线程池。
- 查询返回不可变快照；跨线程只传快照，不传可变对象。
- `tick()` 每客户端 tick 一次；`renderWorld`/`renderHud` 每帧一次；`shutdown()` 取消所有任务并关闭音频行。
- 切世界/退游戏/关闭页面必须取消轮询、预取与解码，避免线程和 `SourceDataLine` 泄漏。

> 这份契约就是“留好的 API 文档”。占位 UI 按它实现；后续自研 lib 只替换 `mc` 层的 `LyricsCanvas`/`IslandCanvas` 实现，`core` 与 `api` 不动。

---

## 5. 工作分解

> 单人、熟悉 1.12.2 Forge 与两边代码；偏差约 ±30%。AI 辅助主要压缩翻译时间，实机调优省不掉。

| 模块 | 内容 | 人日 |
|---|---|---:|
| N1 协议与账号 | `weapi` AES/RSA、扫码轮询、Cookie、账号资料、错误分类 | 4 |
| N2 曲库与搜索 | 歌单/喜欢/日推/FM/榜单/搜索/专辑/歌手、JSON 映射 | 5 |
| N3 取流与缓存 | 音质回退、试听识别、下载、磁盘缓存、封面缓存 | 4 |
| A1 解码与输出 | MP3/FLAC/Vorbis、Java Sound、淡入淡出、软限幅 | 6 |
| A2 播放器 | 队列、循环/随机、暂停/切歌/seek、预取、续播、失败跳过 | 6 |
| L1 歌词基础 | LRC/YRC 解析、翻译/音译、行/字时序、当前帧 | 4 |
| L2 字体 | TTF 光栅化、字形图集、CJK 回退、世界文字度量 | 4 |
| L3 3D 世界歌词 | 诗节/散落排版、距离缩放、遮挡、转身避让 | 4 |
| L4 墙面歌词 | 射线寻墙、可投影面、凹凸折面、裁剪、遮挡、回退 | 7 |
| L5 重力雨 | 三维落点、避让、多列、落地判定、涟漪 | 5 |
| L6 驾驶舱歌词 | 侧边 HUD 排版、悬停/滚轮/点击、间奏淡出 | 3 |
| I1 灵动岛 | 状态机、展开/收起、封面/进度/歌词胶囊、拖动、F1 | 5 |
| U1 简易 UI | 播放器页、登录弹窗、列表、播放条 | 3 |
| G1 集成 | 配置、键位、事件、原版音乐压制、打包 | 2 |
| G2 API 文档 | 接口/模型/线程契约、示例 | 2 |
| T1 联调 | 真实账号、接口回归、GL/OptiFine/缩放、性能 | 6 |
| **合计** | | **70** |

上表是“逐项都做扎实”的偏保守估算；按 3.1 的 LOC 折算下限约 **55**。差异主要来自是否复用占位 UI 的简单实现、是否把发光/玻璃/反色降级为纯 GL。

**建议对外口径：55–70 人日（单人 11–14 周；AI 辅助 6–8 周），其中歌词引擎 25–30 人日。**

---

## 6. 分阶段计划

| 阶段 | 交付 | 通过标准 | 人日 |
|---|---|---|---:|
| P0 协议 spike | 独立 Java 8 程序：扫码 → 搜索 → 取流 → Java Sound 播放 30 秒 | 真实账号可登录、能出声、Cookie 可复用；确认 `weapi` 在本机网络可用 | 3–5 |
| P1 后端闭环 | 协议、曲库、取流、缓存、解码、播放器 | 匿名+登录两种模式；切歌/seek/暂停稳定；断网/过期/试听有提示 | 12–15 |
| P2 歌词基础 | `LyricDocument`、时序、字体图集、`LyricsCanvas` 抽象、驾驶舱 | 行级同步正确；中英混排正常；驾驶舱可点句跳转 | 8–10 |
| P3 3D 世界歌词 | 诗节/散落排版、距离缩放、遮挡 | 三种 GUI 缩放、转身、远近距离下可读 | 5–7 |
| P4 墙面歌词 | 寻墙、折面、裁剪、回退 | 玻璃/整格机器/墙角/水下等场景可用；挖放方块后不瞬移 | 8–10 |
| P5 重力雨 | 落点、避让、落地涟漪 | 多列同屏、间奏止步、高低空都能落地 | 6–8 |
| P6 灵动岛 | 状态机、展开/收起、封面/进度/歌词胶囊 | F1、拖动、缩放、切歌动画正常 | 5–7 |
| P7 占位 UI + 集成 + 文档 | 播放器页、登录、列表、配置、键位、API 文档 | 全流程可玩；文档可让第三方实现 `LyricsCanvas` | 6–8 |
| P8 联调 | 真实账号、OptiFine/SmoothFont、性能、回归 | 无明显卡顿/泄漏；崩溃率为 0 | 6–9 |

**并行建议**：P1 与 P2 可并行（两人）；P3/P4/P5 共用同一套歌词时序与字体，必须串行；P6 可在 P1 后独立做。

---

## 7. 照抄映射（实现清单）

“允许照抄”不等于复制粘贴能编译。建议按下面这张表逐类翻译，保留算法、改接口：

| Kotlin 参照 | Java 目标 | 处理 |
|---|---|---|
| `NeteaseApi` / `NeteaseLogin` / `NeteasePlayback` | `music/netease/NeteaseClient`、`NeteaseAuth`、`NeteaseStream` | 直译；`object` → 单例或实例 |
| `NeteaseTrack` / `NeteasePlaylist` | `MusicTrack` / `MusicPlaylist` | 去掉 QQ/Apple 字段 |
| `NeteaseDiskCache` / `SessionFiles` | `NeteaseCache` / `AccountStore` | 简化；保留原子写 |
| `AudioDecoder` / `FlacReader` / `DangoVorbis` | `audio/Mp3Decoder`、`FlacDecoder`、`VorbisDecoder` | 后两者已是 Java，改包名即可 |
| `MusicPlayer` | `player/PlayerEngine` | **重写**，剥离 Apple/QQ/点歌/多人 |
| `LyricsProvider` | `lyrics/LyricParser` | 直译 |
| `WallLyricPlacer` / `WallSurfaceFold` / `WallSearchBackoff` | `lyrics/wall/*` | 直译，`Platform` 换成 `WorldQuery` |
| `GravityRainLayout` | `lyrics/rain/*` | 直译 |
| `StanzaBlockLayout` | `lyrics/world/StanzaLayout` | 直译 |
| `SideLyrics` | `lyrics/hud/CockpitLyrics` | 直译 + 简化绘制 |
| `LyricsModule` | `lyrics/LyricsEngine` | 拆分：状态、模式、渲染调度 |
| `CjkFont` / `UiFont` / `MixedText` | `font/*` | 直译；`BufferedImage` → 纹理上传回调 |
| `DynamicIslandModule` / `IslandPlayerCard` | `hud/island/*` | 直译 + 简化绘制 |
| `CoverCache` / `CoverArt` | `cover/*` | 直译 |
| `Platform` | `api/WorldQuery` + `mc/McPlatform` | 接口化 |
| `Gfx` / `LegacyGfx` | `api/LyricsCanvas` + `mc/GlLyricsCanvas` | 重写绘制，保留布局 |

**注意**：`MusicPlayer`、`LyricsModule` 都是 1000+ / 4000+ 行的全局单例，直接翻译会保留它们的耦合。Java 版应先拆成 `PlayerEngine`（状态机）+ `Queue`（队列）+ `StreamLoader`（取流/缓存）+ `AudioPipeline`（解码/输出），再让 `LyricsEngine` 只读 `PlaybackSnapshot`。

---

## 8. 风险

| 风险 | 影响 | 概率 | 缓解 |
|---|---|---|---|
| 网易云接口变更/风控 | 功能失效 | 中 | 协议层隔离；匿名兜底；错误可读；预留维护时间 |
| 真实账号/网络不可用 | 无法验收 | 中 | P0 先在本机验证；准备无会员路径 |
| 歌词渲染与 GL 状态 | 画面错乱/崩溃 | 高 | 一期不用自定义着色器；保存/恢复 GL 状态；多环境实测 |
| CJK 字体图集 | 缺字/模糊/卡顿 | 中 | 预生成常用字；缺字回退；图集分页 |
| OptiFine/SmoothFont | 冲突 | 中 | 提供开关；在 `RenderGameOverlayEvent`/`RenderWorldLastEvent` 内做状态快照 |
| 55–70 人日估算偏差 | 工期 | 中 | P0 后重估；P3–P5 单独设里程碑 |
| 照抄引入 Kotlin 语义 bug | 空指针/相等性/默认值 | 中 | 逐类对照；关键算法写 JUnit |
| 性能（每帧分配、3D 文字 draw call） | 卡顿 | 中 | 缓存布局；批量绘制；距离裁剪 |
| 音频设备/独占 | 无声/爆音 | 中 | 设备探测 + 重建；不接管 OpenAL |

---

## 9. 建议的下一步

1. **P0（3–5 天）**：只验证“扫码 → 搜索 → 取流 → 出声”。这是唯一能证伪项目的一步。
2. **P0 通过后冻结 `api` 包**（数据模型 + `MusicService` + `LyricsCanvas`/`IslandCanvas` + 线程契约），再写占位 UI。
3. **歌词按 P2 → P3 → P4 → P5 顺序做**，每阶段实机验收；不要先做 UI 再补歌词。
4. **灵动岛在 P1 之后即可并行**，它只依赖 `PlaybackSnapshot` 和封面纹理。

---

## 附：关键数字

- 目标代码量：约 1.4 万–1.6 万行 Java 8。
- 估算：**55–70 人日**（逐项 70，按 LOC 折算下限约 55）。
- 关键路径：歌词引擎（25–30 人日）> 后端（18–22）> 灵动岛（6–8）> UI/集成（6–9）。
- 参照实现：DangoMusic `core` 84 文件 / 1.03 万行 / 0 个 Minecraft import；1.7.10 层 115 文件 / 3.21 万行，其中 80 文件 / 2.04 万行不依赖 Minecraft。
- 本会话无法访问 `music.163.com`，真实接口验证必须在你的本机完成。
