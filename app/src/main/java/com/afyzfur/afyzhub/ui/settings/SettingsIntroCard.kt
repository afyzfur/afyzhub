package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

/** Semantic theme roles, not fixed hues: compatible with dark mode and dynamic color. */
enum class SettingsIntroAccent { PRIMARY, SECONDARY, TERTIARY }

/** Non-interactive introduction, placed inside the page's existing scroll container. */
@Composable
fun SettingsIntroCard(
    title: String,
    body: String,
    icon: ImageVector,
    accent: SettingsIntroAccent = SettingsIntroAccent.PRIMARY,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val container = when (accent) {
        SettingsIntroAccent.PRIMARY -> scheme.primaryContainer
        SettingsIntroAccent.SECONDARY -> scheme.secondaryContainer
        SettingsIntroAccent.TERTIARY -> scheme.tertiaryContainer
    }
    val foreground = when (accent) {
        SettingsIntroAccent.PRIMARY -> scheme.onPrimaryContainer
        SettingsIntroAccent.SECONDARY -> scheme.onSecondaryContainer
        SettingsIntroAccent.TERTIARY -> scheme.onTertiaryContainer
    }
    Surface(
        color = container,
        contentColor = foreground,
        shape = AppShapeTokens.SettingsGroup,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.Top) {
            Surface(
                color = foreground.copy(alpha = 0.10f),
                contentColor = foreground,
                shape = AppShapeTokens.CircleButton,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
