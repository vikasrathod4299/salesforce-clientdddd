package com.powertakeoff.salesforce.client.schema;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

import com.powertakeoff.salesforce.client.exception.SalesforceException;
import com.powertakeoff.salesforce.client.http.SalesforceResponse;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.json.SalesforceJsonReader;
import com.powertakeoff.salesforce.client.schema.SObjectDescribe.ChildRelationshipDescribe;
import com.powertakeoff.salesforce.client.schema.SObjectDescribe.FieldDescribe;
import com.powertakeoff.salesforce.client.schema.SObjectDescribe.PicklistEntry;
import com.powertakeoff.salesforce.client.schema.SchemaIssue.Severity;
import com.powertakeoff.salesforce.soql.internal.SoqlIdentifiers;
import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;
import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.RelationshipDescriptor;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;

/**
 * Detects drift between the {@code @SObject} DTOs in a {@link SalesforceModelRegistry} and the org, using
 * {@code GET /sobjects/{name}/describe}. Thread-safe.
 *
 * <p>Errors: object missing or not queryable; {@code @SField} missing/invisible or of an incompatible type;
 * {@code @SParent} relationship missing or not referencing the target sObject; {@code @SChildren} relationship missing
 * or pointing at another sObject. Warnings: active picklist values without an enum constant (they map to
 * {@code UNKNOWN}); polymorphic parent references.
 *
 * <p>Each distinct sObject is described once per {@link #validate()} call. Describe results are cached and revalidated
 * with {@code If-Modified-Since}; a {@code 304} reuses the cached copy. Authentication and transport failures
 * propagate; a {@code 404} describe is reported as an error.
 */
public final class SchemaValidator {

    private static final Logger log = LoggerFactory.getLogger(SchemaValidator.class);

    private final SalesforceRestExecutor executor;
    private final SalesforceModelRegistry registry;
    private final SalesforceJsonReader json = new SalesforceJsonReader();
    private final Map<String, CachedDescribe> cache = new ConcurrentHashMap<>();

