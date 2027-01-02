package com.afyzfur.afyzhub.ui.chat

import android.app.ActivityManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.afyzfur.afyzhub.data.local.database.AppDatabase
import com.afyzfur.afyzhub.data.remote.provider.*
import com.afyzfur.afyzhub.data.repository.ChatRepositoryImpl
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.settings.SettingsProvider
import com.afyzfur.afyzhub.domain.model.SendPhase
import com.afyzfur.afyzhub.domain.usecase.GenerateTitleUseCase
import com.afyzfur.afyzhub.domain.usecase.SendMessageUseCase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.junit.Assert.*
import org.junit.Test
import org.koin.java.KoinJavaComponent

class ChatBackgroundTasksTest {
    @Test fun regenerationCommitsOneFinalRoomSnapshot() = runBlocking {
        val app=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(app,AppDatabase::class.java).build()
        try {
            val dao=db.messageDao()
            val id=db.conversationDao().insertConversation(com.afyzfur.afyzhub.data.local.entity.ConversationEntity(title="测试"))
            val question=com.afyzfur.afyzhub.data.local.entity.MessageEntity(conversationId=id,content="问题",role="user",status="success")
            val parent=dao.appendNode(question)
            val answer=question.copy(content="初版",role="assistant",parentId=parent)
            val old=dao.appendNode(answer)
            val fresh=dao.appendNode(answer.copy(content="生成中",status="sending"))
            val snapshots=mutableListOf<List<com.afyzfur.afyzhub.data.local.entity.MessageEntity>>()
            val collector=launch { dao.getMessagesByConversationId(id).collect { snapshots.add(it) } }
            withTimeout(5000) { while(snapshots.isEmpty()) delay(10) }
            val text="<think>思考</think>"+"第一段\n\n```kt\nval a=1\n```\n\n".repeat(60)
            dao.completeReply(parent,answer.copy(id=fresh,content=text,completionTokens=227),true)
            withTimeout(5000) { while(snapshots.last().last().status!="success") delay(10) }
            collector.cancelAndJoin()
            assertEquals(2,snapshots.size)
            val rows=snapshots.last().associateBy { it.id }
            assertEquals(fresh,rows.getValue(parent).selectedChild)
            assertFalse(rows.getValue(old).onPath)
            assertTrue(rows.getValue(fresh).onPath)
            assertEquals(text,rows.getValue(fresh).content)
            assertEquals(227,rows.getValue(fresh).completionTokens)
            dao.selectVersion(old)
            assertTrue(dao.getMessageById(old)!!.onPath)
        } finally { db.close() }
    }

    @Suppress("DEPRECATION")
    @Test fun stoppedActivityKeepsOneStreamAndFlushesBeforeServiceExit() = runBlocking {
        val app=InstrumentationRegistry.getInstrumentation().targetContext
        val manager=app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val tasks=KoinJavaComponent.get<GenerationTasks>(GenerationTasks::class.java)
        val db=Room.inMemoryDatabaseBuilder(app,AppDatabase::class.java).build()
        val settings=AppSettings(apiKey="offline-test",model="test",streamEnabled=true,webSearchEnabled=false)
        val provider=object:SettingsProvider { override suspend fun current()=settings }
        val resume=CompletableDeferred<Unit>()
        val finish=CompletableDeferred<Unit>()
        var streams=0
        val client=object:ChatClient {
            override suspend fun complete(turns:List<ChatTurn>,settings:AppSettings)=CompletionResult("本地标题")
            override suspend fun listModels(settings:AppSettings)=emptyList<String>()
            override fun stream(turns:List<ChatTurn>,settings:AppSettings)=flow<StreamEvent> {
                streams++
                emit(StreamEvent.TextDelta("前台"))
                when(streams) {
                    1 -> { resume.await();emit(StreamEvent.TextDelta("后台"));finish.await();emit(StreamEvent.Finished(null)) }
                    2 -> awaitCancellation()
                    else -> throw java.io.IOException("模拟中断")
                }
            }
        }
        val registry=ChatClientRegistry(mapOf(settings.provider to client))
        val repo=ChatRepositoryImpl(db.conversationDao(),db.messageDao(),registry,provider,
            KoinJavaComponent.get<WebSearchService>(WebSearchService::class.java))
        val id=repo.createConversation("测试")
        val owner=ViewModelStore()
        fun vm()=ChatViewModel(repo,SendMessageUseCase(repo),GenerateTitleUseCase(registry,provider),tasks)
        suspend fun waitForService(expected:Boolean) = withTimeout(10000) {
            while(manager.getRunningServices(100).any { it.service.className==GenerationService::class.java.name && (!expected || it.foreground) }!=expected) delay(50)
        }
        suspend fun waitForText(text:String)=withTimeout(10000) {
            while(db.messageDao().getMessagesOnce(id).lastOrNull()?.content!=text) delay(40)
        }
        val previous=tasks.error.value
        val scenario=ActivityScenario.launch(ComponentActivity::class.java)
        try {
            lateinit var chat:ChatViewModel
            scenario.onActivity {
                chat=vm();owner.put("chat",chat);chat.loadMessages(id)
                chat.sendMessage("第一条") { id }
            }
            waitForService(true)
            waitForText("前台")
            scenario.moveToState(Lifecycle.State.CREATED)
            withContext(Dispatchers.Main) { owner.clear() }
            resume.complete(Unit)
            waitForText("前台后台")
            assertTrue(db.messageDao().getMessagesOnce(id).last().status==com.afyzfur.afyzhub.util.Constants.STATUS_SENDING)
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity {
                chat=vm();owner.put("chat",chat);chat.loadMessages(id)
                assertEquals(SendPhase.RECEIVING,chat.sendPhase.value)
                chat.sendMessage("不能重复提交") { id }
            }
            withTimeout(10000) { while(chat.messages.value.lastOrNull()?.content!="前台后台") delay(30) }
            assertEquals(1,streams)
            finish.complete(Unit)
            waitForService(false)
            assertFalse(chat.isLoading.value)
            withTimeout(10000) {
                repo.getConversationItems().first { items -> items.singleOrNull()?.summary != null }
            }
            scenario.onActivity { chat.sendMessage("暂停") { id } }
            waitForService(true);waitForText("前台")
            scenario.onActivity { chat.stopGenerating() }
            waitForService(false)
            assertEquals("前台",db.messageDao().getMessagesOnce(id).last().content)
            scenario.onActivity { chat.sendMessage("失败") { id } }
            withTimeout(10000) { while(chat.error.value!="模拟中断") delay(40) }
            waitForService(false)
            assertEquals(3,streams)
            assertTrue(db.messageDao().getMessagesOnce(id).none { it.status==com.afyzfur.afyzhub.util.Constants.STATUS_SENDING })
        } finally {
            withContext(Dispatchers.Main) { tasks.job?.cancelAndJoin();owner.clear();tasks.error.value=previous }
            scenario.close();db.close()
        }
    }
}
