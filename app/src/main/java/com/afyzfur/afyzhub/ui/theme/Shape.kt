package com.afyzfur.afyzhub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

internal val MenuRadius = 26.dp

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(MenuRadius),
    small = RoundedCornerShape(20.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

object AppShapeTokens {
    val InputContainer = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val FloatingInputContainer = AppShapes.large
    val AssistantMessage = RoundedCornerShape(26.dp)
    val UserMessage = AssistantMessage
    val Pill = RoundedCornerShape(percent = 50)
    val CircleButton = Pill
    val StopSquare = RoundedCornerShape(2.dp)
    val SettingsGroup = AppShapes.large
    val IconContainer = RoundedCornerShape(16.dp)
    val InputField = AppShapes.small
    val DropdownButton = Pill
    val ActionPanel = AppShapes.large
    val BottomSheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val Drawer = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
    val CodeBlock = RoundedCornerShape(18.dp)
    val None = RoundedCornerShape(0.dp)
}
