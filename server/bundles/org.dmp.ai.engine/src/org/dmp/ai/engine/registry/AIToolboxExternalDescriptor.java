package org.dmp.ai.engine.registry;

import org.dmp.ai.engine.AIBaseProFeatures;
import org.dmp.ai.engine.registry.mcp.HttpClientConfiguration;
import org.dmp.ai.engine.registry.mcp.McpClientFactory;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.InitializeResult;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionPurpose;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIToolboxAuth;
import org.jkiss.dbeaver.model.ai.AIToolboxManager;
import org.jkiss.dbeaver.model.ai.registry.AIToolboxDescriptor;
import org.jkiss.dbeaver.model.ai.utils.JsonSchemaType;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.utils.GeneralUtils;
import org.jkiss.dbeaver.utils.SystemVariablesResolver;
import org.jkiss.utils.CommonUtils;

public class AIToolboxExternalDescriptor implements AIToolboxDescriptor, AIToolboxAuth {
   private static final Log log = Log.getLog(AIToolboxExternalDescriptor.class);
   private static final JsonMapper mapper = new JsonMapper();
   private final McpClientFactory clientFactory;
   private final AIToolboxManager toolboxManager;
   private final String toolboxId;
   private final Map<String, Object> configuration;
   private final String type;
   private final String url;
   private final Map<String, String> headers;
   private final Map<String, AIFunctionDescriptor> functions = new LinkedHashMap<>();
   private String displayName;
   private String instructions;
   private Throwable initializationError;
   private boolean initialized = false;

   public AIToolboxExternalDescriptor(McpClientFactory clientFactory, AIToolboxManager toolboxManager, String toolboxId, Map<String, Object> configuration) {
      this.clientFactory = clientFactory;
      this.toolboxManager = toolboxManager;
      this.toolboxId = toolboxId;
      this.configuration = configuration;
      this.type = (String)CommonUtils.notNull(JSONUtils.getString(this.configuration, "type"), "http");
      this.url = JSONUtils.getString(this.configuration, "url");
      this.headers = JSONUtils.deserializeStringMap(this.configuration, "headers");
   }

   public String getToolboxId() {
      return this.toolboxId;
   }

   public Map<String, Object> getConfigurationMap() {
      return this.configuration;
   }

   public Map<String, Object> getToolboxSettings() {
      return this.getConfigurationMap();
   }

   public String getDisplayName() {
      return this.getToolboxId();
   }

   public String getDescription() {
      this.initializeMetadata();
      return this.instructions;
   }

   public boolean isEnabled() {
      return this.toolboxManager.getFunctionSettings().getToolboxSettings(this).isEnabled();
   }

   public boolean isAccessible() {
      return true;
   }

   public String getType() {
      return this.type;
   }

   public String getUrl() {
      return this.url;
   }

   public Map<String, String> getHeaders() {
      return this.headers;
   }

   public synchronized boolean isMetadataInitialized() {
      return this.initialized;
   }

   public synchronized Throwable getMetadataLoadError() {
      return this.initializationError;
   }

   public List<AIFunctionDescriptor> getSupportedFunctions(AIFunctionPurpose purpose) {
      if (purpose == AIFunctionPurpose.MCP) {
         return List.of();
      } else {
         this.initializeMetadata();
         return new ArrayList<>(this.functions.values());
      }
   }

   public AIFunctionDescriptor getFunctionById(String id) {
      this.initializeMetadata();
      return this.functions.get(id);
   }

   public AIFunctionResult callFunction(AIFunctionContext context, AIFunctionDescriptor descriptor, Map<String, Object> arguments) throws DBException {
      return descriptor.getInstance().callFunction(context, arguments);
   }

   public synchronized void initializeMetadata() {
      if (!this.initialized) {
         this.initializationError = null;
         this.displayName = null;
         this.instructions = null;
         this.functions.clear();
         String resolvedUrl = GeneralUtils.replaceVariables(this.url, SystemVariablesResolver.INSTANCE);
         Map<String, String> resolvedHeaders = this.resolveHeaders(this.headers);
         HttpClientConfiguration clientConfiguration = new HttpClientConfiguration(resolvedUrl, resolvedHeaders);

         try {
            McpSyncClient client = this.clientFactory.buildHttpClient(clientConfiguration);

            try {
               AIBaseProFeatures.AI_MCP.use(Map.of("actionType", "connect"));
               InitializeResult initializationResult = client.initialize();
               this.displayName = initializationResult.serverInfo().name();
               this.instructions = initializationResult.instructions();

               for (Tool tool : client.listTools().tools()) {
                  AIFunctionDescriptor fd = this.createFunctionDescriptor(clientConfiguration, tool);
                  this.functions.put(fd.getId(), fd);
               }

               this.initialized = true;
            } catch (Throwable var10) {
               if (client != null) {
                  try {
                     client.close();
                  } catch (Throwable var9) {
                     var10.addSuppressed(var9);
                  }
               }

               throw var10;
            }

            if (client != null) {
               client.close();
            }
         } catch (Exception var11) {
            this.initializationError = var11;
            log.error("Error initializing AI toolbox metadata from " + this.url, var11);
         }
      }
   }

   private Map<String, String> resolveHeaders(Map<String, String> headers) {
      Map<String, String> resolvedHeaders = new HashMap<>();

      for (Entry<String, String> entry : headers.entrySet()) {
         resolvedHeaders.put(entry.getKey(), GeneralUtils.replaceVariables(entry.getValue(), SystemVariablesResolver.INSTANCE));
      }

      return resolvedHeaders;
   }

   private AIFunctionDescriptor createFunctionDescriptor(HttpClientConfiguration clientConfiguration, Tool tool) {
      JsonSchema inputSchema = tool.inputSchema();
      Set<String> requiredParameters = (Set<String>)(inputSchema.required() == null ? Collections.emptySet() : new HashSet<>(inputSchema.required()));
      AIFunctionExternalParameter[] parameters = inputSchema.properties()
         .entrySet()
         .stream()
         .map(
            entry -> {
               String parameterName = (String)entry.getKey();
               JsonSchemaType schemaType = (JsonSchemaType)mapper.convertValue(entry.getValue(), JsonSchemaType.class);
               return new AIFunctionExternalParameter(
                  parameterName,
                  schemaType.type(),
                  schemaType.description(),
                  schemaType.defaultValue(),
                  schemaType.validValues(),
                  requiredParameters.contains(parameterName)
               );
            }
         )
         .toArray(AIFunctionExternalParameter[]::new);
      return new AIFunctionExternalDescriptor(
         this,
         tool.name(),
         tool.title(),
         this.toolboxId,
         tool.description(),
         parameters,
         new AIFunctionExternalMCP(tool.name(), this.clientFactory, clientConfiguration)
      );
   }
}
