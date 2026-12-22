plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

/** Settings from gradle.properties. None are secret, since every copy of the app has them. */
fun setting(name: String) = providers.gradleProperty("stockroom.$name").get()

android {
    namespace = "com.reillyfarrell.stockroom"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.reillyfarrell.stockroom"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0"

        buildConfigField("String", "API_URL", "\"${setting("apiUrl")}\"")
        buildConfigField("String", "AUTH0_DOMAIN", "\"${setting("auth0Domain")}\"")
        buildConfigField("String", "AUTH0_CLIENT_ID", "\"${setting("auth0ClientId")}\"")
        buildConfigField("String", "AUTH_AUDIENCE", "\"${setting("authAudience")}\"")
        // The address the browser returns to after sign-in.
        manifestPlaceholders["auth0Scheme"] = "stockroom"
        manifestPlaceholders["auth0Domain"] = setting("auth0Domain").ifEmpty { "not-set.invalid" }

        // Phones and emulators from about the last ten years. Each kind of processor
        // adds around 30 MB of recognition code.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        // For createDebugUnitTestCoverageReport.
        debug { enableUnitTestCoverage = true }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // The sync tests only run when this is set, so changing it must run them again.
        unitTests.all {
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
            // Robolectric loads classes in a way that coverage otherwise ignores.
            it.extensions.configure<JacocoTaskExtension> {
                isIncludeNoLocationClasses = true
                excludes = listOf("jdk.internal.*")
            }
            it.inputs.property("testApi", providers.environmentVariable("STOCKROOM_TEST_API").orElse(""))
        }
    }
}

// Saved so that upgrades from older versions of the database can be tested.
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.core)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.okhttp.coroutines)

    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.mlkit.image.labeling.custom)
    implementation(libs.mlkit.text.recognition)

    implementation(libs.auth0)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
