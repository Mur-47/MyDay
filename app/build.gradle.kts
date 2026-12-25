import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val signingFile = rootProject.file("keystore.properties")
val signing = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use { load(it) } }

android {
    namespace = "com.mur47.gunlukprogramim"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mur47.gunlukprogramim"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "2.1"

        // -PguncellemeAdresi=http://… yalnızca yerel deneme içindir.
        val testUrl = providers.gradleProperty("guncellemeAdresi").orNull
        buildConfigField("String", "UPDATE_URL", "\"${testUrl ?: "https://raw.githubusercontent.com/Mur-47/MyDay/main/indir/"}\"")
        manifestPlaceholders["duzMetin"] = (testUrl != null).toString()
        providers.gradleProperty("denemeSurumu").orNull?.let { versionCode = it.toInt(); versionName = "$it.0" }
    }

    // İsteğe bağlı yerel başlangıç programı (ozel/ git dışındadır). -Pgenel ile dahil edilmez.
    if (!project.hasProperty("genel")) sourceSets["main"].assets.srcDir(rootProject.file("ozel"))

    signingConfigs {
        if (signingFile.exists()) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { localeFilters += listOf("tr") }
    dependenciesInfo { includeInApk = false }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxHeapSize = "2g" }
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.splash)
    implementation(libs.coroutines.android)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.test)
    testImplementation(libs.test.core)
    testImplementation(libs.coroutines.test)
    debugImplementation(libs.compose.test.manifest)
}
