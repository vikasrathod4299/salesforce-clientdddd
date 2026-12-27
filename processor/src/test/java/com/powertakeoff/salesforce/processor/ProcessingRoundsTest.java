package com.powertakeoff.salesforce.processor;

import com.google.testing.compile.Compilation;
import com.powertakeoff.salesforce.soql.Soql;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;
import com.powertakeoff.salesforce.soql.model.RelationshipDescriptor;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.tools.JavaFileObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.powertakeoff.salesforce.processor.TestCompiler.compile;
import static com.powertakeoff.salesforce.processor.TestCompiler.source;
import static org.assertj.core.api.Assertions.assertThat;

/** Multi-round processing, the registry package option and DTOs from already-compiled jars. */
class ProcessingRoundsTest {

    /** Generates an {@code @SObject} DTO in the first round, as another annotation processor might. */
    static final class DtoGeneratingProcessor extends AbstractProcessor {
        private boolean done;

        @Override
        public Set<String> getSupportedAnnotationTypes() {
            return Set.of("*");
        }

        @Override
        public SourceVersion getSupportedSourceVersion() {
            return SourceVersion.latestSupported();
        }

        @Override
        public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
            if (!done) {
                done = true;
                try {
                    JavaFileObject file = processingEnv.getFiler().createSourceFile("test.gen.RecordType");
                    try (Writer w = file.openWriter()) {
                        w.write("""
                                package test.gen;

                                import com.powertakeoff.salesforce.soql.annotation.SField;
                                import com.powertakeoff.salesforce.soql.annotation.SObject;

                                @SObject("RecordType")
                                public record RecordType(@SField("DeveloperName") String developerName) {}
                                """);
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            return false;
        }
    }

    @Test
    void dtosFromLaterRoundsAndDeferredReferencesLandInOneIndex(@TempDir Path dir) throws Exception {
        JavaFileObject account = source("test.gen.app.Account",
                "package test.gen.app;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "import test.gen.RecordType;",
                "",
                "@SObject(\"Account\")",
                "public record Account(",
                "        @SField(\"Name\") String name,",
                "        @SParent(\"RecordType\") RecordType recordType) {",
                "}");

        Compilation compilation = TestCompiler.compiler(List.of(), new DtoGeneratingProcessor()).compile(account);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.gen.RecordType_");
        assertThat(compilation).generatedSourceFile("test.gen.app.Account_");
        assertThat(compilation).generatedSourceFile("test.gen."
                + IndexGenerator.defaultSimpleName(List.of("test.gen.RecordType", "test.gen.app.Account")));
        try (URLClassLoader loader = TestCompiler.classLoader(TestCompiler.writeClassOutput(compilation, dir))) {
            SalesforceModelRegistry registry = SalesforceModelRegistry.load(loader);
            assertThat(registry.sobjects()).extracting(SObjectDescriptor::sobjectName)
                    .containsExactly("RecordType", "Account");
            assertThat(registry.find("Account").orElseThrow().parents()).containsExactly(new RelationshipDescriptor(
                    "recordType", "RecordType", loader.loadClass("test.gen.RecordType"), "RecordType"));
        }
    }

    @Test
    void registryPackageOptionOverridesTheCommonPackage(@TempDir Path dir) throws IOException {
        Compilation compilation = compile(List.of("-Asoql.registry.package=com.example.registry"), Fixtures.crm());

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("com.example.registry." + Fixtures.CRM_INDEX);
        TestCompiler.writeClassOutput(compilation, dir);
        assertThat(Files.readString(dir.resolve(IndexGenerator.SERVICE_FILE)))
                .isEqualTo("com.example.registry." + Fixtures.CRM_INDEX + "\n");
    }

    @Test
    void indexGoesIntoTheUnnamedPackageWhenThereIsNoCommonPackage(@TempDir Path dir) throws Exception {
        JavaFileObject a = source("alpha.A",
                "package alpha;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"A__c\") public record A(@SField(\"Id\") String id) {}");
        JavaFileObject b = source("beta.B",
                "package beta;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"B__c\") public record B(@SField(\"Id\") String id) {}");

        Compilation compilation = compile(a, b);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile(IndexGenerator.defaultSimpleName(List.of("alpha.A", "beta.B")));
        try (URLClassLoader loader = TestCompiler.classLoader(TestCompiler.writeClassOutput(compilation, dir))) {
            assertThat(SalesforceModelRegistry.load(loader).sobjects()).extracting(SObjectDescriptor::sobjectName)
                    .containsExactly("A__c", "B__c");
        }
    }

    @Test
    void registryClassOptionSetsTheIndexName(@TempDir Path dir) throws IOException {
        Compilation compilation = compile(List.of("-Asoql.registry.class=CrmModel"), Fixtures.crm());

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.crm.CrmModel");
        TestCompiler.writeClassOutput(compilation, dir);
        assertThat(Files.readString(dir.resolve(IndexGenerator.SERVICE_FILE))).isEqualTo("test.crm.CrmModel\n");

        assertThat(compile(List.of("-Asoql.registry.class=not valid"), Fixtures.crm())).hadErrorContaining(
                "invalid -Asoql.registry.class value 'not valid': must be a valid Java class name");
        assertThat(compile(List.of("-Asoql.registry.class=class"), Fixtures.crm())).failed();
    }

    @Test
    void indexNameDependsOnlyOnTheSetOfDtos() {
        assertThat(IndexGenerator.defaultSimpleName(List.of("a.X", "b.Y")))
                .isEqualTo(IndexGenerator.defaultSimpleName(List.of("b.Y", "a.X")))
                .isNotEqualTo(IndexGenerator.defaultSimpleName(List.of("a.X")))
                .matches("SalesforceModelIndex_[0-9a-f]{8}");
    }

    @Test
    void twoJarsWithDtosInTheSamePackageBothRegister(@TempDir Path dir) throws Exception {
        JavaFileObject first = source("com.acme.model.First",
                "package com.acme.model;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"First__c\") public record First(@SField(\"Id\") String id) {}");
        JavaFileObject second = source("com.acme.model.Second",
                "package com.acme.model;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"Second__c\") public record Second(@SField(\"Id\") String id) {}");
        Compilation one = compile(first);
        Compilation two = compile(second);
        assertThat(one).succeededWithoutWarnings();
        assertThat(two).succeededWithoutWarnings();
        Path jar1 = TestCompiler.writeClassOutput(one, Files.createDirectories(dir.resolve("one")));
        Path jar2 = TestCompiler.writeClassOutput(two, Files.createDirectories(dir.resolve("two")));

        try (URLClassLoader loader = TestCompiler.classLoader(jar1, jar2)) {
            assertThat(SalesforceModelRegistry.load(loader).sobjects()).extracting(SObjectDescriptor::sobjectName)
                    .containsExactlyInAnyOrder("First__c", "Second__c");
        }
    }

    @Test
    void noIndexWithoutSObjectTypes() {
        JavaFileObject plain = source("test.none.Plain", "package test.none;", "public record Plain(String id) {}");

        Compilation compilation = compile(plain);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation.generatedSourceFiles()).isEmpty();
    }

