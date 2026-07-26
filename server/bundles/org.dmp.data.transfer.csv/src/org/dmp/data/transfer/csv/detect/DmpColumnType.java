/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

/**
 * Port of TypeInterface.
 */
public interface DmpColumnType {

    void save(DmpPgCopyWithModel model);
}
