import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.secrets)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example"
    compileSdk { version = release(36) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.aistudio.phoneagent.wakeel"
        minSdk = 24
        targetSdk = 36
        versionCode = 32
        versionName = "1.0.31"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Do not remove or modify these signingConfigs. They are necessary for building, installing,
    // and updating Android apps in AI Studio.
    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
            storeFile = file(keystorePath)
            storePassword = System.getenv("STORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
            keyPassword = System.getenv("KEY_PASSWORD")
        }
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isCrunchPngs = false
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
            // AI Studio.
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
            // AI Studio.
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions { unitTests { isIncludeAndroidResources = true } }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }
}

// v1.0.31 fix round 5 (CI runs #52-#54: testDebugUnitTest hung to the
// 60-min job timeout with zero per-class output). Gradle's default test
// logging prints nothing while classes run, so the log could not tell a
// hang BEFORE any test class runs (Robolectric android-all download /
// sandbox init) from a hang INSIDE a test class. Log every test start /
// finish, with full failure detail, and surface the test workers'
// standard streams. Robolectric's download log ("Transferring ...",
// "Found ... in local maven repository") is gated on
// robolectric.logging.enabled (org.robolectric.util.Logger.info) and
// goes to the worker's stdout, which the standard_out event surfaces
// in the CI log.
// NOTE on the lambda shape: the lambdas below name their parameter
// explicitly (testTask ->, logging ->) instead of the bare receiver
// style (configureEach { testLogging { ... } }). The receiver style
// relies on Gradle's Kotlin DSL script compiler accepting a receiver
// lambda for Java's Action<T>; plain kotlinc 2.4.21 does NOT resolve
// it (verified: "unresolved reference 'testLogging'"), so this file
// uses the explicit-parameter form, which kotlinc proves against the
// real Gradle 9.3.1 API jars — see BUILD-1.0.31-FIX5.md §5.
tasks.withType<Test>().configureEach { testTask ->
    testTask.testLogging { logging ->
        logging.events("started", "passed", "failed", "skipped", "standard_out", "standard_error")
        logging.exceptionFormat = TestExceptionFormat.FULL
        logging.showExceptions = true
        logging.showCauses = true
        logging.showStackTraces = true
        logging.showStandardStreams = true
    }
    testTask.systemProperty("robolectric.logging.enabled", "true")
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
    propertiesFileName = ".env"
    defaultPropertiesFileName = ".env.example"
    ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(platform(libs.firebase.bom))
    // implementation(libs.accompanist.permissions)
    implementation(libs.androidx.activity.compose)
    // implementation(libs.androidx.camera.camera2)
    // implementation(libs.androidx.camera.core)
    // implementation(libs.androidx.camera.lifecycle)
    // implementation(libs.androidx.camera.view)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)
    // v1.0.22 (الوكيل الليلي): العمل الدوري N2+N3 عبر WorkManager.
    implementation(libs.androidx.work.runtime.ktx)
    // implementation(libs.coil.compose)
    // implementation(libs.converter.moshi)
    implementation(libs.firebase.ai)
    // v1.0.30 fix round (CI run #48): FunctionCallPart.args is
    // Map<String, JsonElement>; firebase-ai 18.1.0 declares
    // kotlinx-serialization-json 1.8.1 scope=runtime in its POM
    // (non-transitive for compile), so it is declared directly here.
    // No @Serializable types are used — the serialization Gradle plugin
    // is NOT needed, only this runtime library for the JsonElement type.
    implementation(libs.kotlinx.serialization.json)
    // Uncomment to use Firestore:
    // implementation(libs.firebase.firestore)
    // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
    // Sign-In via Credential Manager:
    // implementation(libs.firebase.auth)
    // implementation(libs.androidx.credentials)
    // implementation(libs.androidx.credentials.play.services)
    // implementation(libs.googleid)
    implementation(libs.firebase.appcheck.playintegrity)
    implementation(libs.firebase.appcheck.debug)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    // v1.0.29 (33): wake word — openWakeWord detection (ONNX Runtime)
    // + Vosk post-wake transcription. Models are NOT bundled (see
    // WakeWordDetector / VoskTranscriber): the trained «يا وكيل» model
    // needs Ali's voice samples; the Vosk Arabic model downloads once
    // on demand with a size + SHA-256 check.
    implementation(libs.onnxruntime.android)
    implementation(libs.vosk.android)
    // implementation(libs.logging.interceptor)
    // implementation(libs.moshi.kotlin)
    // implementation(libs.okhttp)
    // implementation(libs.play.services.location)
    // implementation(libs.retrofit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    // v1.0.31 fix round 3 (CI run #52, F1): org.json ships inside
    // android.jar as stubs that throw RuntimeException in plain-JUnit
    // local unit tests (Builder1031Test P0-6 AppReport JSON round trip).
    // The real library shadows the stub on the unit-test classpath;
    // it is test-scoped only — production keeps using the framework
    // org.json on-device. See gradle/libs.versions.toml (orgJson).
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // v1.0.22 (الوكيل الليلي): ترقية قاعدة البيانات v6→v7 تحتاج معالجة
    // Room لملفات الاختبار أيضاً (قاعدة v6 الاختبارية في NightMigrationTest).
    "ksp"(libs.androidx.room.compiler)
    kspTest(libs.androidx.room.compiler)
    // "ksp"(libs.moshi.kotlin.codegen)
}

