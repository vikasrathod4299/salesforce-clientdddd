description = "Salesforce REST client: auth, token lifecycle, SoqlTemplate, pagination, schema validation."

dependencies {
    api(project(":core"))
    api("org.springframework:spring-web")
    implementation("com.fasterxml.jackson.core:jackson-databind")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")
    implementation("org.slf4j:slf4j-api")
    testImplementation(libs.wiremock)
    testImplementation("ch.qos.logback:logback-classic")
}
