import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// التوقيع بييجي من بره المستودع: CI بيديه متغيّرات بيئة من أسرار الـworkflow،
// ومفيش أي keystore ولا كلمة سر جوه المستودع.
val envStorePath = System.getenv("CC_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val envStorePassword = System.getenv("CC_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val envKeyAlias = System.getenv("CC_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val envKeyPassword = System.getenv("CC_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val hasEnvSigning = envStorePath != null && file(envStorePath).exists() &&
    envStorePassword != null && envKeyAlias != null && envKeyPassword != null

android {
    namespace = "com.commandcenter.nativeapp"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.commandcenter.nativeapp"
        minSdk = 26
        targetSdk = 35
        versionCode = 19
        versionName = "2.3.2"
    }
    signingConfigs {
        if (hasEnvSigning) {
            create("release") {
                storeFile = file(envStorePath!!)
                storePassword = envStorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    debugImplementation("androidx.compose.ui:ui-tooling-preview")
    testImplementation("junit:junit:4.13.2")
    // org.json الحقيقي على classpath الاختبارات، لأن نسخة android.jar بتعمل stub وترمي استثناء
    testImplementation("org.json:json:20240303")
}
