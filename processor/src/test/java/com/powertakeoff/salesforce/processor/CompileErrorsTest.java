package com.powertakeoff.salesforce.processor;

import com.google.testing.compile.Compilation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import java.nio.file.Path;
import java.util.List;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.powertakeoff.salesforce.processor.TestCompiler.compile;
import static com.powertakeoff.salesforce.processor.TestCompiler.source;
import static org.assertj.core.api.Assertions.assertThat;

/** Every compile-time error, with its message and the element it is reported on. */
class CompileErrorsTest {

    private static final String IMPORTS = "import com.powertakeoff.salesforce.soql.annotation.*; import java.util.*;";

    /** A one-file DTO {@code test.err.Dto} whose body lines are given. */
    private static JavaFileObject dto(String... lines) {
        String[] all = new String[lines.length + 2];
        all[0] = "package test.err;";
        all[1] = IMPORTS;
        System.arraycopy(lines, 0, all, 2, lines.length);
        return source("test.err.Dto", all);
    }

    private static final JavaFileObject NOT_AN_SOBJECT = source("test.err.Plain",
            "package test.err;",
            "public record Plain(String id) {}");

    private static final JavaFileObject TARGET = source("test.err.Target",
            "package test.err;",
            "import com.powertakeoff.salesforce.soql.annotation.*;",
            "@SObject(\"Target__c\")",
            "public record Target(@SField(\"Id\") String id) {}");

    private static void assertSingleError(Compilation compilation, JavaFileObject file, String message, String line) {
        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(message).inFile(file).onLineContaining(line);
        assertThat(compilation.errors()).hasSize(1);
    }

