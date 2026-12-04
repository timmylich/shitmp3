import java.util.Properties

plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.compose")
  id("org.jetbrains.kotlin.plugin.serialization")
}

android {
  namespace = "io.github.timmylich.shitmp3"
  compileSdk = 36

  defaultConfig {
    applicationId = "io.github.timmylich.shitmp3"
    // 29: MediaStore RELATIVE_PATH lets the app write to Music/ without storage permission.
    minSdk = 29
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"
    // shortcut: arm64 only keeps the APK small (yt-dlp bundles Python + ffmpeg per ABI); add ABIs for old/x86 devices.
    ndk { abiFilters += "arm64-v8a" }
  }

  // keystore.properties (gitignored): storeFile, storePassword, keyAlias, keyPassword.
  val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use(::load) } }
  if (keystore != null) signingConfigs.create("release") {
    storeFile = rootProject.file(keystore.getProperty("storeFile"))
    storePassword = keystore.getProperty("storePassword")
    keyAlias = keystore.getProperty("keyAlias")
    keyPassword = keystore.getProperty("keyPassword")
  }

  buildTypes {
    debug { applicationIdSuffix = ".debug" }
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (keystore != null) signingConfig = signingConfigs.getByName("release")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  kotlinOptions { jvmTarget = "17" }
  buildFeatures { compose = true }
  // yt-dlp runs Python/ffmpeg binaries from the native lib dir, so they must be extracted.
  packaging { jniLibs.useLegacyPackaging = true }
  testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
  val bom = platform("androidx.compose:compose-bom:2025.06.01")
  implementation(bom)
  implementation("androidx.compose.foundation:foundation")
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.activity:activity-compose:1.11.0")
  implementation("androidx.core:core-ktx:1.17.0")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
  // Frosted (backdrop-blur) bottom bar.
  implementation("dev.chrisbanes.haze:haze:1.6.10")
  implementation("androidx.media3:media3-exoplayer:1.9.0")
  implementation("androidx.media3:media3-session:1.9.0")
  implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
  implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
  testImplementation("junit:junit:4.13.2")
  // Android's org.json is a stub in JVM tests.
  testImplementation("org.json:json:20240303")
}
