package meowmel.quantumhue;

import com.meowmel.quantumhue.Tags;
import net.minecraftforge.common.config.Config;

@Config(modid = Tags.MOD_ID)
public class QuantumHueConfig {

    @Config.Name("Tooltips Color")
    public static TooltipColor tooltips_custom = new TooltipColor();

    @Config.Name("The One Probe Color")
    public static TOPCustomColor top_custom = new TOPCustomColor();

    @Config.Name("Tooltip Animation")
    public static TooltipAnimation tooltip_animation = new TooltipAnimation();

    @Config.Name("Tooltip Background")
    public static TooltipBackground tooltip_background = new TooltipBackground();

    @Config.Name("Tooltip Aesthetic")
    public static TooltipAesthetic tooltip_aesthetic = new TooltipAesthetic();

    @Config.Name("Tooltip Text Effects")
    public static TooltipTextEffects tooltip_text_effects = new TooltipTextEffects();

    @Config.Name("Tooltip Smart Bars")
    public static TooltipSmartBars tooltip_smart_bars = new TooltipSmartBars();

    @Config.Name("Blur Config")
    public static Blur blur = new Blur();

    @Config.Name("Biome Info")
    public static BiomeInfo biome_info = new BiomeInfo();

    @Config.Name("Smooth Scrolling")
    public static SmoothScrolling smoothScrolling = new SmoothScrolling();

    @Config.Name("Middle Click Highlight")
    public static Highlight highlight = new Highlight();

    @Config.Name("Equipment Comparison")
    public static EquipmentComparison equipmentComparison = new EquipmentComparison();

    public static class SmoothScrolling {
        @Config.Name("Scroll Duration")
        @Config.Comment({
                "滚动动画持续时间（毫秒）",
                "值越大，滚动越慢",
                "范围: 0 ~ 5000"
        })
        @Config.RangeInt(min = 0, max = 5000)
        public int scrollDuration = 600;

        @Config.Name("Scroll Step")
        @Config.Comment({
                "滚动步长（像素）",
                "影响每帧滚动的距离",
                "范围: 0 ~ 100"
        })
        @Config.RangeDouble(min = 0, max = 100)
        public double scrollStep = 19.0;

        @Config.Name("Bounce Back Multiplier")
        @Config.Comment({
                "回弹系数",
                "控制滚动超出边界后的回弹强度",
                "建议值: 0.0 ~ 1.0"
        })
        public double bounceBackMultiplier = 0.24;

        @Config.Name("Unlimit FPS")
        @Config.Comment({
                "在标题画面解除 FPS 限制（默认 Minecraft 限制为 30 FPS）",
                "true: 解除限制",
                "false: 保持原有限制"
        })
        public boolean unlimitFps = true;
    }

    public static class BiomeInfo {
        @Config.Name("Enabled")
        @Config.Comment("Enable/disable biome info display")
        public boolean ENABLED = true;

        @Config.Name("Change Delay Ticks")
        @Config.Comment("Consecutive ticks in a new biome before showing its name (20 ticks = 1 second, 0 = immediate)")
        @Config.RangeInt(min = 0, max = 200)
        public int CHANGE_DELAY_TICKS = 20;

        @Config.Name("Fade Out")
        @Config.Comment("Fade out text after biome change")
        public boolean FADE_OUT = true;

        @Config.Name("Display Time")
        @Config.Comment("Duration (in ticks) to show text after biome change when fadeOut=true")
        @Config.RangeInt(min = 0)
        public int DISPLAY_TIME = 40;

        @Config.Name("Fade Speed")
        @Config.Comment("Transparency change speed per tick during fade out")
        @Config.RangeInt(min = 1, max = 255)
        public int FADE_SPEED = 8;

        @Config.Name("Scale")
        @Config.Comment("Text scale multiplier (1.0 = default size)")
        @Config.RangeDouble(min = 0.5, max = 5.0)
        public double SCALE = 3;

        @Config.Name("Text Color")
        @Config.Comment("Text color in RGB hex (e.g. FFFFFF = white)")
        public String TEXT_COLOR = "FFFFFF";

        @Config.Name("Text Shadow")
        @Config.Comment("Enable text shadow")
        public boolean TEXT_SHADOW = true;
    }

