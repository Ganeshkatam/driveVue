import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val tmdbApiToken = (
    localProps.getProperty("TMDB_READ_ACCESS_TOKEN")
        ?: localProps.getProperty("TMDB_API_KEY")
        ?: System.getenv("TMDB_READ_ACCESS_TOKEN")
        ?: System.getenv("TMDB_API_KEY")
        ?: ""
    ).trim()

val releaseKeystorePath = (
    localProps.getProperty("DRIVEVUE_KEYSTORE_PATH")
        ?: System.getenv("DRIVEVUE_KEYSTORE_PATH")
        ?: ""
    ).trim()
val releaseKeystorePassword = (
    localProps.getProperty("DRIVEVUE_KEYSTORE_PASSWORD")
        ?: System.getenv("DRIVEVUE_KEYSTORE_PASSWORD")
        ?: ""
    ).trim()
val releaseKeyAlias = (
    localProps.getProperty("DRIVEVUE_KEY_ALIAS")
        ?: System.getenv("DRIVEVUE_KEY_ALIAS")
        ?: ""
    ).trim()
val releaseKeyPassword = (
    localProps.getProperty("DRIVEVUE_KEY_PASSWORD")
        ?: System.getenv("DRIVEVUE_KEY_PASSWORD")
        ?: ""
    ).trim()
val hasReleaseSigning = releaseKeystorePath.isNotEmpty() &&
    rootProject.file(releaseKeystorePath).exists() &&
    releaseKeystorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

android {
    namespace = "com.drivevue.tv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.drivevue.tv"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "TMDB_API_TOKEN", "\"${tmdbApiToken.replace("\"", "\\\"")}\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:metadata"))
    implementation(project(":core:ui"))
    implementation(project(":feature:authentication"))
    implementation(project(":feature:library"))
    implementation(project(":feature:home"))
    implementation(project(":feature:details"))
    implementation(project(":feature:search"))
    implementation(project(":feature:playback"))

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.tv.material)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.work.runtime.ktx)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)
    testImplementation(composeBom)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
