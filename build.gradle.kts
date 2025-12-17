plugins {
    kotlin("jvm") version "2.1.21"
    kotlin("plugin.serialization") version "2.1.21"
    id("application")
}

group = "com.example"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
    
    // Cassandra driver
    implementation("com.datastax.oss:java-driver-core:4.15.0")
    implementation("com.datastax.oss:java-driver-query-builder:4.15.0")
    
    // Kotlin coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.5.1")
    
    // Libraries for data generation
    implementation("com.github.javafaker:javafaker:1.0.2")
    
    // Metrics
    implementation("io.dropwizard.metrics:metrics-core:4.2.18")
    
    // Charting for result visualization
    implementation("org.jfree:jfreechart:1.5.4")
    
    // Logging
    implementation("ch.qos.logback:logback-classic:1.4.11")
    implementation("org.slf4j:slf4j-api:2.0.9")
    
    // CLI parsing
    implementation("com.github.ajalt.clikt:clikt:3.5.2")
}

tasks.test {
    useJUnitPlatform()
}
kotlin {
    jvmToolchain(17)
}

// Set the main class for running the application
tasks.named<JavaExec>("run") {
    mainClass.set("com.hydro.HydroCassandraBenchmarkKt")
}

// Define additional applications for the tools
tasks.register<JavaExec>("runGenerator") {
    group = "application"
    description = "Run the data generator tool"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.hydro.tools.DataGeneratorToolKt")
    standardInput = System.`in`
}

tasks.register<JavaExec>("runQuery") {
    group = "application"
    description = "Run the data query tool"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.hydro.tools.DataQueryToolKt")
    standardInput = System.`in`
}