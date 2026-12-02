plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
// Version test des tirages : chances boostées (-PgachaTest=true).
val gachaTest = (project.findProperty("gachaTest") as String?) == "true"
// Adresse du serveur des paris (fournie par la CI après déploiement, vide sinon).
// Sinon, adresse du serveur déjà déployé (server/deployed-url.txt).
val parisUrl = ((project.findProperty("parisUrl") as String?)?.takeIf { it.isNotBlank() }
    ?: rootProject.file("server/deployed-url.txt").takeIf { it.exists() }?.readText()
    ?: "").trim().trimEnd('/')

android {
    namespace = "fr.scodocprime.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.scodocprime.app"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber" + if (gachaTest) "-test" else ""
        buildConfigField("boolean", "GACHA_TEST", gachaTest.toString())
        buildConfigField("String", "PARIS_URL", "\"$parisUrl\"")
    }

    signingConfigs {
        // Clé de debug fixe pour que chaque nouvel APK s'installe par-dessus l'ancien.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.biometric:biometric:1.1.0")
}
