package com.powertakeoff.salesforce.soql.annotation;

import com.powertakeoff.salesforce.soql.testmodel.Industry;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.RecordComponent;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnnotationsTest {

    private static final ElementType[] MEMBER_TARGETS = {
            ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER};

    @Test
    void metaAnnotations() {
        for (Class<?> type : List.of(SObject.class, SField.class, SParent.class, SChildren.class, SValue.class)) {
            assertThat(type.getAnnotation(Retention.class).value()).isEqualTo(RetentionPolicy.RUNTIME);
            assertThat(type.isAnnotationPresent(Documented.class)).isTrue();
        }
        assertThat(SObject.class.getAnnotation(Target.class).value()).containsExactly(ElementType.TYPE);
        assertThat(SValue.class.getAnnotation(Target.class).value()).containsExactly(ElementType.FIELD);
        for (Class<?> type : List.of(SField.class, SParent.class, SChildren.class)) {
            assertThat(type.getAnnotation(Target.class).value()).containsExactlyInAnyOrder(MEMBER_TARGETS);
        }
    }

    @Test
    void annotationsAreVisibleOnRecordComponentsAndCanonicalConstructor() throws Exception {
        assertThat(TestAccount.class.getAnnotation(SObject.class).value()).isEqualTo("Account");
        RecordComponent name = TestAccount.class.getRecordComponents()[1];
        assertThat(name.getAnnotation(SField.class).value()).isEqualTo("Name");
        assertThat(TestAccount.class.getDeclaredField("name").getAnnotation(SField.class).value()).isEqualTo("Name");
        assertThat(TestAccount.class.getRecordComponents()[9].getAnnotation(SParent.class).value()).isEqualTo("Owner");
        assertThat(TestAccount.class.getRecordComponents()[11].getAnnotation(SChildren.class).value())
                .isEqualTo("Opportunities");
        assertThat(TestAccount.class.getDeclaredConstructors()[0].getParameters()[1].getAnnotation(SField.class))
                .isNotNull();
        assertThat(Industry.class.getField("REAL_ESTATE").getAnnotation(SValue.class).value()).isEqualTo("Real Estate");
    }
}
