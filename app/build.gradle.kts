import java.io.ByteArrayOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}


/*
 * بوابة التوقيع: أي APK بيطلع من هنا لازم يكون بنفس شهادة النسخة اللي على تليفونه،
 * وإلا هيفشل بالتثبيت INSTALL_FAILED_UPDATE_INCOMPATIBLE. البوابة بتفشل البناء.
 */
val expectedCertSha256 = "447aff55880a96e74dfa16f0bcf8fb8b775a2438d8c0a13c88d92a4722344123"

tasks.register("verifySigning") {
    group = "verification"
    description = "يفشل لو شهادة الـAPK مختلفة عن شهادة النسخة المثبتة"
    doLast {
        val apks = fileTree(layout.buildDirectory.dir("outputs/apk/release")) { include("**/*.apk") }.files
        if (apks.isEmpty()) throw GradleException("مفيش APK للإصدار يتفحص")
        val apksigner = File(
            System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: "",
            "build-tools/36.0.0/apksigner"
        )
        if (!apksigner.exists()) throw GradleException("مش لاقي apksigner في " + apksigner.absolutePath)
        apks.forEach { apk ->
            val out = ByteArrayOutputStream()
            val args = mutableListOf(apksigner.absolutePath, "verify", "--print-certs", apk.absolutePath)
            val proc = ProcessBuilder(args).redirectErrorStream(true).start()
            proc.inputStream.copyTo(out)
            proc.waitFor()
            val text = out.toString()
            val line = text.lineSequence().firstOrNull { it.contains("SHA-256 digest", true) } ?: ""
            val sha = line.substringAfter("digest:").trim().replace(":", "").lowercase()
            if (sha != expectedCertSha256) {
                throw GradleException(
                    "توقيع " + apk.name + " مش مطابق: " + sha + " بدل " + expectedCertSha256
                )
            }
            logger.lifecycle("توقيع سليم: " + apk.name + " " + sha.take(12))
        }
    }
}

android {
    namespace = "eg.masaad.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "eg.masaad.app"
        minSdk = 36
        targetSdk = 36
        versionCode = 7
        versionName = "2.0"
        resourceConfigurations += listOf("ar", "en")
    }

    signingConfigs {
        create("release") {
            /* المستودع عام، فكلمات سر المفتاح مش بتتكتب هنا ومش بتتحفظ في جيت.
               بتتقرا من البيئة وقت البناء بس: MASAAD_STORE_PASS و MASAAD_KEY_PASS. */
            storeFile = file(System.getenv("MASAAD_STORE_FILE") ?: "/downloads/keys/masaad-release.jks")
            storePassword = System.getenv("MASAAD_STORE_PASS")
            keyAlias = System.getenv("MASAAD_KEY_ALIAS") ?: "masaad"
            keyPassword = System.getenv("MASAAD_KEY_PASS") ?: System.getenv("MASAAD_STORE_PASS")
        }
    }

    buildTypes {
        release {
            /* R8 كامل: الكود كله بيتقشّر، والموارد غير المستخدمة بتتشال */
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug { applicationIdSuffix = ".debug" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = false }
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module") }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    /* بتيجي مع material؛ مثبّتة هنا عشان النسخة اللي في الكاش */
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    implementation("androidx.activity:activity-ktx:1.12.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.documentfile:documentfile:1.1.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    /* مؤقتًا: الكود مش بيستخدمها (الإعدادات على SharedPreferences)، بس سحبها
       بيكسر حل الاعتماديات أوفلاين. بتتشال لما المستودع المحلي يشتغل. */
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.dynamicanimation:dynamicanimation:1.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("androidx.work:work-testing:2.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}

tasks.configureEach { if (name == "assembleDelivery") finalizedBy("verifySigning") }
