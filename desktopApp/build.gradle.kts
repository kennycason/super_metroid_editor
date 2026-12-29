import java.security.MessageDigest
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask

plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization") version "1.9.0"
    id("org.jetbrains.compose")
}

val asarVersion = "1.81"
val asarTag = "v1.81"
val asarCommit = "a8538ca8582cdc81de6941223b358aa851e3b7b1"
val asarRepositoryUrl = "https://github.com/RPGHacker/asar.git"
val hostOs = System.getProperty("os.name").lowercase()
val hostArch = System.getProperty("os.arch").lowercase()
val hostIsWindows = hostOs.contains("win")
val hostIsArm64 = hostArch == "aarch64" || hostArch == "arm64"
val javaFxVersion = "21.0.13.1"
val javaFxPlatform = when {
    hostOs.contains("mac") -> if (hostIsArm64) "mac-aarch64" else "mac"
    hostIsWindows -> "win"
    hostIsArm64 -> "linux-aarch64"
    else -> "linux"
}
val javaFxModules by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies {
    for (module in listOf("base", "graphics", "controls", "media", "swing", "web")) {
        javaFxModules("org.openjfx:javafx-$module:$javaFxVersion:$javaFxPlatform")
    }
}
val bankLogJvmModules = "--add-modules=javafx.swing,javafx.web"
val appResourcePlatformDir = when {
    hostOs.contains("mac") && hostIsArm64 -> "macos-arm64"
    hostOs.contains("mac") -> "macos-x64"
    hostIsWindows && hostIsArm64 -> "windows-arm64"
    hostIsWindows -> "windows-x64"
    hostIsArm64 -> "linux-arm64"
    else -> "linux-x64"
}
val asarExecutableName = "asar-standalone" + if (hostIsWindows) ".exe" else ""
val asarToolchainRoot = layout.buildDirectory.dir("toolchains/asar-$asarVersion")
val asarSourceDirectory = asarToolchainRoot.map { it.dir("source") }
val asarBuildDirectory = asarToolchainRoot.map { it.dir("build") }
val asarRuntimeOutputDirectory = asarToolchainRoot.map { it.dir("runtime") }
val asarBuiltExecutable = asarRuntimeOutputDirectory.map { it.file(asarExecutableName) }
val platformAppResourcesDirectory = layout.buildDirectory.dir("appResources/$appResourcePlatformDir")
val packagedAsarDirectory = platformAppResourcesDirectory.map { it.dir("tools/asar/$asarVersion") }
val generatedAsmTemplatesDirectory = layout.buildDirectory.dir("generated/asm-module-templates")

val macAsarClang = if (hostOs.contains("mac")) providers.exec {
    commandLine("/usr/bin/xcrun", "--sdk", "macosx", "--find", "clang")
}.standardOutput.asText.map { it.trim() } else null
val macAsarClangxx = if (hostOs.contains("mac")) providers.exec {
    commandLine("/usr/bin/xcrun", "--sdk", "macosx", "--find", "clang++")
}.standardOutput.asText.map { it.trim() } else null
val macAsarSdk = if (hostOs.contains("mac")) providers.exec {
    commandLine("/usr/bin/xcrun", "--sdk", "macosx", "--show-sdk-path")
}.standardOutput.asText.map { it.trim() } else null
val macAsarToolchainIdentity = if (hostOs.contains("mac")) providers.exec {
    commandLine("/usr/bin/xcrun", "--sdk", "macosx", "clang", "--version")
}.standardOutput.asText.map { it.trim() } else null

val prepareAsmModuleTemplates by tasks.registering(Sync::class) {
    group = "build"
    description = "Bundle the readable ASM examples used by new project workspaces"
    from(rootProject.file("examples/asm")) {
        include("*.asm")
        into("asm-templates")
    }
    into(generatedAsmTemplatesDirectory)
}

val macGestureJvmArgs = listOf(
    "--add-exports", "java.desktop/com.apple.eawt.event=ALL-UNNAMED",
    "--add-opens", "java.desktop/com.apple.eawt.event=ALL-UNNAMED",
)

