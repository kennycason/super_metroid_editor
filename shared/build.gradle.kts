plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization") version "1.9.0"
}

// ─── Native libspc build ────────────────────────────────────────────────
// Compiles blargg's snes_spc (tools/snes_spc submodule) into a shared
// library and places it in the JNA resource path for the current platform.
//
// macOS: builds a universal (fat) binary covering arm64 + x86_64 so that
// the packaged .app works on both Apple Silicon and Intel Macs.  The same
// fat dylib is written to both darwin-aarch64/ and darwin-x86-64/ because
// JNA selects the resource directory based on the JVM's reported arch.

fun detectJnaPlatformDir(): String {
    val osName = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    val os = when {
        osName.contains("mac") || osName.contains("darwin") -> "darwin"
        osName.contains("win") -> "win32"
        osName.contains("linux") -> "linux"
        else -> error("Unsupported OS: $osName")
    }
    val cpu = when {
        arch == "aarch64" || arch == "arm64" -> "aarch64"
        arch == "amd64" || arch == "x86_64" -> "x86-64"
        else -> error("Unsupported arch: $arch")
    }
    return "$os-$cpu"
}

fun detectLibName(): String {
    val osName = System.getProperty("os.name").lowercase()
    return when {
        osName.contains("mac") || osName.contains("darwin") -> "libspc.dylib"
        osName.contains("win") -> "spc.dll"
        else -> "libspc.so"
    }
}

val spcSourceDir = rootProject.file("tools/snes_spc")
val jnaPlatform = detectJnaPlatformDir()
val libName = detectLibName()
val nativeOutputDir = file("src/jvmMain/resources/$jnaPlatform")
val spcMakefile = spcSourceDir.resolve("Makefile")
val spcSourceFilesDir = spcSourceDir.resolve("snes_spc")
val spcHostOs = System.getProperty("os.name").lowercase()
val spcHostIsMac = spcHostOs.contains("mac") || spcHostOs.contains("darwin")
val macSpcSdk = if (spcHostIsMac) providers.exec {
    commandLine("/usr/bin/xcrun", "--sdk", "macosx", "--show-sdk-path")
}.standardOutput.asText.map { it.trim() } else null
val macSpcToolchainIdentity = if (spcHostIsMac) providers.exec {
    commandLine("/usr/bin/xcrun", "--sdk", "macosx", "clang++", "--version")
}.standardOutput.asText.map { it.trim() } else null

val buildNativeSpc = tasks.register("buildNativeSpc") {
    description = "Compile libspc shared library for the current platform"
    group = "build"

    if (spcMakefile.exists() && spcSourceFilesDir.exists()) {
        inputs.files(fileTree(spcSourceFilesDir) { include("**/*.cpp", "**/*.h") })
        inputs.file(spcMakefile)
    }
    // On macOS we output to both arch dirs (fat binary)
    if (spcHostIsMac) {
        inputs.property("macSpcSdk", macSpcSdk!!)
        inputs.property("macSpcToolchainIdentity", macSpcToolchainIdentity!!)
        outputs.file(file("src/jvmMain/resources/darwin-aarch64/$libName"))
        outputs.file(file("src/jvmMain/resources/darwin-x86-64/$libName"))
    } else {
        outputs.file(nativeOutputDir.resolve(libName))
    }

    doLast {
        check(spcMakefile.isFile && spcSourceFilesDir.isDirectory) {
            "Native SPC sources are missing. Run git submodule update --init tools/snes_spc before building."
        }

        val osName = spcHostOs
        val isMac = osName.contains("mac") || osName.contains("darwin")
        val dynlibExt = when {
            isMac -> ".dylib"
            osName.contains("win") -> ".dll"
            else -> ".so"
        }

        exec {
            workingDir = spcSourceDir
            commandLine("make", "clean")
            isIgnoreExitValue = true
        }

        exec {
            workingDir = spcSourceDir
            val args = mutableListOf("make", "DYNLIB_EXT=$dynlibExt")
            if (isMac) {
                // Keep the compiler and SDK paired. A newer Command Line Tools
                // SDK can contain linker metadata an older selected Xcode cannot
                // parse, even when /usr/bin/c++ resolves to that Xcode compiler.
                val sdk = macSpcSdk!!.get()
                check(file(sdk).isDirectory) { "xcrun returned a missing macOS SDK: $sdk" }
                environment("SDKROOT", sdk)
                // Make expands CXX into both compile and link recipes. xcrun
                // avoids embedding an Xcode path (which may contain spaces).
                args.add("CXX=/usr/bin/xcrun --sdk macosx clang++ -arch arm64 -arch x86_64")
            }
            if (osName.contains("win")) {
                args.add("DYNLIB_PREFIX=")
                // The installed application must work without MSYS2/MinGW on PATH.
                args.add("CXX=g++ -static -static-libgcc -static-libstdc++")
            }
            commandLine(args)
        }

        val builtLib = spcSourceDir.resolve("${if (osName.contains("win")) "" else "lib"}spc$dynlibExt")

        if (isMac) {
            // Copy the fat binary into both JNA platform resource dirs so
            // JNA finds it regardless of whether the JVM reports aarch64 or x86-64.
            val arm64Dir = file("src/jvmMain/resources/darwin-aarch64")
            val x64Dir   = file("src/jvmMain/resources/darwin-x86-64")
            arm64Dir.mkdirs()
            x64Dir.mkdirs()
            builtLib.copyTo(arm64Dir.resolve(libName), overwrite = true)
            builtLib.copyTo(x64Dir.resolve(libName), overwrite = true)
            logger.lifecycle("Built universal $libName -> darwin-aarch64/ and darwin-x86-64/")
        } else {
            nativeOutputDir.mkdirs()
            builtLib.copyTo(nativeOutputDir.resolve(libName), overwrite = true)
            logger.lifecycle("Built $libName -> $nativeOutputDir/$libName")
        }
    }
}

