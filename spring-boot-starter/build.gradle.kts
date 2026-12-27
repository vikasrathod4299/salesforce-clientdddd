description = "Spring Boot auto-configuration for the Salesforce SOQL client."

dependencies {
    api(project(":client"))
    api(project(":model"))
    api("org.springframework.boot:spring-boot-autoconfigure")
    compileOnly("org.springframework.boot:spring-boot-actuator")
    // Annotations referenced by actuator class files; needed only so javac -Werror can read them.
    compileOnly("com.fasterxml.jackson.core:jackson-annotations")
    testCompileOnly("com.fasterxml.jackson.core:jackson-annotations")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-actuator")
    testImplementation(libs.wiremock)
}

// Lets the configuration processor merge META-INF/additional-spring-configuration-metadata.json.
tasks.named<JavaCompile>("compileJava") {
    inputs.files(tasks.named("processResources"))
}
