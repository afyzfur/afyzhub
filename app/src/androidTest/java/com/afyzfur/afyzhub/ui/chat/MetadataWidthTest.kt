package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.util.Constants
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MetadataWidthTest {
    @get:Rule val compose = createComposeRule()

    @Test fun userTimeAndAvatarShareHeaderAboveRightAlignedBody() {
        var avatar by mutableStateOf(true)
        var time by mutableStateOf(true)
        var opened = false
        val msg = Message(1, 1, "hello", Constants.ROLE_USER, createdAt = 0L)
        compose.setContent { MaterialTheme {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val speech = remember { ReplySpeech(ctx) }
            val options = MessageDisplayOptions(showTimestamp = time)
            Box(Modifier.width(280.dp).testTag("row")) {
                MessageBlock(msg, options, ChatAppearance(showUserAvatar = avatar), "test") {
                    ReplyActions(msg, options, false, speech, {}, {}, { "" }, { opened = true })
                }
            }
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(0))
        compose.onAllNodesWithText(date).assertCountEquals(1)
        compose.onNodeWithTag("metadata-chip").assertDoesNotExist()
        val icon = bounds("user-avatar")
        val stamp = bounds("user-time")
        val body = bounds("message-body")
        val row = bounds("row")
        assertTrue(stamp.right < icon.left && icon.bottom < body.top)
        assertEquals(stamp.center.y, icon.center.y, 1f)
        assertEquals(row.right, icon.right, 1f)
        assertEquals(row.right, body.right, 1f)
        compose.onNodeWithContentDescription("更多操作").performClick()
        compose.runOnIdle { assertTrue(opened); avatar = false }
        assertEquals(row.right, bounds("user-time").right, 1f)
        compose.runOnIdle { time = false }
        compose.onNodeWithTag("user-header").assertDoesNotExist()
        assertEquals(row.top, bounds("message-body").top, 1f)
        compose.runOnIdle { avatar = true }
        compose.onNodeWithTag("user-time").assertDoesNotExist()
        assertEquals(row.right, bounds("user-avatar").right, 1f)
    }
}
