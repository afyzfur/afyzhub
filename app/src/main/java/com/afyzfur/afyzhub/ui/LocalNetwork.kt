package com.afyzfur.afyzhub.ui

import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.InetAddress

private const val LAN = "android.permission.ACCESS_LOCAL_NETWORK"

/** Classify explicit LAN endpoints only. Never resolve an arbitrary hostname to decide whether to prompt. */
internal fun isLanEndpoint(url: String): Boolean {
    val host = url.trim().toHttpUrlOrNull()?.host?.trimEnd('.') ?: return false
    if (host.endsWith(".local")) return true
    if (':' !in host && !host.matches(Regex("[0-9]+(\\.[0-9]+){3}"))) return false
    val address = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
    return address.isSiteLocalAddress || address.isLinkLocalAddress ||
        (address.address.size == 16 && (address.address[0].toInt() and 0xfe) == 0xfc)
}

@Composable
internal fun rememberNetworkAction(url: String, identity: Any? = url): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val local = remember(url) { Build.VERSION.SDK_INT >= 37 && isLanEndpoint(url) }
    var pending by remember(identity,url) { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pending
        pending = null
        if (granted) action?.invoke() else Toast.makeText(context,
            "未获本地网络权限，无法连接局域网模型。可在应用权限中允许，或改用公网地址。", Toast.LENGTH_LONG).show()
    }
    return { action ->
        if (!local || context.checkSelfPermission(LAN) == PackageManager.PERMISSION_GRANTED) action()
        else if (pending == null) {
            pending = action
            permission.launch(LAN)
        }
    }
}
