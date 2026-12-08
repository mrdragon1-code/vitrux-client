import net.ltgt.gradle.errorprone.errorprone

plugins {
    alias(libs.plugins.fabric.loom)
    alias(libs.plugins.errorprone)
}

val archivesBaseName = providers.gradleProperty("archives_base_name").get()
val mavenGroup = providers.gradleProperty("maven_group").get()
val runErrorProne = providers.gradleProperty("errorprone").isPresent

base {
    archivesName = archivesBaseName
    group = mavenGroup

    val suffix = providers.gradleProperty("build_number").getOrElse("local")
    version = "${libs.versions.minecraft.get()}-$suffix"
}

repositories {
    maven {
        name = "meteor-maven"
        url = uri("https://maven.meteordev.org/releases")
    }
    maven {
        name = "meteor-maven-snapshots"
        url = uri("https://maven.meteordev.org/snapshots")
    }
    maven {
        name = "ViaVersion"
        url = uri("https://repo.viaversion.com")
    }
    mavenCentral()

    exclusiveContent {
        forRepository {
            maven {
                name = "modrinth"
                url = uri("https://api.modrinth.com/maven")
            }
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }
}

val modInclude = configurations.create("modInclude")
val jij = configurations.create("jij")
val launcher = sourceSets.create("launcher") {
    java.srcDir("src/launcher/java")
}

configurations {
    // include mods
    implementation.configure {
        extendsFrom(modInclude)
    }
    include.configure {
        extendsFrom(modInclude)
    }

    // include libraries (jar-in-jar)
    implementation.configure {
        extendsFrom(jij)
    }
    include.configure {
        extendsFrom(jij)
    }
}

dependencies {
    // Fabric
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)

    val fapiVersion = libs.versions.fabric.api.get()
    modInclude(fabricApi.module("fabric-api-base", fapiVersion))
    modInclude(fabricApi.module("fabric-resource-loader-v1", fapiVersion))
    // Needed by the bundled spark: without them Fabric Loader leaves it out, without a word
    modInclude(fabricApi.module("fabric-command-api-v2", fapiVersion))
    modInclude(fabricApi.module("fabric-lifecycle-events-v1", fapiVersion))

    // Compat fixes
    compileOnly(fabricApi.module("fabric-renderer-indigo", fapiVersion))
    compileOnly(libs.iris) { isTransitive = false }

    compileOnly(libs.baritone)
    compileOnly(libs.modmenu)

    // Bundled mods (jar-in-jar), with licences that allow it: see CREDITS.md.
    // They go through jij so the transitive-library handling below still applies to the other bundled libraries.
    jij("maven.modrinth:ferrite-core:9.0.0-fabric") { isTransitive = false }
    jij("maven.modrinth:spark:1.10.187-fabric") { isTransitive = false }
    jij(libs.lithium) { isTransitive = false }
    jij(libs.sodium) { isTransitive = false } // PolyForm Shield 1.0.0, brings its Fabric API modules inside
    // Version IDs: the version number is shared with builds for other Minecraft versions
    jij("maven.modrinth:badoptimizations:J0NMnnFn") { isTransitive = false } // 3.0.1
    jij("maven.modrinth:immediatelyfast:3MP9UR23") { isTransitive = false } // 1.17.1+26.3
    jij("maven.modrinth:moreculling:loquqFkT") { isTransitive = false } // 1.9.2
    jij("maven.modrinth:cloth-config:x10ElkQ0") { isTransitive = false } // 26.3.161, needed by More Culling
    // ViaFabricPlus (GPL-3.0): joins servers of other versions; brings its Fabric API modules and Via libraries inside
    jij("com.viaversion:viafabricplus:5.1.4") { isTransitive = false }
    compileOnly("com.viaversion:viafabricplus-api:5.1.4") { isTransitive = false }
    compileOnly("com.viaversion:viaversion-api:5.12.3") { isTransitive = false }

    // Libraries (JAR-in-JAR)
    jij(libs.orbit)
    jij(libs.starscript)

    jij(libs.reflections)
    jij(libs.netty.handler.proxy) { isTransitive = false }
    jij(libs.netty.codec.socks) { isTransitive = false }
    jij(libs.waybackauthlib)
    jij(libs.minecraft.auth) {
        exclude("com.google.code.gson")
        exclude("com.google.errorprone")
    }

    // Error Prone
    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt()))
    }

    if (System.getenv("CI")?.toBoolean() == true) {
        withSourcesJar()
        withJavadocJar()
    }
}

// Handle transitive dependencies for jar-in-jar
// Based on implementation from BaseProject by florianreuth/EnZaXD
// Source: https://github.com/florianreuth/BaseProject/blob/main/src/main/kotlin/de/florianreuth/baseproject/Fabric.kt
// Licensed under Apache License 2.0
val jijExcluded = setOf("org.slf4j", "jsr305")
listOf("api", "implementation", "include").forEach { configName ->
    configurations.named(configName).configure {
        defaultDependencies {
            configurations.getByName("jij").incoming.resolutionResult.allComponents
                .mapNotNull { it.id as? ModuleComponentIdentifier }
                .forEach { id ->
                    val notation = "${id.group}:${id.module}:${id.version}"
                    if (jijExcluded.none { notation.contains(it) }) {
                        add(project.dependencies.create(notation) {
                            isTransitive = false
                        })
                    }
                }
        }
    }
}

loom {
    accessWidenerPath = file("src/main/resources/vitrux-client.classtweaker")
}