val appLoggingJvmArgs = listOf(
    "-Dorg.slf4j.simpleLogger.defaultLogLevel=info",
    "-Dorg.slf4j.simpleLogger.showThreadName=false",
    "-Dorg.slf4j.simpleLogger.showDateTime=false",
    "-Dorg.slf4j.simpleLogger.showLogName=false",
    "-Dorg.slf4j.simpleLogger.showShortLogName=false",
    "-Dorg.slf4j.simpleLogger.logFile=System.out",
)

kotlin {
    jvm {
        jvmToolchain(17)
        withJava()
        testRuns["test"].executionTask.configure {
            dependsOn("copyAsarToAppResources", "copyLibretroToAppResources")
            systemProperty("compose.application.resources.dir", platformAppResourcesDirectory.get().asFile.absolutePath)
            useJUnitPlatform {
                excludeTags("community-samus-rom", "asm-reference-network", "asm-toolchain", "asm-symbol-coverage")
            }
            systemProperty("smedit.realItFixture", System.getProperty("smedit.realItFixture", ""))
        }
    }
    
    sourceSets {
        val jvmMain by getting {
            resources.srcDir(generatedAsmTemplatesDirectory)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(project(":shared"))
                
                // Material3 for Compose
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)

                implementation(files(javaFxModules))
                
                // JSON parsing
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.2")

                // Runtime logging
                implementation("io.github.oshai:kotlin-logging-jvm:5.1.0")
                implementation("org.slf4j:slf4j-simple:2.0.9")

                // JNA (for libretro core loading)
                implementation("net.java.dev.jna:jna:5.14.0")

                // Jamepad (SDL2-based gamepad support)
                implementation("com.badlogicgames.jamepad:jamepad:2.30.0.0")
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

val regularJvmTest = tasks.named<org.gradle.api.tasks.testing.Test>("jvmTest")

tasks.register<JavaExec>("generateAsmContext") {
    group = "documentation"
    description = "Refresh the checked ASM ownership and proof index for tools/context.py"
    dependsOn("jvmTestClasses")
    classpath = regularJvmTest.get().classpath
    mainClass.set("com.supermetroid.editor.asm.AsmContextManifest")
    args(rootProject.file("tools/asm-context.json").absolutePath)
}

tasks.register<JavaExec>("extractVanillaTileDefaults") {
    group = "development"
    description = "Extract tile collision defaults from the clean SMEDIT_TEST_ROM fixture"
    dependsOn("jvmTestClasses")
    classpath = regularJvmTest.get().classpath
    mainClass.set("com.supermetroid.editor.ui.ExtractVanillaTileDefaults")
    systemProperty("smedit.repositoryRoot", rootProject.projectDir.absolutePath)
    args(project.file("src/jvmMain/resources/vanilla_tile_defaults.tsv").absolutePath)
}

val asmFastProofSuites = listOf(
    "com.supermetroid.editor.asm.AsmIntegrationContractTest",
    "com.supermetroid.editor.asm.AsmRoomPropertiesSourceTest",
    "com.supermetroid.editor.asm.AsmRoomSelectorsSourceTest",
    "com.supermetroid.editor.asm.AsmRoomGenerationSourceTest",
    "com.supermetroid.editor.asm.AsmRoomLayoutSourceTest",
    "com.supermetroid.editor.asm.AsmRoomThemeSourceTest",
    "com.supermetroid.editor.asm.AsmPlmSourceBridgeTest",
    "com.supermetroid.editor.asm.AsmRoomObjectSourceTest",
    "com.supermetroid.editor.asm.AsmDoorSourceTest",
    "com.supermetroid.editor.ui.RoomCameraEditingTest",
    "com.supermetroid.editor.asm.AsmDoorArrivalsSourceTest",
    "com.supermetroid.editor.asm.AsmSaveStationSourceTest",
    "com.supermetroid.editor.asm.AsmFxSourceTest",
    "com.supermetroid.editor.asm.AsmEnemySourceTest",
    "com.supermetroid.editor.asm.AsmInitialScrollSourceTest",
    "com.supermetroid.editor.asm.AsmScrollCommandSourceTest",
    "com.supermetroid.editor.asm.AsmMinimapSourceBridgeTest",
    "com.supermetroid.editor.ui.MinimapEditorStateTest",
    "com.supermetroid.editor.asm.AsmTilesetGraphicsBridgeTest",
    "com.supermetroid.editor.ui.AsmTilesetGraphicsEditorStateTest",
    "com.supermetroid.editor.asm.AsmTilesetPaletteBridgeTest",
    "com.supermetroid.editor.ui.AsmTilesetPaletteEditorStateTest",
    "com.supermetroid.editor.asm.AsmNativeSpriteAssetBridgeTest",
    "com.supermetroid.editor.asm.AsmNativeSpritePaletteBridgeTest",
    "com.supermetroid.editor.ui.AsmNativeSpriteEditorStateTest",
    "com.supermetroid.editor.asm.AsmCinematicMapAssetBridgeTest",
    "com.supermetroid.editor.ui.AsmCinematicMapEditorStateTest",
    "com.supermetroid.editor.asm.AsmTextSourceBridgeTest",
    "com.supermetroid.editor.ui.AsmTextEditorStateTest",
    "com.supermetroid.editor.asm.AsmTypewriterTextBridgeTest",
    "com.supermetroid.editor.asm.AsmIntroStoryTextBridgeTest",
    "com.supermetroid.editor.asm.AsmCreditsSourceBridgeTest",
    "com.supermetroid.editor.ui.CreditsEditorStateTest",
    "com.supermetroid.editor.asm.AsmEnemyTuningSourceTest",
    "com.supermetroid.editor.asm.AsmBeamDamageSourceTest",
    "com.supermetroid.editor.asm.AsmBossStatsSourceTest",
    "com.supermetroid.editor.asm.AsmEnvironmentalDamageSourceTest",
    "com.supermetroid.editor.asm.AsmDataPatchSourceTest",
    "com.supermetroid.editor.asm.AsmFastDoorsModuleTest",
    "com.supermetroid.editor.ui.MusicBankTransitionsTest",
    "com.supermetroid.editor.asm.AsmProjectWorkspaceTest",
    "com.supermetroid.editor.asm.AsmCheckedHookTest",
    "com.supermetroid.editor.asm.AsmLibraryTest",
)

val asmColdBuildProofSuites = listOf(
    "com.supermetroid.editor.asm.AsmProjectCompilerTest",
    "com.supermetroid.editor.asm.AsmShotSwitchCompilerTest",
    "com.supermetroid.editor.asm.AsmManagedAssetCompilerTest",
    "com.supermetroid.editor.asm.AsmManagedAssetPointerTest",
    "com.supermetroid.editor.asm.AsmNativeSpriteCompilerTest",
    "com.supermetroid.editor.asm.AsmCinematicMapCompilerTest",
    "com.supermetroid.editor.asm.AsmTextCompilerTest",
    "com.supermetroid.editor.asm.AsmTypewriterTextCompilerTest",
    "com.supermetroid.editor.asm.AsmIntroStoryTextCompilerTest",
    "com.supermetroid.editor.asm.AsmCreditsSourceCompilerTest",
    "com.supermetroid.editor.asm.AsmFastDoorsCompilerTest",
)

tasks.register<org.gradle.api.tasks.testing.Test>("asmFastTest") {
    group = "verification"
    description = "Run the checked fast ASM/Visual reciprocity contract and bridge suites"
    dependsOn(tasks.named("jvmTestClasses"))
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform()
    filter { asmFastProofSuites.forEach(::includeTestsMatching) }
}

tasks.register<org.gradle.api.tasks.testing.Test>("asmReciprocityTest") {
    group = "verification"
    description = "Run fast ASM reciprocity checks plus focused cache-free compiler proofs"
    dependsOn(tasks.named("jvmTestClasses"), "copyAsarToAppResources")
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    maxHeapSize = "2g"
    useJUnitPlatform()
    filter { (asmFastProofSuites + asmColdBuildProofSuites).forEach(::includeTestsMatching) }
    systemProperty("compose.application.resources.dir", platformAppResourcesDirectory.get().asFile.absolutePath)
}

// Only reviewed application references are bundled. Project notes and old
// reviews use separate sources and cannot shadow the installed documentation.
tasks.named<org.gradle.language.jvm.tasks.ProcessResources>("jvmProcessResources") {
    dependsOn(prepareAsmModuleTemplates)
    val manifest = file("src/jvmMain/resources/smedit-docs/index.txt")
    from(rootProject.file("docs")) {
        include(manifest.readLines().filter(String::isNotBlank))
        into("smedit-docs")
    }
}

tasks.register<org.gradle.api.tasks.testing.Test>("asmReferenceIntegrationTest") {
    group = "verification"
    description = "Download the pinned ASM source and derive all assets from SMEDIT_TEST_ROM"
    dependsOn(tasks.named("jvmTestClasses"))
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("asm-reference-network") }
    systemProperty("smedit.requireParityFixtures", "true")
    outputs.upToDateWhen { false }
}

tasks.register<org.gradle.api.tasks.testing.Test>("asmBuildIntegrationTest") {
    group = "verification"
    description = "Prove symbolic room resources and mixed ASM backends in isolated projects using explicit parity fixtures"
    dependsOn(tasks.named("jvmTestClasses"), "copyAsarToAppResources")
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    // Full-source indexing plus retained compiled-base caches need headroom when
    // multiple cold-rebuild scenarios share a worker; 1 GiB is insufficient.
    maxHeapSize = "2g"
    useJUnitPlatform()
    filter {
        includeTestsMatching("com.supermetroid.editor.ui.AsmBuildPipelineIntegrationTest")
        includeTestsMatching("com.supermetroid.editor.ui.LayoutBuildRoundTripTest")
        includeTestsMatching("com.supermetroid.editor.asm.AsmProjectCompilerTest")
    }
    systemProperty("smedit.requireParityFixtures", "true")
    systemProperty("compose.application.resources.dir", platformAppResourcesDirectory.get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}

tasks.register<org.gradle.api.tasks.testing.Test>("asmSymbolCoverageTest") {
    group = "verification"
    description = "Prove every emitted symbol referenced by the pinned ASM source resolves in SMEDIT"
    dependsOn(tasks.named("jvmTestClasses"), rootProject.tasks.named("parityBuildReference"))
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    // Compare original/augmented indexes and every frozen baseline migration in
    // one worker. The documented source graph no longer fits reliably in 1 GiB.
    maxHeapSize = "2g"
    useJUnitPlatform { includeTags("asm-symbol-coverage") }
    systemProperty("smedit.requireParityFixtures", "true")
    systemProperty("smedit.asmEnrichmentReviewDirectory", layout.buildDirectory.dir("reports/asm-enrichment").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}

tasks.register("verifyAsmEnrichment") {
    group = "verification"
    description = "Verify augmented source/ROM equivalence, native identities, module bindings and the packaged compiler"
    dependsOn("asmSymbolCoverageTest", "asarToolchainSmokeTest")
}

tasks.register<org.gradle.api.tasks.testing.Test>("communitySamusRomTest") {
    group = "verification"
    description = "Compare project Samus ROM export with pinned Map Randomizer IPS output"
    dependsOn(
        tasks.named("jvmTestClasses"),
        rootProject.tasks.named("communitySamusFixtures"),
    )
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("community-samus-rom") }
    systemProperty("smedit.requireParityFixtures", "true")
    systemProperty(
        "smedit.communitySamusDir",
        rootProject.file("parity/work/community/MapRandoSprites/samus_sprites").absolutePath,
    )
    systemProperty(
        "smedit.communitySamusPatchDir",
        rootProject.file("parity/work/community/MapRandomizerPatches").absolutePath,
    )
    outputs.upToDateWhen { false }
}

tasks.register<JavaExec>("benchmark") {
    description = "Run emulator backend benchmark (libretro/snes9x)"
    group = "verification"
    dependsOn("jvmMainClasses")
    mainClass.set("com.supermetroid.editor.benchmark.EmulatorBenchmarkKt")
    val jvmTarget = kotlin.targets.getByName("jvm")
    val mainCompilation = jvmTarget.compilations.getByName("main")
    classpath = mainCompilation.output.allOutputs + mainCompilation.runtimeDependencyFiles!!
    workingDir = rootProject.projectDir
    // Forward benchmark env vars
    listOf("SMEDIT_ROM_PATH", "SMEDIT_LIBRETRO_CORE", "BENCH_BACKENDS", "BENCH_FRAMES", "BENCH_WARMUP_FRAMES").forEach { key ->
        System.getenv(key)?.let { environment(key, it) }
    }
}

tasks.withType<JavaExec>().configureEach {
    jvmArgs(macGestureJvmArgs + appLoggingJvmArgs)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("--module-path=${javaFxModules.asPath}", bankLogJvmModules) })
}
tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("--module-path=${javaFxModules.asPath}", bankLogJvmModules) })
}

