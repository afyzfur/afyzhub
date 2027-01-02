package com.afyzfur.afyzhub.ui.settings

import com.afyzfur.afyzhub.ui.theme.ink

import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import com.afyzfur.afyzhub.ui.motionMillis
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import com.afyzfur.afyzhub.ui.theme.MenuRadius

/**
 * 设置页的公共组件。
 *
 * 版式要点（见 docs/ui-redesign.md 4.4）：
 * - 分类标题在容器**外部**，用强调色
 * - 同类项装进一个圆角容器，靠间距分隔，不用分割线
 * - 每项带图标、标题、副标题，副标题说明该项管什么
 */

/** 分类标题。置于分组容器外侧 */
@Composable
fun SettingsCategoryTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 32.dp, top = 16.dp, bottom = 4.dp)
    )
}

/**
 * 设置行的统一点击修饰符。
 *
 * 用整行的轻微底色反馈，裁剪交给分组或选项本身，不叠加第二层涟漪。
 */
@Composable
fun Modifier.settingsRowClickable(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val tint = MaterialTheme.colorScheme.onSurface
    val strength by animateFloatAsState(if (pressed) .065f else 0f,
        tween(motionMillis(if (pressed) 75 else 145)), label = "row-press")
    return drawWithContent {
        if (strength > 0f) drawRect(tint.copy(alpha = strength))
        drawContent()
    }.clickable(interactionSource = source, indication = null, onClick = onClick)
}

/** 设置模块的实色分组；不修改聊天界面共用的形状令牌。 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape: androidx.compose.ui.graphics.Shape = AppShapeTokens.SettingsGroup,
    content: @Composable () -> Unit
) {
    Surface(
        color = color,
        shape = shape,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        // 内容层再裁一次圆角。形状定义在 Surface 上时，组内各项的
        // clickable 拿不到这个形状，涟漪按整行矩形扩散，首尾两项按下
        // 就会在圆角处露出方角。裁剪把涟漪限制在圆角轮廓内。
        //
        // 这里不能再加竖向内边距。加了之后首尾两项与圆角之间会隔开
        // 一段距离，涟漪止步于内边距的直边而非圆角轮廓，看起来仍是
        // 方的——上一版就是这么写的，所以只改了一半。条目自身已有
        // 足够的高度与内边距，不需要在组这一层再补
        Column(modifier = Modifier.clip(shape)) {
            content()
        }
    }
}

/**
 * 组内条目之间的分隔线。
 *
 * 由调用方在需要的位置显式插入，而不是让 [SettingsGroup] 自动在
 * 每个子项之间加：Compose 的 content lambda 拿不到子项数量，
 * 无法判断哪里是边界，硬做需要引入子项包装类型。
 *
 * 两端与内容区内边距对齐，既适用于图标行也适用于表单。
 */
@Composable
fun SettingsItemDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        modifier = Modifier.padding(horizontal = 18.dp)
    )
}

/**
 * 文本输入条目。
 *
 * 用 BasicTextField 而非 OutlinedTextField：后者自带描边与浮动标签，
 * 与分组容器的设计语言冲突——容器已经提供了边界，再套一层描边会
 * 出现双重框线。标签改为条目内的固定标题。
 *
 * [trailing] 用于放「默认」这类就地操作，避免为一个按钮单开一行。
 */
