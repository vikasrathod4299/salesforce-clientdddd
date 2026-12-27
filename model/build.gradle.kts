description = "Shared, hand-written Salesforce DTOs for powertakeoff; metamodels generated at build time."

dependencies {
    api(project(":core"))
    annotationProcessor(project(":processor"))
    testImplementation(project(":client"))
    testRuntimeOnly("ch.qos.logback:logback-classic")
}

// Live drift check against a real org: ./gradlew :model:schemaTest (needs SF_* env vars)
tasks.register<Test>("schemaTest") {
    description = "Validates the model against a live Salesforce org via describe."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    // The root build excludes this tag from every Test task; reset that here.
    useJUnitPlatform {
        excludeTags = mutableSetOf()
        includeTags("salesforce-schema")
    }
    // Depends on the live org, not only on inputs: never consider it up to date.
    outputs.upToDateWhen { false }
    testLogging { showStandardStreams = true }
}
