package com.powertakeoff.salesforce.client.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SValue;

public enum Industry {
    @SValue("Technology") TECHNOLOGY,
    @SValue("Real Estate") REAL_ESTATE,
    ENERGY,
    UNKNOWN
}
