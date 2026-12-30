import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)

    id("com.gladed.androidgitversion")
}

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    FileInputStream(keystorePropertiesFile).use { keystoreProperties.load(it) }
}

// Project rule: every APK build automatically increments the patch (small) version.
val versionPropertiesFile = rootProject.file("version.properties")
val versionProperties = Properties()
if (versionPropertiesFile.exists()) {
    FileInputStream(versionPropertiesFile).use { versionProperties.load(it) }
}
var appVersionName = versionProperties.getProperty("versionName", "2.0.0")
val buildingApk = gradle.startParameter.taskNames.any {
    it.contains("assemble", ignoreCase = true) || it.contains("install", ignoreCase = true)
}
if (buildingApk) {
    val parts = appVersionName.split(".")
    val major = parts.getOrNull(0)?.toIntOrNull() ?: 2
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val patch = (parts.getOrNull(2)?.toIntOrNull() ?: 0) + 1
    appVersionName = "$major.$minor.$patch"
    versionProperties.setProperty("versionName", appVersionName)
    versionPropertiesFile.outputStream().use {
        versionProperties.store(it, "Auto-incremented on APK build")
    }
}
val versionParts = appVersionName.split(".")
val appVersionCode = (versionParts.getOrNull(0)?.toIntOrNull() ?: 2) * 1000000 +
    (versionParts.getOrNull(1)?.toIntOrNull() ?: 0) * 10000 +
    (versionParts.getOrNull(2)?.toIntOrNull() ?: 0) * 100

android {
    // compileSdk { version = release(36) { minorApiLevel = 1 } }
    compileSdk = 37
    flavorDimensions += listOf("main", "icon")
    namespace = "nl.mpcjanssen.simpletask"

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    packaging {
        resources {
            excludes +=
                setOf(
                    "META-INF/LICENSE.txt",
                    "META-INF/DEPENDENCIES",
                    "META-INF/LICENSE",
                    "META-INF/NOTICE.txt",
                    "LICENSE.txt",
                )
        }
    }

    defaultConfig {
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "GIT_VERSION", "\"" + androidGitVersion.name() + "\"")

        // minSdk = 23
        minSdk = 29
        targetSdk = 37

        applicationId = "xiangming.simpletask.multiwidgets"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    productFlavors {
        create("cloudless") {
            dimension = "main"
            applicationId = "xiangming.simpletask.multiwidgets"
        }
        create("color") {
            dimension = "icon"
        }
        create("mono") {
            dimension = "icon"
        }
    }

    signingConfigs {
        maybeCreate("release").apply {
            if (keystorePropertiesFile.exists()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug (Simpletask fork)"
            // manifestPlaceholders["providerBuildType"] = "debug"
        }
        release {
            versionNameSuffix = " (Simpletask fork)"

            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // manifestPlaceholders["providerBuildType"] = "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // lint {
    //     disable += setOf("InvalidPackage", "MissingTranslation", "ResourceType")
    // }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.viewpager2)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.commonmark)
    implementation(libs.hirondelle.date4j)
    implementation(libs.material)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    // androidTestImplementation(libs.androidx.espresso.core)
    // androidTestImplementation(libs.androidx.test.runner)
}

allprojects {
    afterEvaluate {
        tasks.withType<JavaCompile> {
            options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation"))
        }
    }
}
