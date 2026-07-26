/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

/**
 * Port of UnknownType.
 */
public class DmpUnknownType implements DmpColumnType {

    private final String name;

    public DmpUnknownType(String name) {
        this.name = name;
    }

    @Override
    public void save(DmpPgCopyWithModel model) {
        model.columns().put(name, "varchar null");
    }

    @Override
    public String toString() {
        return name + ": unknown";
    }
}
