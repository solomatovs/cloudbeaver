package org.dmp.service.ai.gql;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.WebAction;
import io.cloudbeaver.WebObjectId;
import io.cloudbeaver.WebParameterSecure;
import io.cloudbeaver.WebProjectAction;
import io.cloudbeaver.model.WebAsyncTaskInfo;
import io.cloudbeaver.model.WebPropertyInfo;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.DBWService;
import org.dmp.service.ai.model.SystemMessageType;
import org.dmp.service.ai.model.WebAIChatConversation;
import org.dmp.service.ai.model.WebAIDataSourceSettings;
import org.dmp.service.ai.model.WebAIToolboxInfo;
import org.dmp.service.ai.model.WebAIToolsSettingsInfo;
import org.dmp.service.ai.model.functions.WebAIFunctionInfo;
import org.dmp.service.ai.model.inputs.DataSourceId;
import org.dmp.service.ai.model.inputs.WebAIChatConversationInput;
import org.dmp.service.ai.model.inputs.WebAIToolboxSettingsInput;
import org.dmp.service.ai.model.inputs.WebAiChatCompletionSettingsInput;
import io.cloudbeaver.service.sql.WebSQLContextInfo;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

public interface DBWServiceAI extends DBWService {
   @WebAction(
      requirePermissions = {"admin"}
   )
   WebAISettingsConfig getAiSettings() throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   List<WebAIEngine> getEngineConfigurations() throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   List<WebPropertyInfo> getEngineConfigurationParameters(WebSession var1, String var2, Map<String, Object> var3) throws DBWebException;

   @WebAction
   List<WebAIFunctionInfo> getFunctions(WebSession var1) throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   WebAISettingsConfig saveAiSettings(WebSession var1, WebAISettingsConfig var2) throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   boolean saveEngineConfiguration(WebSession var1, String var2, @WebParameterSecure Map<String, Object> var3) throws DBWebException;

   @WebAction
   WebAsyncTaskInfo performQueryCompletion(WebSession var1, WebSQLContextInfo var2, String var3) throws DBWebException;

   @WebAction
   String performQueryCompletionResult(WebSession var1, String var2) throws DBWebException;

   @WebAction
   WebAIChatConversation createChat(WebSession var1, WebAIChatConversationInput var2) throws DBWebException;

   @WebAction
   WebAIChatConversation updateChatConversation(WebSession var1, String var2, WebAIChatConversationInput var3) throws DBWebException;

   @WebAction
   boolean deleteChatConversation(WebSession var1, String var2) throws DBWebException;

   @WebAction
   List<WebAIChatConversation> getChatConversations(WebSession var1, DataSourceId var2) throws DBWebException;

   @WebAction
   WebAIChatConversation getChatConversationInfo(WebSession var1, String var2, Boolean var3) throws DBWebException;

   @WebAction
   WebServiceAI.WebAISendChatMessageInfo asyncSendChatMessage(WebSession var1, String var2, String var3) throws DBWebException;

   @WebAction
   boolean setLastChatMessage(WebSession var1, String var2, String var3) throws DBWebException;

   @WebAction
   WebServiceAI.WebAISendChatMessageInfo asyncSendSystemChatMessage(WebSession var1, String var2, SystemMessageType var3, Map<String, Object> var4) throws DBWebException;

   @WebAction
   WebAIDataSourceSettings getDataSourceAiSettings(HttpServletRequest var1, WebSession var2, DataSourceId var3) throws DBWebException;

   @WebProjectAction(
      requireProjectPermissions = {"project-datasource-edit"}
   )
   WebAIDataSourceSettings saveDataSourceAiSettings(
      HttpServletRequest var1, WebSession var2, @WebObjectId String var3, DataSourceId var4, WebAiChatCompletionSettingsInput var5
   ) throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   WebAIToolsSettingsInfo getToolsSettings(WebSession var1) throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   WebAIToolboxInfo saveToolboxSettings(WebSession var1, @WebParameterSecure WebAIToolboxSettingsInput var2) throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   List<WebAIToolboxInfo> deleteToolbox(WebSession var1, List<String> var2) throws DBWebException;

   @WebAction(
      requirePermissions = {"admin"}
   )
   WebAIToolsSettingsInfo setFunctionsEnabled(WebSession var1, boolean var2) throws DBWebException;
}
