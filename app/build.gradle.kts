import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.cyclonedx)
}

// Release signing material is never in the repository. It comes from either
//   - a properties file named by -PsigningProperties=/path (or $WPRINT_SIGNING_PROPERTIES) with
//     storeFile, storePassword, keyAlias and keyPassword, or
//   - the environment: WPRINT_KEYSTORE (path), WPRINT_KEYSTORE_PASSWORD, WPRINT_KEY_ALIAS,
//     WPRINT_KEY_PASSWORD (CI decodes the keystore from a secret into a temporary file).
// Without either, release artifacts are left unsigned.
val signingProps: Map<String, String>? = run {
    val file = (providers.gradleProperty("signingProperties").orNull
        ?: System.getenv("WPRINT_SIGNING_PROPERTIES"))?.let { File(it) }
    if (file != null && file.isFile) {
        val props = Properties().apply { file.inputStream().use { load(it) } }
        props.stringPropertyNames().associateWith { props.getProperty(it) }
    } else if (System.getenv("WPRINT_KEYSTORE") != null) {
        mapOf(
            "storeFile" to System.getenv("WPRINT_KEYSTORE"),
            "storePassword" to (System.getenv("WPRINT_KEYSTORE_PASSWORD") ?: ""),
            "keyAlias" to (System.getenv("WPRINT_KEY_ALIAS") ?: ""),
            "keyPassword" to (System.getenv("WPRINT_KEY_PASSWORD") ?: ""),
        )
    } else {
        null
    }
}

android {
    namespace = "com.android.bips"
    compileSdk = 37
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.lavabs.ippeverywhere"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += (providers.gradleProperty("wprintAbis").orNull ?: "arm64-v8a").split(",")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_static",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                )
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/jni/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    signingConfigs {
        if (signingProps != null) {
            create("release") {
                storeFile = file(signingProps.getValue("storeFile"))
                storePassword = signingProps.getValue("storePassword")
                keyAlias = signingProps.getValue("keyAlias")
                keyPassword = signingProps.getValue("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            signingProps?.let { signingConfig = signingConfigs.getByName("release") }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        // The imported upstream translations lag behind new strings; English is the fallback.
        disable += "MissingTranslation"
    }

    buildFeatures {
        aidl = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric's native graphics runtime is order-sensitive across test classes
        // (MarkerAdapterTest's PathInterpolator inflation fails after some other classes ran in the
        // same JVM), so each class gets a fresh JVM.
        unitTests.all { it.setForkEvery(1) }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.truth)
    testImplementation(libs.mockito.kotlin)
}

tasks.cyclonedxDirectBom {
    includeConfigs = listOf("releaseRuntimeClasspath")
    projectType = org.cyclonedx.model.Component.Type.APPLICATION
    schemaVersion = org.cyclonedx.Version.VERSION_16
    jsonOutput = layout.buildDirectory.file("reports/sbom/gradle-bom.json")
    xmlOutput.unsetConvention()
}