// Ensure the libretro core is built before running or packaging
tasks.named("jvmMainClasses") {
    dependsOn(rootProject.tasks.named("buildLibretroCore"))
}

// Wire the copy into packaging tasks so the core is bundled in the app
afterEvaluate {
    tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach {
        dependsOn(copyLibretroToAppResources, copyAsarToAppResources, copyLegalNoticesToAppResources, copyJavaFxModules)
    }
    tasks.withType<AbstractJPackageTask>().configureEach {
        launcherJvmArgs.addAll("--module-path=\$APPDIR/resources/javafx", bankLogJvmModules)
    }
}

val copyJavaFxModules by tasks.registering(Sync::class) {
    from(javaFxModules)
    into(platformAppResourcesDirectory.map { it.dir("javafx") })
}

val javaFxProguardRules by tasks.registering {
    val rules = layout.buildDirectory.file("compose/javafx-libraries.pro")
    inputs.files(javaFxModules)
    outputs.file(rules)
    doLast {
        rules.get().asFile.writeText(javaFxModules.files.sortedBy { it.name }.joinToString("\n") {
            "-libraryjars \"${it.invariantSeparatorsPath}\"(!module-info.class)"
        })
    }
}

// A standalone fat jar still carries WebKit. Native installers load its original named modules.
tasks.withType<Jar>().matching { it.name == "packageUberJarForCurrentOS" }.configureEach {
    from(provider { javaFxModules.files.map { zipTree(it) } })
}

