plugins {
    java
    kotlin("jvm") version "2.5.0"
}

group = "info.xcharlottex"
version = "0.18.1"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    // the server already has netty, it's only needed to build
    compileOnly("io.netty:netty-transport:4.1.118.Final")
    testImplementation("io.netty:netty-transport:4.1.118.Final")
    testImplementation("io.papermc.paper:paper-api:26.3.build.+")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    val props = mapOf("version" to version, "kotlin" to kotlin.coreLibrariesVersion)
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}
