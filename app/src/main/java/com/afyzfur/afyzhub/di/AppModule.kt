package com.afyzfur.afyzhub.di

import com.afyzfur.afyzhub.data.repository.ChatRepository
import com.afyzfur.afyzhub.data.repository.ChatRepositoryImpl
import com.afyzfur.afyzhub.data.image.ImageStore
import com.afyzfur.afyzhub.domain.usecase.GenerateTitleUseCase
import com.afyzfur.afyzhub.domain.usecase.SendMessageUseCase
import com.afyzfur.afyzhub.ui.chat.ChatViewModel
import com.afyzfur.afyzhub.ui.chat.ChatHostViewModel
import com.afyzfur.afyzhub.ui.settings.RequestLogViewModel
import com.afyzfur.afyzhub.ui.settings.ApiProfilesViewModel
import com.afyzfur.afyzhub.ui.settings.ProfileModelsViewModel
import com.afyzfur.afyzhub.ui.settings.SettingsViewModel
import com.afyzfur.afyzhub.ui.settings.UiPreferencesViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {

    // Repository：conversationDao, messageDao, clientRegistry, settingsProvider, webSearchService
    single<ChatRepository> { ChatRepositoryImpl(get(), get(), get(), get(), get(), get<com.afyzfur.afyzhub.data.memory.MemoryRepository>(), get<com.afyzfur.afyzhub.data.image.ImageGenerationService>()) }
    single { com.afyzfur.afyzhub.data.memory.MemoryRepository(get(), get(), get(), get(), get()) }
    viewModel { com.afyzfur.afyzhub.ui.settings.MemoryViewModel(get()) }
    // 应用层网络搜索: 复用 Transport, 无新增依赖
    single { com.afyzfur.afyzhub.data.remote.provider.WebSearchService(get()) }

    single { com.afyzfur.afyzhub.data.image.ImageGenerationService(get()) }
    // UseCases
    single { SendMessageUseCase(get()) }
    // 标题与总结生成：需要网络客户端与当前设置
    single { GenerateTitleUseCase(get(), get()) }

    // ViewModels
    single { com.afyzfur.afyzhub.ui.chat.GenerationTasks(androidContext().applicationContext) }
    viewModel { ChatHostViewModel(get(), get(), get(), get()) }
    viewModel { ChatViewModel(get(), get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { com.afyzfur.afyzhub.ui.settings.ModelParametersViewModel(get()) }
    viewModel { ApiProfilesViewModel(get(), get()) }
    viewModel { ProfileModelsViewModel(get(), get()) }
    // 图片存取需要 Context，用 androidContext() 注入
    single { ImageStore(androidContext()) }
    viewModel { UiPreferencesViewModel(get(), get()) }
    viewModel { com.afyzfur.afyzhub.ui.settings.BrowserSettingsViewModel(get()) }
    viewModel { RequestLogViewModel(get(), get()) }
}
