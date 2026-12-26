plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.redstar.redefinebili"
    compileSdk = 37
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "com.redstar.redefinebili"
        minSdk = 28
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0"
        manifestPlaceholders["moduleActivity"] = "com.redstar.settings.ModuleActivity"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Keep the fixture tests runnable on ARM64 hosts without x86 native libraries.
            it.systemProperty("robolectric.graphicsMode", "LEGACY")
            it.systemProperty("robolectric.sqliteMode", "LEGACY")
            it.systemProperty("robolectric.conscryptMode", "OFF")
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["moduleActivity"] = "com.redstar.redefinebili.demo.PreviewSettingsActivity"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.4")
    compileOnly("io.github.libxposed:api:102.0.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    // Exercise the host's MATCH_CONSTRAINT / MATCH_PARENT split without packaging ConstraintLayout.
    testImplementation("androidx.constraintlayout:constraintlayout:2.2.1")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.annotation:annotation:1.9.1")
    androidTestImplementation("junit:junit:4.13.2")
}
