plugins {
    java
    application
}

group = "rspsi"
version = "2.5.6S"

java {
    toolchain {
        // Latest JDK feature release. Auto-provisioned via the foojay resolver (see settings.gradle.kts).
        languageVersion = JavaLanguageVersion.of(27)
    }
}

application {
    mainClass = "rspsi.Main"
}

repositories {
    mavenCentral()

    // Each third-party repository may only serve the group it hosts, so these
    // repositories cannot substitute artifacts for anything else in the build.
    exclusiveContent {
        forRepository {
            maven(url = "https://spring-rich-c.sourceforge.net/maven2repository/")
        }
        filter { includeGroup("com.l2fprod") }
    }
}

dependencies {
    // Used by the game client for BZip2 and gzip decoding.
    implementation("org.apache.commons:commons-compress:1.28.0")

    // https://mvnrepository.com/artifact/com.l2fprod/l2fprod-common-all
    implementation("com.l2fprod:l2fprod-common-all:7.3")

    // Project files (project.json).
    implementation("com.google.code.gson:gson:2.13.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:removal"))
}

tasks.processResources {
    // The editor shows its version (rspsi.Main.VERSION): the one above, written into its resources.
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("rspsi/version.properties") {
        expand("version" to version)
    }
}

tasks.jar {
    manifest {
        attributes("Main-Class" to application.mainClass)
    }
}

tasks.named<JavaExec>("run") {
    // The editor resolves .file_store/, Images/ and Saves/ relative to the working directory.
    workingDir = rootDir
}

/*
 * Tests: the harnesses in tests/ (see tests/README.md). Each runs as its own program, in a
 * sandbox folder of its own (build/test-runs/<name>/) with a copy of the cache, so the cache in
 * .file_store/ is never written to, and with separate settings, so yours are left alone.
 *
 *   ./gradlew headlessTests   the logic, without a window (about a minute)
 *   ./gradlew liveTests       the editor itself, driven by mouse and key events (several minutes;
 *                             a window opens, but does not take the keyboard)
 *   ./gradlew allTests        both
 *
 * -Ptests=DeleteTest,ComponentMenuTest runs only those; -PtestCache=<folder> uses another cache.
 */
val harness: SourceSet by sourceSets.creating {
    java.setSrcDirs(listOf("tests/src"))
    resources.setSrcDirs(listOf<String>())
    compileClasspath += sourceSets["main"].output + configurations["runtimeClasspath"]
    runtimeClasspath += sourceSets["main"].output + configurations["runtimeClasspath"]
}

/** Runs harnesses, each in a fresh sandbox, and fails if any check in them fails. */
abstract class RunHarnesses @Inject constructor(private val exec: ExecOperations) : DefaultTask() {

    @get:Input abstract val harnesses: ListProperty<String>
    @get:Classpath abstract val classpath: ConfigurableFileCollection
    @get:Nested abstract val launcher: Property<JavaLauncher>
    @get:Internal abstract val cache: DirectoryProperty
    @get:Internal abstract val media: DirectoryProperty
    @get:Internal abstract val data: DirectoryProperty
    @get:Internal abstract val runs: DirectoryProperty
    @get:Input abstract val only: ListProperty<String>