@Composable
fun SettingsTextFieldItem(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    subtitle: String? = null,
    singleLine: Boolean = true,
    /**
     * 编辑对象的标识。它变化时输入框才用外部值重建。
     *
     * 不传则整个界面生命周期内只初始化一次——对于设置项里那些
     * 一对一绑定某个键的输入框，这正是想要的。切换配置组这类
     * "同一个输入框换了编辑对象"的场景必须传，否则会继续显示上一组的值。
     */
    identityKey: Any? = Unit,
    trailing: (@Composable () -> Unit)? = null,
    passwordVisibleToggle: Boolean = false,
    maxLines: Int = Int.MAX_VALUE
) {
    var passwordVisible by remember(identityKey) { mutableStateOf(false) }
    var editing by remember(identityKey) { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (editing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            trailing?.invoke()
        }

        Spacer(Modifier.height(6.dp))
        // 用 TextFieldValue 而非 String：String 重载在外部值回填时会把
        // 选区重置到 0。这里的值要经过 DataStore 异步往返才回来，于是每敲
        // 一个字光标就跳回开头，下一个字符插到最前面。
        //
        // 本地状态是打字期间的唯一来源，外部值只在 identityKey 变化时
        // 用来重建。上一版试图比较"外部值是否变了"，但 DataStore 回填的
        // 是上一次的值，快速连打时回填到达那刻 value 与本地记录必然不等，
        // 条件再次成立、光标被拉走，于是仍然打不进字。
        //
        // 关键在于：外部值在打字期间的每次变化都是我们自己刚写出去的回声，
        // 没有任何一次需要反向覆盖本地。真正需要重建的只有换了编辑对象
        // （切换配置组、换一条会话），而那由 identityKey 标识。
        var field by remember(identityKey) {
            mutableStateOf(TextFieldValue(value))
        }
        LaunchedEffect(identityKey, value, editing) {
            if (!editing && field.text != value) {
                field = TextFieldValue(value)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().testTag("settings-editor-$title").editorSurface(editing)
                .padding(start = 12.dp, end = if (passwordVisibleToggle) 0.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        BasicTextField(
            value = field,
            onValueChange = {
                field = it
                onValueChange(it.text)
            },
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else maxLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            visualTransformation = if (passwordVisibleToggle && !passwordVisible) {
                PasswordVisualTransformation()
            } else VisualTransformation.None,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.weight(1f).onFocusChanged { editing = it.isFocused }.keepEditorVisible(),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = if (singleLine) 6.dp else 12.dp),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                    if (field.text.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge,
                            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    inner()
                }
            }
        )
        if (passwordVisibleToggle) {
            Icon(
                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = if (passwordVisible) com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_f3d9423a572e) else com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_caddc83f0131),
                modifier = Modifier.testTag("password-toggle").size(48.dp).clip(AppShapeTokens.CircleButton)
                    .clickable { passwordVisible = !passwordVisible }
                    .padding(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        }

        subtitle?.let {
            Spacer(Modifier.height(6.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // 说明文字不换行，超出部分横向滑动查看。换行会让每个
                // 输入项的高度参差不齐，一屏能看到的项数也少掉几个；
                // 而这些说明本身是一句话，横向读比折成两行更连贯
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )
        }
    }
}

/**
 * 跳转型条目。右侧箭头表明会进入子页面。
 */
@Composable
fun SettingsNavItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    SettingsRowBase(
        icon = icon,
        title = title,
        subtitle = subtitle,
        modifier = Modifier.settingsRowClickable(onClick = onClick)
    ) {
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 操作型条目。点击就地执行，不跳页，因此右侧不放箭头。
 *
 * [destructive] 为 true 时整行用错误色——删除这类不可撤销的操作
 * 值得在点之前就看出来，而不是只在确认弹窗里才提示。
 */
@Composable
fun SettingsActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    SettingsRowBase(
        icon = icon,
        title = title,
        subtitle = subtitle.orEmpty(),
        modifier = Modifier.settingsRowClickable(onClick = onClick),
        accent = tint
    )
}

/**
 * 行内开关条目。整行可点，与只点开关等效。
 */
@Composable
fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    SettingsRowBase(
        icon = icon,
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        modifier = if (enabled) {
            Modifier.settingsRowClickable { onCheckedChange(!checked) }
        } else {
            Modifier
        }
    ) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

/**
 * 行内展示型条目，右侧放当前值。
 * 用于取值简单、无需子页面的项，例如颜色模式。
 */
@Composable
fun SettingsValueItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String,
    onClick: () -> Unit
) {
    SettingsRowBase(
        icon = icon,
        title = title,
        subtitle = subtitle,
        modifier = Modifier.settingsRowClickable(onClick = onClick)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * 下拉选择条目。
 *
 * 相比循环点击：取值超过两三个时，循环要点很多次才能到目标，而且
 * 点之前看不到有哪些选项。相比进子页面：下拉不离开当前页，选完
 * 立刻能看到效果，适合像颜色模式这种"改完要马上看结果"的项。
 *
 * 右侧的选择按钮本身显示当前值，兼作展开入口——不额外放一个箭头
 * 图标是因为按钮自带的下箭头已经表明可展开。
 */
@Composable
fun <T> SettingsDropdownItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    SettingsRowBase(icon = icon, title = title, subtitle = subtitle) {
        SettingsDropdownControl(options, selected, label, onSelect, fullWidth = false)
    }
}

@Composable
internal fun <T> SettingsDropdownControl(
    options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, fullWidth: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .testTag("settings-dropdown").editorSurface(expanded),
            onClick = { expanded = true },
            color = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = AppShapeTokens.InputField
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = label(selected),
                    modifier = Modifier.weight(1f, fill = fullWidth),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = if (fullWidth) Int.MAX_VALUE else 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp).rotate(if (expanded) 180f else 0f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (expanded) {
            Popup(
                popupPositionProvider = remember { SettingsMenuPositionProvider() },
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 3.dp
                ) {
                    Column(Modifier.width(IntrinsicSize.Max).heightIn(max = 320.dp)
                        .clip(MaterialTheme.shapes.extraSmall).testTag("settings-dropdown-content")
                        .verticalScroll(rememberScrollState())) {
                        options.forEachIndexed { index, option ->
                            DropdownMenuItem(
                                modifier = Modifier.testTag("settings-dropdown-option-$index")
                                    .clip(settingsDropdownOptionShape(index, options.size)),
                                text = { Text(label(option)) },
                                onClick = { onSelect(option); expanded = false },
                                trailingIcon = {
                                    if (option == selected) {
                                        Icon(Icons.Default.Check, null, Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Anchor below the button, flip above it when needed, and stay inside the window. */
internal class SettingsMenuPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width
            else anchorBounds.left
        val below = anchorBounds.bottom
        val y = if (below + popupContentSize.height <= windowSize.height) below
            else anchorBounds.top - popupContentSize.height
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
        )
    }
}

/** Match only the exposed ends of a menu; interior rows remain flush. */
internal fun settingsDropdownOptionShape(index: Int, count: Int): RoundedCornerShape = RoundedCornerShape(
    topStart = if (index == 0) MenuRadius else 0.dp,
    topEnd = if (index == 0) MenuRadius else 0.dp,
    bottomStart = if (index == count - 1) MenuRadius else 0.dp,
    bottomEnd = if (index == count - 1) MenuRadius else 0.dp
)

/**
 * 单选条目。用于同一分组内的互斥选项，例如颜色模式。
 *
 * 不带图标：同组选项共用一个语义，逐项配图标反而制造噪音。
 */
@Composable
fun SettingsRadioItem(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .settingsRowClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )

        Spacer(Modifier.width(8.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * 条目的共同骨架：图标 + 两行文字 + 尾部控件。
 *
 * 抽出来是为了保证各类条目的图标尺寸、行距、内边距完全一致——
 * 分组容器内部不画分割线，对齐不齐会立刻显脏。
 */
@Composable
private fun SettingsRowBase(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: androidx.compose.ui.graphics.Color? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) accent ?: com.afyzfur.afyzhub.ui.theme.LocalLook.current.ink("icon",secondary) else disabled,
            modifier = Modifier.size(20.dp)
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) accent ?: MaterialTheme.colorScheme.onSurface else disabled
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) secondary else disabled
                )
            }
        }

        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * 子页面的通用外壳：大字标题 + 圆形返回按钮。
 *
 * 不用 TopAppBar 的标准标题栏——参考对象把标题做成独立大字，
 * 返回键是浮于内容之上的圆形按钮，层级感更强。
 */
@Composable
fun SettingsPageHeader(
    title: String,
    onNavigateBack: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = AppShapeTokens.CircleButton,
            onClick = onNavigateBack,
            modifier = Modifier.size(48.dp).padding(4.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_11d024154013),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = title,
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}


private fun ColorScheme.editorFill(base: Color, focused: Boolean): Color {
    // A small neutral shift darkens light cards and lifts dark cards without a second outline.
    val fill = onSurface.copy(alpha = if (base.luminance() < 0.5f) 0.09f else 0.07f).compositeOver(base)
    return if (focused) primary.copy(alpha = 0.03f).compositeOver(fill) else fill
}

@Composable
internal fun Modifier.editorSurface(focused: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    return heightIn(min = 48.dp).clip(AppShapeTokens.InputField)
        .background(colors.editorFill(colors.surfaceContainerLowest, focused))
}

@Composable
internal fun SettingsMultilineEditor(
    label: String, value: String, onChange: (String) -> Unit, minLines: Int, maxLines: Int,
    modifier: Modifier = Modifier, placeholder: String = "", enabled: Boolean = true, invalid: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge,
            color = when { invalid -> colors.error; focused -> colors.primary; else -> colors.onSurfaceVariant })
        Spacer(Modifier.height(6.dp))
        BasicTextField(value, onChange, enabled = enabled, minLines = minLines, maxLines = maxLines,
            modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.keepEditorVisible(),
            textStyle = style.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().editorSurface(focused).padding(12.dp)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant)
                    inner()
                }
            })
    }
}

@Composable
internal fun editorColors() = MaterialTheme.colorScheme.let { colors ->
    val base = androidx.compose.material3.AlertDialogDefaults.containerColor
    val fill = colors.editorFill(base, false)
    androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.editorFill(base, true),
        unfocusedContainerColor = fill,
        errorContainerColor = fill,
        disabledContainerColor = fill,
        focusedBorderColor = Color.Transparent,
        unfocusedBorderColor = Color.Transparent,
        errorBorderColor = Color.Transparent,
        disabledBorderColor = Color.Transparent
    )
}
