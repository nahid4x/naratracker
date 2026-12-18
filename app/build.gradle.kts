import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}
// Push is optional: enabled only when google-services.json is present (never committed).
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

val localProps = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use(::load) }
fun prop(name: String, default: String) = (localProps.getProperty(name) ?: System.getenv(name) ?: default)

android {
    namespace = "app.nara.tracker"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.nara.tracker"
        minSdk = 26; targetSdk = 35
        versionCode = 2; versionName = "0.2.0"
        // Public values only. The service-role key must never appear here.
        buildConfigField("String", "SUPABASE_URL", "\"${prop("SUPABASE_URL", "https://YOUR-PROJECT.supabase.co")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${prop("SUPABASE_ANON_KEY", "")}\"")
    }
    flavorDimensions += "backend"
    productFlavors {
        create("live") { dimension = "backend" }
        create("demo") { dimension = "backend"; applicationIdSuffix = ".demo" }   // mock data, debug only
    }
    buildTypes {
        release {
            isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}
// Mock data can never ship: the demo flavor has no release variant.
androidComponents { beforeVariants { if (it.flavorName == "demo" && it.buildType == "release") it.enable = false } }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui); implementation(libs.compose.material3)
    implementation(libs.compose.material3.wsc); implementation(libs.compose.icons)
    implementation(libs.compose.tooling.preview); debugImplementation(libs.compose.tooling)
    implementation(libs.activity.compose); implementation(libs.nav.compose)
    implementation(libs.lifecycle.vm); implementation(libs.lifecycle.rt)
    implementation(libs.hilt.android); ksp(libs.hilt.compiler); implementation(libs.hilt.nav)
    implementation(libs.coil); implementation(libs.biometric); implementation(libs.core.splash)
    implementation(libs.okhttp); implementation(libs.security.crypto); implementation(libs.coroutines.android)
    implementation(platform(libs.firebase.bom)); implementation(libs.firebase.messaging)
    testImplementation(libs.junit); testImplementation(libs.coroutines.test)
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