    public static class Blur {
        @Config.Comment({
                "是否启用模糊效果",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("启用模糊效果")
        public boolean enabled = true;

        @Config.Comment({
                "自定义着色器文件",
                "留空使用Minecraft内置的blur.json",
                "如果要使用自定义着色器，请填写路径，如: shaders/post/custom_blur.json",
                "默认: shaders/post/blur.json"
        })
        @Config.Name("自定义着色器")
        public String customShader = "shaders/post/blur.json";
    }

    public static class TooltipColor {
        @Config.Comment("是否启用自定义物品提示框颜色")
        @Config.Name("启用")
        public boolean enabled = true;

        @Config.Comment({
                "背景颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xCC1f1f1f (80% 不透明的深灰色)"
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        @Config.Name("背景颜色")
        public int backgroundColor = 0xCC1f1f1f;

        @Config.Comment({
                "默认边框颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xFF4b4b4b (不透明灰色)",
                "当【稀有度着色】关闭时使用此颜色"
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        @Config.Name("边框颜色")
        public int borderColor = 0xFF4b4b4b;

        @Config.Comment({
                "是否根据物品稀有度自动着色边框",
                "true: 启用 (边框颜色根据物品稀有度变化)",
                "false: 禁用 (始终使用默认边框颜色)"
        })
        @Config.Name("稀有度着色")
        public boolean enableRarityColors = true;

        @Config.Comment("List of GUI class names to skip (wildcard support: *Drawer*)")
        @Config.Name("Skipped GUI Patterns")
        public static String[] skippedGuiPatterns = new String[] {
                "*GuiDrawer*"
        };
    }

    public static class TooltipAnimation {
        @Config.Comment({
                "是否启用Tooltip切换动画",
                "当鼠标从不同物品间切换时，Tooltip框会平滑过渡而非瞬间变换",
                "true: 启用平滑过渡",
                "false: 禁用（瞬间切换）"
        })
        @Config.Name("启用")
        public boolean enabled = true;

        @Config.Comment({
                "动画持续时间（毫秒）",
                "值越大，过渡越慢",
                "范围: 50 ~ 500"
        })
        @Config.RangeInt(min = 50, max = 500)
        @Config.Name("动画时长")
        public int duration = 150;

        @Config.Comment({
                "切换物品时物品图标的果冻弹出动画",
                "图标会从略小尺寸弹性弹出、微量过冲后回弹稳定",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("图标弹出动画")
        public boolean icon_pop_enabled = true;

        @Config.Comment({
                "图标弹出动画持续时间（毫秒）",
                "值越大，动画越慢",
                "范围: 100 ~ 1000"
        })
        @Config.RangeInt(min = 100, max = 1000)
        @Config.Name("图标弹出时长")
        public int icon_pop_duration = 800;

        @Config.Comment({
                "图标弹出力度",
                "控制弹性的强弱程度",
                "0.0 = 无弹性效果",
                "1.0 = 最强弹性",
                "范围: 0.0 ~ 1.0"
        })
        @Config.RangeDouble(min = 0.0, max = 1.0)
        @Config.Name("图标弹出力度")
        public double icon_pop_strength = 1.0;
    }

    public static class TooltipBackground {

        @Config.Comment({
                "是否启用Tooltip内部填充和页眉渐变视觉效果",
                " - 内部填充：在背景上叠加一层极淡的边框色",
                " - 页眉渐变：物品名字区域从左到右渐隐的色块",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("启用")
        public boolean enabled = true;
    }

    public static class TooltipAesthetic {

        @Config.Comment({
                "是否启用面板外观增强（圆角、边框流光、四角渐变、稀有度微光）",
                "关闭后完全回到旧版平涂面板",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("启用")
        public boolean enabled = true;

        @Config.Comment({
                "面板四角改为圆角，描边跟着一起圆",
                "true: 圆角面板（旧风格）",
                "false: 直角科技面板（扫描线 + 双层外框 + 窄高光）"
        })
        @Config.Name("圆角面板")
        public boolean rounded = false;

        @Config.Comment({
                "圆角半径（像素），越大越圆",
                "1 = 只切掉一个角像素（一像素圆角）",
                "范围: 1 ~ 10"
        })
        @Config.RangeInt(min = 1, max = 10)
        @Config.Name("圆角半径")
        public int corner_radius = 1;

        @Config.Comment({
                "描边上环绕流动的高光（跑马灯）",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("边框流光")
        public boolean border_flow = true;

        @Config.Comment({
                "给物品图标垫一个 20×20 的极淡白格子（参考 Obscure Tooltips 的默认 slot）",
                "true: 图标落在格子里",
                "false: 裸图标"
        })
        @Config.Name("图标包边")
        public boolean icon_frame = true;

        @Config.Comment({
                "面板内每两行一条的极淡扫描线强度",
                "0 = 关闭，1 ~ 16 = 扫描线的不透明度"
        })
        @Config.RangeInt(min = 0, max = 16)
        @Config.Name("扫描线强度")
        public int scanline_strength = 4;

        @Config.Comment({
                "面板四角渐变：顶部略亮、底部略暗，做出打光感",
                "true: 启用",
                "false: 单色平涂"
        })
        @Config.Name("四角渐变")
        public boolean corner_gradient = true;

        @Config.Comment({
                "稀有度决定描边与强调色（低 alpha 描边），EPIC 额外带环绕微光",
                "需要同时开启 Tooltips Color 里的「稀有度着色」",
                "true: 启用",
                "false: 使用统一描边色"
        })
        @Config.Name("稀有度调色")
        public boolean rarity_palette = true;

        @Config.Comment({
                "EPIC 面板描边上流动的微光",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("稀有度微光")
        public boolean shimmer = true;

        @Config.Comment({
                "微光流动速度",
                "范围: 0.2 ~ 5.0"
        })
        @Config.RangeDouble(min = 0.2, max = 5.0)
        @Config.Name("微光速度")
        public double shimmer_speed = 1.6;
    }

    public static class TooltipTextEffects {

        @Config.Comment({
                "是否启用 Tooltip 字体特效",
                "包含逐字显现、发光、标签高亮条与故障乱码",
                "true: 启用",
                "false: 禁用（完全回退到原版纯文字渲染）"
        })
        @Config.Name("启用")
        public boolean enabled = true;

        @Config.Comment({
                "正文逐字显现（打字机效果）",
                "每页文字在打开 Tooltip 时快速逐个显现",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("逐字显现")
        public boolean typewriter = true;

        @Config.Comment({
                "整页文字显现总时长（毫秒）",
                "越短打字越快；0 表示瞬时全部显示",
                "范围: 0 ~ 3000"
        })
        @Config.RangeInt(min = 0, max = 3000)
        @Config.Name("显现时长")
        public int introDuration = 420;

        @Config.Comment({
                "相邻两行开始打字的间隔（毫秒）",
                "制造从上到下逐行铺开的感觉",
                "范围: 0 ~ 200"
        })
        @Config.RangeInt(min = 0, max = 200)
        @Config.Name("行间隔")
        public int lineStagger = 25;

        @Config.Comment({
                "文字外发光",
                "物品名与 [发光] 区间的文字会带一圈柔和光晕",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("发光")
        public boolean glow = true;

        @Config.Comment({
                "发光强度",
                "0.0 = 无光晕",
                "1.0 = 最强光晕",
                "范围: 0.0 ~ 1.0"
        })
        @Config.RangeDouble(min = 0.0, max = 1.0)
        @Config.Name("发光强度")
        public double glowStrength = 0.35;

        @Config.Comment({
                "标签高亮条",
                "带 [高亮] / [效果] 标签的片段后方会浮现一条发光色带",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("标签高亮")
        public boolean highlight = true;

        @Config.Comment({
                "高亮颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xFFFF3B30 (警示红)"
        })
        @Config.RangeInt(min = Integer.MIN_VALUE, max = Integer.MAX_VALUE)
        @Config.Name("高亮颜色")
        public int highlightColor = 0xFFFF3B30;

        @Config.Comment({
                "故障/乱码特效",
                "带 [故障] / [效果] 标签的片段会周期性爆发出字形位移、缺字、白色块遮挡与红/青残影",
                "true: 启用",
                "false: 禁用"
        })
        @Config.Name("故障特效")
        public boolean glitch = true;

        @Config.Comment({
                "故障爆发间隔（毫秒）",
                "每到这个时间点，故障片段会抖动一次",
                "范围: 1000 ~ 60000"
        })
        @Config.RangeInt(min = 1000, max = 60000)
        @Config.Name("故障间隔")
        public int glitchInterval = 7000;

        @Config.Comment({
                "单次故障爆发持续时间（毫秒）",
                "范围: 100 ~ 1500"
        })
        @Config.RangeInt(min = 100, max = 1500)
        @Config.Name("故障时长")
        public int glitchDuration = 420;

        @Config.Comment({
                "故障强度",
                "控制位移距离、遮挡块大小与残影浓度",
                "0.0 = 最轻微",
                "1.0 = 最剧烈",
                "范围: 0.0 ~ 1.0"
        })
        @Config.RangeDouble(min = 0.0, max = 1.0)
        @Config.Name("故障强度")
        public double glitchIntensity = 0.45;
    }

    public static class TooltipSmartBars {

        @Config.Comment({
                "是否启用智能数值条",
                "检测 tooltip 正文里的「标签: 当前值 / 最大值」行，自动替换为进度条",
                "例如「能量: 1,024 / 10,000 EU」，替换后该行文字会从正文删除，",
                "数值条固定在正文第一条的位置渲染",
                "按住 Shift 时临时回退为原始纯文字，不显示数值条",
                "true: 启用",
                "false: 禁用（所有行保持原文字样式）"
        })
        @Config.Name("启用")
        public boolean enabled = true;

        @Config.Comment({
                "对 Applied Energistics 2 的数值 tooltip 做兼容归一化",
                "例如「Stored Energy: 1.5k/2.0k AE (75%)」「123 Bytes Used / 456」",
                "「123 of 456 Types」会在显示前转成「标签: 数值 / 数值」标准格式",
                "不引用 AE2 类，未安装 AE2 时自动跳过",
                "true: 启用",
                "false: 保持 AE2 原始文案"
        })
        @Config.Name("AE2 兼容")
        public boolean ae2Compat = true;

        @Config.Comment({
                "最多替换多少条",
                "超出的比值行保持原文字，避免一页说明被全部吞掉",
                "范围: 1 ~ 8"
        })
        @Config.RangeInt(min = 1, max = 8)
        @Config.Name("最大数量")
        public int maxBars = 4;

        @Config.Comment({
                "数值条高度（像素）",
                "范围: 8 ~ 12"
        })
        @Config.RangeInt(min = 8, max = 12)
        @Config.Name("条高")
        public int barHeight = 8;

        @Config.Comment({
                "数值条间距（像素）",
                "同时作为最后一条与正文之间的留白",
                "范围: 0 ~ 8"
        })
        @Config.RangeInt(min = 0, max = 8)
        @Config.Name("条间距")
        public int barSpacing = 4;

        @Config.Comment({
                "在条内显示「当前值 / 最大值 单位」",
                "true: 显示",
                "false: 只显示进度与标签"
        })
        @Config.Name("显示数值")
        public boolean showValues = true;

        @Config.Comment({
                "在条内左侧显示标签",
                "true: 显示",
                "false: 只显示进度条与数值"
        })
        @Config.Name("显示标签")
        public boolean showLabel = true;

        @Config.Comment({
                "按标签关键词自动配色",
                "能量=青蓝、温度=橙、耐久=绿、生命=红、流体=蓝、燃料=琥珀、进度=紫等",
                "无法识别的标签使用面板强调色",
                "true: 语义配色",
                "false: 全部使用面板强调色"
        })
        @Config.Name("语义配色")
        public boolean semanticColors = true;
    }

    public static class TOPCustomColor {

        @Config.Comment({
                " 【边框颜色】",
                " 格式: 0xAARRGGBB (ARGB 十六进制)",
                " - AA: 透明度 (00=透明, FF=不透明)",
                " - RR: 红色分量 (00-FF)",
                " - GG: 绿色分量 (00-FF)",
                " - BB: 蓝色分量 (00-FF)",
                " 默认值: 0xFF4b4b4b (不透明的深灰色)",
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        @Config.Name("边框颜色")
        public int borderColor = -16711936;

        @Config.Comment({
                " 【填充颜色】",
                " 格式: 0xAARRGGBB (ARGB 十六进制)",
                " - AA: 透明度 (推荐 88 = 约 53% 不透明)",
                " - RR: 红色分量 (00-FF)",
                " - GG: 绿色分量 (00-FF)",
                " - BB: 蓝色分量 (00-FF)",
                " 默认值: 0x884b4b4b (半透明深灰色)",
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        @Config.Name("填充颜色")
        public int fillColor = 0xCC000033;

        @Config.Comment({
                " 【边框厚度】",
                " 单位: 像素",
                " 范围: 0-10",
                " - 0: 无边框 (完全透明主题)",
                " - 1: 细边框 (简约风格)",
                " - 2: 标准边框 (默认值)",
                " - 3+: 粗边框 (强调效果)",
        })
        @Config.RangeInt(min = 0, max = 10)
        @Config.Name("边框厚度")
        public int thickness = 1;

        @Config.Comment({
                " 【边框偏移】",
                " 单位: 像素",
                " 范围: 0-20",
                " - 0: 边框紧贴内容 (无间距)",
                " - 1: 轻微内边距 (推荐)",
                " - 2-5: 中等间距",
                " - 5+: 较大间距",
        })
        @Config.RangeInt(min = 0, max = 20)
        @Config.Name("边框偏移")
        public int offset = 1;
    }

    public static class Highlight {
        @Config.Name("Enabled")
        @Config.Comment({
                "启用/禁用手表中键提醒功能",
                "true: 启用",
                "false: 禁用"
        })
        public boolean enabled = true;

        @Config.Name("Duration")
        @Config.Comment({
                "高亮持续显示时间（秒）",
                "范围: 1 ~ 120"
        })
        @Config.RangeInt(min = 1, max = 120)
        public int duration = 5;

        @Config.Name("Block Outline Color")
        @Config.Comment({
                "方块线框颜色 (RGB 十六进制)",
                "默认: 00FF00 (绿色)"
        })
        public int color = 0x00FF00;

        @Config.Name("Entity Outline Color")
        @Config.Comment({
                "生物/实体线框颜色 (RGB 十六进制)",
                "默认: FF0000 (红色)"
        })
        public int entityColor = 0xFF0000;

        @Config.Name("Opacity")
        @Config.Comment({
                "线框透明度",
                "范围: 0 ~ 255, 0=完全透明, 255=完全不透明"
        })
        @Config.RangeInt(min = 0, max = 255)
        public int opacity = 200;

        @Config.Name("Line Width")
        @Config.Comment({
                "线框线条宽度",
                "范围: 0.5 ~ 10"
        })
        @Config.RangeDouble(min = 0.5, max = 10)
        public float lineWidth = 2.0f;
    }

    @Config.Name("Chat")
    public static ChatConfig chat = new ChatConfig();

    public static class ChatConfig {
        @Config.Name("Panel Width %")
        @Config.Comment({ "聊天面板占屏幕宽度的百分比", "范围: 30 ~ 90" })
        @Config.RangeInt(min = 30, max = 90)
        public int panelWidthPercent = 65;

        @Config.Name("Panel Max Width")
        @Config.Comment({ "面板最大宽度（像素）", "范围: 200 ~ 1920" })
        @Config.RangeInt(min = 200, max = 1920)
        public int panelMaxWidth = 700;

        @Config.Name("Panel Min Width")
        @Config.Comment({ "面板最小宽度（像素）", "范围: 200 ~ 1000" })
        @Config.RangeInt(min = 200, max = 1000)
        public int panelMinWidth = 300;

        @Config.Name("Sidebar Width")
        @Config.Comment({ "侧边栏宽度（像素）", "范围: 80 ~ 250" })
        @Config.RangeInt(min = 80, max = 250)
        public int sidebarWidth = 115;

        @Config.Name("Accent Color")
        @Config.Comment({ "主题强调色 (RRGGBB 十六进制)", "用于高亮、边框、名字等", "默认: 6688CC (蓝)" })
        public String accentColor = "6688CC";

        @Config.Name("Background Color")
        @Config.Comment({ "面板底色 (RRGGBB 十六进制)", "默认: 0E0E16 (深蓝黑)" })
        public String bgColor = "0E0E16";

        @Config.Name("Own Bubble Color")
        @Config.Comment({ "自己消息气泡颜色 (RRGGBB 十六进制)", "默认: 181830" })
        public String ownBubbleColor = "181830";

        @Config.Name("Other Bubble Color")
        @Config.Comment({ "他人消息气泡颜色 (RRGGBB 十六进制)", "默认: 0E0E22" })
        public String otherBubbleColor = "0E0E22";

        @Config.Name("Text Light")
        @Config.Comment({ "主文字颜色 (RRGGBB 十六进制)", "默认: DDDDDD" })
        public String textLight = "DDDDDD";

        @Config.Name("Text Dim")
        @Config.Comment({ "次要文字颜色 (RRGGBB 十六进制)", "默认: 999999" })
        public String textDim = "999999";
    }

    @Config.Name("Task Board")
    public static TaskBoard taskBoard = new TaskBoard();

    public static class TaskBoard {
        @Config.Name("Enabled")
        @Config.Comment({ "启用群聊任务板（公共记事板）" })
        public boolean enabled = true;

        @Config.Name("Max Tasks Per Group")
        @Config.Comment({ "每个群最多保留多少个任务；超出时优先淘汰最旧的已完成/已删除任务", "范围: 10 ~ 500" })
        @Config.RangeInt(min = 10, max = 500)
        public int maxTasksPerGroup = 100;

        @Config.Name("Max Items Per Task")
        @Config.Comment({ "单个任务最多多少个检查项", "范围: 1 ~ 50" })
        @Config.RangeInt(min = 1, max = 50)
        public int maxItemsPerTask = 20;

        @Config.Name("Max Comments Per Task")
        @Config.Comment({ "单个任务最多多少条评论", "范围: 10 ~ 500" })
        @Config.RangeInt(min = 10, max = 500)
        public int maxCommentsPerTask = 100;

        @Config.Name("Archive Days")
        @Config.Comment({ "已完成任务保留多少天后自动清理", "范围: 1 ~ 365" })
        @Config.RangeInt(min = 1, max = 365)
        public int archiveDays = 30;
    }

    public static class EquipmentComparison {
        @Config.Name("Enabled")
        @Config.Comment({
                "启用/禁用装备对比功能",
                "鼠标悬停在可装备物品上时，同时显示已装备物品的Tooltip进行对比",
                "true: 启用",
                "false: 禁用"
        })
        public boolean enabled = true;

        @Config.Name("Default On")
        @Config.Comment({
                "默认显示对比（按下快捷键隐藏而非显示）",
                "true: 默认显示对比，按键时隐藏",
                "false: 默认隐藏对比，按键时显示"
        })
        public boolean defaultOn = false;

        @Config.Name("Strict Mode")
        @Config.Comment({
                "严格模式：只比较相同物品类型",
                "例如：剑只能与剑对比，不能与斧对比",
                "true: 启用严格模式",
                "false: 关闭严格模式"
        })
        public boolean strict = false;

        @Config.Name("Blacklist")
        @Config.Comment({
                "不参与对比的物品注册名列表",
                "格式: modid:item_name",
                "例如: minecraft:stick"
        })
        public String[] blacklist = new String[0];

        @Config.Name("Badge Text")
        @Config.Comment({
                "对比徽章显示的文字",
                "留空则使用默认文字\"已装备\""
        })
        public String badgeText = "";

        @Config.Name("Override Badge Text")
        @Config.Comment({
                "是否使用自定义徽章文字",
                "true: 使用 badgeText 中的自定义文字",
                "false: 使用内置默认文字\"已装备\""
        })
        public boolean overrideBadgeText = false;

        @Config.Name("Badge Text Color")
        @Config.Comment({
                "徽章文字颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xFFFFFFFF (白色)"
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        public int badgeTextColor = 0xFFFFFFFF;

        @Config.Name("Badge Background Color")
        @Config.Comment({
                "徽章背景颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xCC1f1f1f"
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        public int badgeBackgroundColor = 0xCC1f1f1f;

        @Config.Name("Badge Border Start Color")
        @Config.Comment({
                "徽章上/左边框颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xFF4b4b4b"
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        public int badgeBorderStartColor = 0xFF4b4b4b;

        @Config.Name("Badge Border End Color")
        @Config.Comment({
                "徽章下/右边框颜色",
                "格式: 0xAARRGGBB",
                "默认: 0xFF4b4b4b"
        })
        @Config.RangeInt(min = 0x00000000, max = 0xFFFFFFFF)
        public int badgeBorderEndColor = 0xFF4b4b4b;
    }

    /**
     * 创建世界界面现代化（移植自 CreateWorldUI）
     */
    @Config.Name("Create World UI")
    public static CreateWorld createWorld = new CreateWorld();

    public static class CreateWorld {

        public String[] preferredWorldTypes = { "ffd_cac", "rtgc", "BIOMESOP", "default" };

        @Config.Name("Modern White Tab Text")
        @Config.Comment({
                "顶部标签页文字使用白色",
                "需要 vintagefix + 现代纹理资源包(modernity/mc-new-textures)才生效",
                "false: 悬停/选中时文字为黄色"
        })
        public boolean topTabCharatorModernWhite = false;

        @Config.Name("Enable Gamerule Editor")
        @Config.Comment({
                "启用游戏规则编辑器",
                "在创建世界界面的\"更多\"标签页中显示入口按钮"
        })
        public boolean gameruleEdit = true;

        @Config.Name("In-Game Gamerule Editor")
        @Config.Comment({
                "启用游戏内游戏规则编辑器",
                "允许使用 /gameruleEditor 命令在游戏内打开编辑器"
        })
        public boolean igGameruleEdit = false;

        @Config.Name("Enable Other More Tab Button")
        @Config.Comment({
                "显示未使用的现代功能按钮",
                "在\"更多\"标签页中显示实验性功能和数据包占位按钮"
        })
        public boolean enableOtherMoreTabButton = false;

        @Config.Name("Show World Name Placeholder")
        @Config.Comment({
                "世界名称输入框为空时显示占位提示文字"
        })
        public boolean showWorldNamePlaceHolder = false;

        @Config.Name("Disable Create Button When World Name Is Blank")
        @Config.Comment({
                "世界名称为空时禁用创建按钮"
        })
        public boolean disableCreateButtonWhenWNIsBlank = false;

        @Config.Name("Enable Difficulty Lock Button")
        @Config.Comment({
                "在难度选择旁显示难度锁定按钮"
        })
        public boolean enableLock = false;

        @Config.Name("Enable Reload Button")
        @Config.Comment({
                "在游戏规则编辑器中显示重置按钮"
        })
        public boolean enableResetButton = false;

        @Config.Name("Highlight Changed Rules in Chat")
        @Config.Comment({
                "聊天栏通知中修改的规则名用黄色高亮显示"
        })
        public boolean changedRulesInChatHighLighted = false;

        @Config.Name("Highlight Modified Rules in GUI")
        @Config.Comment({
                "游戏规则编辑器中修改过的规则名用黄色高亮显示"
        })
        public boolean highlightModifiedRulesInGUI = true;
    }

    /**
     * 主菜单（标题画面）科幻化接管
     */
    @Config.Name("Main Menu")
    public static MainMenu mainMenu = new MainMenu();

    public static class MainMenu {

        @Config.Name("Enabled")
        @Config.Comment({
                "接管主菜单：不透明自绘背景（网格 + PCB 走线）盖掉全景天空盒与 Minecraft 标题图，",
                "按钮改为右侧仪器台布局，左上角放 GTQT 齿轮 + 字标",
                "false: 完全保持原版主菜单"
        })
        public boolean enabled = true;

        @Config.Name("Dyson Sphere")
        @Config.Comment("背景左侧画三维戴森球（球心在屏幕左边缘，直径等于屏幕高度）")
        public boolean emblem = true;

        // 网格曾经是主菜单独有的一层开关。背景统一之后网格属于共享背景（Backdrop），
        // 与加载画面/其它界面用的是同一条绘制路径，按屏幕单独开关已经没有意义，故移除。
    }

    /**
     * ESC 暂停界面科幻化接管
     */
    @Config.Name("Pause Menu")
    public static PauseMenu pauseMenu = new PauseMenu();

    public static class PauseMenu {

        @Config.Name("Enabled")
        @Config.Comment({
                "接管 ESC 暂停界面：中心圆盘 + 戴森球（取代等高线地图），左侧四张主卡，",
                "右侧弧形排列的磁贴，圆盘底部弧形「返回游戏」，左下电源键与玩家档案卡",
                "按钮动作、存档退出、选项返回链仍走原版逻辑；只换绘制与命中判定",
                "false: 完全保持原版暂停菜单（含模糊与黑纱）"
        })
        public boolean enabled = true;

        @Config.Name("Animation")
        @Config.Comment({
                "开场/收场动画：圆盘展开 → 卡片依次飞入 → 磁贴沿弧浮现 → 档案卡弹入",
                "关闭后界面立即定格出现（低配机、录屏或对动效敏感时使用）"
        })
        public boolean animation = true;

        @Config.Name("Parallax")
        @Config.Comment({
                "鼠标视差：面板随指针位置轻微倾斜（指针按下时自动归位）",
                "窄窗口（紧凑布局）下自动停用"
        })
        public boolean parallax = true;

        @Config.Name("Vanilla Shortcuts")
        @Config.Comment({
                "在右侧磁贴列追加原版子界面的快捷入口（都已存在，只是原本藏在「选项」里两跳）：",
                "视频设置 / 按键 / 声音 / 聊天 / 语言 / 资源包 / 皮肤定制 / Snooper",
                "点进去按「完成」会回到本界面；false 则只显示原版暂停菜单本来就有的按钮"
        })
        public boolean vanillaShortcuts = true;

        @Config.Name("Debug Tiles")
        @Config.Comment({
                "调试用：在右侧磁贴列追加 N 个空磁贴（无动作、无标签含义），",
                "用于在包里还没有那么多按钮时检查滚轮与排布；正式使用请设为 0"
        })
        @Config.RangeInt(min = 0, max = 12)
        public int placeholderTiles = 0;
    }

    /**
     * 进入世界（读取存档）时的界面
     */
    @Config.Name("World Loading")
    public static WorldLoading worldLoading = new WorldLoading();

    public static class WorldLoading {

        @Config.Name("Enabled")
        @Config.Comment({
                "接管读取存档、进入世界时的界面：原版的泥土平铺底 + 两行文字 + 双色进度条",
                "替换为共享背景（网格 + PCB 走线）与自绘 HUD",
                "false: 保持原版泥土底"
        })
        public boolean enabled = true;
    }

    /**
     * 公告的远程拉取参数，这里是唯一一份（没有另外的内置默认值类）
     *
     * <p>页签不在这里配置：公告页固定为更新日志 / 公告 / 社群服务 / 邮件四个。
     */
    @Config.Name("Notice")
    public static Notice notice = new Notice();

    public static class Notice {

        @Config.Name("Check Version On Login")
        @Config.Comment({
                "登录时检查远程版本",
                "只影响聊天栏提示，不弹窗"
        })
        public boolean checkVersionOnLogin = true;

        @Config.Name("Show On Login")
        @Config.Comment({
                "登录时自动打开公告页"
        })
        public boolean showOnLogin = true;

        @Config.Name("Version Index Url")
        @Config.Comment({
                "版本更新公告索引（纯 JSON），索引列出目录内的版本 JSON 文件名",
                "模组先比较文件名里的版本号，只下载比本地新的文件",
                "留空表示不拉取该项"
        })
        public String versionIndexUrl =
                "https://raw.githubusercontent.com/GTQT/GT-QuantumTransition/main/remote/version/index.json";

        @Config.Name("Announcement Index Url")
        @Config.Comment({
                "公告索引（纯 JSON），索引列出公告 JSON 文件名",
                "留空表示不拉取"
        })
        public String announcementIndexUrl =
                "https://raw.githubusercontent.com/GTQT/GT-QuantumTransition/main/remote/announcement/index.json";

        @Config.Name("Community Url")
        @Config.Comment({
                "社群服务远程文本地址",
                "留空表示不拉取"
        })
        public String communityUrl =
                "https://raw.githubusercontent.com/GTQT/GT-QuantumTransition/main/remote/community.txt";

        @Config.Name("Mirrors")
        @Config.Comment({
                "直连失败后的镜像模板，按顺序逐个尝试；空列表表示不启用",
                "模板里的 {url} 会替换成原始地址，没有占位符时按前缀拼接",
                "例如: https://ghfast.top/{url}",
                "镜像只是 GitHub 直连失败时的备选，直连成功时不会走它"
        })
        public String[] mirrors = new String[0];

        @Config.Name("Local Proxy Port")
        @Config.Comment({
                "直连失败后尝试的本机代理端口（127.0.0.1），只允许填一个；填 0 表示不启用",
                "常见取值: Clash 混合端口 7890、 Clash Verge 7897、 v2rayN 10809",
                "端口没在监听时会自动跳过"
        })
        @Config.RangeInt(min = 0, max = 65535)
        public int localProxyPort = 7890;

        @Config.Name("Timeout Ms")
        @Config.Comment({
                "单次 HTTP 请求超时（毫秒）"
        })
        @Config.RangeInt(min = 1000, max = 60000)
        public int timeoutMs = 10000;
    }
}
