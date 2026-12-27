package com.powertakeoff.salesforce.client.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import com.powertakeoff.salesforce.client.schema.SchemaIssue.Severity;
import org.junit.jupiter.api.Test;

class ValidationReportTest {

    private static final SchemaIssue ERROR = new SchemaIssue(Severity.ERROR, "Opportunity", "Amount",
            "Java BigDecimal but org type is 'string'");
    private static final SchemaIssue WARNING = new SchemaIssue(Severity.WARNING, "Account", null, "heads up");

    @Test
    void splitsErrorsAndWarnings() {
        ValidationReport report = new ValidationReport(List.of(WARNING, ERROR));
        assertThat(report.hasErrors()).isTrue();
        assertThat(report.errors()).containsExactly(ERROR);
        assertThat(report.warnings()).containsExactly(WARNING);
    }

    @Test
    void formatsErrorsBeforeWarnings() {
        String nl = System.lineSeparator();
        assertThat(new ValidationReport(List.of(WARNING, ERROR)).format()).isEqualTo(
                "Salesforce schema validation failed: 1 error(s), 1 warning(s)" + nl
                        + "  ERROR   Opportunity.Amount: Java BigDecimal but org type is 'string'" + nl
                        + "  WARNING Account: heads up");
        assertThat(new ValidationReport(List.of(WARNING)).hasErrors()).isFalse();
    }

    @Test
    void isImmutable() {
        List<SchemaIssue> source = new ArrayList<>(List.of(ERROR));
        ValidationReport report = new ValidationReport(source);
        source.add(WARNING);
        assertThat(report.issues()).containsExactly(ERROR);
        assertThatThrownBy(() -> report.issues().add(WARNING)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> new ValidationReport(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void issueValidatesAndRenders() {
        assertThat(ERROR.toString()).isEqualTo("ERROR Opportunity.Amount: Java BigDecimal but org type is 'string'");
        assertThat(WARNING.location()).isEqualTo("Account");
        assertThatThrownBy(() -> new SchemaIssue(null, "A", null, "m")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SchemaIssue(Severity.ERROR, null, null, "m"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SchemaIssue(Severity.ERROR, "A", null, null))
                .isInstanceOf(NullPointerException.class);
    }
}
