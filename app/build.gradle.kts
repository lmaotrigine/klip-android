import com.android.build.api.variant.FilterConfiguration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// rust stuff
// this is probably less than ideal, and tools like cargo-ndk can automate most
// of this, but it's another thing to install

val rustRoot = rootProject.file("rust")
val abiMap =
    mapOf(
        "arm64-v8a" to "aarch64-linux-android",
        "armeabi-v7a" to "armv7-linux-androideabi",
        "x86" to "i686-linux-android",
        "x86_64" to "x86_64-linux-android",
    )

fun buildDir(path: String): File {
    return layout.buildDirectory.dir(path).get().asFile
}

fun registerCargoTask(variant: String, abis: Set<String>) =
    tasks.register<Exec>("cargoBuild${variant.replaceFirstChar { it.uppercase() }}") {
        group = "build"
        description = "Build libklip.so for $variant: $abis and generate bindings."
        val outDir = buildDir("jniLibs/$variant")
        workingDir = rustRoot
        val args = mutableListOf("cargo", "build")
        if (variant == "release") args += "--release"
        abis.forEach { args += listOf("--target", abiMap.getValue(it)) }
        commandLine(args)
        inputs.dir(rustRoot.resolve("src"))
        inputs.files(
            rustRoot.resolve("Cargo.toml"),
            rustRoot.resolve("Cargo.lock"),
            rustRoot.resolve(".cargo/config.toml"),
        )
        inputs.property("abis", abis)
        outputs.dir(outDir)
        doLast {
            abis.forEach { abi ->
                copy {
                    from(rustRoot.resolve("target/${abiMap.getValue(abi)}/$variant/libklip.so"))
                    into("$outDir/$abi")
                }
            }
        }
    }

val debugAbis =
    providers
        .gradleProperty("libklip.debugAbis")
        .getOrElse("arm64-v8a")
        .split(",")
        .map { it.trim() }
        .toSet()

require(debugAbis.all { it in abiMap }) {
    "libklip.debugAbis=$debugAbis is invalid. must be a comma-separated list of valid Android ABIs"
}

val cargoBuildDebug = registerCargoTask("debug", debugAbis)
val cargoBuildRelease =
    registerCargoTask("release", setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))

tasks.register<Exec>("uniffiBindgen") {
    group = "build"
    description = "generate kotlin bindings for libklip.so"
    val triple = abiMap.getValue(debugAbis.first())
    // realistically, this task is only run as a dependency of compile$variantKotlin
    // so we can reliably look for that. if this was run by itself for some reason,
    // the debug build should be fine.
    val isRelease =
        gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }
    val variant = if (isRelease) "release" else "debug"
    val cargoTask = "cargoBuild${variant.replaceFirstChar { it.uppercase() }}"
    val bindgenDir = buildDir("generated/kotlin")
    workingDir = rustRoot
    commandLine(
        "cargo",
        "run",
        "--no-default-features",
        "-F",
        "cli",
        "--bin",
        "bindgen",
        "--",
        "generate",
        "--config",
        "uniffi.toml",
        "--language",
        "kotlin",
        "--no-format",
        "-o",
        bindgenDir.absolutePath,
        "target/$triple/$variant/libklip.so",
    )
    dependsOn(cargoTask)
    outputs.dir(bindgenDir)
}

tasks.configureEach {
    when (name) {
        "mergeDebugJniLibFolders" -> dependsOn(cargoBuildDebug)
        "mergeReleaseJniLibFolders" -> dependsOn(cargoBuildRelease)
    }
}

tasks
    .matching { it.name.startsWith("compile") && it.name.endsWith("Kotlin") }
    .configureEach { dependsOn("uniffiBindgen") }

android {
    namespace = "me.isis.klip"
    compileSdk = Versions.COMPILE_SDK
    compileSdkMinor = Versions.COMPILE_SDK_MINOR
    buildToolsVersion = Versions.BUILD_TOOLS

    defaultConfig {
        applicationId = "me.isis.klip"
        minSdk = Versions.MIN_SDK
        targetSdk = Versions.TARGET_SDK
        versionCode = Versions.APP_CODE
        versionName = Versions.APP_NAME

        buildConfigField("String", "COMMIT_COUNT", "\"${getCommitCount()}\"")
        buildConfigField("String", "COMMIT_SHA", "\"${getGitSha()}\"")
        buildConfigField("String", "BUILD_TIME", "\"${getBuildTime()}\"")
    }

    sourceSets {
        getByName("main").kotlin.directories += "${buildDir("generated/kotlin")}"
        getByName("debug").jniLibs.directories += "${buildDir("jniLibs/debug")}"
        getByName("release").jniLibs.directories += "${buildDir("jniLibs/release")}"
    }

    buildTypes {
        named("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-${getCommitCount()}"
        }
        named("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    splits {
        abi {
            // detect app bundle and conditionally disable split abis
            // this is needed due to a "Multiple shrunk-resources files found in directory"
            // error present since AGP 8.9.0, for more info see:
            // https://issuetracker.google.com/issues/402800800
            val isBuildingBundle =
                gradle.startParameter.taskNames.any { it.lowercase().contains("bundle") }
            isEnable = !isBuildingBundle

            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            val abi =
                output.filters
                    .firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }
                    ?.identifier ?: "universal"
            output.outputFileName.set("klip-v${output.versionName.get()}-$abi.apk")
        }
    }
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.outputs.forEach { output ->
            val abi =
                output.filters
                    .firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }
                    ?.identifier ?: "universal"
            output.outputFileName.set("klip-$abi-debug.apk")
        }
    }
}

dependencies {
    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.ui.unit)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore.core)
    implementation(libs.androidx.lifecycle.common)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.jna) { artifact { type = "aar" } }
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
