import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val ciKeystoreBase64 = providers.environmentVariable("ANDROID_KEYSTORE_BASE64").orNull
val ciKeystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val ciSigningConfigured = !ciKeystoreBase64.isNullOrBlank() && !ciKeystorePassword.isNullOrBlank()
val ciKeystoreFile = layout.buildDirectory.file("ci-signing/NoNameBelowBot-release.jks").get().asFile
if (ciSigningConfigured) {
    ciKeystoreFile.parentFile.mkdirs()
    ciKeystoreFile.writeBytes(Base64.getDecoder().decode(requireNotNull(ciKeystoreBase64)))
}

val githubRunNumber = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toLongOrNull() ?: 1L
val githubRunAttempt = providers.environmentVariable("GITHUB_RUN_ATTEMPT").orNull?.toLongOrNull() ?: 1L
val generatedVersionCode = (githubRunNumber * 100L + githubRunAttempt).coerceAtMost(2_100_000_000L).toInt()

android {
    namespace = "com.nonamebelow.bot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nonamebelow.bot"
        minSdk = 26
        targetSdk = 35
        versionCode = generatedVersionCode
        versionName = "0.1.0-build$generatedVersionCode"
    }

    signingConfigs {
        if (ciSigningConfigured) {
            create("ci") {
                storeFile = ciKeystoreFile
                storePassword = requireNotNull(ciKeystorePassword)
                keyAlias = "nonamebelow"
                keyPassword = requireNotNull(ciKeystorePassword)
            }
        }
    }

    buildTypes {
        debug {
            if (ciSigningConfigured) {
                signingConfig = signingConfigs.getByName("ci")
            }
        }
        release {
            isMinifyEnabled = false
            if (ciSigningConfigured) {
                signingConfig = signingConfigs.getByName("ci")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}
