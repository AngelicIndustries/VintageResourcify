import com.gtnewhorizons.gtnhgradle.GTNHGradlePlugin
import com.gtnewhorizons.retrofuturagradle.mcp.ReobfuscatedJar
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import net.darkhax.curseforgegradle.CurseForgeGradlePlugin
import net.darkhax.curseforgegradle.TaskPublishCurseForge
import org.gradle.api.DefaultTask
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.tasks.Jar

abstract class GenerateCurseForgeMcmodInfoTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputFile: ConfigurableFileCollection

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @get:Input
    abstract val limitedMessage: Property<String>

    @TaskAction
    fun generate() {
        val parsed = JsonSlurper().parse(inputFile.singleFile) as MutableMap<*, *>
        val modList = parsed["modList"] as? List<*> ?: emptyList<Any>()
        val message = limitedMessage.get()

        for (modEntry in modList) {
            @Suppress("UNCHECKED_CAST")
            val mod = modEntry as? MutableMap<String, Any?> ?: continue
            val currentDescription = mod["description"]?.toString().orEmpty()
            mod["description"] = if (currentDescription.contains(message)) {
                currentDescription
            } else if (currentDescription.isBlank()) {
                message
            } else {
                "$currentDescription\n\n$message"
            }
        }

        val target = outputFile.get().asFile
        target.parentFile.mkdirs()
        target.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(parsed)) + "\n")
    }
}

// Pin Angelic Maven as the topmost repo so AngelLib resolves reliably even after
// GTNH's settingsconvention prepends its own mirrors. Mirrors AngelLib's own
// addon.gradle.kts verbatim.
val angelicMavenName = "Angelic Maven"
val angelicMavenUrl = uri("https://maven.angelic.industries/releases")

fun RepositoryHandler.keepAngelicMavenFirst() {
    fun currentAngelicRepo(): MavenArtifactRepository? = withType(MavenArtifactRepository::class.java)
        .firstOrNull { it.url == angelicMavenUrl || it.name == angelicMavenName }

    fun promoteAngelicRepo() {
        val angelicRepo = currentAngelicRepo() ?: maven {
            name = angelicMavenName
            url = angelicMavenUrl
        }
        if (firstOrNull() !== angelicRepo) {
            remove(angelicRepo)
            addFirst(angelicRepo)
        }
    }

    promoteAngelicRepo()
    whenObjectAdded {
        promoteAngelicRepo()
    }
}

gradle.allprojects {
    repositories.keepAngelicMavenFirst()
    buildscript.repositories.keepAngelicMavenFirst()
}

// commonmark 0.22+ targets Java 11. Transform these dependencies to Java 8;
// VintageResourcify itself stays on the normal Jabel/Java 8 build path.
plugins.apply(xyz.wagyourtail.jvmdg.gradle.JVMDowngraderPlugin::class.java)
val downgradedCommonmark = configurations.create("downgradedCommonmark") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
for (module in listOf("commonmark", "commonmark-ext-gfm-tables")) {
    val coordinate = "org.commonmark:$module:0.29.0"
    dependencies.add(downgradedCommonmark.name, coordinate)
    dependencies.add("compileOnly", coordinate)
}
extensions.configure<xyz.wagyourtail.jvmdg.gradle.JVMDowngraderExtension>("jvmdg") {
    downgradeTo.set(JavaVersion.VERSION_1_8)
    dg(downgradedCommonmark, shade = true)
}
dependencies.add("shadowImplementation", files(downgradedCommonmark))

val curseForgeLimitedMessage =
    "This CurseForge build disables user-configured platforms. Additional providers require an addon mod."
val configuredCurseForgeProjectId = providers.gradleProperty("curseForgeProjectId")
    .orNull
    ?.trim()
    .orEmpty()
val configuredCurseForgeRelations = providers.gradleProperty("curseForgeRelations")
    .orNull
    ?.trim()
    .orEmpty()
val configuredCurseForgeEnvironments = providers.gradleProperty("curseForgeEnvironments")
    .getOrElse("client,server")
    .split(",")
    .map { environment ->
        when (environment.trim().lowercase()) {
            "client" -> "Client"
            "server" -> "Server"
            else -> error("Invalid CurseForge environment: $environment")
        }
    }
