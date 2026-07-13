package org.dmp.ai.mcp;

import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpServerTransportProvider;
import io.modelcontextprotocol.spec.McpStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIAssistant;
import org.jkiss.dbeaver.model.ai.AIContextSettings;
import org.jkiss.dbeaver.model.ai.AIDataSourceSettings;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionParameter;
import org.jkiss.dbeaver.model.ai.AIFunctionPurpose;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIPromptGenerator;
import org.jkiss.dbeaver.model.ai.AIToolboxManager;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.registry.AIAssistantRegistry;
import org.jkiss.dbeaver.model.ai.utils.DisposableLazyValue;
import org.jkiss.dbeaver.model.ai.utils.JsonSchemaType;
import org.jkiss.dbeaver.model.app.DBPProject;
import org.jkiss.dbeaver.model.app.DBPWorkspace;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.runtime.VoidProgressMonitor;
import org.jkiss.dbeaver.utils.GeneralUtils;
import org.jkiss.utils.LazyValue;

public class McpServerFactory {
   private static final Log log = Log.getLog(McpServerFactory.class);

   public <T extends McpStreamableServerTransportProvider> McpServerInstance<T> createInstanceFor(
      T transportProvider, final DBPWorkspace workspace, final McpServerId serverId
   ) throws DBException {
      DisposableLazyValue<AIDatabaseContext, DBException> lazyDatabaseContext = new DisposableLazyValue<AIDatabaseContext, DBException>() {
         protected void onDispose(AIDatabaseContext disposedValue) throws DBException {
            disposedValue.getDataSource().getDataSourceContainer().disconnect(new VoidProgressMonitor());
         }

         protected AIDatabaseContext initialize() throws DBException {
            return McpServerFactory.aiDatabaseContextForDatasource(workspace, serverId.projectId(), serverId.datasourceId());
         }
      };
      return new McpServerInstance(this.createSyncServerFor(transportProvider, lazyDatabaseContext), transportProvider, lazyDatabaseContext);
   }

   public <T extends McpServerTransportProvider> McpServerInstance<T> createInstanceFor(
      T transportProvider, final DBPWorkspace workspace, final McpServerId serverId
   ) throws DBException {
      DisposableLazyValue<AIDatabaseContext, DBException> lazyDatabaseContext = new DisposableLazyValue<AIDatabaseContext, DBException>() {
         protected void onDispose(AIDatabaseContext disposedValue) throws DBException {
            disposedValue.getDataSource().getDataSourceContainer().disconnect(new VoidProgressMonitor());
         }

         protected AIDatabaseContext initialize() throws DBException {
            return McpServerFactory.aiDatabaseContextForDatasource(workspace, serverId.projectId(), serverId.datasourceId());
         }
      };
      return new McpServerInstance(this.createSyncServerForSingleSession(transportProvider, lazyDatabaseContext), transportProvider, lazyDatabaseContext);
   }

   private McpSyncServer createSyncServerFor(
      McpStreamableServerTransportProvider transportProvider, LazyValue<AIDatabaseContext, DBException> lazyDatabaseContext
   ) throws DBException {
      List<SyncToolSpecification> syncTools = this.getSyncTools(lazyDatabaseContext);
      return McpServer.sync(transportProvider)
         .serverInfo(GeneralUtils.getProductName(), GeneralUtils.getProductVersion().toString())
         .capabilities(ServerCapabilities.builder().resources(false, false).tools(true).prompts(false).logging().completions().build())
         .tools(syncTools)
         .build();
   }

   private McpSyncServer createSyncServerForSingleSession(
      McpServerTransportProvider transportProvider, LazyValue<AIDatabaseContext, DBException> lazyDatabaseContext
   ) throws DBException {
      List<SyncToolSpecification> syncTools = this.getSyncTools(lazyDatabaseContext);
      return McpServer.sync(transportProvider)
         .serverInfo(GeneralUtils.getProductName(), GeneralUtils.getProductVersion().toString())
         .capabilities(ServerCapabilities.builder().resources(false, false).tools(true).prompts(false).logging().completions().build())
         .tools(syncTools)
         .build();
   }

