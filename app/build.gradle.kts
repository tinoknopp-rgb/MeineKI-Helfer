plugins { id("com.android.application") }

val vc = (System.getenv("VC") ?: "1").toInt()

android {
    // Für IzzyOnDroid/F-Droid: keinen verschlüsselten Google-Abhängigkeitsblock in die APK schreiben
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    namespace = "io.github.tinoknopprgb.meinekihelfer"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.tinoknopprgb.meinekihelfer"
        minSdk = 24
        targetSdk = 35
        versionCode = vc
        versionName = "1.$vc"
        // Update- und Feedback-Ziel = dieses Repo (öffentlich)
        buildConfigField("String", "APP_REPO", "\"tinoknopp-rgb/MeineKI-Helfer\"")
        buildConfigField("String", "FEEDBACK_TOKEN", "\"\"")
    }
    buildFeatures { buildConfig = true }
    // Signatur mit mitgeliefertem Schlüssel (Wegwerf-Key, wie bei MeinTV) – kein Secret nötig
    signingConfigs {
        create("fest") {
            storeFile = rootProject.file("meinekihelfer.keystore")
            storePassword = "meinekihelfer"
            keyAlias = "tino"
            keyPassword = "meinekihelfer"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fest")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("junit:junit:4.13.2")
}