val configuredMinecraftVersion = providers.gradleProperty("minecraftVersion")
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: "1.7.10"
val configuredUsesMixins = providers.gradleProperty("usesMixins")
    .orNull
    ?.trim()
    ?.equals("true", ignoreCase = true) == true

extensions.findByType<GTNHGradlePlugin.GTNHExtension>()
    ?.configuration
    ?.curseForgeProjectId = ""

val sourceSets = extensions.getByType<SourceSetContainer>()
val mainSourceSet = sourceSets.named("main").get()
val curseForgeReplacementSourceSet = sourceSets.create("curseforgeReplacement") {
    java.srcDir("src/curseforge/java")
    resources.setSrcDirs(emptyList<String>())
    compileClasspath = mainSourceSet.compileClasspath + mainSourceSet.output
    runtimeClasspath = output + compileClasspath
}

tasks.named<JavaCompile>(curseForgeReplacementSourceSet.compileJavaTaskName).configure {
    sourceCompatibility = tasks.named<JavaCompile>("compileJava").get().sourceCompatibility
    targetCompatibility = tasks.named<JavaCompile>("compileJava").get().targetCompatibility
    options.encoding = "UTF-8"
    options.annotationProcessorPath = configurations.named("annotationProcessor").get()
}

val curseForgeMcmodInfoFile = layout.buildDirectory.file("generated/curseforgeResources/mcmod.info")
val generateCurseForgeMcmodInfo = tasks.register<GenerateCurseForgeMcmodInfoTask>("generateCurseForgeMcmodInfo") {
    // The expanded mcmod.info, from processMcmodInfo on gtnhgradle 2.0.36 and newer and from processResources before
    inputFile.from(mainSourceSet.output.asFileTree.matching { include("mcmod.info") })
    outputFile.set(curseForgeMcmodInfoFile)
    limitedMessage.set(curseForgeLimitedMessage)
}

val curseForgeJar = tasks.register<Jar>("curseForgeJar") {
    group = "build"
    description = "Assembles a CurseForge-specific dev jar with configured platforms disabled and addon providers enabled."

    val normalJar = tasks.named<AbstractArchiveTask>("shadowJar")

    dependsOn(normalJar, tasks.named(curseForgeReplacementSourceSet.classesTaskName), generateCurseForgeMcmodInfo)
    archiveClassifier.set("curseforge-dev")
    manifest {
        attributes(
            "FMLCorePluginContainsFMLMod" to "true",
            "FMLCorePlugin" to "industries.angelic.vintageresourcify.core.EarlyMixinLoader",
            "TweakClass" to "org.spongepowered.asm.launch.MixinTweaker",
            "MixinConfigs" to "mixins.vintage-resourcify.json",
            "ForceLoadAsMod" to "true",
        )
    }

    from(normalJar.map { zipTree(it.archiveFile.get().asFile) }) {
        exclude(
            "META-INF/MANIFEST.MF",
            "mcmod.info",
            "industries/angelic/vintageresourcify/config/ConfiguredPlatforms*.class",
            "industries/angelic/vintageresourcify/services/DistributionPolicy.class",
        )
    }
    from(curseForgeReplacementSourceSet.output.classesDirs) {
        include(
            "industries/angelic/vintageresourcify/config/ConfiguredPlatforms.class",
            "industries/angelic/vintageresourcify/services/DistributionPolicy.class",
        )
    }
    from(curseForgeMcmodInfoFile)
}

val reobfCurseForgeJar = tasks.named<ReobfuscatedJar>("reobfCurseForgeJar") {
    archiveClassifier.set("curseforge")
    getExtraSrgFiles().from(layout.buildDirectory.file("tmp/mixins/mixins.srg"))
}

tasks.named("assemble").configure {
    dependsOn(reobfCurseForgeJar)
}

