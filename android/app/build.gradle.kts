import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val appVersionCode = versionProps.getProperty("versionCode").trim().toInt()
val appVersionName = versionProps.getProperty("versionName").trim()

// 鸿蒙专版独立版本号（versionCode 沿用鸿蒙渠道自己的递增序列，versionName 带 -harmony 后缀）。
// 自动更新按 versionName 里的 -harmony / release tag 的 harmony- 前缀分通道，两版互不串包。
val harmonyVersionProps = Properties().apply {
    rootProject.file("harmony-version.properties").inputStream().use { load(it) }
}
val harmonyVersionCode = harmonyVersionProps.getProperty("versionCode").trim().toInt()
val harmonyVersionName = harmonyVersionProps.getProperty("versionName").trim()

android {
    namespace = "com.tstc.zstangshi"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    // ZSTS_DEMO=1 时构建「演示截图版」：内置虚构演示账号（见 DemoSeeder.kt）。
    // 默认独立 applicationId；ZSTS_DEMO_SAME_ID=1 时沿用正式包名，便于 adb install -r 覆盖安装。
    // 正式构建不受影响。
    val demoMode = System.getenv("ZSTS_DEMO") == "1"
    val demoSameId = System.getenv("ZSTS_DEMO_SAME_ID") == "1"

    defaultConfig {
        applicationId = if (demoMode && !demoSameId) "com.tstc.zstangshi.demo" else "com.tstc.zstangshi"
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = if (demoMode && !demoSameId) "$appVersionName-demo" else appVersionName
        buildConfigField("boolean", "DEMO_MODE", demoMode.toString())
    }

    // 双版本渠道：standard = 普通安卓标准版（com.tstc.zstangshi，zsts keystore）
    //            harmony  = 鸿蒙专版（同包名、鸿蒙专用签名、应用名「掌上唐师·鸿蒙版」、独立版本号）
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            buildConfigField("boolean", "HARMONY", "false")
        }
        create("harmony") {
            dimension = "edition"
            versionCode = harmonyVersionCode
            versionName = harmonyVersionName
            buildConfigField("boolean", "HARMONY", "true")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        create("zsts") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androidkey"
            keyPassword = "android"
        }
        create("harmony") {
            storeFile = rootProject.file("keystore/harmony.keystore")
            storePassword = "android"
            keyAlias = "androidkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("zsts")
        }
        release {
            // A1：发布包走 R8 压缩 + 资源收缩（原 debug 发包 dex 占 30MB+）
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("zsts")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

androidComponents {
    onVariants { variant ->
        if (variant.flavorName == "harmony") {
            variant.signingConfig?.setConfig(android.signingConfigs.getByName("harmony"))
        }
    }
}

dependencies {
    implementation(project(":coui"))
    implementation(project(":coui-icons"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.ui)
}
