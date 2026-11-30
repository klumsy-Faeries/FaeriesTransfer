plugins {
    java
}

group = "com.faeries"
version = "1.0.0"
description = "Turn in Nexo cosmetics for Cosmetic Coins and spend them in a configurable shop."

val paperApiVersion: String by project
val pluginApiVersion: String by project
val nexoVersion: String by project
val placeholderApiVersion: String by project
val hikariVersion: String by project
val mariadbDriverVersion: String by project
val mysqlDriverVersion: String by project

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.nexomc.com/releases")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly("com.nexomc:nexo:$nexoVersion") { isTransitive = false }
    compileOnly("me.clip:placeholderapi:$placeholderApiVersion") { isTransitive = false }
    compileOnly("com.zaxxer:HikariCP:$hikariVersion")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 25
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "apiVersion" to pluginApiVersion,
        "hikariVersion" to hikariVersion,
        "mariadbDriverVersion" to mariadbDriverVersion,
        "mysqlDriverVersion" to mysqlDriverVersion,
    )
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
    }
}

tasks.jar {
    archiveFileName = "CosmeticCoins-${project.version}.jar"
}