kotlin {
    jvm {
        testRuns["test"].executionTask.configure {
            // Source/ROM parity has its own fixture-generating parityTest task.
            // Running those 25 heavyweight tests again in the ordinary suite can
            // exhaust the test worker while building the all-species render atlas.
            useJUnitPlatform { excludeTags("parity", "community-samus", "asset-export") }
            systemProperty("smedit.expandedRomFixture", System.getProperty("smedit.expandedRomFixture", ""))
            systemProperty("smedit.expandedRomRenderOut", System.getProperty("smedit.expandedRomRenderOut", ""))
        }
    }
    
    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.2")
            }
        }
        
        val jvmMain by getting {
            dependencies {
                implementation("io.github.oshai:kotlin-logging-jvm:5.1.0")
                implementation("org.slf4j:slf4j-simple:2.0.9")
                implementation("net.java.dev.jna:jna:5.14.0")
            }
        }
        
        val jvmTest by getting {
            kotlin.srcDir(rootProject.file("parity/test-support/src/main/kotlin"))
            dependencies {
                implementation(kotlin("test"))
                implementation("org.junit.jupiter:junit-jupiter:5.10.0")
            }
        }
    }
}

tasks.named("jvmProcessResources") {
    dependsOn(buildNativeSpc)
}

val regularJvmTest = tasks.named<org.gradle.api.tasks.testing.Test>("jvmTest")

tasks.register<org.gradle.api.tasks.testing.Test>("memoryGameExport") {
    group = "verification"
    description = "Run the opt-in local asset export suite"
    dependsOn(tasks.named("jvmTestClasses"))
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("asset-export") }
}

tasks.register<org.gradle.api.tasks.testing.Test>("spcRuntimeSmokeTest") {
    group = "verification"
    description = "Verify the packaged native SPC runtime without private ROM fixtures"
    dependsOn(tasks.named("jvmTestClasses"))
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform()
    filter { includeTestsMatching("com.supermetroid.editor.rom.NativeSpcRuntimeTest") }
    outputs.upToDateWhen { false }
}

tasks.register<org.gradle.api.tasks.testing.Test>("spriteCoverageTest") {
    group = "verification"
    description = "Audit visible previews for every source enemy header"
    dependsOn(tasks.named("jvmTestClasses"), rootProject.tasks.named("parityEnemyHeaders"))
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("parity") }
    filter { includeTestsMatching("com.supermetroid.editor.rom.EnemySpeciesStatusSourceParityTest") }
    systemProperty("smedit.requireParityFixtures", "true")
    outputs.upToDateWhen { false }
}

tasks.register<org.gradle.api.tasks.testing.Test>("parityTest") {
    group = "verification"
    description = "Run strict source/ROM parity-tagged tests"
    dependsOn(
        tasks.named("jvmTestClasses"),
        rootProject.tasks.named("parityTileFormats"),
        rootProject.tasks.named("parityAnimatedTiles"),
        rootProject.tasks.named("parityItemPlmGraphics"),
        rootProject.tasks.named("parityEnemyHeaders"),
        rootProject.tasks.named("parityEnemyOam"),
        rootProject.tasks.named("parityEnemyInstructions"),
        rootProject.tasks.named("parityEnemyVerticalSlices"),
        rootProject.tasks.named("parityKraid"),
        rootProject.tasks.named("parityPhantoon"),
        rootProject.tasks.named("parityDraygon"),
        rootProject.tasks.named("parityMotherBrain"),
        rootProject.tasks.named("parityRidley"),
        rootProject.tasks.named("parityCrocomire"),
        rootProject.tasks.named("paritySporeSpawn"),
        rootProject.tasks.named("parityBotwoon"),
        rootProject.tasks.named("parityTorizo"),
        rootProject.tasks.named("parityMetroid"),
        rootProject.tasks.named("parityOrdinaryEnemyAnimations"),
        rootProject.tasks.named("paritySamus"),
        rootProject.tasks.named("parityRooms"),
        rootProject.tasks.named("parityScrollRuntime"),
        rootProject.tasks.named("parityBackgrounds"),
        rootProject.tasks.named("parityMinimap"),
        rootProject.tasks.named("parityLoadStations"),
    )
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("parity") }
    systemProperty("smedit.requireParityFixtures", "true")
    outputs.upToDateWhen { false }
}

tasks.register<org.gradle.api.tasks.testing.Test>("communitySamusTest") {
    group = "verification"
    description = "Validate the Kotlin decoder against pinned MapRandoSprites PNGs"
    dependsOn(
        tasks.named("jvmTestClasses"),
        rootProject.tasks.named("communitySamusFixtures"),
    )
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("community-samus") }
    systemProperty(
        "smedit.communitySamusDir",
        rootProject.file("parity/work/community/MapRandoSprites/samus_sprites").absolutePath,
    )
    outputs.upToDateWhen { false }
}
