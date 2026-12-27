package com.powertakeoff.salesforce.model;

import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModel;
import java.lang.Override;
import java.lang.String;
import java.time.OffsetDateTime;
import java.util.List;
import javax.annotation.processing.Generated;

/**
 * Generated {@link SalesforceModel} describing the {@code @SObject} DTOs of one compilation.
 */
@Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class SalesforceModelIndex implements SalesforceModel {
  private static final List<SObjectDescriptor> SOBJECTS = List.of(
      describeAccount());

  /**
   * Creates the index; called by {@link java.util.ServiceLoader}.
   */
  public SalesforceModelIndex() {
  }

  private static SObjectDescriptor describeAccount() {
    return new SObjectDescriptor("Account", Account.class,
        List.of(
            new FieldDescriptor("id", "Id", String.class, null, FieldKind.ID),
            new FieldDescriptor("name", "Name", String.class, null, FieldKind.STRING),
            new FieldDescriptor("type", "Type", String.class, null, FieldKind.STRING),
            new FieldDescriptor("industry", "Industry", String.class, null, FieldKind.STRING),
            new FieldDescriptor("lastModifiedDate", "LastModifiedDate", OffsetDateTime.class, null, FieldKind.DATETIME)),
        List.of(),
        List.of());
  }

  @Override
  public List<SObjectDescriptor> sobjects() {
    return SOBJECTS;
  }
}
