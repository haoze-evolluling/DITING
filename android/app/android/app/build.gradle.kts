import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("dev.flutter.flutter-gradle-plugin")
}

val keystorePropertiesFile: File = rootProject.file("key.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

val releaseStoreFilePath: String? = keystoreProperties.getProperty("storeFile")
    ?: System.getenv("DITING_KEYSTORE_FILE")
val releaseStorePassword: String? = keystoreProperties.getProperty("storePassword")
    ?: System.getenv("DITING_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = keystoreProperties.getProperty("keyAlias")
    ?: System.getenv("DITING_KEY_ALIAS")
val releaseKeyPassword: String? = keystoreProperties.getProperty("keyPassword")
    ?: System.getenv("DITING_KEY_PASSWORD")

val releaseKeystoreFile: File? = releaseStoreFilePath?.let { path ->
    val fromPropDir = File(keystorePropertiesFile.parentFile, path)
    val fromAndroidRoot = rootProject.file(path)
    val fromAppDir = file(path)
    when {
        fromPropDir.exists() -> fromPropDir
        fromAndroidRoot.exists() -> fromAndroidRoot
        fromAppDir.exists() -> fromAppDir
        else -> null
    }
}

val hasReleaseSigning: Boolean = releaseKeystoreFile != null &&
    releaseKeystoreFile.exists() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank()

val signDebugWithRelease: Boolean =
    project.findProperty("signDebugWithRelease")?.toString()?.let {
      it.isBlank() || it == "true" || it == "1"
    } ?: true

val targetAbi: String = project.findProperty("ditingAbi")?.toString()?.lowercase() ?: ""

val compressNativeLibs: Boolean =
    project.findProperty("ditingCompressNativeLibs")?.toString()?.toBoolean() ?: true

val compressDex: Boolean =
    project.findProperty("ditingCompressDex")?.toString()?.toBoolean() ?: true

android {
    namespace = "com.haoze.diting"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    defaultConfig {
        applicationId = "com.haoze.diting"
        minSdk = 28
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword ?: releaseStorePassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            if (signDebugWithRelease) {
                signingConfigs.findByName("release")?.let { signingConfig = it }
            }
        }
        release {
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                null
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

val abisToShip: Set<String> = setOf("arm64-v8a", "x86_64")

val targetPlatform: String =
    project.findProperty("target-platform")?.toString()?.trim() ?: ""

fun excludedJniAbis(variantName: String): List<String> {
    val kept = when {
        targetAbi == "x86_64" -> setOf("x86_64")
        targetAbi == "arm64" -> setOf("arm64-v8a")
        targetAbi == "all" -> abisToShip
        targetPlatform == "android-x64" -> setOf("x86_64")
        variantName == "release" -> setOf("arm64-v8a")
        else -> abisToShip
    }
    return listOf("armeabi-v7a", "x86") + (abisToShip - kept)
}

val splitPerAbi: Boolean =
    project.findProperty("split-per-abi")?.toString()?.toBoolean() ?: false

androidComponents {
    onVariants { variant ->
        if (!splitPerAbi) {
            variant.packaging.jniLibs.excludes.addAll(
                excludedJniAbis(variant.name).map { "**/$it/**" }
            )
        }
        variant.packaging.jniLibs.useLegacyPackaging.set(compressNativeLibs)
        if (variant.name == "release") {
            variant.packaging.dex.useLegacyPackaging.set(compressDex)
        }

        val capitalized = variant.name.replaceFirstChar { it.uppercase() }

        if (variant.name == "release" && !hasReleaseSigning) {
            tasks.matching { it.name == "pre${capitalized}Build" }.configureEach {
                doFirst {
                    throw GradleException(
                        "Release signing is not configured: create " +
                            "android/app/android/key.properties with storeFile/storePassword/" +
                            "keyAlias/keyPassword, or set the DITING_KEYSTORE_FILE / " +
                            "DITING_KEYSTORE_PASSWORD / DITING_KEY_ALIAS / DITING_KEY_PASSWORD " +
                            "environment variables. Refusing to build a release APK signed " +
                            "with the debug key."
                    )
                }
            }
        }

        val expected = abisToShip - excludedJniAbis(variant.name).toSet()
        val requiredLibs = listOf("libditing_native.so")
        val checkNativeLibs = tasks.register("checkNativeLibs${capitalized}") {
            val libsDir = layout.projectDirectory.dir("src/main/jniLibs")
            val abis = expected
            doLast {
                val missing = abis
                    .sorted()
                    .flatMap { abi -> requiredLibs.map { "$abi/$it" } }
                    .filterNot { libsDir.file(it).asFile.exists() }
                if (missing.isNotEmpty()) {
                    throw GradleException(
                        "Missing native libraries: ${missing.joinToString(", ")}\n" +
                            "Build them with `python rust/build_android.py` (or run android/app/build_apk.bat, " +
                            "which does it for you); see docs/development/android-build-environment.md"
                    )
                }
            }
        }
        tasks.matching { it.name == "pre${capitalized}Build" }.configureEach {
            dependsOn(checkNativeLibs)
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

val apkVersionName: String = project.findProperty("ditingApkVersionName")?.toString()
    ?: run {
        val pubspec = rootProject.file("../pubspec.yaml")
        val match = Regex("^version:\\s*([^+\\s]+)", RegexOption.MULTILINE)
            .find(pubspec.readText())
        match?.groupValues?.get(1) ?: "unknown"
    }
if (!splitPerAbi) {
    listOf("debug", "release").forEach { buildType ->
        val capitalized = buildType.replaceFirstChar { it.uppercase() }
        val copyTask = tasks.register<Copy>("copy${capitalized}ApkWithVersion") {
            from(layout.buildDirectory.dir("outputs/apk/$buildType")) {
                include("app-$buildType.apk")
            }
            rename { "DITING-$buildType-v$apkVersionName.apk" }
            into(layout.buildDirectory.dir("outputs/apk/versioned/$buildType"))
        }
        tasks.configureEach {
            if (name == "assemble$capitalized") {
                finalizedBy(copyTask)
            }
        }
    }
}

flutter {
    source = "../.."
}

dependencies {
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // 「其他设置」页已迁移到 Jetpack Compose，版本由 BOM 统一锁定。
    implementation(platform("androidx.compose:compose-bom:2025.09.01"))
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    // 首页电源按钮的圆 ↔ 九边饼干形状插值（MaterialShapes/Morph）。
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    // 「其他设置」独立 Activity 的 setContent / enableEdgeToEdge。
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.9.4")
    implementation("androidx.savedstate:savedstate:1.3.3")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation(platform("androidx.compose:compose-bom:2025.09.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.3.0")
}
