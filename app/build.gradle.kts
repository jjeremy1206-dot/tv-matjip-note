import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// ── AdMob ID ────────────────────────────────────────────────────────────────
// 우선순위: local.properties (저장소에 올라가지 않음) → gradle.properties / -P → 환경변수 → Google 공식 테스트 ID
// 실 ID는 local.properties 의 ADMOB_APP_ID · ADMOB_BANNER_ID 에만 넣으면 릴리스 빌드에 바로 반영된다.
fun localProperty(name: String): String? = rootProject.file("local.properties")
    .takeIf { it.exists() }
    ?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }.getProperty(name)?.trim()
    }
    ?.takeIf { it.isNotEmpty() }

fun adMobId(name: String, testDefault: String): String =
    localProperty(name)
        ?: providers.gradleProperty(name).orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: testDefault

// Google AdMob 공식 테스트 ID (실제 수익이 발생하지 않는 테스트 광고)
val adMobTestAppId = "ca-app-pub-3940256099942544~3347511713"
val adMobTestBannerId = "ca-app-pub-3940256099942544/6300978111"
val adMobAppId: String = adMobId("ADMOB_APP_ID", adMobTestAppId)
val adMobBannerId: String = adMobId("ADMOB_BANNER_ID", adMobTestBannerId)

// 로컬 디버그 키스토어. HOME/.android/debug.keystore 를 쓰고, 없으면 환경변수 경로를 본다.
// (CI 나 다른 PC 에서는 ./gradlew 가 만들어 주는 기본 키를 그대로 쓴다.)
val sharedDebugKeystore: File? = listOfNotNull(
    System.getenv("TVMATJIP_DEBUG_KEYSTORE"),
    System.getenv("HOME")?.let { "$it/.android/debug.keystore" },
    System.getenv("ANDROID_USER_HOME")?.let { "$it/debug.keystore" }
).map { File(it) }.firstOrNull { it.exists() }

// ── 릴리스 업로드 서명 키 ───────────────────────────────────────────────────
// 우선순위: local.properties (저장소에 올라가지 않음) → 환경변수.
// 키 정보가 없으면 release 빌드는 기존처럼 서명 없이 만들어진다(디버그 빌드에는 영향 없음).
//   RELEASE_STORE_FILE=/workspace/.keys/tv-matjip-upload.jks
//   RELEASE_STORE_PASSWORD=...
//   RELEASE_KEY_ALIAS=tvmatjip-upload
//   RELEASE_KEY_PASSWORD=...
fun signingValue(name: String): String? =
    localProperty(name)
        ?: System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }

val releaseStoreFile: File? = signingValue("RELEASE_STORE_FILE")
    ?.let { rootProject.file(it) }
    ?.takeIf { it.exists() }
val releaseStorePassword: String? = signingValue("RELEASE_STORE_PASSWORD")
val releaseKeyAlias: String? = signingValue("RELEASE_KEY_ALIAS")
val releaseKeyPassword: String? = signingValue("RELEASE_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFile != null &&
    !releaseStorePassword.isNullOrEmpty() &&
    !releaseKeyAlias.isNullOrEmpty() &&
    !releaseKeyPassword.isNullOrEmpty()

android {
    namespace = "com.tvmatjip.android"
    compileSdk = 36

    signingConfigs {
        if (sharedDebugKeystore != null) {
            create("sharedDebug") {
                storeFile = sharedDebugKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword!!
                keyAlias = releaseKeyAlias!!
                keyPassword = releaseKeyPassword!!
            }
        }
    }

    defaultConfig {
        applicationId = "com.tvmatjip.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "0.9.0"

        vectorDrawables {
            useSupportLibrary = true
        }

        // AdMob: AndroidManifest 의 APPLICATION_ID 메타데이터와 BuildConfig 상수로 주입
        manifestPlaceholders["admobAppId"] = adMobAppId
        buildConfigField("String", "ADMOB_APP_ID", "\"$adMobAppId\"")
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$adMobBannerId\"")
    }

    buildTypes {
        debug {
            // 공용 디버그 키가 있으면 그 키로 서명한다.
            signingConfigs.findByName("sharedDebug")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 업로드 키가 준비돼 있을 때만 릴리스 서명한다.
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Google AdMob (하단 배너 광고)
    implementation("com.google.android.gms:play-services-ads:23.6.0")

    // 매일 밤 새 맛집 로컬 알림(v0.7.0): WorkManager 주기 작업
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // 홈 위젯(v0.9.0): Jetpack Glance AppWidget
    implementation("androidx.glance:glance-appwidget:1.1.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
