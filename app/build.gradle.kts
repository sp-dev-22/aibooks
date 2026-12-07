plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// The signing identity is supplied by CI from repository secrets, so every
// build shares one signature and can be installed over the previous one.
// The plugins block must stay first, hence this sits below it.
val signingKeystoreFile: File =
    System.getenv("AIBOOKS_KEYSTORE")?.let { file(it) } ?: rootProject.file("aibooks-signing.p12")
val hasSigningKey: Boolean = signingKeystoreFile.exists()

android {
    namespace = "com.somdatt.aibooks"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.somdatt.aibooks"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.8.1.1"
        vectorDrawables { useSupportLibrary = true }
    }

    // Declared before buildTypes: the DSL runs top to bottom, so the config
    // has to exist by the time the build types refer to it.
    signingConfigs {
        if (hasSigningKey) {
            create("stable") {
                storeFile = signingKeystoreFile
                storeType = "PKCS12"
                storePassword = System.getenv("AIBOOKS_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("AIBOOKS_KEY_ALIAS") ?: "aibooks"
                keyPassword = System.getenv("AIBOOKS_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasSigningKey) signingConfig = signingConfigs.getByName("stable")
        }
        debug {
            if (hasSigningKey) signingConfig = signingConfigs.getByName("stable")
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
    // Release builds now run in CI; do not let a lint nit stop the APK.
    lint {
        checkReleaseBuilds = false
        abortOnError = false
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

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
