package com.powertakeoff.salesforce.client.schema;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Builds realistic {@code /sobjects/X/describe} JSON for tests. */
final class DescribeJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String name;
    private boolean queryable = true;
    private final Map<String, Map<String, Object>> fields = new LinkedHashMap<>();
    private final List<Map<String, Object>> children = new ArrayList<>();

    private DescribeJson(String name) {
        this.name = name;
    }

    static DescribeJson sobject(String name) {
        return new DescribeJson(name);
    }

    static DescribeJson account() {
        return sobject("Account")
                .field("Id", "id")
                .field("Name", "string")
                .field("AnnualRevenue", "currency")
                .field("NumberOfEmployees", "int")
                .picklist("Industry", "picklist", "Technology", "Real Estate", "ENERGY", "UNKNOWN")
                .picklist("Regions__c", "multipicklist", "North America", "EMEA", "APAC")
                .field("SLAExpirationDate__c", "date")
                .field("LastModifiedDate", "datetime")
                .field("CreatedDate", "datetime")
                .reference("OwnerId", "Owner", "User")
                .reference("ParentId", "Parent", "Account")
                .child("Opportunity", "AccountId", "Opportunities")
                .child("AccountHistory", "AccountId", "Histories")
                .child("FeedComment", "ParentId", null);
    }

    static DescribeJson opportunity() {
        return sobject("Opportunity")
                .field("Id", "id")
                .field("Name", "string")
                .field("Amount", "currency")
                .field("CloseDate", "date")
                .picklist("StageName", "picklist", "Prospecting", "Closed Won")
                .reference("AccountId", "Account", "Account");
    }

    static DescribeJson user() {
        return sobject("User")
                .field("Id", "id")
                .field("Name", "string")
                .field("Email", "email")
                .field("IsActive", "boolean")
                .reference("ManagerId", "Manager", "User");
    }

    DescribeJson queryable(boolean value) {
        this.queryable = value;
        return this;
    }

    DescribeJson field(String fieldName, String type) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("name", fieldName);
        f.put("label", fieldName);
        f.put("type", type);
        f.put("filterable", true);
        f.put("sortable", !type.equals("textarea"));
        f.put("nillable", !fieldName.equals("Id"));
        f.put("relationshipName", null);
        f.put("referenceTo", List.of());
        f.put("picklistValues", List.of());
        f.put("custom", fieldName.endsWith("__c"));
        fields.put(fieldName, f);
        return this;
    }

    DescribeJson picklist(String fieldName, String type, String... values) {
        field(fieldName, type);
        List<Map<String, Object>> entries = new ArrayList<>();
        for (String value : values) {
            entries.add(picklistEntry(value, true));
        }
        fields.get(fieldName).put("picklistValues", entries);
        return this;
    }

    @SuppressWarnings("unchecked")
    DescribeJson addPicklistValue(String fieldName, String value, boolean active) {
        List<Map<String, Object>> entries =
                new ArrayList<>((List<Map<String, Object>>) fields.get(fieldName).get("picklistValues"));
        entries.add(picklistEntry(value, active));
        fields.get(fieldName).put("picklistValues", entries);
        return this;
    }

    DescribeJson reference(String fieldName, String relationshipName, String... referenceTo) {
        field(fieldName, "reference");
        fields.get(fieldName).put("relationshipName", relationshipName);
        fields.get(fieldName).put("referenceTo", List.of(referenceTo));
        return this;
    }

    DescribeJson child(String childSObject, String field, String relationshipName) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("cascadeDelete", false);
        c.put("childSObject", childSObject);
        c.put("deprecatedAndHidden", false);
        c.put("field", field);
        c.put("relationshipName", relationshipName);
        children.add(c);
        return this;
    }

    DescribeJson withType(String fieldName, String type) {
        fields.get(fieldName).put("type", type);
        return this;
    }

    DescribeJson without(String fieldName) {
        fields.remove(fieldName);
        return this;
    }

    DescribeJson withoutChild(String relationshipName) {
        children.removeIf(c -> relationshipName.equals(c.get("relationshipName")));
        return this;
    }

    String json() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("actionOverrides", List.of());
        root.put("name", name);
        root.put("label", name);
        root.put("queryable", queryable);
        root.put("custom", name.endsWith("__c"));
        root.put("urls", Map.of("describe", "/services/data/v62.0/sobjects/" + name + "/describe"));
        root.put("fields", new ArrayList<>(fields.values()));
        root.put("childRelationships", children);
        try {
            return MAPPER.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, Object> picklistEntry(String value, boolean active) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("active", active);
        entry.put("defaultValue", false);
        entry.put("label", value);
        entry.put("validFor", null);
        entry.put("value", value);
        return entry;
    }
}
