package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SValue;

public enum Region {
    EMEA,
    @SValue("North America") NA,
    APAC {
        @Override
        public String toString() {
            return "constant with a body";
        }
    },
    UNKNOWN
}
