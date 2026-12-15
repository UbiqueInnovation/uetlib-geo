plugins {
    kotlin("multiplatform")
    `maven-publish`
}

group = "ch.uetlib"
version = providers.gradleProperty("libraryVersion").get()

repositories {
    mavenCentral()
}

kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()
    iosX64()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Maven's reactor resolves project dependencies from target/classes before packaging.
val jvmJar = tasks.named<Jar>("jvmJar")
tasks.register<Sync>("copyJvmClassesForMaven") {
    group = "build"
    description = "Copies JVM classes to the Maven output directory."
    dependsOn(jvmJar)
    from(jvmJar.map { zipTree(it.archiveFile) })
    into(providers.gradleProperty("mavenOutputDirectory").orElse(layout.projectDirectory.dir("target/classes").asFile.absolutePath))
}
