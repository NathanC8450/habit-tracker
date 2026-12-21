import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.nathancameron.habit"
    compileSdk = 36 // Health Connect 1.1 needs 36 to compile; targetSdk stays 35

    defaultConfig {
        applicationId = "com.nathancameron.habit"
        minSdk = 26 // java.time without desugaring
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    // One fixed signing key for every build. CI used to generate a fresh debug key per run, so
    // Android rejected each new APK as an update and the app had to be uninstalled (wiping its data).
    // Same key → new builds install over the old one and keep everything. Personal sideload key only;
    // a Play Store release would use a separate, secret key.
    signingConfigs {
        getByName("debug") {
            storeFile = file("habit-debug.keystore")
            storePassword = "android"
            keyAlias = "habitdebug"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)

    // Health Connect: on-device health data shared with Samsung Health, Google Health / Fitbit.
    implementation(libs.androidx.health.connect)
    // Health Connect pulls in Guava's empty ListenableFuture stub, which hides the real class CameraX needs.
    implementation("com.google.guava:guava:33.3.1-android")
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)

    // Form check: camera + on-device pose detection (the model ships inside the app; no video leaves the phone).
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.pose.detection)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // Screenshot tests: render real screens under Robolectric and save PNGs for design review.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Robolectric normally downloads its Android jars itself at test time, which can fail on CI runners.
// Let Gradle resolve them instead (same repositories as every other dependency) and point Robolectric
// at the folder.
val robolectricJars: Configuration by configurations.creating { isTransitive = false }
dependencies {
    robolectricJars("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7") // matches Robolectric 4.16.x
}
val robolectricJarDir = layout.buildDirectory.dir("robolectric-jars")
val copyRobolectricJars by tasks.registering(Copy::class) {
    from(robolectricJars.incoming.artifactView { lenient(true) }.files)
    into(robolectricJarDir)
}
tasks.withType<Test>().configureEach {
    dependsOn(copyRobolectricJars)
    systemProperty("robolectric.dependency.dir", robolectricJarDir.get().asFile.absolutePath)
    systemProperty("screens.dir", layout.buildDirectory.dir("screens").get().asFile.absolutePath)
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; events("failed"); showStandardStreams = true }
    // A hung UI test should fail the build, not hold the runner for hours.
    timeout.set(Duration.ofMinutes(15))
    doFirst { logger.lifecycle("Robolectric jars: " + robolectricJarDir.get().asFile.list()?.joinToString()) }
}