// ── Copy libretro core into app resources for packaging ───────────────
val copyLibretroToAppResources by tasks.registering(Copy::class) {
    dependsOn(rootProject.tasks.named("buildLibretroCore"))

    val ext = when {
        hostOs.contains("mac") -> ".dylib"
        hostIsWindows -> ".dll"
        else -> ".so"
    }
    val coreFile = rootProject.file("tools/snes9x/libretro/snes9x_libretro$ext")

    from(coreFile)
    into(project.layout.buildDirectory.dir("appResources/$appResourcePlatformDir"))
    onlyIf { coreFile.exists() }
}

// ── Build and bundle the pinned Asar compiler ─────────────────────────────

val provisionAsarSource by tasks.registering {
    group = "build"
    description = "Fetch the exact Asar $asarVersion source used by Project ASM"
    inputs.property("asarCommit", asarCommit)
    val marker = asarSourceDirectory.map { it.file(".smedit-commit") }
    outputs.file(marker)
    doLast {
        val source = asarSourceDirectory.get().asFile
        val current = marker.get().asFile.takeIf { it.isFile }?.readText()?.trim()
        if (current != asarCommit || !source.resolve("src/CMakeLists.txt").isFile) {
            if (source.exists()) source.deleteRecursively()
            source.parentFile.mkdirs()
            project.exec {
                commandLine(
                    "git", "clone", "--filter=blob:none", "--no-checkout", "--depth=1",
                    "--branch", asarTag, asarRepositoryUrl, source.absolutePath,
                )
            }
            project.exec {
                workingDir(source)
                commandLine("git", "checkout", "--detach", asarCommit)
            }
            marker.get().asFile.writeText("$asarCommit\n")
        }
    }
}

