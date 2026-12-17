plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val versionFile = rootProject.file("version.txt")
val versionParts = if (versionFile.exists()) versionFile.readText().trim().split(" ") else listOf("1", "1.0.0")
val versionCodeFromEnv = System.getenv("VERSION_CODE")?.toIntOrNull()
    ?: versionParts.getOrNull(0)?.toIntOrNull() ?: 1
val versionNameFromEnv = System.getenv("VERSION_NAME") ?: versionParts.getOrNull(1) ?: "1.0.0"

android {
    namespace = "dev.codixa.stix"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.codixa.stix"
        minSdk = 26
        targetSdk = 34
        versionCode = versionCodeFromEnv
        versionName = versionNameFromEnv
        manifestPlaceholders["contentProviderAuthority"] = "dev.codixa.stix.stickercontentprovider"
    }

    signingConfigs {
        create("release") {
            val path = System.getenv("STIX_KEYSTORE") ?: ""
            if (path.isNotEmpty()) {
                storeFile = file(path)
                storePassword = System.getenv("STIX_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("STIX_KEY_ALIAS") ?: "stix"
                keyPassword = System.getenv("STIX_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["contentProviderAuthority"] = "dev.codixa.stix.debug.stickercontentprovider"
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
