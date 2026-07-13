package org.dmp.ai.mcp;

public record McpServerId(String projectId, String datasourceId) {
   public String asString() {
      return this.projectId + "/" + this.datasourceId;
   }
}