val configureAsarStandalone by tasks.registering(Exec::class) {
    group = "build"
    description = "Configure pinned Asar $asarVersion for the current platform"
    dependsOn(provisionAsarSource)
    inputs.property("asarCommit", asarCommit)
    inputs.file(asarSourceDirectory.map { it.file("src/CMakeLists.txt") })
    outputs.file(asarBuildDirectory.map { it.file("CMakeCache.txt") })
    doFirst {
        asarBuildDirectory.get().asFile.mkdirs()
        asarRuntimeOutputDirectory.get().asFile.mkdirs()
    }
    commandLine(
        "cmake",
        "-Wno-dev",
        "-Wno-deprecated",
        "-S", asarSourceDirectory.get().asFile.resolve("src").absolutePath,
        "-B", asarBuildDirectory.get().asFile.absolutePath,
        "-DCMAKE_BUILD_TYPE=Release",
        "-DASAR_GEN_EXE=ON",
        "-DASAR_GEN_DLL=OFF",
        "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY=${asarRuntimeOutputDirectory.get().asFile.absolutePath}",
        "-DCMAKE_RUNTIME_OUTPUT_DIRECTORY_RELEASE=${asarRuntimeOutputDirectory.get().asFile.absolutePath}",
    )
    if (hostOs.contains("mac")) {
        // CMake otherwise retains whichever Command Line Tools/Xcode SDK was
        // present on its first build. Include the active toolchain in Gradle's
        // input identity so an Xcode/SDK switch reconfigures Asar reliably.
        inputs.property("macAsarClang", macAsarClang!!)
        inputs.property("macAsarClangxx", macAsarClangxx!!)
        inputs.property("macAsarSdk", macAsarSdk!!)
        inputs.property("macAsarToolchainIdentity", macAsarToolchainIdentity!!)
        argumentProviders.add(org.gradle.process.CommandLineArgumentProvider {
            listOf(
                "-DCMAKE_C_COMPILER=${macAsarClang.get()}",
                "-DCMAKE_CXX_COMPILER=${macAsarClangxx.get()}",
                "-DCMAKE_OSX_SYSROOT=${macAsarSdk.get()}",
            )
        })
        args(
            "-DCMAKE_OSX_DEPLOYMENT_TARGET=11.0",
            "-DCMAKE_CXX_FLAGS=-Wno-deprecated-declarations -Wno-unknown-warning-option",
        )
    }
}

