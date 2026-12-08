package com.afyzfur.afyzhub.data.settings

import com.afyzfur.afyzhub.ui.theme.ThemePalette

/**
 * 消息的呈现形态。
 *
 * 改版初期助手消息一律无容器、用户消息一律有气泡，靠不对称区分双方。
 * 但这个不对称本身会让人觉得两边"不是一套东西"，是否接受因人而异，
 * 因此改为两边各自可选。
 */
enum class ChatAnimation(val id: String, val label: String) {
    FADE("fade", "渐隐淡出"),
    SLIDE("slide", "水平滑入");
    companion object { fun fromId(id: String?) = if (id == "slide") SLIDE else FADE }
}
enum class BubbleStyle(val id: String, val label: String) {
    /** 有底色容器，宽度随内容 */
    BUBBLE("bubble", "气泡"),

    /**
     * 无容器，占满可用宽度。
     *
     * 助手消息用这个的好处是代码块与表格能获得完整宽度；
     * 代价是与用户消息的区分只剩对齐方向。
     */
    PLAIN("plain", "无气泡");

    companion object {
        fun fromId(id: String?, default: BubbleStyle): BubbleStyle =
            entries.firstOrNull { it.id == id } ?: default
    }
}

/**
 * 头像显示方式。
 *
 * 不做「自动获取模型 logo」：各提供商没有稳定的公开 logo 地址，
 * 网络拉取既不可靠也会引入额外请求与缓存问题。内置图标按提供商区分，
 * 用户也可以自选图片。
 */
enum class AvatarMode(val id: String, val label: String) {
    /**
     * 不显示头像。
     *
     * 保留以兼容旧存值，但不再作为可选项呈现——"是否显示"已由
     * showUserAvatar / showAssistantAvatar 两个开关表达，
     * 三处控制同一件事会互相干扰：此前 NONE 会静默拦住那两个开关，
     * 用户打开开关却看不到任何变化。
     */
    NONE("none", "不显示"),

    /** 内置图标：助手按当前提供商取标识，用户用通用人形图标 */
    BUILTIN("builtin", "默认"),

    /** 用户自选图片，未设置时回落到内置图标 */
    CUSTOM("custom", "自定义图片");

