
plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services") version "4.4.4"
}

val sampleAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val sampleInterstitialId = "ca-app-pub-3940256099942544/1033173712"
val releaseAdMobAppId = providers.gradleProperty("adMobAppId").orElse("").get().trim()
val releaseInterstitialId = providers.gradleProperty("adMobInterstitialId").orElse("").get().trim()
require(releaseAdMobAppId.isEmpty() == releaseInterstitialId.isEmpty()) {
    "Configure both adMobAppId and adMobInterstitialId, or leave both blank."
}

android {
    namespace = "crosswordtime.magicapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "crosswordtime.magicapp"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("playVersionCode").orElse("19").get().toInt()
        versionName = "1.1"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["analyticsDeactivated"] = true
            buildConfigField("boolean", "SHOW_AD_DIAGNOSTICS", "true")
            manifestPlaceholders["adMobAppId"] = sampleAdMobAppId
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$sampleInterstitialId\"")
        }
        release {
            val diagnostics = providers.gradleProperty("showAdDiagnostics").orNull == "true"
            // Internal diagnostic releases must not contribute to production reports.
            manifestPlaceholders["analyticsDeactivated"] = diagnostics
            buildConfigField("boolean", "SHOW_AD_DIAGNOSTICS", diagnostics.toString())
            manifestPlaceholders["adMobAppId"] = releaseAdMobAppId.ifEmpty { sampleAdMobAppId }
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$releaseInterstitialId\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(
            org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
        )
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.6.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.android.billingclient:billing:9.0.0")
    implementation("com.google.android.gms:play-services-ads:24.9.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
