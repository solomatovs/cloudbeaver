package org.dmp.ai.engine.registry;

import org.dmp.ai.engine.registry.mcp.HttpClientConfiguration;
import org.dmp.ai.engine.registry.mcp.McpClientFactory;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;

public class AIFunctionExternalMCP implements AIFunction {
   private final String toolName;
   private final McpClientFactory clientFactory;
   private final HttpClientConfiguration clientConfiguration;

   public AIFunctionExternalMCP(String toolName, McpClientFactory clientFactory, HttpClientConfiguration clientConfiguration) {
      this.toolName = toolName;
      this.clientFactory = clientFactory;
      this.clientConfiguration = clientConfiguration;
   }

   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      try {
         McpSyncClient mcpSyncClient = this.clientFactory.buildHttpClient(this.clientConfiguration);

         AIFunctionResult var6;
         try {
            CallToolResult toolResult = mcpSyncClient.callTool(new CallToolRequest(this.toolName, parameters, Map.of()));
            Object result = toolResult.content() != null ? toolResult.content() : toolResult.structuredContent();
            var6 = new AIFunctionResult(AIFunctionType.INFORMATION, result);
         } catch (Throwable var8) {
            if (mcpSyncClient != null) {
               try {
                  mcpSyncClient.close();
               } catch (Throwable var7) {
                  var8.addSuppressed(var7);
               }
            }

            throw var8;
         }

         if (mcpSyncClient != null) {
            mcpSyncClient.close();
         }

         return var6;
      } catch (Exception var9) {
         throw new DBException("Error calling AI function '" + this.toolName + "'", var9);
      }
   }
}