   private List<SyncToolSpecification> getSyncTools(LazyValue<AIDatabaseContext, DBException> lazyDatabaseContext) throws DBException {
      DBPWorkspace workspace = ((AIDatabaseContext)lazyDatabaseContext.getInstance()).getDataSource().getDataSourceContainer().getProject().getWorkspace();
      AIAssistant assistant = AIAssistantRegistry.getInstance().getAssistant(workspace);
      AIToolboxManager toolboxManager = assistant.getToolboxManager();
      return toolboxManager.getAllFunctions(AIFunctionPurpose.MCP)
         .stream()
         .map(descriptor -> specificationFromDescriptor(descriptor, lazyDatabaseContext))
         .toList();
   }

   private static SyncToolSpecification specificationFromDescriptor(
      AIFunctionDescriptor descriptor, LazyValue<AIDatabaseContext, DBException> lazyDatabaseContext
   ) {
      return SyncToolSpecification.builder()
         .tool(toolFromDescriptor(descriptor))
         .callHandler(
            (exchange, arguments) -> {
               try {
                  log.debug("Calling MCP tool: " + descriptor.getId() + " with arguments: " + arguments.arguments());
                  AIFunctionContext context = new AIFunctionContext(
                     new VoidProgressMonitor(), (AIDatabaseContext)lazyDatabaseContext.getInstance(), new McpServerFactory.EmptyPromptGenerator()
                  );
                  AIFunction function = descriptor.getInstance();
                  AIFunctionResult functionResult = function.callFunction(context, arguments.arguments());
                  return CallToolResult.builder().addTextContent(functionResult.getValue().toString()).build();
               } catch (Exception var7) {
                  log.error("Error calling MCP tool: " + descriptor.getId(), var7);
                  return CallToolResult.builder().addTextContent(McpUtils.findRootCause(var7).getMessage()).isError(true).build();
               }
            }
         )
         .build();
   }

   private static Tool toolFromDescriptor(AIFunctionDescriptor descriptor) {
      return Tool.builder()
         .name(descriptor.getId())
         .title(descriptor.getName())
         .description(descriptor.getAiDescription())
         .inputSchema(schemaFromDescriptor(descriptor))
         .build();
   }

   private static JsonSchema schemaFromDescriptor(AIFunctionDescriptor descriptor) {
      Map<String, Object> properties = Arrays.stream(descriptor.getParameters())
         .collect(
            Collectors.toMap(
               AIFunctionParameter::getName, it -> new JsonSchemaType(it.getType(), it.getDescription(), it.getValidValues(), it.getDefaultValue())
            )
         );
      List<String> required = Arrays.stream(descriptor.getParameters())
         .filter(AIFunctionParameter::isRequired)
         .<String>map(AIFunctionParameter::getName)
         .toList();
      return new JsonSchema("object", properties, required, false, Map.of(), Map.of());
   }

   private static AIDatabaseContext aiDatabaseContextForDatasource(DBPWorkspace workspace, String projectId, String datasourceId) throws DBException {
      DBPProject project = workspace.getProjectById(projectId);
      if (project == null) {
         throw new DBException("Project not found: " + projectId);
      } else {
         DBPDataSourceContainer dataSource = project.getDataSourceRegistry().getDataSource(datasourceId);
         if (dataSource == null) {
            throw new DBException("Datasource not found: " + datasourceId);
         } else {
            // Port convention: CE-absent AICompletionSettings replaced by CE AIDataSourceSettings (same base type / behavior).
            AIContextSettings settings = new AIDataSourceSettings(dataSource);
            if (!settings.isMcpEnabled()) {
               throw new DBException("MCP is not enabled for datasource %s in project %s".formatted(datasourceId, projectId));
            } else {
               if (!dataSource.isConnected()) {
                  boolean connect = dataSource.connect(new VoidProgressMonitor(), true, false);
                  if (!connect) {
                     throw new DBException("Can't connect to datasource");
                  }
               }

               DBCExecutionContext executionContext = DBUtils.getOrOpenDefaultContext(dataSource.getDataSource(), false);
               return new Builder(new DBSLogicalDataSource(dataSource))
                  .setExecutionContext(executionContext)
                  .setScope(AIDatabaseScope.CURRENT_DATASOURCE)
                  .build();
            }
         }
      }
   }

   private static class EmptyPromptGenerator implements AIPromptGenerator {
      public String generatorId() {
         return "";
      }

      public String build(AIAssistant assistant, AIDatabaseContext context) {
         return "";
      }
   }
}
