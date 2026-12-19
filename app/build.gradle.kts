plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val essai = project.hasProperty("essai")
val versionOffset = 70
val mainCommits = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "--first-parent", "HEAD") }.standardOutput.asText.get().trim().toInt()
}.getOrDefault(1)
val buildNumber = mainCommits + versionOffset

android {
    namespace = "fr.scodocprime.app"
    compileSdk = 35

    defaultConfig {
        applicationId = if (essai) "fr.scodocprime.app.essai" else "fr.scodocprime.app"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = if (essai) "1.0.$buildNumber-essai" else "1.0.$buildNumber"
        manifestPlaceholders["appLabel"] = if (essai) "Blagnion essai" else "Blagnion"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (essai) signingConfig = signingConfigs.getByName("debug")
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
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.testLogging.showStandardStreams = true; it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
        unitTests.all {
            it.dependsOn("robolectricSdk")
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
        }
    }
}

val robolectric14 by configurations.creating { isTransitive = false }
val robolectric15 by configurations.creating { isTransitive = false }

tasks.register<Copy>("robolectricSdk") {
    from(robolectric14, robolectric15)
    into(layout.buildDirectory.dir("robolectric"))
}

dependencies {
    robolectric14("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectric15("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.browser:browser:1.8.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.0.21")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
