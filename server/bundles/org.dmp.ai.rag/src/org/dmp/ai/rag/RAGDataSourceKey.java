package org.dmp.ai.rag;

public record RAGDataSourceKey(String projectId, String datasourceId) {
   public static RAGDataSourceKey fromString(String datasourceKey) {
      String[] parts = datasourceKey.split("/", 2);
      if (parts.length != 2) {
         throw new IllegalArgumentException("Invalid datasource key: " + datasourceKey);
      } else {
         return new RAGDataSourceKey(parts[0], parts[1]);
      }
   }

   public String asString() {
      return this.projectId + "/" + this.datasourceId;
   }
}
