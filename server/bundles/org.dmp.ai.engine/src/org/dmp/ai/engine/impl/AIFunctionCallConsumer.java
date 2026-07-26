package org.dmp.ai.engine.impl;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatResponseConsumer;
import org.dmp.ai.engine.AIChatSession;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionParameter;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.registry.AISettingsUserContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

public class AIFunctionCallConsumer implements Consumer<List<AIFunctionCall>> {
   private static final Log log = Log.getLog(AIFunctionCallConsumer.class);
   private final AIChatSession chatSession;
   private final AIChatResponseConsumer chatListener;
   private final AIChatConversation conversation;
   private final DBRProgressMonitor monitor;
   // DMP: the consumer is created on a thread with the settings user bound, but accept()
   // fires from streaming (reactor) threads — capture the user and re-bind it there so
   // per-user AI settings resolve on conversation continuations after tool calls.
   private final String settingsUserId;

   public AIFunctionCallConsumer(AIChatSession chatSession, AIChatResponseConsumer chatListener, AIChatConversation conversation, DBRProgressMonitor monitor) {
      this.chatSession = chatSession;
      this.chatListener = chatListener;
      this.conversation = conversation;
      this.monitor = monitor;
      this.settingsUserId = AISettingsUserContext.getCurrentUserId();
   }

   public void accept(List<AIFunctionCall> aiFunctionCalls) {
      AISettingsUserContext.withUser(this.settingsUserId, () -> this.doAccept(aiFunctionCalls));
   }

   private void doAccept(List<AIFunctionCall> aiFunctionCalls) {
      List<AIFunctionCall> validFunctionCalls = new ArrayList<>();
      List<AIFunctionCall> invalidFunctionCalls = new ArrayList<>();

      for (AIFunctionCall fc : aiFunctionCalls) {
         AIFunctionDescriptor function = fc.getOrResolveFunction(this.chatSession.getAssistant().getToolboxManager());
         if (function == null) {
            invalidFunctionCalls.add(fc);
            continue;
         }

         boolean hasInvalidParameters = false;
         for (AIFunctionParameter parameter : function.getParameters()) {
            if (parameter.isRequired()) {
               String strValue = CommonUtils.toString(fc.getArguments().get(parameter.getName()));
               if (CommonUtils.isEmpty(strValue)) {
                  hasInvalidParameters = true;
                  break;
               }
            }
         }

         if (hasInvalidParameters) {
            invalidFunctionCalls.add(fc);
         } else {
            validFunctionCalls.add(fc);
         }
      }

      if (!invalidFunctionCalls.isEmpty()) {
         this.chatListener
            .warning(
               "Invalid function call(s): "
                  + invalidFunctionCalls.stream().<CharSequence>map(AIFunctionCall::getFunctionDisplayName).collect(Collectors.joining(", "))
            );
      }

      this.chatSession.declineFunctionCalls(this.conversation, invalidFunctionCalls);
      if (validFunctionCalls.isEmpty()) {
         try {
            this.chatSession.processAICompletion(this.monitor, this.conversation, this.chatListener, null, null);
         } catch (DBException var13) {
            log.error(var13);
         }
      } else {
         AIChatMessage confirmMessage = this.conversation.addMessage(AIMessage.functionConfirmation(validFunctionCalls));
         this.chatSession.notifyMessageAdd(this.conversation, confirmMessage);
      }
   }
}
