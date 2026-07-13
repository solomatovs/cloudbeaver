package org.dmp.ai.rag;

import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.struct.DBSObject;

public record RAGObjectKey(RAGDataSourceKey datasourceKey, String objectName) {
   public String asString() {
      return this.datasourceKey.asString() + "/" + this.objectName;
   }

   public static RAGObjectKey fromString(String keyString) {
      String[] parts = keyString.split("/", 3);
      if (parts.length != 3) {
         throw new IllegalArgumentException("Invalid key string: " + keyString);
      } else {
         RAGDataSourceKey datasourceKey = new RAGDataSourceKey(parts[0], parts[1]);
         return new RAGObjectKey(datasourceKey, parts[2]);
      }
   }

   public static RAGObjectKey fromEntity(DBPDataSource dataSource, DBSObject object) {
      return new RAGObjectKey(
         new RAGDataSourceKey(dataSource.getContainer().getProject().getId(), dataSource.getContainer().getId()), DBUtils.getObjectFullId(object)
      );
   }
}
