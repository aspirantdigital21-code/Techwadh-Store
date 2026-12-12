plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.techwadh.store"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.techwadh.store"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("techwadhBuild").orElse("1").get().toInt()
        versionName = "0.1-build-$versionCode"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies { implementation(project(":engine-core")) }
