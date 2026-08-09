plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val debugApiBaseUrl = providers.gradleProperty("FILEMATE_API_BASE_URL")
    .orElse("http://10.0.2.2:8080/api/v1/")
val releaseApiBaseUrl = providers.gradleProperty("FILEMATE_RELEASE_API_BASE_URL")
    .orElse(providers.environmentVariable("FILEMATE_RELEASE_API_BASE_URL"))
val releaseApiBaseUrlForCompilation = releaseApiBaseUrl
    .orElse("https://invalid.local/api/v1/")
val releaseStoreFile = providers.gradleProperty("FILEMATE_RELEASE_STORE_FILE")
    .orElse(providers.environmentVariable("FILEMATE_RELEASE_STORE_FILE"))
val releaseStorePassword = providers.gradleProperty("FILEMATE_RELEASE_STORE_PASSWORD")
    .orElse(providers.environmentVariable("FILEMATE_RELEASE_STORE_PASSWORD"))
val releaseKeyAlias = providers.gradleProperty("FILEMATE_RELEASE_KEY_ALIAS")
    .orElse(providers.environmentVariable("FILEMATE_RELEASE_KEY_ALIAS"))
val releaseKeyPassword = providers.gradleProperty("FILEMATE_RELEASE_KEY_PASSWORD")
    .orElse(providers.environmentVariable("FILEMATE_RELEASE_KEY_PASSWORD"))
val allowUnsignedRelease = providers.gradleProperty("FILEMATE_ALLOW_UNSIGNED_RELEASE")
    .map(String::toBoolean)
    .orElse(false)
val releaseSigningConfigured = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { it.isPresent }

fun String.asBuildConfigString(): String = "\"${replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "com.example.filemanageragent"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.filemanageragent"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
        manifestPlaceholders["usesCleartextTraffic"] = "true"
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(releaseStoreFile.get())
                storePassword = releaseStorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField(
                "String",
                "FILEMATE_API_BASE_URL",
                debugApiBaseUrl.get().asBuildConfigString(),
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            buildConfigField(
                "String",
                "FILEMATE_API_BASE_URL",
                releaseApiBaseUrlForCompilation.get().asBuildConfigString(),
            )
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        aidl = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs.excludes += setOf(
            "lib/armeabi/libjnidispatch.so",
            "lib/mips/libjnidispatch.so",
            "lib/mips64/libjnidispatch.so",
        )
    }

    bundle {
        abi.enableSplit = true
        density.enableSplit = true
        language.enableSplit = true
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    lint {
        // lifecycle 2.9.1's LiveData detector is binary-incompatible with the UAST bundled in
        // AGP 8.7.3 and crashes before producing a report. This project uses StateFlow only, so
        // disabling this single inapplicable rule preserves the rest of the lint quality gate.
        disable += "NullSafeMutableLiveData"
        abortOnError = true
        checkReleaseBuilds = true
        htmlReport = true
        xmlReport = true
        sarifReport = true
    }
}

val validateReleaseConfiguration = tasks.register("validateReleaseConfiguration") {
    group = "verification"
    description = "Validates configuration required to produce a distributable release build."
    doLast {
        val configuredUrl = releaseApiBaseUrl.orNull?.trim()
        check(!configuredUrl.isNullOrBlank()) {
            "Release API address is missing. Set FILEMATE_RELEASE_API_BASE_URL as a Gradle property or environment variable."
        }
        check(configuredUrl.startsWith("https://", ignoreCase = true)) {
            "FILEMATE_RELEASE_API_BASE_URL must use HTTPS."
        }
        check(configuredUrl.endsWith('/')) {
            "FILEMATE_RELEASE_API_BASE_URL must end with '/'."
        }
        check(releaseSigningConfigured || allowUnsignedRelease.get()) {
            "Release signing is missing. Configure FILEMATE_RELEASE_STORE_FILE, FILEMATE_RELEASE_STORE_PASSWORD, " +
                "FILEMATE_RELEASE_KEY_ALIAS and FILEMATE_RELEASE_KEY_PASSWORD. For local verification only, pass " +
                "-PFILEMATE_ALLOW_UNSIGNED_RELEASE=true."
        }
        if (releaseSigningConfigured) {
            check(file(releaseStoreFile.get()).isFile) {
                "FILEMATE_RELEASE_STORE_FILE does not point to an existing keystore."
            }
        }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(validateReleaseConfiguration)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")

    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-process:2.9.1")
    implementation("androidx.navigation:navigation-compose:2.9.1")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    androidTestImplementation("androidx.room:room-testing:2.7.2")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")
    implementation("com.squareup.okhttp3:okhttp-sse:4.12.0")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
