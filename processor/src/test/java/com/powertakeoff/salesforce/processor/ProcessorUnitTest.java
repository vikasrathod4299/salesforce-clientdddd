package com.powertakeoff.salesforce.processor;

import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.TypeName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.lang.model.SourceVersion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests of naming rules, package computation, model validation and processor registration. */
class ProcessorUnitTest {

    @ParameterizedTest
    @CsvSource({"Account, account", "TestAccount, testAccount", "URLRecord, urlRecord", "ABC, abc", "A, a",
            "AB1, ab1", "already, already", "X2Y, x2Y"})
    void lowerCamel(String simpleName, String expected) {
        assertThat(ModelExtractor.lowerCamel(simpleName)).isEqualTo(expected);
    }

    @Test
    void rootFieldNameAppendsRootOnMemberCollisionAndKeywords() {
        assertThat(ModelExtractor.rootFieldName("Account", Set.of("id"))).isEqualTo("account");
        assertThat(ModelExtractor.rootFieldName("Account", Set.of("account"))).isEqualTo("accountRoot");
        assertThat(ModelExtractor.rootFieldName("Account", Set.of("account", "accountRoot")))
                .isEqualTo("accountRootRoot");
        assertThat(ModelExtractor.rootFieldName("Case", Set.of())).isEqualTo("caseRoot");
    }

    @ParameterizedTest
    @CsvSource({"Id, true", "OwnerId, true", "AccountId, true", "Name, false", "Paid, false", "Legacy_Id__c, false",
            "IdNumber, false"})
    void idRule(String apiName, boolean id) {
        assertThat(ModelExtractor.isIdName(apiName)).isEqualTo(id);
    }

    @Test
    void commonPackage() {
        assertThat(IndexGenerator.commonPackage(List.of("a.b.c", "a.b.d", "a.b"))).isEqualTo("a.b");
        assertThat(IndexGenerator.commonPackage(List.of("a.b.c"))).isEqualTo("a.b.c");
        assertThat(IndexGenerator.commonPackage(List.of("a.bc", "a.b"))).isEqualTo("a");
        assertThat(IndexGenerator.commonPackage(List.of("x.y", "z"))).isEmpty();
        assertThat(IndexGenerator.commonPackage(List.of("", "a"))).isEmpty();
    }

    @Test
    void scalarFieldRequiresEnumTypeExactlyForPicklistKinds() {
        ClassName e = ClassName.get("x", "E");
        assertThatThrownBy(() -> new SObjectModel.ScalarField("f", "F", FieldKind.PICKLIST, e, e, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SObjectModel.ScalarField("f", "F", FieldKind.STRING, TypeName.OBJECT,
                TypeName.OBJECT, e)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SObjectModel.ScalarField(null, "F", FieldKind.STRING, TypeName.OBJECT,
                TypeName.OBJECT, null)).isInstanceOf(NullPointerException.class).hasMessage("javaName");
    }

    @Test
    void sobjectModelCopiesItsCollections() {
        List<SObjectModel.ScalarField> fields = new java.util.ArrayList<>();
        SObjectModel model = new SObjectModel(ClassName.get("p", "Dto"), "Dto__c", "dto", fields, List.of(),
                List.of(), Set.of("p.Dto"));
        fields.add(new SObjectModel.ScalarField("f", "F", FieldKind.STRING, TypeName.OBJECT, TypeName.OBJECT, null));

        assertThat(model.fields()).isEmpty();
        assertThat(model.metamodel()).isEqualTo(ClassName.get("p", "Dto_"));
        assertThat(model.qualifiedName()).isEqualTo("p.Dto");
    }

    @Test
    void declaresOptionsAnnotationsAndLatestSourceVersion() {
        SoqlMetamodelProcessor processor = new SoqlMetamodelProcessor();

        assertThat(processor.getSupportedOptions()).containsExactlyInAnyOrder("soql.registry.package", "soql.registry.class");
        assertThat(processor.getSupportedSourceVersion()).isEqualTo(SourceVersion.latestSupported());
        assertThat(processor.getSupportedAnnotationTypes()).containsExactlyInAnyOrder(
                "com.powertakeoff.salesforce.soql.annotation.SObject",
                "com.powertakeoff.salesforce.soql.annotation.SField",
                "com.powertakeoff.salesforce.soql.annotation.SParent",
                "com.powertakeoff.salesforce.soql.annotation.SChildren",
                "com.powertakeoff.salesforce.soql.annotation.SValue");
    }

    @Test
    void registeredAsServiceAndAsAggregatingGradleProcessor() throws IOException {
        assertThat(resource("META-INF/services/javax.annotation.processing.Processor"))
                .contains(SoqlMetamodelProcessor.class.getName());
        assertThat(resource("META-INF/gradle/incremental.annotation.processors").strip())
                .isEqualTo(SoqlMetamodelProcessor.class.getName() + ",aggregating");
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = SoqlMetamodelProcessor.class.getClassLoader().getResourceAsStream(name)) {
            assertThat(in).as(name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
