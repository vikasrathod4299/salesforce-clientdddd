package com.powertakeoff.salesforce.model;

import com.powertakeoff.salesforce.soql.meta.DateTimeField;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;
import java.lang.Override;
import java.util.List;
import javax.annotation.processing.Generated;

/**
 * SOQL metamodel of {@link Account} (sObject {@code Account}).
 *
 * @param <R> the query root DTO type
 */
@Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class Account_<R> extends SObjectPath<R, Account> {
  /**
   * The query root metamodel of {@code Account}.
   */
  public static final Account_<Account> account = new Account_<>(Path.root("Account"));

  /**
   * Field {@code Id}.
   */
  public final IdField<R> id;

  /**
   * Field {@code Name}.
   */
  public final StringField<R> name;

  /**
   * Field {@code Type}.
   */
  public final StringField<R> type;

  /**
   * Field {@code Industry}.
   */
  public final StringField<R> industry;

  /**
   * Field {@code LastModifiedDate}.
   */
  public final DateTimeField<R> lastModifiedDate;

  /**
   * @param path the path from the query root to this object
   */
  public Account_(Path path) {
    super(path, "Account", Account.class);
    this.id = new IdField<>(path, "Id");
    this.name = new StringField<>(path, "Name");
    this.type = new StringField<>(path, "Type");
    this.industry = new StringField<>(path, "Industry");
    this.lastModifiedDate = new DateTimeField<>(path, "LastModifiedDate");
  }

  @Override
  public List<Field<R, ?>> fields() {
    return List.of(id, name, type, industry, lastModifiedDate);
  }
}