fun toMinecraftCompat(version: String): String {
    // Stable release
    val stable = Regex("""^(\d{2})\.([1-9]\d*)(?:\.(\d+))?$""")

    stable.matchEntire(version)?.let {
        val (year, drop, _) = it.destructured
        return "~$year.$drop"
    }

    // Prerelease
    val pre = Regex("""^(\d{2})\.([1-9]\d*)-pre[-.](\d+)$""")
    pre.matchEntire(version)?.let {
        return version.replace("-pre-", "-pre.")
    }

    // Release Candidate
    val rc = Regex("""^(\d{2})\.([1-9]\d*)-rc[-.](\d+)$""")
    rc.matchEntire(version)?.let {
        return version.replace("-rc-", "-rc.")
    }

    // fallback
    return version
}

tasks {
    processResources {
        val buildNumber = providers.gradleProperty("build_number").getOrElse("")
        val commit = providers.gradleProperty("commit").getOrElse("")

        val propertyMap = mapOf(
            "version" to project.version,
            "build_number" to buildNumber,
            "commit" to commit,
            "jdk_version" to libs.versions.jdk.get(),
            "minecraft_version" to toMinecraftCompat(libs.versions.minecraft.get()),
            "loader_version" to libs.versions.fabric.loader.get()
        )

        inputs.properties(propertyMap)
        filesMatching("fabric.mod.json") {
            expand(propertyMap)
        }
    }

    // Compile launcher with Java 8 for backwards compatibility
    named<JavaCompile>("compileLauncherJava").configure {
        sourceCompatibility = JavaVersion.VERSION_1_8.toString()
        targetCompatibility = JavaVersion.VERSION_1_8.toString()
        options.compilerArgs.add("-Xlint:-options")
    }

    jar {
        inputs.property("archivesName", archivesBaseName)
        val licenseName = "LICENSE_$archivesBaseName"

        from("LICENSE") {
            rename("LICENSE", licenseName)
        }

        // Include launcher classes
        from(launcher.output)

        manifest {
            attributes["Main-Class"] = "dev.vitrux.client.Main"
        }
    }

    withType<JavaCompile>().configureEach {
        options.compilerArgs.addAll(
            listOf(
                "-Xlint:deprecation",
                "-Xlint:unchecked"
            )
        )

        options.errorprone.enabled.set(runErrorProne)

        if (runErrorProne) {
            options.errorprone {
                check("NullAway", net.ltgt.gradle.errorprone.CheckSeverity.ERROR)
                option("NullAway:AnnotatedPackages", "dev.vitrux.client")
                option("NullAway:JSpecifyMode", "true")
                // Event handlers are discovered reflectively by Orbit.
                option("UnusedMethod:ExcludedAnnotations", "meteordevelopment.orbit.EventHandler")
            }
        }
    }

    javadoc {
        with(options as StandardJavadocDocletOptions) {
            addStringOption("Xdoclint:none", "-quiet")
            addStringOption("encoding", "UTF-8")
            addStringOption("charSet", "UTF-8")
        }
    }

    named<Test>("test") {
        // The test sources are main() harnesses, run through the verification tasks below.
        failOnNoDiscoveredTests = false
    }

    register<JavaExec>("verifyMixins") {
        group = "verification"
        description = "Applies every mixin without starting the game."
        dependsOn("testClasses")
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass = "dev.vitrux.client.MixinAuditHarness"
        javaLauncher = project.extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt()))
        }
        val output = sourceSets.main.get().output
        args(output.classesDirs.asPath)
        // Lets Fabric Loader see the compiled classes and resources as one mod
        systemProperty("fabric.development", "true")
        systemProperty("fabric.classPathGroups", (output.classesDirs.files + output.resourcesDir!!).joinToString(File.pathSeparator))
        val gameDir = layout.buildDirectory.dir("mixin-audit")
        workingDir(gameDir)
        doFirst { gameDir.get().asFile.mkdirs() }
    }

    register<JavaExec>("verifyOreSim") {
        group = "verification"
        description = "Headless smoke test of the ore simulator on a synthetic world."
        dependsOn("testClasses")
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass = "dev.vitrux.client.systems.modules.render.seedxray.OreSimHarness"
        javaLauncher = project.extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt()))
        }
    }

    register<JavaExec>("verifySeedCracker") {
        group = "verification"
        description = "Headless check that the long seed cracker finds known seeds from structures placed by the game's own code."
        dependsOn("testClasses")
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass = "dev.vitrux.client.systems.modules.render.seedxray.crack.SeedCrackerHarness"
        javaLauncher = project.extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt()))
        }
    }

    register<JavaExec>("verifyMaceMath") {
        group = "verification"
        description = "Headless check of the mace damage math against the game's formulas."
        dependsOn("testClasses")
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass = "dev.vitrux.client.utils.combat.MaceMathHarness"
        javaLauncher = project.extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt()))
        }
    }

    register<JavaExec>("verifyRewardCode") {
        group = "verification"
        description = "Headless check that the client reads the Discord bot's reward codes and link server ids."
        dependsOn("testClasses")
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass = "dev.vitrux.client.systems.rewards.RewardCodeHarness"
        args(file("tools/discord-bot/test/fixtures/reward-vector.json").absolutePath)
        javaLauncher = project.extensions.getByType<JavaToolchainService>().launcherFor {
            languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get().toInt()))
        }
    }

    build {
        if (System.getenv("CI")?.toBoolean() == true) {
            dependsOn("javadocJar")
        }
    }
}
