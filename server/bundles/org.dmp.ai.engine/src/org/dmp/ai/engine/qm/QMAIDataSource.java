package org.dmp.ai.engine.qm;

public record QMAIDataSource(String projectId, String dataSourceId) {
   public String asString() {
      return this.dataSourceId + "@" + this.projectId;
   }

   public static QMAIDataSource fromString(String srt) {
      if (srt == null) {
         return null;
      } else {
         String[] parts = srt.split("@");
         return parts.length != 2 ? null : new QMAIDataSource(parts[1], parts[0]);
      }
   }
}
