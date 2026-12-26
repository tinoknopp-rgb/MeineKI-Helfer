plugins { id("com.android.application") }

val vc = (System.getenv("VC") ?: "1").toInt()
val ks = System.getenv("KEYSTORE_FILE")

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
        // Kein Konto fest im Code: kommt aus dem Build (Besitzer/MeineKI-Helfer-Updates)
        buildConfigField("String", "APP_REPO", "\"${System.getenv("APP_REPO") ?: ""}\"")
        buildConfigField("String", "FEEDBACK_TOKEN", "\"${System.getenv("FEEDBACK_TOKEN") ?: ""}\"")
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        create("fest") {
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASS")
                keyAlias = System.getenv("KEY_ALIAS") ?: "tino"
                keyPassword = System.getenv("KEYSTORE_PASS")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (ks != null) signingConfigs.getByName("fest") else signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("junit:junit:4.13.2")
}
