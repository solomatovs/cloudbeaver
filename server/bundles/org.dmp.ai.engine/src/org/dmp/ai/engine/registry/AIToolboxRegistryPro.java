package org.dmp.ai.engine.registry;

import org.dmp.ai.engine.registry.mcp.McpClientFactory;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIToolbox;
import org.jkiss.dbeaver.model.ai.registry.AIToolboxDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIToolboxInternalDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIToolboxRegistry;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.model.secret.DBSSecretController;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.CommonUtils;

/**
 * Pro toolbox registry: loads external MCP-based toolboxes from {@code mcp.json} (plain) or from the
 * secret controller (encrypted).
 *
 * <p>Commercial adaptation: the decompiled Enterprise source used {@code com.dbeaver.model.DBSecureConfigurationController}
 * (absent in the Community Edition) as an {@code instanceof} check on the platform configuration
 * controller, falling back to {@link DBSSecretController} when the controller was not a secure one.
 * Since {@code DBSecureConfigurationController} does not exist in CE, that branch is dropped and the
 * secure MCP config is always stored/loaded via the CE-available {@link DBSSecretController}
 * (the former fallback path). All toolbox-construction logic is preserved.
 */
public class AIToolboxRegistryPro extends AIToolboxRegistry {
   private static final Log log = Log.getLog(AIToolboxRegistryPro.class);
   public static final String MCP_CONFIG_FILE_NAME = "mcp.json";
   private static final String MCP_SECRET_KEY = "mcp/config";
   private static final String TAG_MCP_SERVERS = "mcpServers";
   private static final String EMPTY_MCP_CONFIG = "{\"mcpServers\":{}}";

   public void saveToolboxSettings(List<? extends AIToolbox> toolboxes) throws DBException {
      Map<String, Map<String, Object>> toolboxConfigurations = new LinkedHashMap<>();

      for (AIToolbox toolbox : toolboxes) {
         if (!(toolbox instanceof AIToolboxInternalDescriptor)) {
            toolboxConfigurations.put(toolbox.getToolboxId(), new LinkedHashMap<>(toolbox.getToolboxSettings()));
         }
      }

      Map<String, Object> root = new LinkedHashMap<>();
      root.put("mcpServers", new LinkedHashMap<>(toolboxConfigurations));
      String content = JSONUtils.PRETTY_GSON.toJson(root);
      boolean encrypted = this.getFunctionSettings().isMcpConfigEncrypted();
      if (encrypted) {
         this.saveSecure(content);
         DBWorkbench.getPlatform().getConfigurationController().saveConfigurationFile("mcp.json", "{\"mcpServers\":{}}");
      } else {
         DBWorkbench.getPlatform().getConfigurationController().saveConfigurationFile("mcp.json", content);
         this.clearSecure();
      }

      List<AIToolboxDescriptor> externalToolboxes = new ArrayList<>();

      for (Entry<String, Map<String, Object>> entry : toolboxConfigurations.entrySet()) {
         externalToolboxes.add(new AIToolboxExternalDescriptor(new McpClientFactory(), this, entry.getKey(), entry.getValue()));
      }

      this.updateExternalToolboxes(externalToolboxes);
   }

   // Commercial adaptation: DBSecureConfigurationController is CE-absent; use DBSSecretController directly.
   private void saveSecure(String content) throws DBException {
      DBSSecretController.getGlobalSecretController().setPrivateSecretValue("mcp/config", content);
   }

   private void clearSecure() {
      try {
         DBSSecretController.getGlobalSecretController().setPrivateSecretValue("mcp/config", null);
      } catch (Exception var3) {
         log.debug("Could not clear secure MCP config: " + var3.getMessage());
      }
   }

   protected List<AIToolboxDescriptor> readExternalToolboxes() throws DBException {
      String mcpConfig = null;
      if (this.getFunctionSettings().isMcpConfigEncrypted()) {
         mcpConfig = this.loadSecure();
      }

      if (CommonUtils.isEmpty(mcpConfig)) {
         mcpConfig = DBWorkbench.getPlatform().getConfigurationController().loadConfigurationFile("mcp.json");
      }

      if (CommonUtils.isEmpty(mcpConfig)) {
         return super.readExternalToolboxes();
      } else {
         try {
            Object var16;
            try (Reader configReader = new StringReader(mcpConfig)) {
               Map<String, Object> configuration = JSONUtils.parseMap(JSONUtils.GSON, configReader);
               Map<String, Object> servers;
               if (configuration.get("mcpServers") instanceof Map<?, ?> m) {
                  servers = (Map<String, Object>)m;
               } else {
                  servers = configuration;
               }

               List<AIToolboxDescriptor> toolboxes = new ArrayList<>();

               for (Entry<String, ?> entry : servers.entrySet()) {
                  String serverId = entry.getKey();
                  if (entry.getValue() instanceof Map<?, ?> m) {
                     AIToolboxExternalDescriptor aed = new AIToolboxExternalDescriptor(new McpClientFactory(), this, serverId, (Map<String, Object>)m);
                     toolboxes.add(aed);
                  }
               }

               var16 = toolboxes;
            }

            return (List<AIToolboxDescriptor>)var16;
         } catch (IOException var13) {
            throw new DBException("Error reading local mcp configuration", var13);
         }
      }
   }

   // Commercial adaptation: DBSecureConfigurationController is CE-absent; use DBSSecretController directly.
   private String loadSecure() {
      try {
         return DBSSecretController.getGlobalSecretController().getPrivateSecretValue("mcp/config");
      } catch (Exception var3) {
         log.error("Error loading secure MCP configuration", var3);
         return null;
      }
   }
}
