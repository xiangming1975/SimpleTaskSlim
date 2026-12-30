import java.io.FileInputStream
import java.util.Locale
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean

plugins {
    alias(libs.plugins.android.application)

    id("com.gladed.androidgitversion")
}

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")
if (keystorePropertiesFile.exists()) {
    FileInputStream(keystorePropertiesFile).use { keystoreProperties.load(it) }
}

// Project rule: every artifact build (assemble/install/bundle/build) increments the
// patch version; color and mono share the version of the same build batch; a failed
// build must not consume a version.
//
// Implementation notes:
// - The candidate version is computed at configuration time and used for this build.
// - version.properties is only written back from doLast of a successfully executed
//   artifact task. A failed build leaves the file untouched, so the same version is
//   proposed again on the next run (no version is lost on failure).
// - A back-to-back build of the complementary icon flavor (color <-> mono) with the
//   same main flavor and build type, within the batch window, reuses the previous
//   version so both flavors share one version number.
val versionPropertiesFile = rootProject.file("version.properties")
val versionProperties = Properties()
if (versionPropertiesFile.exists()) {
    FileInputStream(versionPropertiesFile).use { versionProperties.load(it) }
}

val sameBatchWindowMillis = 10 * 60 * 1000L
val artifactTaskRegex = Regex("^(assemble|install|bundle)", RegexOption.IGNORE_CASE)
val requestedTaskNames = gradle.startParameter.taskNames.map { it.substringAfterLast(':') }
val isArtifactBuild = requestedTaskNames.any {
    it.equals("build", ignoreCase = true) || artifactTaskRegex.containsMatchIn(it)
}

fun parseVariantKey(taskName: String): String? {
    if (taskName.equals("build", ignoreCase = true)) {
        return "*|*|*"
    }
    val match = artifactTaskRegex.find(taskName) ?: return null
    val variant = taskName.substring(match.value.length)
    if (variant.isEmpty()) {
        return "*|*|*"
    }
    val lower = variant.lowercase(Locale.ROOT)
    val main = if ("cloudless" in lower) "cloudless" else "*"
    val icon = when {
        "color" in lower -> "color"
        "mono" in lower -> "mono"
        else -> "*"
    }
    val type = when {
        "release" in lower -> "release"
        "debug" in lower -> "debug"
        else -> "*"
    }
    return "$main|$icon|$type"
}

fun swapIconFlavor(key: String): String {
    val parts = key.split("|").toMutableList()
    parts[1] = when (parts[1]) {
        "color" -> "mono"
        "mono" -> "color"
        else -> parts[1]
    }
    return parts.joinToString("|")
}

val storedVersionName = versionProperties.getProperty("versionName", "2.0.0")
val lastBuildMillis = versionProperties.getProperty("lastBuildMillis")?.toLongOrNull() ?: 0L
val lastBuildVariants = versionProperties.getProperty("lastBuildVariants")
    ?.split(',')?.filter { it.isNotBlank() } ?: emptyList()

var appVersionName = storedVersionName
var reuseBatchVersion = false
val currentVariantKeys = requestedTaskNames
    .mapNotNull(::parseVariantKey)
    .toSortedSet()
    .toList()
if (isArtifactBuild && currentVariantKeys.isNotEmpty()) {
    val withinWindow = lastBuildMillis > 0 &&
        (System.currentTimeMillis() - lastBuildMillis) <= sameBatchWindowMillis
    val canonicalPrevious = lastBuildVariants.map(::swapIconFlavor).toSet()
    val canonicalCurrent = currentVariantKeys.map(::swapIconFlavor).toSet()
    reuseBatchVersion = withinWindow &&
        lastBuildVariants.isNotEmpty() &&
        canonicalPrevious == canonicalCurrent &&
        lastBuildVariants.toSet().intersect(currentVariantKeys.toSet()).isEmpty()
    if (!reuseBatchVersion) {
        val parts = appVersionName.split(".")
        val major = parts.getOrNull(0)?.toIntOrNull() ?: 2
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = (parts.getOrNull(2)?.toIntOrNull() ?: 0) + 1
        appVersionName = "$major.$minor.$patch"
    }
}
val versionParts = appVersionName.split(".")
val appVersionCode = (versionParts.getOrNull(0)?.toIntOrNull() ?: 2) * 1000000 +
    (versionParts.getOrNull(1)?.toIntOrNull() ?: 0) * 10000 +
    (versionParts.getOrNull(2)?.toIntOrNull() ?: 0) * 100

if (isArtifactBuild) {
    val persistedForInvocation = AtomicBoolean(false)
    tasks.matching { task ->
        task.name.equals("build", ignoreCase = true) ||
            artifactTaskRegex.containsMatchIn(task.name)
    }.configureEach {
        doLast {
            if (persistedForInvocation.compareAndSet(false, true)) {
                versionProperties.setProperty("versionName", appVersionName)
                versionProperties.setProperty("lastBuildMillis", System.currentTimeMillis().toString())
                val mergedVariants = if (reuseBatchVersion) {
                    (lastBuildVariants.toSet() + currentVariantKeys).toSortedSet()
                } else {
                    currentVariantKeys.toSortedSet()
                }
                versionProperties.setProperty("lastBuildVariants", mergedVariants.joinToString(","))
                versionPropertiesFile.outputStream().use {
                    versionProperties.store(it, "Auto-incremented on successful APK build")
                }
            }
        }
    }
}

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
