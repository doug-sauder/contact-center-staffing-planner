plugins {
    java
    checkstyle
    id("com.github.spotbugs") version "6.5.15"
    id("com.gradleup.shadow") version "9.2.2"
}

group = "ccsim"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    // Runtime: Parquet writing, JSON, command line (plan.md "Runtime Dependencies").
    // parquet-hadoop needs Hadoop classes; the client-api/runtime pair is the smallest
    // supported set (shaded, so it brings no transitive dependency conflicts).
    implementation("org.apache.parquet:parquet-hadoop:1.18.2")
    implementation("org.apache.hadoop:hadoop-client-api:3.4.3")
    runtimeOnly("org.apache.hadoop:hadoop-client-runtime:3.4.3")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.23.1")
    implementation("info.picocli:picocli:4.7.7")

    // Test: JUnit, AssertJ, jqwik (property tests), DuckDB (reads Event History),
    // commons-math3 (reference distributions for statistical tests).
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testImplementation("net.jqwik:jqwik:1.10.2")
    testImplementation("org.duckdb:duckdb_jdbc:2.0.1.0")
    testImplementation("org.apache.commons:commons-math3:3.6.1")
}

// --- Static analysis (constitution quality gates): warnings are errors, no suppressions ---

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    options.encoding = "UTF-8"
}

checkstyle {
    toolVersion = "14.5.0"
    configFile = file("config/checkstyle/checkstyle.xml")
    maxWarnings = 0
}

spotbugs {
    toolVersion = "4.10.5"
}

// --- Tests: the statistical tag runs only under statisticalTest ---

val statisticalTag = "statistical"

// DuckDB loads a native library; allowing it explicitly avoids a JDK 25 warning in test output.
tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.test {
    useJUnitPlatform {
        excludeTags(statisticalTag)
    }
    // No tests exist yet (Phase 1). Remove once Phase 2 adds the first tests.
    failOnNoDiscoveredTests = false
}

val statisticalTest by tasks.registering(Test::class) {
    description = "Runs only the statistical tests (JUnit tag '$statisticalTag')."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags(statisticalTag)
    }
    // No statistical tests exist until US2 (T045).
    failOnNoDiscoveredTests = false
}

// --- Packaging: one runnable JAR, build/libs/ccsim.jar ---

tasks.shadowJar {
    archiveBaseName = "ccsim"
    archiveClassifier = ""
    archiveVersion = ""
    mergeServiceFiles()
    manifest {
        attributes["Main-Class"] = "ccsim.cli.Main"
    }
}

tasks.jar {
    // The plain library JAR must not collide with the runnable one.
    archiveClassifier = "plain"
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}

// --- Traceability: every test names the requirements it covers (see gradle/traceability.gradle.kts) ---

apply(from = "gradle/traceability.gradle.kts")
