import java.util.Properties

plugins { id("com.android.application") }

// Kunci rilis disimpan di luar repo. Lokasi lain: set env PINEDRAMA_KEYSTORE_PROPERTIES.
val keystoreFile = file(
  System.getenv("PINEDRAMA_KEYSTORE_PROPERTIES")
    ?: "${System.getProperty("user.home")}/.android/keystores/pinedrama/keystore.properties"
)
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use(::load) }

android {
  namespace = "id.akhfhid.pinedrama"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "id.akhfhid.pinedrama"
    minSdk = 26
    targetSdk = 36
    versionCode = 4
    versionName = "0.5.1"
  }
  signingConfigs {
    if (keystoreFile.exists()) create("release") {
      storeFile = file(keystore.getProperty("storeFile"))
      storePassword = keystore.getProperty("storePassword")
      keyAlias = keystore.getProperty("keyAlias")
      keyPassword = keystore.getProperty("keyPassword")
    }
  }
  buildTypes {
    release {
      isMinifyEnabled = false
      signingConfig = signingConfigs.findByName("release")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

dependencies {
  implementation("androidx.core:core-ktx:1.18.0")
  implementation("androidx.activity:activity-ktx:1.10.1")
  implementation("androidx.webkit:webkit:1.12.1")
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.json:json:20240303")
}