    @Test
    void duplicateFieldApiName() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Name\") String name,",
                "    @SField(\"NAME\") String otherName) {}");

        assertSingleError(compile(file), file,
                "duplicate @SField API name 'NAME' (already used by member 'name')", "otherName");
    }

    @ParameterizedTest
    @ValueSource(strings = {"java.util.UUID", "char", "float", "Float", "String[]", "Set<String>", "List<Integer>",
            "Map<String, String>", "java.time.LocalDateTime", "Short", "java.math.BigInteger"})
    void unsupportedType(String type) {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Value__c\") " + type + " value) {}");

        assertSingleError(compile(file), file,
                "unsupported type " + expandedTypeName(type) + " for @SField; supported types are "
                        + ModelExtractor.SUPPORTED_TYPES, " value)");
    }

    private static String expandedTypeName(String type) {
        return switch (type) {
            case "Float", "Short" -> "java.lang." + type;
            case "String[]" -> "java.lang.String[]";
            case "Set<String>" -> "java.util.Set<java.lang.String>";
            case "List<Integer>" -> "java.util.List<java.lang.Integer>";
            case "Map<String, String>" -> "java.util.Map<java.lang.String,java.lang.String>";
            default -> type;
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"Set<Target>", "Target", "Collection<Target>", "List<? extends Target>"})
    void childrenNotOnList(String type) {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SChildren(\"Targets__r\") " + type + " targets) {}");

        assertSingleError(compile(file, TARGET), file,
                "@SChildren must be declared as List<T> where T is an @SObject type", "targets)");
    }

    @Test
    void parentTargetNotAnSObject() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SParent(\"Plain__r\") Plain plain) {}");

        assertSingleError(compile(file, NOT_AN_SOBJECT), file,
                "@SParent target test.err.Plain is not an @SObject type", "plain)");
    }

    @Test
    void parentTargetOfUnsupportedKind() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SParent(\"Owner\") String owner) {}");

        assertSingleError(compile(file), file,
                "@SParent target java.lang.String is not an @SObject type", "owner)");
    }

    @Test
    void childTargetNotAnSObject() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SChildren(\"Plains__r\") List<Plain> plains) {}");

        assertSingleError(compile(file, NOT_AN_SOBJECT), file,
                "@SChildren target test.err.Plain is not an @SObject type", "plains)");
    }

    @Test
    void picklistEnumWithoutUnknown() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Status__c\") Dto.Status status) {",
                "  public enum Status { OPEN, CLOSED }",
                "}");

        assertSingleError(compile(file), file,
                "picklist enum test.err.Dto.Status must declare an UNKNOWN constant", "status)");
    }

    @Test
    void multiPicklistEnumWithoutUnknown() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Statuses__c\") Set<Dto.Status> statuses) {",
                "  public enum Status { OPEN, CLOSED }",
                "}");

        assertSingleError(compile(file), file,
                "picklist enum test.err.Dto.Status must declare an UNKNOWN constant", "statuses)");
    }

    @Test
    void picklistEnumWithDuplicateValues() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Status__c\") Dto.Status status) {",
                "  public enum Status { @SValue(\"Open\") OPEN, @SValue(\"Open\") REOPENED, UNKNOWN }",
                "}");

        assertSingleError(compile(file), file,
                "picklist enum test.err.Dto.Status maps both OPEN and REOPENED to the value 'Open'", "status)");
    }

    @Test
    void picklistEnumNotAccessibleFromMetamodel() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Status__c\") Dto.Status status) {",
                "  private enum Status { OPEN, UNKNOWN }",
                "}");

        Compilation compilation = compile(file);

        assertThat(compilation).hadErrorContaining(
                "type test.err.Dto.Status is not accessible from generated class test.err.Dto_; make it public")
                .inFile(file).onLineContaining("status)");
    }

    @Test
    void nestedStaticType() {
        JavaFileObject file = dto(
                "public class Dto {",
                "  @SObject(\"Account\")",
                "  public static class Nested { @SField(\"Id\") String id; }",
                "}");

        assertSingleError(compile(file), file,
                "@SObject type must be a top-level type; nested and inner (non-static) classes are not supported",
                "class Nested");
    }

    @Test
    void innerNonStaticType() {
        JavaFileObject file = dto(
                "public class Dto {",
                "  @SObject(\"Account\")",
                "  public class Inner { @SField(\"Id\") String id; }",
                "}");

        assertSingleError(compile(file), file, "@SObject type must be a top-level type", "class Inner");
    }

    @Test
    void genericType() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto<T>(@SField(\"Id\") String id) {}");

        assertSingleError(compile(file), file, "@SObject type must not be generic", "record Dto");
    }

    @ParameterizedTest
    @ValueSource(strings = {"interface Dto {}", "enum Dto { A }", "@interface Dto {}"})
    void notAClassOrRecord(String declaration) {
        JavaFileObject file = dto("@SObject(\"Account\")", "public " + declaration);

        assertSingleError(compile(file), file, "@SObject is only supported on classes and records", "Dto");
    }

    @Test
    void twoMappingAnnotationsOnOneMember() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"OwnerId\") @SParent(\"Owner\") Target owner) {}");

        assertSingleError(compile(file, TARGET), file,
                "only one of @SField, @SParent and @SChildren may be used on a member", "owner)");
    }

    @Test
    void invalidApiNames() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Bad Name\") String bad,",
                "    @SParent(\"Owner.Manager\") Target owner) {}");

        Compilation compilation = compile(file, TARGET);

        assertThat(compilation).hadErrorContaining("invalid field API name 'Bad Name'")
                .inFile(file).onLineContaining("bad,");
        assertThat(compilation).hadErrorContaining("invalid relationship name 'Owner.Manager'")
                .inFile(file).onLineContaining("owner)");
        assertThat(compilation.errors()).hasSize(2);
    }

    @Test
    void invalidSObjectName() {
        JavaFileObject file = dto(
                "@SObject(\"1Account\")",
                "public record Dto(@SField(\"Id\") String id) {}");

        assertSingleError(compile(file), file, "invalid sObject API name '1Account'", "record Dto");
    }

    @Test
    void duplicateRelationshipName() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SParent(\"Owner\") Target owner,",
                "    @SParent(\"owner\") Target owner2) {}");

        assertSingleError(compile(file, TARGET), file,
                "duplicate relationship name 'owner' (already used by member 'owner')", "owner2)");
    }

    @Test
    void fieldNamedLikeATopLevelPackageIsRejected() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Com__c\") String com) {}");

        assertSingleError(compile(file), file,
                "field member name 'com' would hide a package name used by the generated metamodel", "String com");
    }

    @Test
    void relationshipNameClashingWithInheritedMethod() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SParent(\"Path__r\") Target path) {}");

        assertSingleError(compile(file, TARGET), file,
                "relationship member name 'path' clashes with a method inherited by the generated metamodel",
                "path)");
    }

    @Test
    void annotatedStaticField() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public class Dto {",
                "  @SField(\"Name\") static String name;",
                "}");

        assertSingleError(compile(file), file,
                "@SField, @SParent and @SChildren must not be used on static fields", "static String name");
    }

    @Test
    void parentTargetFromClasspathWithoutMetamodel(@TempDir Path dir) {
        JavaFileObject lib = source("test.lib.Owner",
                "package test.lib;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"User\")",
                "public record Owner(@SField(\"Id\") String id) {}");
        Compilation libCompilation = com.google.testing.compile.Compiler.javac()
                .withOptions("-proc:none").compile(lib);
        assertThat(libCompilation).succeeded();
        Path classes = TestCompiler.writeClassOutput(libCompilation, dir);
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SParent(\"Owner\") test.lib.Owner owner) {}");

        Compilation compilation = TestCompiler.compiler(List.of())
                .withClasspath(TestCompiler.classpathWith(classes)).compile(file);

        assertSingleError(compilation, file, "metamodel test.lib.Owner_ for @SParent target test.lib.Owner was not"
                + " found; compile test.lib.Owner with the SOQL metamodel processor", "owner)");
    }

    @Test
    void invalidRegistryPackageOption() {
        Compilation compilation = compile(List.of("-Asoql.registry.package=not a package"), Fixtures.crm());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining(
                "invalid -Asoql.registry.package value 'not a package': must be a valid Java package name");
    }

    @Test
    void dtoNotAccessibleFromIndexPackage() {
        JavaFileObject hidden = source("test.idx.a.Hidden",
                "package test.idx.a;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"Hidden__c\")",
                "record Hidden(@SField(\"Id\") String id) {}");
        JavaFileObject visible = source("test.idx.b.Visible",
                "package test.idx.b;",
                "import com.powertakeoff.salesforce.soql.annotation.*;",
                "@SObject(\"Visible__c\")",
                "public record Visible(@SField(\"Id\") String id) {}");

        Compilation compilation = compile(hidden, visible);

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("type test.idx.a.Hidden is not accessible from generated class"
                + " test.idx." + IndexGenerator.defaultSimpleName(List.of("test.idx.a.Hidden", "test.idx.b.Visible"))
                + "; make it public or set -Asoql.registry.package")
                .inFile(hidden).onLineContaining("record Hidden");
    }

    @Test
    void errorsAreReportedForEveryBadMember() {
        JavaFileObject file = dto(
                "@SObject(\"Account\")",
                "public record Dto(",
                "    @SField(\"Name\") Object name,",
                "    @SChildren(\"Kids\") Target kids) {}");

        Compilation compilation = compile(file, TARGET);

        assertThat(compilation).hadErrorContaining("unsupported type java.lang.Object").inFile(file)
                .onLineContaining("name,");
        assertThat(compilation).hadErrorContaining("@SChildren must be declared as List<T>").inFile(file)
                .onLineContaining("kids)");
        assertThat(compilation.errors()).hasSize(2);
        assertThat(compilation.diagnostics()).allSatisfy(d -> assertThat(d.getKind()).isEqualTo(Diagnostic.Kind.ERROR));
    }
}
