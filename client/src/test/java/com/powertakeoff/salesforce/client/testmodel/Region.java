package com.powertakeoff.salesforce.client.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SValue;

public enum Region {
    @SValue("North America") NORTH_AMERICA,
    @SValue("EMEA") EMEA,
    @SValue("APAC") APAC,
    UNKNOWN
}