    companion object {
        /**
         * 默认显示内置图标。
         *
         * 此前默认 NONE，与「显示我的头像」「显示助手头像」两个开关冲突：
         * 那两项默认开启，却被这里的 NONE 全部拦住，
         * 用户设了自定义头像也看不到变化，只会以为功能没生效。
         */
        val DEFAULT = BUILTIN

        fun fromId(id: String?): AvatarMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** 聊天背景的显示方式。 */
/**
 * 背景图的视觉处理方式。
 *
 * 遮罩与模糊解决的是同一个问题——背景图削弱文字对比度——但手段
 * 不同：遮罩压低整体亮度，保留画面细节；模糊抹掉高频细节，保留
 * 色调与明暗关系。图片本身花哨时模糊更有效，而想看清画面内容时
 * 遮罩更合适，所以让用户自己选而不是替他决定。
 *
 * 两者可以同时生效（[BOTH]）：深色图配深色文字时，单靠模糊不够，
 * 还得压暗。
 */
enum class ChatBackgroundEffect(val id: String, val label: String) {
    /** 只压暗 */
    DIM("dim", "遮罩"),

    /** 只模糊 */
    BLUR("blur", "模糊"),

    /** 先模糊再压暗 */
    BOTH("both", "模糊 + 遮罩");

    /** 该效果是否用到遮罩强度 */
    val usesDim: Boolean get() = this != BLUR

    /** 该效果是否用到模糊强度 */
    val usesBlur: Boolean get() = this != DIM

    companion object {
        /**
         * 默认只用遮罩。
         *
         * 与旧版本行为一致：此前只有遮罩这一种处理，升级上来的用户
         * 不该因为默认值变化而看到背景突然变模糊。
         */
        val DEFAULT = DIM

        fun fromId(id: String?): ChatBackgroundEffect =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

enum class ChatBackgroundMode(val id: String, val label: String) {
    /** 纯色，取主题的 surfaceContainer */
    NONE("none", "跟随主题"),

    /** 用户自选图片 */
    IMAGE("image", "自定义图片");

    companion object {
        val DEFAULT = NONE

        fun fromId(id: String?): ChatBackgroundMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** 颜色模式。 */
enum class ColorMode(val id: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        val DEFAULT = SYSTEM
        fun fromId(id: String?): ColorMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT

        /**
         * 按 跟随系统 → 浅色 → 深色 循环。
         *
         * 三个取值点两次就能到任意一个，比进子页面选再退出来更快，
         * 所以设置首页那一项直接点着切。
         */
        fun next(current: ColorMode): ColorMode =
            entries[(entries.indexOf(current) + 1) % entries.size]
    }
}

/**
 * 消息元信息的显示开关。
 *
 * 分项而非单个总开关：参考对象把 token 用量、缓存命中、吐字速度、耗时、
 * 完整时间戳和操作行全部常驻，一条消息带三行元信息，默认状态偏拥挤。
 * 这里把暴露程度交给用户决定——默认只开时间戳与操作行，
 * 需要调试的用户可以全部打开。
 *
 * [showTokenUsage] / [showSpeed] / [showLatency] 依赖阶段 6 的 Room 字段，
 * 历史消息缺少数据时对应项不显示。
 */
enum class MetadataStyle(val id: String) {
    SEPARATE("separate"), COMBINED("combined");
    companion object {
        fun fromId(id: String?): MetadataStyle = entries.firstOrNull { it.id == id } ?: SEPARATE
    }
}

data class MessageDisplayOptions(
    val showTimestamp: Boolean = true,
    val showActions: Boolean = true,
    val showModelName: Boolean = false,
    // 默认开: 用户需要常驻看到 token 用量与缓存命中
    val showTokenUsage: Boolean = true,
    val showSpeed: Boolean = false,
    val showLatency: Boolean = false,
    val metadataStyle: MetadataStyle = MetadataStyle.SEPARATE
) {
    /** 是否有任何依赖 usage 数据的项被打开，用于跳过整行渲染 */
    val anyUsageShown: Boolean
        get() = showTokenUsage || showSpeed || showLatency
}

/**
 * 聊天界面的外观设置。
 *
 * 单独成组而非平铺进 [UiPreferences]：这几项只影响消息列表的渲染，
 * 由聊天页整体接收，避免为每项单独穿参。
 */
data class ChatAppearance(
    val modelPanelSeeThrough: Float = 0.35f,
    val thinkingPanelSeeThrough: Float = 0.35f,
    val condensedGlass: Boolean = true,
    val animation: ChatAnimation = ChatAnimation.FADE,
    /**
     * 用户消息默认有气泡。
     *
     * 曾改为默认无气泡以求两侧形态一致，但那样在有背景图时几乎
     * 分不出哪句是自己说的——文字直接浮在图上，没有边界。气泡
     * 提供了这个边界，这比形态统一更要紧。
     */
    val userBubble: BubbleStyle = BubbleStyle.BUBBLE,
    /**
     * 助手消息默认有气泡。
     *
     * 代价是代码块与表格用不满整个宽度，但可读性优先——尤其配
     * 背景图时，无气泡的正文与背景混在一起很难读。
     */
    val assistantBubble: BubbleStyle = BubbleStyle.BUBBLE,
    val avatarMode: AvatarMode = AvatarMode.DEFAULT,
    /** 自定义用户头像的本地文件路径，未设置为 null */
    val userAvatarPath: String? = null,
    /** 自定义助手头像的本地文件路径，未设置为 null */
    val assistantAvatarPath: String? = null,
    /**
     * 是否显示用户头像。
     *
     * 与 [avatarMode] 分工：模式决定"用什么图"（默认图标还是自定义图片），
     * 这两个开关决定"哪一侧显示"。分开是因为两个诉求正交——
     * 有人只想看助手头像，不希望自己的重复出现在每条消息旁。
     *
     * 默认开启：用户设置了自定义头像却看不到它在哪，会以为没生效。
     */
    val showUserAvatar: Boolean = true,
    /** 是否显示助手头像。默认开启 */
    val showAssistantAvatar: Boolean = true,
    val backgroundMode: ChatBackgroundMode = ChatBackgroundMode.DEFAULT,
    /** 背景图的本地文件路径 */
    val backgroundPath: String? = null,
    /**
     * 背景图暗化程度（0..1）。
     *
     * 背景图会削弱文字对比度，尤其浅色图配深色文字。
     * 叠一层可调的遮罩比要求用户自己处理图片实际。
     */
    val backgroundDim: Float = 0.35f,
    /**
     * 顶栏是否透明，仅在有背景图时有意义。
     *
     * 默认透明：顶栏本就没有独立内容，铺色会把背景图切掉一条。
     */
    val transparentTopBar: Boolean = true,
    /**
     * 输入栏是否透明。
     *
     * 默认不透明：输入栏承载文本输入，背景图透上来会明显影响
     * 输入内容与占位文字的可读性。想要通透观感的用户可以打开。
     */
    val transparentInputBar: Boolean = false,
    /**
     * 输入栏的透视强度。
     *
     * 与 [transparentInputBar] 并存而非取代：那个开关决定"要不要透"，
     * 这个决定"透多少"。合成一个 0..1 的值看着更简洁，但那样关掉再打开
     * 就丢了原先调好的强度。
     */
    val inputBarSeeThrough: Float = 0.35f,
    /**
     * 输入栏是否悬浮样式。
     *
     * 悬浮式四周留边、四角全圆、不贴屏幕底边，通栏式铺满宽度只圆上方
     * 两角。两者对透视的观感差别很大：悬浮式露出的背景更多，透视强度
     * 低一点就够；通栏式则要调高才看得出。
     */
    val inputBarFloating: Boolean = false,
    /**
     * 是否增强透视。
     *
     * 关闭时只有底色半透，输入的文字与图标保持不透明——透上来的是背景图，
     * 文字始终清晰。开启时纳入背后压着的消息，输入文字、光标与控件仍保持不透明。
     *
     * 分成两档而非只给一个强度：两者的取舍点不同，前者要的是"背景好看
     * 且不影响打字"，后者要的是"界面通透"，用同一个滑块表达不了。
     */
    val inputBarDeepSeeThrough: Boolean = false,
    /**
     * 背景图的处理方式：遮罩、模糊或两者。
     */
    val backgroundEffect: ChatBackgroundEffect = ChatBackgroundEffect.DEFAULT,
    /**
     * 背景图模糊半径（0..1，映射到实际 dp）。
     *
     * 默认给一个中等值而非 0：用户切到模糊效果时应当立刻看到区别，
     * 若默认为 0 会以为切换没生效。
     */
    val backgroundBlur: Float = 0.4f,
    /**
     * 头像模糊半径（0..1）。
     *
     * 默认 0 即不模糊。这个选项的用途是让自定义头像不那么抢眼——
     * 有人想用一张画面复杂的图当头像，又不希望它盖过消息内容。
     */
    val avatarBlur: Float = 0f,
    val searchOpacity: Float = 1f,
    val thinkingOpacity: Float = 1f,
    val bodyOpacity: Float = 1f,
    val infoOpacity: Float = 1f,
    /**
     * 图片内容的版本号，每次保存图片递增。
     *
     * ImageStore 用固定文件名保存，换图后路径不变，渲染层无法从路径
     * 判断内容已更新。这个值参与图片解码的缓存 key，使换图后能立即刷新。
     */
    val imageVersion: Long = 0L
) {
    /** 是否需要渲染背景图层 */
    val hasBackgroundImage: Boolean
        get() = backgroundMode == ChatBackgroundMode.IMAGE && !backgroundPath.isNullOrBlank()

    /**
     * 是否需要为消息预留头像位。
     *
     * 只看两个显示开关，不再看 [avatarMode]。后者现在只决定"用什么图"，
     * 旧存值里的 NONE 不再拦住显示——那个耦合导致开关看似无效，
     * 且靠迁移修复的方案在标记已置而值未改的状态下无法自愈。
     */
    val showAvatars: Boolean get() = showUserAvatar || showAssistantAvatar
}

/**
 * 界面偏好。与 [AppSettings] 分开：后者是"以什么配置发请求"，
 * 这里是"界面怎么显示"，两者的读取方与变更频率都不同。
 */
data class UiPreferences(
    val colorMode: ColorMode = ColorMode.DEFAULT,
    /**
     * Android 12+ 生效，取系统壁纸配色。
     *
     * 开启时 [palette] 不生效——动态取色的整套色板来自壁纸，
     * 无法与预设配色叠加。
     */
    val dynamicColor: Boolean = true,
    /** 关闭动态取色时使用的预设配色 */
    val palette: ThemePalette = ThemePalette.DEFAULT,
    val messageDisplay: MessageDisplayOptions = MessageDisplayOptions(),
    val chatAppearance: ChatAppearance = ChatAppearance(),
    /** 空会话首屏的提示词候选池 */
    val quickPrompts: List<String> = DefaultQuickPrompts,
    /**
     * 是否每次进入空会话时随机抽取一批提示词。
     *
     * 关闭时按配置顺序取前若干条，行为可预期；开启时同一份配置
     * 每次展示不同组合，适合候选池较大的情况。
     */
    val shufflePrompts: Boolean = true
)

/**
 * 首次安装时的日常问候与聊天开场候选。
 *
 * 用户可在快捷提示设置中自行编辑；重置时恢复这一组默认内容。
 */
val DefaultQuickPrompts = listOf(
    "今天过得怎么样？",
    "今天有什么新鲜事想分享吗？",
    "最近有什么事让你开心？",
    "最近有遇到什么烦心事吗？",
    "今天有什么计划？",
    "最近在忙些什么？",
    "最近在看什么书或剧？",
    "最近听到什么好听的歌？",
    "这几天休息得怎么样？",
    "有什么小事值得庆祝吗？",
    "最近在尝试什么新东西？",
    "今天想聊点什么？",
    "有什么想法想一起梳理吗？",
    "最近有什么期待的事？",
    "今天需要我帮你做点什么？",
    "要不要先从一件轻松的事聊起？"
)

/** 首屏一次展示的提示词条数。 */
const val QUICK_PROMPT_DISPLAY_COUNT = 4
