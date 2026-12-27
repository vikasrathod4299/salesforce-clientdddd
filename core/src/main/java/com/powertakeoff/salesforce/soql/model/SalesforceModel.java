package com.powertakeoff.salesforce.soql.model;

import java.util.List;

/**
 * SPI implemented by processor-generated code ({@code SalesforceModelIndex_<hash>}) and discovered through
 * {@link java.util.ServiceLoader}.
 */
public interface SalesforceModel {

    /** @return the descriptors of every {@code @SObject} in one compilation */
    List<SObjectDescriptor> sobjects();
}
