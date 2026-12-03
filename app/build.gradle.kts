plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val signingKeystorePath = System.getenv("LISTAMIA_KEYSTORE_PATH")

android {
    namespace = "com.listamia.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.listamia.app"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.environmentVariable("LISTAMIA_VERSION_CODE").orNull?.takeIf { it.isNotBlank() }?.toInt() ?: 23
        versionName = providers.environmentVariable("LISTAMIA_VERSION_NAME").orNull?.takeIf { it.isNotBlank() } ?: "0.9.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resValue("bool", "listamia_lan_demo_mode", "false")
    }

    signingConfigs {
        if (!signingKeystorePath.isNullOrBlank()) {
            create("listamia") {
                storeFile = file(signingKeystorePath)
                storePassword = System.getenv("LISTAMIA_SIGNING_PASSWORD")
                keyAlias = "listamia"
                keyPassword = System.getenv("LISTAMIA_SIGNING_PASSWORD")
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (providers.environmentVariable("LISTAMIA_LAN_ISOLATED_INSTALL").orNull == "1") {
                applicationIdSuffix = ".lanpilot"
                resValue("string", "app_name", "Листамия · проверка связи")
                if (providers.environmentVariable("LISTAMIA_LAN_DEMO_MODE").orNull == "1") {
                    resValue("bool", "listamia_lan_demo_mode", "true")
                }
            }
        }
        getByName("release") {
            isMinifyEnabled = false
            if (!signingKeystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("listamia")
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
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")

    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    kapt("androidx.room:room-compiler:2.7.2")
    implementation("androidx.datastore:datastore-preferences:1.1.6")
    implementation("androidx.work:work-runtime-ktx:2.10.1")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
