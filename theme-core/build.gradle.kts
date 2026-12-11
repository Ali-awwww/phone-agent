// مكتبة ثيمات علي (theme-core) — نُسخت كوحدة داخل المشروع من
// ~/workspace/theme-library/theme-core (2026-12-10) حتى يبني التطبيق
// مستقلًا دون نشر المكتبة بعد. عند نشرها لاحقًا تُستبدل هذه الوحدة
// بتبعية منشورة ويُحذف المجلد. الإصدارات موائمة لكتالوج التطبيق
// (AGP/Kotlin/Compose BOM) بدل إصدارات مشروع المكتبة الأصلي.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ali.theme"
    compileSdk { version = release(36) { minorApiLevel = 1 } }

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    // أيقونات Material الموحّدة — api لأن نوعها ظاهر في واجهة المكتبة
    api("androidx.compose.material:material-icons-core")
    implementation("androidx.core:core-ktx:1.18.0")
}
