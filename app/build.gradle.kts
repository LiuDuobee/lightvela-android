plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// 正式签名由用户另行提供：设置以下环境变量后 release 用正式密钥签名，
// 否则 release 退回 debug 签名（仅供侧载自测，不要分发）。
val releaseKeystore: String? = System.getenv("LIGHTVELA_KEYSTORE")
val releaseKeystorePassword: String? = System.getenv("LIGHTVELA_KEYSTORE_PASSWORD")
val releaseKeyAlias: String = System.getenv("LIGHTVELA_KEY_ALIAS") ?: "lightvela"
val releaseKeyPassword: String? = System.getenv("LIGHTVELA_KEY_PASSWORD") ?: releaseKeystorePassword
val hasReleaseKey = !releaseKeystore.isNullOrBlank() && file(releaseKeystore).exists() &&
    !releaseKeystorePassword.isNullOrBlank()

android {
    namespace = "com.duobee.lightvela"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.duobee.lightvela"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystore!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.webkit)
    implementation(libs.material)

    testImplementation(libs.junit)
    // android.jar 里的 org.json 在 JVM 单测里是空桩，单测用同接口的参考实现
    testImplementation(libs.json)
}