if (configuredCurseForgeProjectId.isNotEmpty()) {
    plugins.apply(CurseForgeGradlePlugin::class.java)

    val changelogFile = file(System.getenv("CHANGELOG_FILE") ?: "CHANGELOG.md")
    val existingCurseForgeArtifact = providers.gradleProperty("curseForgeArtifact").orNull?.let { file(it) }
    if (existingCurseForgeArtifact != null) {
        require(existingCurseForgeArtifact.name.endsWith("-curseforge.jar")) {
            "A CurseForge-only retry must use the released -curseforge.jar artifact"
        }
    }
    val modVersionProvider = providers.provider {
        val extras = extensions.extraProperties
        if (extras.has("modVersion")) {
            extras.get("modVersion").toString()
        } else {
            version.toString()
        }
    }

    val publishCurseforge = tasks.register<TaskPublishCurseForge>("publishCurseforge") {
        group = "publishing"
        description = "Publishes the CurseForge-specific VintageResourcify jar to CurseForge."
        if (existingCurseForgeArtifact == null) {
            dependsOn(reobfCurseForgeJar)
        }

        apiToken = providers.environmentVariable("CURSEFORGE_TOKEN")
        debugMode = providers.gradleProperty("curseForgeDryRun").map { it.toBoolean() }.getOrElse(false)
        disableVersionDetection()
        val artifact = upload(
            configuredCurseForgeProjectId,
            existingCurseForgeArtifact ?: reobfCurseForgeJar.flatMap { it.archiveFile }
        )
        if (changelogFile.exists()) {
            artifact.changelogType = "markdown"
            artifact.changelog = changelogFile
        }
        artifact.releaseType = modVersionProvider.map { if (it.endsWith("-pre")) "beta" else "release" }
        artifact.addGameVersion(configuredMinecraftVersion, "Forge")
        artifact.addModLoader("Forge")
        configuredCurseForgeEnvironments.forEach { artifact.addEnvironment(it) }

        configuredCurseForgeRelations.split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { relation ->
                val parts = relation.split(":", limit = 2)
                if (parts.size == 2) {
                    artifact.addRelation(parts[1], parts[0])
                }
            }
        if (configuredUsesMixins) {
            artifact.addRelation("unimixins", "requiredDependency")
        }
    }

    if (providers.environmentVariable("CURSEFORGE_TOKEN").orNull != null) {
        tasks.named("publish").configure {
            dependsOn(publishCurseforge)
        }
    }
}

tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>().configureEach {
    relocate("org.commonmark", "industries.angelic.vintageresourcify.libs.commonmark")
}

// ktfmt (the Kotlin formatter spotless uses) crashes on JDK 25 with
// NoClassDefFoundError com.facebook.ktfmt.format.Parser because of how
// ktfmt initialises its kotlinx-coroutines fork. Disable just the Kotlin
// step so spotlessApply works for everything else.
tasks.matching { it.name == "spotlessKotlin" || it.name == "spotlessKotlinApply" || it.name == "spotlessKotlinCheck" || it.name == "spotlessKotlinDiagnose" }
    .configureEach { enabled = false }

tasks.withType<JavaExec>().configureEach {
    if (name.startsWith("runServer")) {
        doFirst("resourcifyStripClientOnlyMods") {
            classpath = classpath.filter { file ->
                val n = file.name
                !n.contains("ModularUI2", ignoreCase = true) &&
                    !n.contains("angelica", ignoreCase = true)
            }
        }
    }
}

// Exercise the public API against the same replacement classes packaged for CurseForge.
tasks.register<Test>("testCurseForgeApi") {
    group = "verification"
    description = "Tests addon registration and download policy in the CurseForge distribution."
    dependsOn(tasks.named(curseForgeReplacementSourceSet.classesTaskName), tasks.named("testClasses"))
    testClassesDirs = sourceSets.named("test").get().output.classesDirs
    classpath = curseForgeReplacementSourceSet.output + sourceSets.named("test").get().runtimeClasspath
    systemProperty("resourcify.test.curseforge", "true")
    include(
        "**/ProviderApiTest.class",
        "**/DownloadManagerTest.class",
        "**/ModrinthProviderTest.class",
        "**/CurseForgeProviderTest.class",
    )
}

tasks.named("check").configure {
    dependsOn("testCurseForgeApi")
}

tasks.withType<Test>().configureEach {
    // Configuration and install-index tests must not read or create the developer's config.
    val testWorkDir = layout.buildDirectory.dir("test-work/$name")
    doFirst {
        testWorkDir.get().asFile.mkdirs()
        workingDir(testWorkDir.get().asFile)
    }
}