val buildAsarStandalone by tasks.registering(Exec::class) {
    group = "build"
    description = "Build pinned Asar $asarVersion for the current platform"
    dependsOn(configureAsarStandalone)
    inputs.dir(asarSourceDirectory.map { it.dir("src") })
    inputs.file(asarBuildDirectory.map { it.file("CMakeCache.txt") })
    if (hostOs.contains("mac")) {
        inputs.property("macAsarToolchainIdentity", macAsarToolchainIdentity!!)
        inputs.property("macAsarSdk", macAsarSdk!!)
    }
    outputs.file(asarBuiltExecutable)
    commandLine(
        "cmake", "--build", asarBuildDirectory.get().asFile.absolutePath,
        "--target", "asar-standalone", "--config", "Release", "--parallel",
    )
    doLast {
        val executable = asarBuiltExecutable.get().asFile
        require(executable.isFile) { "Asar build did not produce ${executable.absolutePath}" }
        if (!hostIsWindows) require(executable.setExecutable(true, false) || executable.canExecute()) {
            "Could not make bundled Asar executable: ${executable.absolutePath}"
        }
    }
}

val copyAsarToAppResources by tasks.registering(Copy::class) {
    group = "build"
    description = "Bundle pinned Asar $asarVersion and its license with this platform's app resources"
    dependsOn(buildAsarStandalone)
    from(asarBuiltExecutable)
    from(asarSourceDirectory.map { it.file("license-gpl.txt") }) {
        rename { "LICENSE-GPL-3.0.txt" }
    }
    from(rootProject.file("docs/licenses/asar.md")) {
        rename { "NOTICE.md" }
    }
    into(packagedAsarDirectory)
    doLast {
        val executable = packagedAsarDirectory.get().file(asarExecutableName).asFile
        require(executable.isFile) { "Packaged Asar is missing: ${executable.absolutePath}" }
        if (!hostIsWindows) require(executable.setExecutable(true, false) || executable.canExecute()) {
            "Could not preserve bundled Asar executable permissions: ${executable.absolutePath}"
        }
        val digest = MessageDigest.getInstance("SHA-256")
        executable.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val sha256 = digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
        packagedAsarDirectory.get().file("SHA256").asFile.writeText("$sha256  $asarExecutableName\n")
    }
}

