plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.techwadh.store"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    ndkVersion = "27.2.12479018"
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
    defaultConfig {
        applicationId = "com.techwadh.store"
        minSdk = 26
        targetSdk = 35
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_static" } }
        versionCode = providers.gradleProperty("techwadhBuild").orElse("1").get().toInt()
        versionName = "0.1-build-$versionCode"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
val flagshipAssets = layout.buildDirectory.dir("generated/flagship-assets")
val generateFlagshipAssets by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/assets/generate-flagship.py")
    inputs.file(script)
    outputs.dir(flagshipAssets)
    commandLine("python3", script.absolutePath, flagshipAssets.get().asFile.absolutePath)
}
android.sourceSets.getByName("main").assets.srcDir(flagshipAssets)
tasks.named("preBuild").configure { dependsOn(generateFlagshipAssets) }
dependencies {
    implementation(project(":engine-core"))
    implementation("com.google.android.filament:filament-android:1.56.0")
    implementation("com.google.android.filament:gltfio-android:1.56.0")
}
