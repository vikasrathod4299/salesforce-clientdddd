rootProject.name = "salesforce-client"

include("core", "processor", "client", "model", "spring-boot-starter")

dependencyResolutionManagement {
    repositories { mavenCentral() }
}