    @Test
    void parentTargetFromAnAlreadyCompiledJarUsesItsExistingMetamodel(@TempDir Path dir) throws Exception {
        JavaFileObject owner = source("test.lib.Owner",
                "package test.lib;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"User\")",
                "public record Owner(@SField(\"Id\") String id, @SField(\"Name\") String name,",
                "        @SField(\"Status__c\") Status status) {",
                "    public enum Status { @SValue(\"Active\") ACTIVE, UNKNOWN }",
                "}");
        Compilation library = compile(owner);
        assertThat(library).succeededWithoutWarnings();
        Path libClasses = TestCompiler.writeClassOutput(library, Files.createDirectories(dir.resolve("lib")));

        JavaFileObject account = source("test.app.Account",
                "package test.app;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "import java.util.List;",
                "import test.lib.Owner;",
                "@SObject(\"Account\")",
                "public record Account(@SField(\"Name\") String name,",
                "        @SField(\"Owner_Status__c\") Owner.Status ownerStatus,",
                "        @SParent(\"Owner\") Owner owner,",
                "        @SChildren(\"Owners__r\") List<Owner> owners) {}");
        Compilation app = TestCompiler.compiler(List.of())
                .withClasspath(TestCompiler.classpathWith(libClasses))
                .compile(account);

        assertThat(app).succeededWithoutWarnings();
        assertThat(app).generatedSourceFile("test.app."
                + IndexGenerator.defaultSimpleName(List.of("test.app.Account")));
        Path appClasses = TestCompiler.writeClassOutput(app, Files.createDirectories(dir.resolve("app")));
        try (URLClassLoader loader = TestCompiler.classLoader(libClasses, appClasses)) {
            SalesforceModelRegistry registry = SalesforceModelRegistry.load(loader);
            assertThat(registry.sobjects()).extracting(d -> d.dtoType().getName())
                    .containsExactlyInAnyOrder("test.lib.Owner", "test.app.Account");
            Class<?> ownerClass = loader.loadClass("test.lib.Owner");
            SObjectDescriptor descriptor = registry.find(loader.loadClass("test.app.Account")).orElseThrow();
            assertThat(descriptor.parents())
                    .containsExactly(new RelationshipDescriptor("owner", "Owner", ownerClass, "User"));
            assertThat(descriptor.children())
                    .containsExactly(new RelationshipDescriptor("owners", "Owners__r", ownerClass, "User"));
            assertThat(descriptor.field("Owner_Status__c").orElseThrow().elementType())
                    .isEqualTo(loader.loadClass("test.lib.Owner$Status"));

            SObjectPath<Object, Object> root = staticField(loader.loadClass("test.app.Account_"), "account");
            Object ownerPath = root.getClass().getMethod("owner").invoke(root);
            assertThat(ownerPath.getClass().getName()).isEqualTo("test.lib.Owner_");
            StringField<Object> ownerName = field(ownerPath, "name");
            StringField<Object> name = field(root, "name");
            assertThat(Soql.from(root).select(name, ownerName).where(ownerName.eq("O'Neil")).toSoql())
                    .isEqualTo("SELECT Name, Owner.Name FROM Account WHERE Owner.Name = 'O\\'Neil'");
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T staticField(Class<?> type, String name) throws ReflectiveOperationException {
        return (T) type.getField(name).get(null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) throws ReflectiveOperationException {
        return (T) target.getClass().getField(name).get(target);
    }
}
