package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SValue;

public enum Industry {
    @SValue("Technology") TECHNOLOGY,
    @SValue("Real Estate") REAL_ESTATE,
    @SValue("O'Reilly") QUOTED,
    UNKNOWN
}
