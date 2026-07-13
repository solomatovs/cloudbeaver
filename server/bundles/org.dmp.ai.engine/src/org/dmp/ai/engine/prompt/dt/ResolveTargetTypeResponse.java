package org.dmp.ai.engine.prompt.dt;

import java.util.List;

public record ResolveTargetTypeResponse(List<DTTargetTableInfo> tableList) {
   public static ResolveTargetTypeResponse example() {
      List<DTTargetColumnInfo> columns = List.of(
         new DTTargetColumnInfo("example_column", "VARCHAR", "VARCHAR(255)"),
         new DTTargetColumnInfo("example_column2", "INTEGER", "INTEGER"),
         new DTTargetColumnInfo("example_column3", "BOOLEAN", "BOOLEAN"),
         new DTTargetColumnInfo("example_column4", "TIMESTAMP", "TIMESTAMP"),
         new DTTargetColumnInfo("example_column5", "NUMERIC", "NUMERIC(10, 2)")
      );
      DTTargetTableInfo table = new DTTargetTableInfo("public", "example_table", columns);
      return new ResolveTargetTypeResponse(List.of(table));
   }
}
