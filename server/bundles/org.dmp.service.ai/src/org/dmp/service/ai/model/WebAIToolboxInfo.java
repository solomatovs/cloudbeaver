package org.dmp.service.ai.model;

import org.dmp.ai.engine.registry.AIToolboxExternalDescriptor;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionPurpose;
import org.jkiss.dbeaver.model.ai.AIToolbox;
import org.jkiss.dbeaver.model.ai.AIToolboxManager;
import org.jkiss.dbeaver.model.ai.AIFunctionSettings.ToolboxSettings;
import org.jkiss.dbeaver.model.ai.registry.AIFunctionCategoryDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIFunctionInternalDescriptor;
import org.jkiss.utils.CommonUtils;

public class WebAIToolboxInfo {
   private static final Log log = Log.getLog(WebAIToolboxInfo.class);
   private final String id;
   private final String name;
   private final String description;
   private final boolean internal;
   private final boolean enabled;
   private final Map<String, Object> configuration;
   private final WebAIToolboxStatus status;
   private final String statusMessage;
   private final List<WebAIFunctionInfo> tools;

   public WebAIToolboxInfo(
      String id,
      String name,
      String description,
      boolean internal,
      boolean enabled,
      Map<String, Object> configuration,
      WebAIToolboxStatus status,
      String statusMessage,
      List<WebAIFunctionInfo> tools
   ) {
      this.id = id;
      this.name = name;
      this.description = description;
      this.internal = internal;
      this.enabled = enabled;
      this.configuration = configuration;
      this.status = status;
      this.statusMessage = statusMessage;
      this.tools = tools;
   }

   public String getId() {
      return this.id;
   }

   public String getName() {
      return this.name;
   }

   public String getDescription() {
      return this.description;
   }

   public boolean isInternal() {
      return this.internal;
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public Map<String, Object> getConfiguration() {
      return this.configuration;
   }

   public WebAIToolboxStatus getStatus() {
      return this.status;
   }

   public String getStatusMessage() {
      return this.statusMessage;
   }

   public List<WebAIFunctionInfo> getTools() {
      return this.tools;
   }

   public static WebAIToolboxInfo fromToolbox(AIToolboxManager toolboxManager, AIToolbox toolbox) {
      ToolboxSettings toolboxSettings = toolboxManager.getFunctionSettings().getToolboxSettings(toolbox);
      List<AIFunctionDescriptor> functions = getVisibleSupportedFunctions(toolbox);
      Map<String, AIFunctionCategoryDescriptor> categories = new HashMap<>();

      for (AIFunctionCategoryDescriptor category : toolboxManager.getAllCategories()) {
         categories.put(category.getId(), category);
      }

      List<WebAIFunctionInfo> webFunctions = functions.stream()
         .map(
            function -> {
               AIFunctionCategoryDescriptor category = function.getCategoryId() == null ? null : categories.get(function.getCategoryId());
               return new WebAIFunctionInfo(
                  function.getId(),
                  function.getName(),
                  function.getType(),
                  getFunctionDescription(function),
                  function.getCategoryId(),
                  category == null ? null : category.getName(),
                  toolboxSettings.isFunctionEnabled(function),
                  function.isEnabledByDefault()
               );
            }
         )
         .toList();
      String statusMessage = getToolboxStatusMessage(toolbox, toolboxSettings, webFunctions);
      WebAIToolboxStatus status = getToolboxStatus(toolbox, toolboxSettings, webFunctions);
      AIToolboxExternalDescriptor externalDescriptor = toolbox instanceof AIToolboxExternalDescriptor descriptor ? descriptor : null;
      String description = externalDescriptor != null && externalDescriptor.getMetadataLoadError() != null ? null : toolbox.getDescription();
      return new WebAIToolboxInfo(
         toolbox.getToolboxId(),
         toolbox.getDisplayName(),
         description,
         "db".equals(toolbox.getToolboxId()),
         toolboxSettings.isEnabled(),
         toolbox.getToolboxSettings(),
         status,
         statusMessage,
         webFunctions
      );
   }

   private static String getFunctionDescription(AIFunctionDescriptor function) {
      if (function instanceof AIFunctionInternalDescriptor internalDescriptor && CommonUtils.isNotEmpty(internalDescriptor.getUserDescription())) {
         return internalDescriptor.getUserDescription();
      }

      return function.getAiDescription();
   }

   private static List<AIFunctionDescriptor> getVisibleSupportedFunctions(AIToolbox toolbox) {
      try {
         if (toolbox instanceof AIToolboxExternalDescriptor externalDescriptor && externalDescriptor.getMetadataLoadError() != null) {
            return List.of();
         }

         return toolbox.getSupportedFunctions(AIFunctionPurpose.TOOL).stream().filter(function -> !function.isSystem()).toList();
      } catch (Exception var2) {
         log.warn("Can't get supported functions for toolbox " + toolbox.getToolboxId(), var2);
         return List.of();
      }
   }

   private static WebAIToolboxStatus getToolboxStatus(AIToolbox toolbox, ToolboxSettings toolboxSettings, List<WebAIFunctionInfo> functions) {
      if (!toolboxSettings.isEnabled()) {
         return WebAIToolboxStatus.DISABLED;
      } else {
         if (toolbox instanceof AIToolboxExternalDescriptor externalDescriptor && !externalDescriptor.isMetadataInitialized()) {
            return WebAIToolboxStatus.ERROR;
         }

         return toolbox.isAccessible() && !functions.isEmpty() ? WebAIToolboxStatus.AVAILABLE : WebAIToolboxStatus.ERROR;
      }
   }

   private static String getToolboxStatusMessage(AIToolbox toolbox, ToolboxSettings toolboxSettings, List<WebAIFunctionInfo> functions) {
      if (!toolboxSettings.isEnabled()) {
         return "Toolbox is disabled";
      } else {
         if (toolbox instanceof AIToolboxExternalDescriptor externalDescriptor && externalDescriptor.getMetadataLoadError() != null) {
            Throwable error = externalDescriptor.getMetadataLoadError();
            return CommonUtils.isNotEmpty(error.getMessage()) ? error.getMessage() : error.toString();
         }

         if (!toolbox.isAccessible()) {
            return CommonUtils.notEmpty(toolbox.getDescription());
         } else {
            return functions.isEmpty() ? "No available tools" : null;
         }
      }
   }
}
