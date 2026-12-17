plugins {
    java
    application
}

group = "rspsi"
version = "1.0-SNAPSHOT"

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
    exclusiveContent {
        forRepository {
            maven(url = "https://raw.githubusercontent.com/MatthewBishop/hosting/master")
        }
        filter { includeGroup("dev.advo") }
    }
}

dependencies {
    // Used by the game client for BZip2 and gzip decoding.
    implementation("org.apache.commons:commons-compress:1.28.0")

    // https://mvnrepository.com/artifact/com.l2fprod/l2fprod-common-all
    implementation("com.l2fprod:l2fprod-common-all:7.3")

    // https://raw.githubusercontent.com/MatthewBishop/hosting/main/dev/advo/cachetool
    implementation("dev.advo:cachetool:1.0.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:removal"))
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
