plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Servis adresi ve şifre: GitHub Actions'ta repo secret'larından gelir.
// Boş kalırsa kullanıcı uygulama içindeki Ayarlar ekranından girer.
val serviceUrl: String = System.getenv("OSF_SERVICE_URL") ?: (project.findProperty("osfServiceUrl") as String? ?: "")
val serviceKey: String = System.getenv("OSF_SERVICE_KEY") ?: (project.findProperty("osfServiceKey") as String? ?: "")
val versionCodeEnv: Int = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.osf.tahmin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.osf.tahmin"
        minSdk = 24
        targetSdk = 35
        versionCode = versionCodeEnv
        versionName = "1.0.$versionCodeEnv"
        buildConfigField("String", "SERVICE_URL", "\"$serviceUrl\"")
        buildConfigField("String", "SERVICE_KEY", "\"$serviceKey\"")
    }

    signingConfigs {
        create("release") {
            storeFile = file("osf-release.jks")
            storePassword = System.getenv("OSF_KEYSTORE_PASSWORD") ?: "osftahmin"
            keyAlias = "osf"
            keyPassword = System.getenv("OSF_KEYSTORE_PASSWORD") ?: "osftahmin"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
