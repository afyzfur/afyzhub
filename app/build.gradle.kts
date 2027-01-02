plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.afyzhub.chat"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.afyzhub.chat"
        minSdk = 26
        targetSdk = 37
        versionCode = 33
        versionName = "0.4.1-dev"
        val revision = providers.environmentVariable("GITHUB_SHA").orNull
            ?.takeIf { it.matches(Regex("[0-9a-f]{40}")) }.orEmpty()
        buildConfigField("String", "SOURCE_REVISION", "\"$revision\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["timeout_msec"] = "90000"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // 签名信息来自环境变量（CI 由仓库 Secret 注入），不落盘到版本库。
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val hasSigningConfig = !keystorePath.isNullOrBlank() && file(keystorePath).isFile &&
        file(keystorePath).length() > 0L &&
        listOf("KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD").all { !System.getenv(it).isNullOrBlank() }

    signingConfigs {
        if (hasSigningConfig) {
            create("release") {
                storeFile = file(requireNotNull(keystorePath))
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 缺少签名材料时保持未签名，便于本地直接构建。
            if (hasSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
    
    lint {
        abortOnError = true
        warningsAsErrors = false
        lintConfig = file("lint.xml")
        htmlReport = true
        xmlReport = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // AndroidX Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation("dev.chrisbanes.haze:haze:1.5.3")
    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Koin
    implementation(libs.io.insert.koin.android)
    implementation(libs.io.insert.koin.compose)

    // Networking
    // Retrofit 已移除：各 provider 的请求路径与鉴权差异过大，
    // 统一改由 OkHttp 直接构造（见 data/remote/provider）。
    implementation(libs.squareup.okhttp)
    implementation(libs.squareup.okhttp.logging.interceptor)
    implementation(libs.kotlinx.serialization.json)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Coil 用于聊天图片、头像和联网来源图标。
    implementation(libs.coil.compose)
    implementation(libs.androidsvg)
    implementation(libs.androidx.compose.material.icons.extended)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    // Android 17 removed the hidden InputManager.getInstance used by older Espresso.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.8.0-alpha04")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

/**
 * 把仓库根目录的 CHANGELOG.md 复制进 assets，供应用内的更新日志页读取。
 *
 * 用构建任务而非手工复制：手工维护两份必然会漏，届时应用内显示的
 * 是过期内容，而这类错误不会被编译或测试发现。
 */
val compactChangelog by tasks.registering(Exec::class) {
    workingDir(rootProject.projectDir)
    commandLine("python3", "scripts/compact_changelog.py", "--write")
    inputs.file(rootProject.file("scripts/compact_changelog.py"))
    // Always normalize before copying; do not skip changed notes through a cache hit.
    outputs.upToDateWhen { false }
}

val syncChangelog by tasks.registering(Copy::class) {
    dependsOn(compactChangelog)
    from(rootProject.file("CHANGELOG.md"))
    into(layout.projectDirectory.dir("src/main/assets"))
}

// 从仓库原件生成 APK 内的署名和许可文件，不在源码目录维护副本。
val attributionAssets = layout.buildDirectory.dir("generated/attributionAssets")
val syncAttribution by tasks.registering(Sync::class) {
    from(
        rootProject.file("NOTICE"),
        rootProject.file("LICENSE"),
        rootProject.file("THIRD_PARTY_NOTICES")
    )
    from(rootProject.file("LICENSES")) {
        into("LICENSES")
    }
    into(attributionAssets)
}
android.sourceSets.getByName("main").assets.srcDir(attributionAssets.get().asFile)

tasks.named("preBuild") {
    dependsOn(syncChangelog, syncAttribution)
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Focused first-party Kotlin analysis. Existing formatting debt is not hidden in a baseline.
detekt {
    buildUponDefaultConfig = false
    config.setFrom(files(rootProject.file("config/detekt.yml")))
    source.setFrom(files("src/main/java", "src/test/java", "src/androidTest/java"))
    ignoreFailures = false
}