    /**
     * @param executor executor for authenticated REST calls
     * @param registry the DTO model to validate
     */
    public SchemaValidator(SalesforceRestExecutor executor, SalesforceModelRegistry registry) {
        this.executor = Objects.requireNonNull(executor, "executor must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    /**
     * Describes every sObject in the registry and checks each DTO against it.
     *
     * @return every issue found
     * @throws SalesforceException on authentication or transport failures, or describe errors other than 404
     */
    public ValidationReport validate() {
        Map<String, List<SObjectDescriptor>> bySObject = new LinkedHashMap<>();
        for (SObjectDescriptor descriptor : registry.sobjects()) {
            bySObject.computeIfAbsent(descriptor.sobjectName().toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                    .add(descriptor);
        }
        Set<SchemaIssue> issues = new LinkedHashSet<>();
        for (List<SObjectDescriptor> descriptors : bySObject.values()) {
            String sobject = descriptors.get(0).sobjectName();
            Optional<SObjectDescribe> describe = describe(sobject, issues);
            describe.ifPresent(d -> descriptors.forEach(descriptor -> check(descriptor, d, issues)));
        }
        ValidationReport report = new ValidationReport(new ArrayList<>(issues));
        log.debug("Schema validation of {} sObject(s): {} error(s), {} warning(s)", bySObject.size(),
                report.errors().size(), report.warnings().size());
        return report;
    }

    private Optional<SObjectDescribe> describe(String sobject, Set<SchemaIssue> issues) {
        SoqlIdentifiers.require(sobject, "sobjectName");
        String key = sobject.toLowerCase(Locale.ROOT);
        CachedDescribe cached = cache.get(key);
        HttpHeaders headers = new HttpHeaders();
        if (cached != null) {
            headers.set(HttpHeaders.IF_MODIFIED_SINCE, cached.lastModified());
        }
        SalesforceResponse response;
        try {
            response = executor.get(executor.dataPath("/sobjects/" + sobject + "/describe"), Map.of(), headers);
        } catch (SalesforceException e) {
            if (e.status() == 404 || "NOT_FOUND".equals(e.errorCode())) {
                cache.remove(key);
                issues.add(new SchemaIssue(Severity.ERROR, sobject, null,
                        "sObject not found or not accessible to the integration user"));
                return Optional.empty();
            }
            throw e;
        }
        if (response.isNotModified()) {
            if (cached != null) {
                log.debug("Describe of {} not modified; reusing cached copy", sobject);
                return Optional.of(cached.describe());
            }
            issues.add(new SchemaIssue(Severity.ERROR, sobject, null,
                    "describe returned 304 Not Modified without a cached copy"));
            return Optional.empty();
        }
        SObjectDescribe describe = json.read(response.body(), SObjectDescribe.class);
        cache.put(key, new CachedDescribe(describe, lastModified(response)));
        return Optional.of(describe);
    }

    private static String lastModified(SalesforceResponse response) {
        String value = response.headers().getFirst(HttpHeaders.LAST_MODIFIED);
        if (value == null) {
            value = response.headers().getFirst(HttpHeaders.DATE);
        }
        if (value == null) {
            value = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC));
        }
        return value;
    }

    private static void check(SObjectDescriptor dto, SObjectDescribe describe, Set<SchemaIssue> issues) {
        String sobject = dto.sobjectName();
        if (!describe.queryable()) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, null, "sObject is not queryable"));
        }
        for (FieldDescriptor field : dto.fields()) {
            checkField(sobject, field, describe, issues);
        }
        for (RelationshipDescriptor parent : dto.parents()) {
            checkParent(sobject, parent, describe, issues);
        }
        for (RelationshipDescriptor child : dto.children()) {
            checkChild(sobject, child, describe, issues);
        }
    }

    private static void checkField(String sobject, FieldDescriptor field, SObjectDescribe describe,
                                   Set<SchemaIssue> issues) {
        Optional<FieldDescribe> found = describe.field(field.apiName());
        if (found.isEmpty()) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, field.apiName(),
                    "field not found or not visible to integration user"));
            return;
        }
        FieldDescribe org = found.get();
        Optional<Set<String>> compatible = TypeCompatibility.compatibleTypes(field);
        if (compatible.isEmpty()) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, field.apiName(),
                    "unsupported Java type " + field.javaType().getName()));
            return;
        }
        String orgType = org.type().toLowerCase(Locale.ROOT);
        if (!compatible.get().contains(orgType)) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, field.apiName(),
                    "Java " + TypeCompatibility.describeJavaType(field) + " but org type is '" + org.type() + "'"));
            return;
        }
        if (field.kind() == FieldKind.PICKLIST || field.kind() == FieldKind.MULTIPICKLIST) {
            checkPicklist(sobject, field, org, issues);
        }
    }

    private static void checkPicklist(String sobject, FieldDescriptor field, FieldDescribe org,
                                      Set<SchemaIssue> issues) {
        Set<String> mapped = new LinkedHashSet<>();
        for (Object constant : field.elementType().getEnumConstants()) {
            mapped.add(SoqlLiterals.enumValue((Enum<?>) constant));
        }
        Set<String> unmapped = new TreeSet<>();
        for (PicklistEntry entry : org.picklistValues()) {
            if (entry.active() && !mapped.contains(entry.value())) {
                unmapped.add(entry.value());
            }
        }
        if (!unmapped.isEmpty()) {
            issues.add(new SchemaIssue(Severity.WARNING, sobject, field.apiName(),
                    "picklist value(s) " + unmapped + " have no constant in " + field.elementType().getSimpleName()
                            + " and will map to UNKNOWN"));
        }
    }

    private static void checkParent(String sobject, RelationshipDescriptor parent, SObjectDescribe describe,
                                    Set<SchemaIssue> issues) {
        Optional<FieldDescribe> found = describe.parentRelationship(parent.relationshipName());
        if (found.isEmpty()) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, parent.relationshipName(),
                    "parent relationship not found or not visible to integration user"));
            return;
        }
        List<String> referenceTo = found.get().referenceTo();
        boolean matches = referenceTo.stream().anyMatch(r -> r.equalsIgnoreCase(parent.targetSObjectName()));
        if (!matches) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, parent.relationshipName(),
                    "relationship references " + referenceTo + " but the DTO expects '"
                            + parent.targetSObjectName() + "'"));
            return;
        }
        if (referenceTo.size() > 1) {
            issues.add(new SchemaIssue(Severity.WARNING, sobject, parent.relationshipName(),
                    "polymorphic relationship references " + referenceTo + "; only '"
                            + parent.targetSObjectName() + "' rows map to the DTO's fields"));
        }
    }

    private static void checkChild(String sobject, RelationshipDescriptor child, SObjectDescribe describe,
                                   Set<SchemaIssue> issues) {
        Optional<ChildRelationshipDescribe> found = describe.childRelationship(child.relationshipName());
        if (found.isEmpty()) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, child.relationshipName(),
                    "child relationship not found or not visible to integration user"));
            return;
        }
        String childSObject = found.get().childSObject();
        if (!childSObject.equalsIgnoreCase(child.targetSObjectName())) {
            issues.add(new SchemaIssue(Severity.ERROR, sobject, child.relationshipName(),
                    "child relationship points to '" + childSObject + "' but the DTO expects '"
                            + child.targetSObjectName() + "'"));
        }
    }

    @Override
    public String toString() {
        return "SchemaValidator" + registry;
    }

    private record CachedDescribe(SObjectDescribe describe, String lastModified) {
    }
}
