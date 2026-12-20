plugins {
    java
}

group = "com.suebern"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.nexomc.com/releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.5-R0.1-SNAPSHOT")
    compileOnly("com.zaxxer:HikariCP:6.3.0")
    compileOnly("org.xerial:sqlite-jdbc:3.49.1.0")
    compileOnly("com.nexomc:nexo:1.20.1")
    compileOnly("org.jetbrains:annotations:26.0.2")
    // Resource-pack mode: BetterModel's per-pixel limb models (MIT). Packed inside the jar; gson and fastutil come with the server.
    implementation("io.github.toxicity188:dynamicuv:1.2.2") { isTransitive = false }
    compileOnly("it.unimi.dsi:fastutil:8.5.18")
    compileOnly("io.netty:netty-transport:4.1.118.Final")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.papermc.paper:paper-api:1.21.5-R0.1-SNAPSHOT")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(21)
    options.compilerArgs.add("-Xlint:all")
}

tasks.processResources {
    filesMatching("paper-plugin.yml") { expand("version" to project.version) }
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName.set("Kinemote.jar")
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
