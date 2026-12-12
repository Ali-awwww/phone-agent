import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.util.Properties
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

    // 1.0.96 (حجم الإصدار/جاهزية المتجر): تقسيم ABI يمنع بناء
    // AAB ‏(bundleRelease يفشل بـ Multiple shrunk-resources)
    // وPlay يحتاج AAB واحدًا يقسّمه بنفسه، ومرشح ndk.abiFilters
    // يتعارض مع تقسيم ABI إن اجتمعا. فعند طلب مهمة bundle:
    // لا تقسيم + مرشح arm فقط؛ ولنسخ APK المباشرة: تقسيم بلا مرشح.
    val buildingBundle = gradle.startParameter.taskNames
        .any { it.contains("bundle", ignoreCase = true) }

    defaultConfig {
        applicationId = "com.aistudio.phoneagent.wakeel"
        minSdk = 24
        targetSdk = 36
        versionCode = 120
        versionName = "1.1.19"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Size: the app ships Arabic + English only; strip every other
        // locale's resources pulled in by libraries.
        resConfigs("ar", "en")

        // التوزيع arm64/armeabi-v7a فقط أصلًا (تقسيم ABI أدناه)،
        // لكن AAB بلا مرشح كان يحمل مكتبات x86/x86_64 أيضًا.
        if (buildingBundle) {
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }

    // 1.0.99 (خطة القمة ٢): نكهتا توزيع — github افتراضية
    // بكامل القدرات كما هي، وplay أضيق أذونات لمتجر Play
    // (بيان src/play يزيل MANAGE_EXTERNAL_STORAGE و
    // QUERY_ALL_PACKAGES؛ البدائل والإفصاح في
    // distribution/DistributionFlavor.kt). لا نشر هنا.
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("boolean", "IS_PLAY_FLAVOR", "false")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_PLAY_FLAVOR", "true")
        }
    }

    androidResources {
        // Hadith assets are real gzip stored as *.json.gz.bin; store
        // them uncompressed in the APK (no second deflate over gzip).
        // SahihHadithStore gunzips by magic bytes.
        noCompress("bin")
    }

    // v1.0.32 (APK size): ABI split — a phone uses only ONE ABI, so ship
    // one APK per ABI instead of all four copies of the native libs
    // (Vosk + ONNX Runtime) in a single 130 MB APK. arm64 APK ≈ 47 MB.
    // Official docs: developer.android.com/build/configure-apk-splits.
    // NO versionCodeOverride: by default every split APK carries the SAME
    // version info as this file (versionCode 38 / versionName 1.0.37);
    // the override exists only because Google Play forbids same-versionCode
    // APKs — we distribute via GitHub releases, not Play.
    splits {
        abi {
            isEnable = !buildingBundle
            reset()
            include("arm64-v8a", "armeabi-v7a")
            // No universal APK: per-ABI splits only (a universal copy
            // duplicates every native lib for no install benefit).
            isUniversalApk = false
        }
    }

    // Do not remove or modify these signingConfigs. They are necessary for building, installing,
    // and updating Android apps in AI Studio.
    signingConfigs {
        // توقيع اختبار محلي بمفتاح علي الثابت (نفس شهادة تطبيق
        // الثيمات المتحكّم — شرط وصول أمر الثيم): يُفعَّل فقط عند
        // ضبط ALI_STABLE_KEYSTORE_PROPS على ملف خصائص خارج المشروع،
        // ولا يُحفظ أي سر أو مسار جهاز داخل المستودع.
        val stablePropsPath = System.getenv("ALI_STABLE_KEYSTORE_PROPS")
        if (!stablePropsPath.isNullOrBlank()) {
            val propsFile = file(stablePropsPath)
            val props = Properties().apply {
                propsFile.inputStream().use { load(it) }
            }
            create("aliStable") {
                val storePath = props.getProperty("storeFile")
                val direct = File(storePath)
                storeFile = when {
                    direct.isAbsolute -> direct
                    File(propsFile.parentFile, storePath).exists() ->
                        File(propsFile.parentFile, storePath)
                    else -> File(propsFile.parentFile.parentFile, storePath)
                }
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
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
            // 1.0.96 (خطة القمة ٥، حجم الإصدار): ضغط PNG في
            // release كان معطّلًا بلا سبب موثق؛ تفعيله آمن
            // (aapt يضغط أيقونات الإطلاق فقط) ويُقاس قبل/بعد
            // في store/SIZE.md.
            isCrunchPngs = true
            // Slice 5 (company-level polish): production builds are
            // minified + resource-shrunk. Debug/test builds stay
            // unminified for fast iteration; R8 is validated by
            // assembling release locally before any publish.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
            // AI Studio.
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
            // AI Studio.
            // استثناء محلي واحد: عند ضبط ALI_STABLE_KEYSTORE_PROPS تُوقَّع
            // نسخة الاختبار بمفتاح علي الثابت حتى يصلها أمر الثيم من
            // المتحكّم (صلاحية بمستوى التوقيع) وتُثبَّت فوق نسخ الاختبار.
            signingConfig = signingConfigs.findByName("aliStable")
                ?: signingConfigs.getByName("debugConfig")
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

    lint {
        // 1.0.96: التوزيع arm64/armeabi-v7a معلن قصدًا (تقسيم
        // ABI ومرشح AAB)؛ تحذير ChromeOS x86_64 معروف ومقبول
        // حتى قرار علي بدعم x86 — انظر store/SIZE.md.
        disable += "ChromeOsAbiSupport"
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }

    packaging {
        resources {
            // 1.0.96 (حجم الإصدار): ملف مجسّات تصحيح
            // الكوروتينات لا يلزم في الإنتاج (يُستخدم فقط مع
            // وضع تصحيح الكوروتينات) — استبعاده موثق في
            // store/SIZE.md. ملفات التراخيص تبقى كما هي.
            excludes += "DebugProbesKt.bin"
        }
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
// NOTE on the lambda shape (corrected in fix round 6, see
// SPEC-1.0.31-FIX6.md §2 and BUILD-1.0.31-FIX6.md): the lambdas below
// MUST be receiver lambdas (configureEach { testLogging { ... } }),
// NOT explicit-parameter lambdas ({ testTask -> ... }). The reason:
// org.gradle.api.Action carries @HasImplicitReceiver, and Gradle's
// kotlin-dsl plugin configures Kotlin's sam-with-receiver compiler
// plugin with that annotation, so a lambda where Action<Test> is
// expected must be Test.() -> Unit. An explicit parameter is a
// Function2 and does not conform — CI run #55 failed with exactly 11
// script compilation errors on the explicit form. WARNING: plain
// kotlinc WITHOUT the sam-with-receiver plugin gives the OPPOSITE
// answer (explicit passes, receiver fails) — never verify this block
// with plain kotlinc. The corrected harness
// (harness/verify-build-script.sh) compiles it with kotlinc 2.4.21 +
// its own sam-with-receiver plugin jar and the
// org.gradle.api.HasImplicitReceiver annotation argument.
tasks.withType<Test>().configureEach {
    testLogging {
        events("started", "passed", "failed", "skipped", "standard_out", "standard_error")
        exceptionFormat = TestExceptionFormat.FULL
        showExceptions = true
        showCauses = true
        showStackTraces = true
        showStandardStreams = true
    }
    systemProperty("robolectric.logging.enabled", "true")
    // Offline/local runs: Robolectric normally downloads android-all at
    // test runtime. When the Gradle JVM is given -Drobolectric.offline=true
    // and -Drobolectric.dependency.dir=<dir with pre-fetched jars>, forward
    // them to the test JVM. The network/encoding properties are forwarded
    // for the same reason: on machines where the daemon needs
    // -Djava.net.preferIPv4Stack=true (or UTF-8 file encoding for Arabic
    // test names), the test worker JVM needs them too or it cannot talk
    // back to the daemon. Absent (CI), behaviour is unchanged.
    listOf(
        "robolectric.offline",
        "robolectric.dependency.dir",
        "java.net.preferIPv4Stack",
        // 1.0.99: على آلة /tmp فيها tmpfs صغير (512MB) امتلأ
        // أثناء الاختبارات فسقطت 221 بلا علاقة بالكود؛ تمرير
        // java.io.tmpdir يتيح توجيه ملفات الاختبار المؤقتة
        // لقرص واسع عند الحاجة، وغيابه = سلوك افتراضي.
        "java.io.tmpdir",
        "file.encoding",
        "sun.jnu.encoding",
        // تصوير الشاشات (PhoneAgentScreenshotsTest): يعمل فقط عند
        // -Dscreenshots=true، ويُتخطى في التشغيل العادي وCI.
        "screenshots",
        "screenshots.dir"
    ).forEach { key ->
        System.getProperty(key)?.let { systemProperty(key, it) }
    }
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
    // مكتبة ثيمات علي: 26 ثيمًا شاشة كاملة + قياسات ثابتة + مستقبِل
    // أمر الثيم من تطبيق الثيمات المتحكّم (يُدمج من بيان المكتبة).
    implementation(project(":theme-core"))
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
    // 1.0.96 (حجم الإصدار): المعاينة الوحيدة انتقلت إلى
    // src/debug فلا تُشحن مكتبة المعاينة في release.
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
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
    // Debug provider only: installed from src/debug (AppCheckVariant.kt),
    // never shipped in release.
    debugImplementation(libs.firebase.appcheck.debug)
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

