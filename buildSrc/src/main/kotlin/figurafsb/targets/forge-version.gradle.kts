/**
 * forge, versioned
 * --------------
 *
 * Forge loader & api & Minecraft
 */

package figurafsb.targets

import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import figurafsb.Names.Companion.names
import figurafsb.asNullable
import figurafsb.configurator.FSBPlatform
import figurafsb.configurator.OptionsExt
import figurafsb.proc.Templater
import figurafsb.proc.shadowDefaults
import figurafsb.versioning.dependencyContext
import figurafsb.versioning.versionFor
import libs
import net.fabricmc.loom.task.RemapJarTask

plugins {
    id("figurafsb.minecraft")
}

the<OptionsExt>().apply {
    minecraft {
        platform = FSBPlatform.FORGE

        plain(":common:any")
        plain(":forge:any")
        plain(":fsb-api", noPrefix = true)
    }
}.adapt {
    val opt = reify()
    val ver = opt.minecraft?.minecraftVersion
        ?: throw IllegalStateException("need Minecraft configuration on forge-version")
    if (ver != "1.16.5") this.minecraft {
        plain(":common:modernish")
    }
}

fun String.property() = providers.gradleProperty(this)

val snapshot: String? by "snapshot".property().asNullable

the<OptionsExt>().then {
    val mc = it.minecraft!!
    architectury {
        platformSetupLoomIde()
        forge()
    }

    loom {
        forge {
            mixinConfig("figura-fsb.mixins.json")
            mixinConfig("figura-fsb-common.mixins.json")
        }
    }

    val version = versionFor(mc.minecraftVersion)

    val template = extra["template"] as Templater
    @Suppress("UNCHECKED_CAST") val upstreamConfigurations =
        extra["upstreamConfigurations"] as MutableMap<String, String>
    @Suppress("UNCHECKED_CAST") val plainConfigurations =
        extra["plainConfigurations"] as MutableMap<String, String>

    configurations {
        afterEvaluate { // wait for loom
            named("developmentForge") {
                extendsFrom(
                    *(upstreamConfigurations + plainConfigurations).values.map { named(it) }.toTypedArray()
                )
            }
        }
    }

    dependencies {
        version.dependencyContext { d ->
            "forge"(d.forgeLoader()) // it doesn't resolve. sorry :/

            libs.mixinExtras.forge.let { dep ->
                include(dep)
                implementation(dep)
            }
            libs.mixinExtras.common.let { dep ->
                compileOnly(dep)
                annotationProcessor(dep)
            }
        }
    }

    val names = project.names()
    project.version = names.version(mc.minecraftVersion)
    project.group = names.forgeGroup

    val componentShadowJar = tasks.register<ShadowJar>("componentShadowJar") {
        shadowDefaults(template)
        exclude("architectury.common.json")

        description = "this + forge-any"
        from(sourceSets.main.map { i -> i.output })
        configurations.add(project.configurations.named("upstreamForgeAny"))
        configurations.add(project.configurations.named("includedResources"))
        archiveClassifier = "component-shadow"
    }

    val remapComponentJar = tasks.register<RemapJarTask>("remapComponentJar") {
        description = "remap the classes in this project only (non-shadow)"

        dependsOn(componentShadowJar)
        inputFile = componentShadowJar.get().archiveFile
        archiveClassifier = "component"
    }

    publishing {
        publications {
            register("maven", MavenPublication::class) {
                artifactId = "${names.artifactRoot}-forge"

                val remapJar = tasks.named<RemapJarTask>("remapJar")
                artifact(remapJar) {
                    builtBy(remapJar)
                    classifier = ""
                }

                artifact(remapComponentJar) {
                    builtBy(remapComponentJar)
                    classifier = "component"
                }

                val sourcesJar = tasks.named<Jar>("sourcesJar")
                artifact(sourcesJar) {
                    builtBy(sourcesJar)
                    classifier = "sources"
                }
            }
        }
    }
}