val copyLegalNoticesToAppResources by tasks.registering(Copy::class) {
    group = "build"
    description = "Bundle SMEDIT and third-party license notices with the desktop application"
    into(platformAppResourcesDirectory.map { it.dir("legal") })
    from(rootProject.file("LICENSE")) {
        rename { "LICENSE-APACHE-2.0.txt" }
    }
    from(rootProject.file("NOTICE"))
    from(rootProject.file("THIRD_PARTY_NOTICES.md"))
    from(project.file("licenses/openjfx")) { into("openjfx") }
    if (hostIsWindows) {
        from(project.file("licenses/windows")) { into("windows") }
    }
    from(rootProject.file("tools/snes9x")) {
        into("snes9x")
        include("LICENSE", "**/LICENSE*", "**/license*", "**/*-license.*")
    }
    from(rootProject.file("tools/snes_spc/license.txt")) {
        into("snes_spc")
        rename { "LICENSE-LGPL-2.1.txt" }
    }
    from(rootProject.file("docs/licenses/maprandomizer-MIT.txt")) {
        into("maprandomizer")
        rename { "LICENSE-MIT.txt" }
    }
    from(rootProject.file("shared/src/jvmMain/resources/samus-community/NOTICE.md")) {
        into("spritesomething")
    }
}

tasks.register<org.gradle.api.tasks.testing.Test>("asarToolchainSmokeTest") {
    group = "verification"
    description = "Run the packaged-layout Asar compiler against a copyright-free synthetic ROM"
    dependsOn(tasks.named("jvmTestClasses"), copyAsarToAppResources)
    testClassesDirs = regularJvmTest.get().testClassesDirs
    classpath = regularJvmTest.get().classpath
    useJUnitPlatform { includeTags("asm-toolchain") }
    systemProperty("smedit.testPackagedResourcesDir", platformAppResourcesDirectory.get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}

compose.desktop {
    application {
        // Glass and WebKit require their module identities and JNI resources in packaged applications.
        // Keep these jars out of Compose's classpath packaging and the release shrinker.
        disableDefaultConfiguration()
        val desktopJar = tasks.named<Jar>("jvmJar")
        dependsOn("jvmJar")
        mainJar.set(desktopJar.flatMap { it.archiveFile })
        fromFiles(desktopJar, configurations["jvmRuntimeClasspath"] - javaFxModules)
        mainClass = "com.supermetroid.editor.MainKt"
        // macOS trackpad pinch-to-zoom (magnification gesture)
        jvmArgs(*(macGestureJvmArgs + appLoggingJvmArgs).toTypedArray())
        buildTypes.release.proguard {
            configurationFiles.from(project.file("compose-desktop.pro"), javaFxProguardRules)
        }
        nativeDistributions {
            includeAllModules = true
            appResourcesRootDir.set(project.layout.buildDirectory.dir("appResources"))

            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Rpm
            )
            packageName = "Super Metroid Editor"
            packageVersion = "1.0.0"
            description = "Super Metroid ROM editor — tile, PLM, enemy, and patch editing"
            copyright = "© 2025-2026 Kenny Cason and Lucas \"Luke\" Vinze"

            macOS {
                bundleID = "com.supermetroid.editor"
                iconFile.set(project.file("src/jvmMain/resources/macos/app_icon.icns"))
            }

            windows {
                iconFile.set(project.file("src/jvmMain/resources/windows/app_icon.ico"))
                menuGroup = "Super Metroid Editor"
                upgradeUuid = "b3a7f2c1-8d4e-4a9f-b6c5-1e3d7f8a2b9c"
            }

            linux {
                packageName = "supermetroideditor"
                iconFile.set(project.file("src/jvmMain/resources/linux/app_icon.png"))
                shortcut = true
                menuGroup = "Games"
            }
        }
    }
}
