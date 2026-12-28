plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningVariables = listOf(
    "VOCALANE_KEYSTORE_PATH",
    "VOCALANE_KEYSTORE_PASSWORD",
    "VOCALANE_KEY_ALIAS",
    "VOCALANE_KEY_PASSWORD"
)
val releaseSigning = releaseSigningVariables.associateWith {
    providers.environmentVariable(it).orNull
}
val signingRequested = releaseSigning.values.any { it != null }
if (signingRequested) {
    val missingVariables = releaseSigning.filterValues { it == null }.keys
    check(missingVariables.isEmpty()) {
        "Incomplete release signing. Set: ${missingVariables.joinToString()}"
    }
}

android {
    namespace = "io.github.vocalane"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.vocalane"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "0.1.1"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        if (signingRequested) {
            create("release") {
                storeFile = rootProject.file(releaseSigning.getValue("VOCALANE_KEYSTORE_PATH")!!)
                storePassword = releaseSigning.getValue("VOCALANE_KEYSTORE_PASSWORD")
                keyAlias = releaseSigning.getValue("VOCALANE_KEY_ALIAS")
                keyPassword = releaseSigning.getValue("VOCALANE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (signingRequested) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.car.app:app:1.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
}
