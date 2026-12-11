import com.github.jk1.license.filter.LicenseBundleNormalizer
import net.researchgate.release.ReleaseExtension
import org.apache.tools.ant.taskdefs.condition.Os
import java.net.URI
import java.nio.file.Files
import java.util.*

plugins {
    `kotlin-dsl`
    `maven-publish`
    idea
    `java-gradle-plugin`
    id("net.researchgate.release") version "3.1.0"
    id("com.github.jk1.dependency-license-report") version "3.1.1"
    id("org.cyclonedx.bom") version "1.10.0"
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

val fsmAnnotationsVersion = "3.3.0"

val branchName = rootDir.resolve(".git/HEAD").readText().substringAfterLast("/").trim()
Regex("(?:.*/)?[^A-Z]*([A-Z]+-[0-9]+).*").matchEntire(branchName)?.let {
    project.version = "${it.groupValues[1]}-SNAPSHOT"
}

description = "Gradle plugin to build FirstSpirit modules (FSMs)."
group = "de.espirit.gradle"

repositories {
    maven(url = "https://artifactory.e-spirit.de/artifactory/repo") {
        credentials {
            username = property("artifactory_username") as String
            password = property("artifactory_password") as String
        }
    }
}

gradlePlugin {
    plugins {
        register("firstSpiritModule") {
            id = "de.espirit.firstspirit-module"
            implementationClass = "org.gradle.plugins.fsm.FSMPlugin"
        }
        register("firstSpiritModuleAnnotations") {
            id = "de.espirit.firstspirit-module-annotations"
            implementationClass = "org.gradle.plugins.fsm.annotations.FSMAnnotationsPlugin"
        }
        register("firstSpiritModuleConfigurations") {
            id = "de.espirit.firstspirit-module-configurations"
            implementationClass = "org.gradle.plugins.fsm.configurations.FSMConfigurationsPlugin"
        }
    }
}

val fsRuntimeVersion = if (project.hasProperty("useLatestFirstSpiritBuild")) {
    logger.info("Using FirstSpirit server version 'EAP-SNAPSHOT'")
    "EAP-SNAPSHOT"
} else {
    "5.2.261315"
}

dependencies {
    implementation("io.github.classgraph:classgraph:4.8.184")
    implementation("com.github.jk1:gradle-license-report:3.1.1")
    implementation("org.redundent:kotlin-xml-builder:1.9.3")
    implementation("org.apache.maven:maven-artifact:3.9.11")
    implementation("com.espirit.moddev.components:annotations:${fsmAnnotationsVersion}")
    implementation("de.espirit.firstspirit:fs-isolated-runtime:${fsRuntimeVersion}")

    compileOnly("com.tngtech.archunit:archunit-junit5:1.4.1")

    testImplementation("de.espirit.firstspirit:fs-isolated-runtime:${fsRuntimeVersion}")
    testImplementation("org.junit.jupiter:junit-jupiter:5.14.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testImplementation("org.mockito:mockito-junit-jupiter:5.21.0")
    testImplementation("org.ow2.asm:asm:9.9")
}

licenseReport {
    allowedLicensesFile = projectDir.resolve("config/allowed-licenses.json")
    filters = arrayOf(LicenseBundleNormalizer())
}

tasks.checkLicense {
    dependsOn(tasks.cyclonedxBom)
}


tasks.cyclonedxBom {
    setIncludeConfigs(listOf("runtimeClasspath"))
    setOutputFormat("json")
}

val bom = configurations.create("bom")
val bomFile = layout.buildDirectory.file("reports/bom.json")
val bomArtifact = artifacts.add(bom.name, bomFile.get().asFile) {
    type = "bom"
    extension = "bom"
    builtBy(tasks.cyclonedxBom)
}

sourceSets {
    test {
        resources.srcDirs += file("src/test/resources")
        resources.srcDirs += file("src/main/resources")
    }
}

val writePropertiesToResourceFile = tasks.register("writePropertiesToResourceFile") {
    outputs.upToDateWhen { false }
    doLast {
        val props = Properties()
        props.setProperty("fsm-annotations-version", fsmAnnotationsVersion)
        props.setProperty("version", version as String)
        val propsFile = sourceSets.main.get().output.resourcesDir!!.resolve("fsm-gradle-plugin/versions.properties")
        val propsFileTest = sourceSets.test.get().output.resourcesDir!!.resolve("fsm-gradle-plugin/versions.properties")
        listOf(propsFile, propsFileTest).forEach { targetFile ->
            targetFile.parentFile.mkdirs()
            if (!targetFile.exists()) {
                Files.createFile(targetFile.toPath())
            }
            targetFile.writer().use { writer ->
                props.store(writer, null)
            }
        }
    }
}

tasks.jar {
    dependsOn(writePropertiesToResourceFile)

    manifest {
        attributes["Implementation-Title"]  = "Gradle FSM plugin"
        attributes["Implementation-Version"]  = archiveVersion
        attributes["Built-By"] = System.getProperty("user.name")
        attributes["Built-Date"]  = Date()
        attributes["Built-JDK"]  = System.getProperty("java.version")
        attributes["Built-Gradle"]  = gradle.gradleVersion
    }
}

/**
 * Bundles together test classes for component scan tests
 */
val testJar = tasks.register<Jar>("testJar") {
    dependsOn(tasks.testClasses)
    archiveClassifier.set("tests")
    from("build/classes/groovy/test")
    from("build/classes/java/test")
    from("build/classes/kotlin/test")

    // These files should only be visible for certain test cases and will be added when needed
    exclude("org/gradle/plugins/fsm/TestModuleImpl.class")
    exclude("org/gradle/plugins/fsm/TestWebAppWithProjectProperties.class")
    exclude("org/gradle/plugins/fsm/TestProjectAppComponentWithProperties.class")
    exclude("org/gradle/plugins/fsm/AbstractWebAppComponent.class")
    exclude("org/gradle/plugins/fsm/NoInterfaceWebAppComponent.class")
    exclude("org/gradle/plugins/fsm/NoInterfaceProjectAppComponent.class")
}

tasks.test {
    dependsOn(writePropertiesToResourceFile)
    dependsOn(testJar)
    filter {
        excludeTestsMatching("*IT")
    }
    systemProperty("artifactory_username", findProperty("artifactory_username") as String)
    systemProperty("artifactory_password", findProperty("artifactory_password") as String)
    systemProperty("gradle.version", gradle.gradleVersion)
    systemProperty("version", version)
    systemProperty("testJar", testJar.get().archiveFile.get().asFile.absolutePath)
    systemProperty("classesDir", layout.buildDirectory.dir("classes").get().asFile.absolutePath)

    if (Os.isFamily(Os.FAMILY_WINDOWS)) {
        // Gradle may keep locks on Windows systems, causing the @TempDir cleanup to fail
        systemProperty("junit.jupiter.tempdir.cleanup.mode.default", "NEVER")
    }

    maxHeapSize = "2048m"
    useJUnitPlatform()
}

val integrationTest = tasks.register<Test>("integrationTest") {
    filter {
        includeTestsMatching("*IT")
    }
    systemProperty("artifactory_username", findProperty("artifactory_username") as String)
    systemProperty("artifactory_password", findProperty("artifactory_password") as String)
    useJUnitPlatform()
}

tasks.check {
    dependsOn(tasks.checkLicense)
}

tasks.publish {
    dependsOn(tasks.checkLicense)
}

publishing {
    publications {
        create<MavenPublication>("pluginMaven") {
            pom.withXml {
                val root = asNode()
                root.appendNode("name", "FSM Gradle plugin")
                root.appendNode("description", "Gradle plugin to build FirstSpirit modules (FSMs).")
                root.appendNode("inceptionYear", "2013")

                val license = root.appendNode("licenses").appendNode("license")
                license.appendNode("name", "The Apache Software License, Version 2.0")
                license.appendNode("url", "https://www.apache.org/licenses/LICENSE-2.0.txt")
                license.appendNode("distribution", "repo")

                val developers = root.appendNode("developers")
                val originalDeveloper = developers.appendNode("developer")
                originalDeveloper.appendNode("id", "moritzzimmer")
                originalDeveloper.appendNode("name", "Moritz Zimmer")
                originalDeveloper.appendNode("email", "moritz.zmmr@gmail.com")

                val developer = developers.appendNode("developer")
                developer.appendNode("id", "crownpeak")
                developer.appendNode("name", "Crownpeak Technology GmbH")
                developer.appendNode("url", "https://www.crownpeak.com")
            }
            artifact(bomArtifact)
        }
    }
    repositories {
        maven {
            credentials {
                username = property("artifactory_username") as String?
                password = property("artifactory_password") as String?
            }
            url = if (version.toString().endsWith("SNAPSHOT")) {
                URI.create("https://artifactory.e-spirit.de/artifactory/core-platform-mvn-snapshot")
            } else {
                URI.create("https://artifactory.e-spirit.de/artifactory/core-platform-mvn-release")
            }
        }
    }
}

rootProject.tasks.afterReleaseBuild {
    dependsOn(tasks.publish)
}

// CI-facing wrappers that build the test-project/ fixture from the repo root.
// The Bamboo plan invokes Gradle on the root project, so we expose
// the two interesting fixture invocations (default descriptor + custom template)
// as separate tasks so a CI run shows a distinct failure per code path.

val testProjectDir = layout.projectDirectory.dir("test-project")
val testProjectWrapper = if (Os.isFamily(Os.FAMILY_WINDOWS)) "gradlew.bat" else "gradlew"

// Run the fixture build on the same JDK as this build's toolchain, so the plugin
// (compiled for that JDK) can be loaded regardless of the caller's JAVA_HOME.
val testProjectJavaHome = javaToolchains.launcherFor(java.toolchain)
    .map { it.metadata.installationPath.asFile.absolutePath }

val buildTestProject = tasks.register<Exec>("buildTestProject") {
    group = "verification"
    description = "Builds the test-project/ fixture with the plugin-provided default descriptor template."
    workingDir(testProjectDir)
    commandLine(testProjectDir.file(testProjectWrapper).asFile.absolutePath, ":fsm:build")
    environment("JAVA_HOME", testProjectJavaHome.get())
}

val buildTestProjectWithTemplate = tasks.register<Exec>("buildTestProjectWithTemplate") {
    group = "verification"
    description = "Builds the test-project/ fixture with the fixture's own custom descriptor template."
    workingDir(testProjectDir)
    commandLine(
        testProjectDir.file(testProjectWrapper).asFile.absolutePath,
        ":fsm:build",
        "-PuseModuleDescriptorTemplate=true"
    )
    environment("JAVA_HOME", testProjectJavaHome.get())
}

configure<ReleaseExtension> {
    with(git) {
        requireBranch.set("master")
    }
}

idea {
    module {
        isDownloadJavadoc = true
        isDownloadSources = true
    }
}