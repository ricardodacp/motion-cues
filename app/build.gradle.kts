import java.time.Duration
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release key lives outside Git: keystore.properties and the keystore it names, at the root.
val signingFile = rootProject.file("keystore.properties")
val signingProperties = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

// release-please raises this line; versionCode follows it so the two never drift apart.
val appVersion = "0.1.0" // x-release-please-version
val (versionMajor, versionMinor, versionPatch) = appVersion.split(".").map(String::toInt)

android {
    namespace = "app.motioncues"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.motioncues"
        minSdk = 30
        targetSdk = 37
        // Minor and patch stay below 100, so the code always grows.
        versionCode = (versionMajor * 10000 + versionMinor * 100 + versionPatch).coerceAtLeast(1)
        versionName = appVersion
    }
    signingConfigs {
        if (signingFile.exists()) create("release") {
            storeFile = rootProject.file(signingProperties.getProperty("storeFile"))
            storePassword = signingProperties.getProperty("storePassword")
            keyAlias = signingProperties.getProperty("keyAlias")
            keyPassword = signingProperties.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug {
            // Shares the release signature when there is one, so either build installs over the other.
            if (signingFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
        release {
            if (signingFile.exists()) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    // Play services pulls in an ancient Fragment that breaks permission requests.
    constraints { implementation("androidx.fragment:fragment:1.9.2") }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}

tasks.withType<Test>().configureEach {
    maxParallelForks = 2
    timeout = Duration.ofMinutes(2)
}
