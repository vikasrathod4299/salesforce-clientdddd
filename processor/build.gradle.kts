description = "JSR 269 annotation processor generating SOQL metamodels and the model registry."

dependencies {
    implementation(project(":core"))
    implementation(libs.javapoet)
    compileOnly(libs.auto.service.annotations)
    annotationProcessor(libs.auto.service)
    // Tests reference the processor class, whose @AutoService annotation must resolve under -Werror.
    testCompileOnly(libs.auto.service.annotations)
    testImplementation(libs.compile.testing)
}

// compile-testing's source-equivalence checks use javac internals.
tasks.test {
    jvmArgs(listOf("api", "code", "file", "main", "parser", "tree", "util").map {
        "--add-exports=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED"
    })
}
