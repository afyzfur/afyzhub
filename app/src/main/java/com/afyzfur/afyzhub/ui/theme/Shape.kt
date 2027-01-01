package com.afyzfur.afyzhub.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

internal val MenuRadius = 24.dp
private val sheetRadius = 28.dp

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(MenuRadius), // dropdown menus
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(MenuRadius),
    extraLarge = RoundedCornerShape(sheetRadius)
)

object AppShapeTokens {
    val InputContainer = RoundedCornerShape(topStart = MenuRadius, topEnd = MenuRadius)
    val FloatingInputContainer = AppShapes.large
    val AssistantMessage = RoundedCornerShape(20.dp)
    val UserMessage = AssistantMessage
    val Pill = RoundedCornerShape(percent = 50)
    val CircleButton = Pill
    val StopSquare = RoundedCornerShape(2.dp)
    val SettingsGroup = AppShapes.medium
    val IconContainer = AppShapes.small
    val InputField = AppShapes.small
    val DropdownButton = Pill
    val ActionPanel = AppShapes.large
    val BottomSheet = RoundedCornerShape(topStart = sheetRadius, topEnd = sheetRadius)
    val Drawer = RoundedCornerShape(topEnd = MenuRadius, bottomEnd = MenuRadius)
    val DrawerRow = AppShapes.medium
    val Thumbnail = AppShapes.small
    val CodeBlock = AppShapes.small
    val None = RoundedCornerShape(0.dp)
}
