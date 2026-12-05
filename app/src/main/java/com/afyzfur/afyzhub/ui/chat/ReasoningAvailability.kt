package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Diagnostic state, explicitly not model-generated reasoning. Never invents a thought trace. */
@Composable
fun ReasoningAvailability(modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().testTag("reasoning-unavailable")) {
        Text("思考过程 · 接口未返回", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { expanded = !expanded }.padding(horizontal = 8.dp, vertical = 6.dp))
        if (expanded) Text("本条回复没有收到可展示的思考内容，并非将思考栏折叠隐藏。可检查本次请求日志中的思考参数及响应字段；开启思考不代表服务一定返回过程。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}