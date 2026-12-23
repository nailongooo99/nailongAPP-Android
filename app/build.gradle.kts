plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val signingKeys = listOf("KEYSTORE_FILE", "KEYSTORE_PASSWORD", "KEYSTORE_ALIAS", "KEYSTORE_ALIAS_PASSWORD")
val signingValues = signingKeys.associateWith { providers.environmentVariable(it).orNull }
val hasSigning = signingValues.values.any { !it.isNullOrBlank() }
if (hasSigning) require(signingValues.values.all { !it.isNullOrBlank() }) { "签名环境变量不完整" }

android {
    namespace = "com.nailong.android"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.nailong.android"
        minSdk = 35
        targetSdk = 36
        versionCode = providers.environmentVariable("NAILONG_VERSION_CODE").orNull?.toInt() ?: 1
        versionName = providers.environmentVariable("NAILONG_VERSION_NAME").orNull ?: "1.0.0"
    }
    buildFeatures { compose = true; buildConfig = true }
    if (hasSigning) {
        signingConfigs.create("production") {
            storeFile = rootProject.file(signingValues.getValue("KEYSTORE_FILE")!!).also { require(it.isFile) }
            storePassword = signingValues.getValue("KEYSTORE_PASSWORD")
            keyAlias = signingValues.getValue("KEYSTORE_ALIAS")
            keyPassword = signingValues.getValue("KEYSTORE_ALIAS_PASSWORD")
        }
    }
    buildTypes {
        release {
            optimization { enable = true }
            if (hasSigning) signingConfig = signingConfigs.getByName("production")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation(project(":coui"))
    implementation(project(":coui-icons"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
