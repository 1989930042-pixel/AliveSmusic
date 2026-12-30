import java.time.LocalDate
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}

fun signingValue(key: String, vararg envKeys: String): String? =
    providers.gradleProperty(key).orNull?.takeIf { it.isNotBlank() }
        ?: envKeys.firstNotNullOfOrNull { envKey ->
            System.getenv(envKey)?.takeIf { it.isNotBlank() }
        }
        ?: localProps.getProperty(key)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("releaseStoreFile", "KEYSTORE_FILE", "RELEASE_STORE_FILE")
val releaseStorePassword = signingValue("releaseStorePassword", "KEYSTORE_PASSWORD", "RELEASE_STORE_PASSWORD")
val releaseKeyAlias = signingValue("releaseKeyAlias", "KEY_ALIAS", "RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("releaseKeyPassword", "KEY_PASSWORD", "RELEASE_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() &&
    !releaseStorePassword.isNullOrEmpty() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrEmpty()
val buildDate = LocalDate.now().toString().replace('-', '.')

android {
    namespace = "btm.m.auraplayer"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    localProps.getProperty("ndk.dir")?.takeIf { it.isNotBlank() }?.let { dir ->
        val srcProps = file("$dir/source.properties")
        if (srcProps.isFile) {
            val props = Properties().apply { srcProps.inputStream().use(::load) }
            props.getProperty("Pkg.Revision")?.takeIf { it.isNotBlank() }?.let { ndkVersion = it }
        }
    }
    defaultConfig {
        minSdk = 33
        targetSdk = 37
        versionCode = 4001035
        versionName = "V4.1.35"
        buildConfigField("String", "BUILD_DATE", "\"$buildDate\"")
        buildConfigField("boolean", "DEFAULT_COLOR_OS_LYRICS", "false")
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                cppFlags += ""
            }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            applicationId = "btm.m.alivesmusic"
            manifestPlaceholders["appLabel"] = "AliveSmusic"
        }
        // 实验支线：伪装成小米音乐包名，用于测试 HyperOS 背屏原生音乐卡片识别。
        create("mi") {
            dimension = "edition"
            applicationId = "com.miui.player"
            versionNameSuffix = "-mi"
            manifestPlaceholders["appLabel"] = "小米音乐"
        }
        // vivo / 小米背屏支线：伪装成 Apple Music 包名与名称，覆盖 vivo OriginOS 原子岛/原子随身听、
        // 小米 HyperOS 背屏音乐卡片。实测 Apple Music 不在 ColorOS 音乐锁屏白名单，OPPO 锁屏歌词无效，
        // ColorOS 锁屏歌词请使用 kugou flavor。
        create("vivo") {
            dimension = "edition"
            applicationId = "com.apple.android.music"
            versionNameSuffix = "-vivo"
            manifestPlaceholders["appLabel"] = "Apple Music"
            buildConfigField("boolean", "DEFAULT_COLOR_OS_LYRICS", "true")
        }
        // OPPO 锁屏歌词 + 小米背屏支线：酷狗完整版包名在 ColorOS 音乐锁屏/流体云白名单内，
        // 同时支持小米 HyperOS 背屏沉浸式歌词；该支线首次启动默认打开「ColorOS 锁屏歌词」开关。
        // 安装前需卸载官方酷狗音乐完整版（酷狗概念版包名不同，可共存）。
        create("kugou") {
            dimension = "edition"
            applicationId = "com.kugou.android"
            versionNameSuffix = "-kugou"
            manifestPlaceholders["appLabel"] = "酷狗音乐"
            buildConfigField("boolean", "DEFAULT_COLOR_OS_LYRICS", "true")
        }
        // 实验支线：伪装成 QQ 音乐包名与名称，测试 ColorOS 等系统对 QQ 音乐的锁屏歌词/媒体卡片识别。
        // 注意：OriginOS 会把 com.tencent.qqmusic 当作官方合作播放器走专用接口，伪装包名缺少对应服务，
        // 无法在 vivo 原子岛创建控制器；vivo 原子岛请使用 vivo flavor（通用媒体会话路径）。
        create("qq") {
            dimension = "edition"
            applicationId = "com.tencent.qqmusic"
            versionNameSuffix = "-qq"
            manifestPlaceholders["appLabel"] = "QQ音乐"
        }
        // 通用支线：使用 ColorOS 媒体流体云/音乐锁屏白名单内的中性音乐包名（咪咕音乐），
        // vivo OriginOS 对非 QQ 合作包名走通用 MediaSession 媒体卡片/原子岛路径，
        // 用来验证一个包同时覆盖 OPPO 锁屏歌词、vivo 原子岛与小米背屏。
        // 首次启动默认打开「ColorOS 锁屏歌词」开关。安装前需卸载官方咪咕音乐（如已安装）。
        create("universal") {
            dimension = "edition"
            applicationId = "cmccwm.mobilemusic"
            versionNameSuffix = "-universal"
            manifestPlaceholders["appLabel"] = "AliveSmusic 通用"
            buildConfigField("boolean", "DEFAULT_COLOR_OS_LYRICS", "true")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            // R8 代码压缩后继续剔除未引用的 drawable/layout/raw 资源，安装包资源审计阶段启用。
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 没有正式 keystore 时回落到 debug 签名：assembleRelease 产出的包可直接安装验证，
            // 只是不能上架。与 /Volumes/szy/YJappV6 的做法保持一致。
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    androidResources {
        // 实时 MSS 人声/伴奏分离模型直接 mmap 读取，必须保持未压缩。
        noCompress += listOf("tflite")
    }
    packaging {
        jniLibs {
            excludes += listOf(
                "**/libonnxruntime.so",
                "**/libonnxruntime4j_jni.so",
            )
        }
        resources {
            // exFAT/外部卷拷贝产生的 macOS 元数据不进入安装包。
            excludes += listOf("**/._*", "**/.DS_Store", "**/__MACOSX/**")
        }
    }
}
dependencies {
    implementation("io.github.proify.lyricon:provider:0.1.85")
    implementation("com.github.Adonai:jaudiotagger:2.3.15")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.github.webrtc-sdk:android:125.6422.07")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
    implementation("com.mocharealm.accompanist:lyrics-core:0.4.7")
    implementation("com.materialkolor:material-color-utilities:6.1.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.31.0")
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-api:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-gpu:2.16.1")
    implementation("org.tensorflow:tensorflow-lite-gpu-api:2.16.1")
    val miuixVersion = "0.9.5-rc03"
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-blur-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-material-android:$miuixVersion")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:$miuixVersion")
    implementation("io.github.itoseo:coui:17.0.0")
    implementation("io.github.kyant0:backdrop:2.0.0")
    implementation("com.github.HaoZai000.SoftGlass:softglass:0.1.7")
    implementation("io.github.feice11:mochi-compose:0.3.0") {
        exclude(group = "io.github.kyant0", module = "backdrop")
    }
    implementation("io.github.kyant0:shapes:1.2.0")
    implementation("io.github.itoseo:coui:0.0.1-alpha9")
    implementation("org.jetbrains.compose.ui:ui:1.13.0-rc01")
    implementation("org.jetbrains.compose.foundation:foundation:1.13.0-rc01")
    implementation("org.jetbrains.compose.animation:animation:1.13.0-rc01")
    implementation("androidx.activity:activity-compose:1.12.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-session:1.9.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.9.0")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
