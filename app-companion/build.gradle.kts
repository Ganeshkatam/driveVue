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

val googleOAuthClientId = (
    localProps.getProperty("GOOGLE_OAUTH_CLIENT_ID")
        ?: System.getenv("GOOGLE_OAUTH_CLIENT_ID")
        ?: ""
    ).trim()

val googleOAuthRedirectScheme = if (googleOAuthClientId.endsWith(".apps.googleusercontent.com")) {
    "com.googleusercontent.apps." + googleOAuthClientId.removeSuffix(".apps.googleusercontent.com")
} else {
    "com.drivevue.companion"
}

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
    namespace = "com.drivevue.companion"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.drivevue.companion"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "GOOGLE_OAUTH_CLIENT_ID", "\"${googleOAuthClientId.replace("\"", "\\\"")}\"")
        manifestPlaceholders["googleOAuthRedirectScheme"] = googleOAuthRedirectScheme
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
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":feature:authentication"))

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.okhttp)
    implementation(libs.gson)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
