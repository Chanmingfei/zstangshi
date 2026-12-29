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
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("zsts")
        }
        release {
            isMinifyEnabled = false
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

dependencies {
    implementation(project(":coui"))
    implementation(project(":coui-icons"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.ui)
}
