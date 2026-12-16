import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "fr.thomas.prisme.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.thomas.prisme.mobile"
        minSdk = 23
        targetSdk = 35
        versionCode = 13
        versionName = "0.5.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("app/proguard-rules.pro"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    sourceSets.named("main") {
        res.srcDir(rootProject.file("app/src/main/res"))
        assets.srcDir(rootProject.file("app/src/main/assets"))
    }
}

kotlin {
    // Les deux APK compilent les mêmes services, sans inclure les écrans TV sur mobile.
    sourceSets.named("main") {
        kotlin.srcDir(rootProject.file("app/src/main/java"))
        kotlin.include(
            "fr/thomas/prisme/mobile/**",
            "fr/thomas/jellyfintv/App.kt",
            "fr/thomas/jellyfintv/data/**",
            "fr/thomas/jellyfintv/ui/player/PlayerViewModel.kt",
            "fr/thomas/jellyfintv/ui/player/PlayerRemote.kt",
            "fr/thomas/jellyfintv/ui/player/SubtitleRendering.kt",
            "fr/thomas/jellyfintv/ui/theme/PrismeIcons.kt",
        )
    }
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
