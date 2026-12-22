import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// 版本號只從根目錄 version.properties 讀。以前 versionCode/versionName 寫死在這裡，
// 每次改版都得記著動 build 檔；多一個 -test.N 之後更不可能靠人腦同步。
val versionProps =
    Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val appVersionCode =
    versionProps.getProperty("versionCode")?.trim()?.toIntOrNull()
        ?: error("version.properties 缺少合法的 versionCode")
val appVersionName = versionProps.getProperty("versionName")?.trim().orEmpty()

// 「檢查更新」用 AppVersion 解析這個字串；解析不了就永遠回「版本資訊無法辨識」。
// 在設定階段擋下來，比等使用者回報「檢查更新壞了」便宜。
require(Regex("""^\d+(\.\d+){1,3}(-[0-9A-Za-z.\-]+)?$""").matches(appVersionName)) {
    "versionName \"$appVersionName\" 無法被 data/update/AppVersion.kt 解析"
}

// 說明頁與倉庫共用 README 和截圖。保留相對路徑，讓離線預覽也能載入圖片。
abstract class SyncHelpAssets : Sync() {
    @get:OutputDirectory abstract val assetsDir: DirectoryProperty

    init {
        into(assetsDir)
    }
}

androidComponents.onVariants { variant ->
    val sync =
        tasks.register<SyncHelpAssets>(
            "sync${variant.name.replaceFirstChar { it.uppercaseChar() }}HelpAssets"
        ) {
            from(rootProject.projectDir) {
                include(
                    "README.md",
                    "README.zh-CN.md",
                    "README.zh-TW.md",
                    "README.fr-FR.md",
                    "docs/screenshots/*.png",
                )
                into("preview")
            }
            from(rootProject.file("THIRD_PARTY_NOTICES.md")) { into("licenses") }
            from(rootProject.file("licenses")) {
                include("inkwell-MIT.txt", "jsoup-MIT.txt", "re2j.txt")
                into("licenses")
            }
        }
    variant.sources.assets?.addGeneratedSourceDirectory(sync, SyncHelpAssets::assetsDir)
}

android {
    namespace = "com.yuzlyn.mdeditor"
    // targetSdk stays at 36 as required by the platform doctrine.
    compileSdk { version = release(37) { minorApiLevel = 0 } }

    defaultConfig {
        applicationId = "com.yuzlyn.mdeditor"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // 這個專案一直用 debug 簽章發佈（v1.0.0 起的 APK 都是同一張憑證）。
            // 沿用同一張：已經裝過舊版的人可以直接覆蓋升級，換簽章就得先卸載。
            // 要改用私人 keystore 的話，這裡換成自己的 signingConfig 即可。
            signingConfig = signingConfigs.getByName("debug")
            // 開 R8：release 從 36 MB 降到十幾 MB，同時把類名、方法名改掉，
            // 反編譯後看不到可讀的結構。風險集中在反射點與 WebView 橋接，
            // keep 規則見 proguard-rules.pro；真機冒煙由使用者驗收。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    sourceSets {
        getByName("androidTest") {
            // 測試樣本只留一份：androidTest 直接吃 test 的資源目錄。
            // 兩份副本以前靠手工同步，實測三支樣本 md5 一直相同，等於白養一份。
            // 路徑前綴必須保留 books/，ReaderRenderingTest 是按 assets.open("books/…") 讀的。
            assets.directories.add("src/test/resources")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    lint { error += setOf("MochiHardcodedShadow", "MochiUnauthorizedShadow", "MochiInlineMotion") }
    buildFeatures { compose = true }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// 上游 Android 版 POI 已處理 StAX。移除重複打包的 Commons，沿用專案版本。
val androidPoi by configurations.creating { isTransitive = false }
val poiLibrary =
    tasks.register<Jar>("poiLibrary") {
        archiveFileName.set("poi-android.jar")
        val archives = androidPoi.elements
        from(
            archives.map { files ->
                val jar = files.single().asFile
                val hash =
                    MessageDigest.getInstance("SHA-256").digest(jar.readBytes()).joinToString("") {
                        "%02x".format(it)
                    }
                check(hash == "95fa47df696b43c68775d4623afccd618c375c045b6a96b9ca593d0aefcab9a3")
                zipTree(jar)
            }
        )
        exclude(
            "org/apache/commons/io/**",
            "org/apache/commons/compress/**",
            "META-INF/versions/**",
        )
    }

dependencies {
    androidPoi(libs.poi.android)
    implementation(files(poiLibrary))
    lintChecks(project(":lint-checks"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    // 前端全部改用 Mochi：元件、主題、圖示集都來自這裡，不再依賴 material3。
    // material-icons-extended 也一併移除——圖示統一走 mochi-icons 的 Ionicons。
    implementation(libs.mochi.compose)
    implementation(libs.mochi.icons)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.material.color.utilities)
    implementation(libs.androidx.documentfile)
    implementation(libs.pdfbox.android)
    // 只用來解壓 FreeDict／StarDict 的 .tar.xz、.tar.bz2 與 zip：
    // 這幾種是免費辭書最主要的發佈格式，而 Java 內建只認 zip。執行期不連網。
    implementation(libs.commons.compress)
    implementation(libs.commons.csv)
    implementation(libs.gson)
    implementation(libs.xz)
    implementation(libs.jsoup)
    implementation(libs.okhttp)
    implementation(libs.re2j)
    implementation(libs.androidx.javascriptengine)
    testImplementation(libs.json)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
