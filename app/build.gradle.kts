plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
// A stable signing key lets in-app updates install over the previous build. CI passes the key in
// through environment variables (see ci/build.yml). Without them the build is signed with the
// throwaway debug key, exactly as before. The key itself is never stored in the repository.
val ciKeystore = System.getenv("KEYSTORE_FILE")?.takeIf { File(it).exists() }
android {
    namespace = "com.example.myvpn"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.myvpn"; minSdk = 24; targetSdk = 35
        versionCode = run; versionName = "1.0.$run"
        buildConfigField("String", "REPO", "\"${System.getenv("GITHUB_REPOSITORY") ?: ""}\"")
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        if (ciKeystore != null) {
            create("ci") {
                storeFile = File(ciKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfigs.findByName("ci")?.let { signingConfig = it }
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(files("libs/libv2ray.aar"))
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.core:core:1.13.1")
    implementation("com.github.Dimezis:BlurView:version-2.0.6")
    // QR: Google's code scanner (no camera permission needed) and ZXing core to draw QR codes
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.zxing:core:3.5.3")
}
