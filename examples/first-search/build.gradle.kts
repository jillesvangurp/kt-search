plugins {
    application
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
}

repositories {
    mavenCentral()
    maven("https://maven.tryformation.com/releases") {
        content { includeGroup("com.jillesvangurp") }
    }
}

dependencies {
    implementation("com.jillesvangurp:search-client:2.10.2")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

application {
    mainClass.set("example.FirstSearchKt")
}