    @TaskAction
    fun runAll() {
        val cacheDir = cache.get().asFile
        if (!File(cacheDir, "main_file_cache.dat").exists()) {
            throw GradleException("No cache in $cacheDir: put a 317 cache there, or pass -PtestCache=<folder>.")
        }
        val chosen = harnesses.get().filter { name -> only.get().isEmpty() || only.get().any { name.endsWith(".$it") } }
        if (chosen.isEmpty()) {
            throw GradleException("No harness matches ${only.get()}.")
        }
        val failed = mutableListOf<String>()
        var passes = 0
        for (name in chosen) {
            val simple = name.substringAfterLast('.')
            val dir = runs.get().dir(simple).asFile
            dir.deleteRecursively()
            File(dir, ".file_store/.cache").mkdirs()
            cacheDir.listFiles { f -> f.name.startsWith("main_file_cache.") }!!.forEach { it.copyTo(File(dir, ".file_store/.cache/${it.name}")) }
            media.get().asFile.takeIf { it.isDirectory }?.copyRecursively(File(dir, ".file_store/media"))
            for (part in listOf("images", "rsi")) {
                File(data.get().asFile, part).takeIf { it.isDirectory }?.copyRecursively(File(dir, "data/$part"))
            }
            val log = File(dir, "test.log")
            val started = System.currentTimeMillis()
            val result = log.outputStream().use { out ->
                exec.javaexec {
                    executable(launcher.get().executablePath.asFile)
                    classpath(this@RunHarnesses.classpath)
                    mainClass.set(name)
                    workingDir(dir)
                    jvmArgs("-Drspsi.settings=test", "-Dapple.awt.UIElement=true", "-Xmx1g")
                    standardOutput = out
                    errorOutput = out
                    isIgnoreExitValue = true
                }
            }
            val lines = log.readLines()
            val pass = lines.count { it.startsWith("PASS ") }
            // An error the editor logged (and carried on from, as drawing does) fails it too.
            val fails = lines.filter { it.startsWith("FAIL ") } +
                lines.filter { it.startsWith("SEVERE:") }.distinct().map { "FAIL the editor logged an error: $it" }
            val seconds = (System.currentTimeMillis() - started) / 1000
            passes += pass
            val ok = (result.exitValue == 0) && fails.isEmpty() && (pass > 0)
            println(String.format("%-4s %-28s %3d passed, %d failed (%ds)", if (ok) "ok" else "FAIL", simple, pass, fails.size, seconds))
            if (!ok) {
                failed += simple
                fails.forEach { println("       $it") }
                if (fails.isEmpty()) {
                    println("       exit ${result.exitValue}; see ${log.relativeTo(runs.get().asFile.parentFile.parentFile)}")
                    lines.filter { it.contains("Exception") || it.startsWith("\tat ") }.take(8).forEach { println("       $it") }
                }
            }
        }
        println("${chosen.size - failed.size} of ${chosen.size} harnesses passed ($passes checks). Logs: build/test-runs/<name>/test.log")
        if (failed.isNotEmpty()) {
            throw GradleException("Failed: ${failed.joinToString()}")
        }
    }
}

fun harnessesIn(group: String): List<String> =
    fileTree("tests/src/rspsi/test/$group").matching { include("*Test.java") }.files
        .map { "rspsi.test.$group.${it.nameWithoutExtension}" }.sorted()

fun RunHarnesses.configure(groups: List<String>) {
    group = "verification"
    dependsOn(tasks.named("harnessClasses"))
    harnesses.set(groups.flatMap { harnessesIn(it) })
    classpath.from(harness.runtimeClasspath)
    launcher.set(javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(27) })
    cache.set(layout.projectDirectory.dir(providers.gradleProperty("testCache").orElse(".file_store/.cache")))
    media.set(layout.projectDirectory.dir(".file_store/media"))
    data.set(layout.projectDirectory.dir("data"))
    runs.set(layout.buildDirectory.dir("test-runs"))
    only.set(providers.gradleProperty("tests").map { it.split(',').map(String::trim).filter(String::isNotEmpty) }.orElse(listOf()))
    outputs.upToDateWhen { false }
}

tasks.register<RunHarnesses>("headlessTests") {
    description = "Runs the test harnesses that need no window (tests/src/rspsi/test/headless)."
    configure(listOf("headless"))
}
tasks.register<RunHarnesses>("liveTests") {
    description = "Runs the test harnesses that drive the editor (tests/src/rspsi/test/live)."
    configure(listOf("live"))
}
tasks.register<RunHarnesses>("allTests") {
    description = "Runs every test harness."
    configure(listOf("headless", "live"))
}
