import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val externalKeystoreProps = file("/home/dev/keystores/piene-release.properties")
val keystorePropertiesFile = if (externalKeystoreProps.exists()) {
    externalKeystoreProps
} else {
    rootProject.file("keystore.properties")
}
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}

android {
    namespace = "com.piene.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.piene.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 37
        versionName = "1.0.9"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val releaseStorePassword = (System.getenv("PIENE_STORE_PASSWORD") as String?)
                ?: keystoreProperties.getProperty("storePassword")
            val releaseKeyPassword = (System.getenv("PIENE_KEY_PASSWORD") as String?)
                ?: keystoreProperties.getProperty("keyPassword")
            if (releaseStorePassword != null && releaseKeyPassword != null) {
                val rawStorePath = System.getenv("PIENE_STORE_FILE")
                    ?: keystoreProperties.getProperty("storeFile", "/home/dev/keystores/piene-release.jks")
                val candidate = file(rawStorePath)
                storeFile = if (candidate.isAbsolute) candidate else rootProject.file(rawStorePath)
                storePassword = releaseStorePassword
                keyAlias = System.getenv("PIENE_KEY_ALIAS")
                    ?: keystoreProperties.getProperty("keyAlias", "piene")
                keyPassword = releaseKeyPassword
            } else if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
                throw GradleException(
                    "Release signing credentials missing. Set PIENE_STORE_PASSWORD/PIENE_KEY_PASSWORD or keystore.properties."
                )
            }
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("com.materialkolor:material-kolor:3.0.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Shevery API (modernized Shizuku privilege API)
    implementation("com.hamondev.shevery.api:api:14.6.4")
    implementation("com.hamondev.shevery.api:provider:14.6.4")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
