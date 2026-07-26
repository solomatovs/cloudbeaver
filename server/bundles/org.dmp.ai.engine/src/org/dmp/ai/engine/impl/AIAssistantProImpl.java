package org.dmp.ai.engine.impl;

import org.dmp.ai.engine.AIAssistantPro;
import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatRequest;
import org.dmp.ai.engine.AIChatResponseConsumer;
import org.dmp.ai.engine.AIChatSession;
import org.dmp.ai.engine.AIUtilsPro;
import org.dmp.ai.engine.audio.AIAudioStream;
import org.dmp.ai.engine.audio.AIEngineAudio;
import org.dmp.ai.engine.audio.AITranscriptResult;
import org.dmp.ai.rag.AIEmbeddingGenerator;
import org.dmp.ai.rag.AIEnginePropertiesEmbedding;
import org.dmp.ai.rag.AIScopeSelectorFactory;
import org.dmp.ai.rag.RAGResponse;
import org.dmp.ai.engine.registry.AIToolboxRegistryPro;
import org.jkiss.dbeaver.model.ai.AIConfigurationProfile;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.ai.registry.AISettingsUserContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIAssistantResponse;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionSettings;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.AIToolboxManager;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIEngine;
import org.jkiss.dbeaver.model.ai.engine.AIEngineRequest;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponse;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseChunk;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseConsumer;
import org.jkiss.dbeaver.model.ai.impl.AIAssistantImpl;
import org.jkiss.dbeaver.model.ai.impl.AIEngineRequestFactory;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.impl.DummyTokenCounter;
import org.jkiss.dbeaver.model.ai.registry.AIEngineDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIEngineRegistry;
import org.jkiss.dbeaver.model.app.DBPWorkspace;
import org.jkiss.dbeaver.model.exec.DBCFeatureNotSupportedException;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.dbeaver.utils.RuntimeUtils;
import org.jkiss.utils.CommonUtils;

public class AIAssistantProImpl extends AIAssistantImpl implements AIAssistantPro {
   private static final Log log = Log.getLog(AIAssistantProImpl.class);
   private static final boolean PRINT_SCOPE_INFO = false;
   private final AIScopeSelectorFactory scopeSelectorFactory = new AIScopeSelectorFactory();

   public AIAssistantProImpl(DBPWorkspace workspace) {
      super(workspace);
   }

   protected AIToolboxManager createToolboxManager() {
      return new AIToolboxRegistryPro();
   }

   protected AIEngineRequestFactory createRequestFactory() {
      return new AIEngineRequestFactoryPro(new DummyTokenCounter());
   }

   @Override
   public AIAssistantResponse generateText(
      DBRProgressMonitor monitor, AIConfigurationProfile profile, AIFunctionContext functionContext, List<AIMessage> messages
   ) throws DBException {
      RAGResponse ragResponse = this.selectRelevantContext(monitor, profile, functionContext, messages);
      AIAssistantResponse result = super.generateText(monitor, profile, functionContext, messages);
      // Enterprise edition persisted the smart-completion result via the commercial
      // com.dbeaver.model.qm.QMService (QMServiceProvider workspace). That service is not part of
      // this fork, so the best-effort legacy smart-completion history save has been dropped.

      List<AIMessageMeta> meta = new ArrayList<>(result.getMeta());
      meta.add(ragResponse.ragResponseMeta());
      return new AIAssistantResponse(result.getType(), result.getText(), meta);
   }

   @Override
   public boolean isFunctionSupported(AIConfigurationProfile profile) {
      AIToolboxManager toolboxManager = this.getToolboxManager();
      AIFunctionSettings functionSettings = toolboxManager.getFunctionSettings();
      if (!functionSettings.isFunctionsEnabled()) {
         return false;
      } else {
         try {
            AIEngineDescriptor engineDescriptor = profile.getEngineDescriptor();
            return engineDescriptor.isSupportsFunctions();
         } catch (DBException var4) {
            log.debug(var4);
            return false;
         }
      }
   }

   @Override
   public CompletableFuture<AIChatConversation> generateTextStream(
      DBRProgressMonitor monitor, AIChatSession chatSession, AIChatConversation conversation, AIChatRequest request, AIChatResponseConsumer chatListener
   ) throws DBException {
      this.checkAiEnablement();
      AIConfigurationProfile profile = AISettingsManager.getStaticSettings().getDefaultConfiguration();
      CompletableFuture<AIChatConversation> future = conversation.startConversation();

      try {
         AIEngineDescriptor engineDescriptor = profile.getEngineDescriptor();
         AIEngine<?> engine = engineDescriptor.createEngineInstance(profile);
         AIFunctionContext functionContext = new AIFunctionContext(monitor, request.context(), conversation.getPromptGenerator());
         List<AIMessage> curMessages = new ArrayList<>(request.messages());
         AIEngineResponseConsumerImpl engineResponseConsumer = new AIEngineResponseConsumerImpl(
            chatListener, monitor, engine, conversation, engineDescriptor, new AIFunctionCallConsumer(chatSession, chatListener, conversation, monitor)
         );
         engineResponseConsumer.setLogResponses(this.isLoggingEnabled());
         if (request.confirmation() != null) {
            if (!(request.confirmation() instanceof AIFunctionCallConfirmation fcc)) {
               conversation.promptProcessed(true);
               throw new DBCFeatureNotSupportedException();
            }

            this.processFunctionCalls(chatSession, conversation, chatListener, functionContext, request, fcc.getFunctionCalls());
         } else {
            this.executeEngineStreamRequest(monitor, profile, functionContext, curMessages, engineResponseConsumer, engine);
         }

         return future;
      } catch (Exception var14) {
         if (var14 instanceof DBException dbe) {
            throw dbe;
         } else {
            throw new DBException("Error requesting completion stream", var14);
         }
      }
   }

   private void executeEngineStreamRequest(
      DBRProgressMonitor monitor,
      AIConfigurationProfile profile,
      AIFunctionContext functionContext,
      List<AIMessage> messages,
      AIEngineResponseConsumer listener,
      AIEngine<?> engine
   ) throws DBException {
      AIEngineRequest request = this.getRequestFactory().build(monitor, this, profile, engine, functionContext, messages);
      if (this.isLoggingEnabled()) {
         log.debug("AI chat request:\n" + CommonUtils.addTextIndent(request.getMessages().toString(), "\t"));
         log.debug("AI chat request functions: " + request.getFunctions().stream().map(AIFunctionDescriptor::getId).toList());
         AIDatabaseContext context = functionContext.getContext();
         if (context != null) {
         }
      }

      AtomicBoolean isTruncated = new AtomicBoolean();
      isTruncated.set(request.wasPromptTruncated());
      callWithRetry(listener, () -> {
         if (isTruncated.get()) {
            isTruncated.set(false);
            listener.warning("Context description was truncated");
         }

         int systemPromptLength = AIPromptUtils.calcSystemPromptLength(request.getMessages());
         listener.systemPromptLength(systemPromptLength);
         if (AIUtilsPro.useStreamMode()) {
            engine.requestCompletionStream(monitor, request, listener);
         } else {
            AIEngineResponse response = engine.requestCompletion(monitor, request);
            if (response.getFunctionCall() != null) {
               listener.nextChunk(new AIEngineResponseChunk(response.getFunctionCall()));
               listener.usage(response.getUsage());
               listener.completeBlock();
            } else if (response.getVariants() != null) {
               listener.nextChunk(new AIEngineResponseChunk(response.getVariants()));
               listener.usage(response.getUsage());
               listener.completeBlock();
            } else {
               listener.error(new DBException("Empty response"));
            }
         }

         return null;
      });
   }

   private void processFunctionCalls(
      AIChatSession chatSession,
      AIChatConversation conversation,
      AIChatResponseConsumer chatListener,
      AIFunctionContext functionContext,
      AIChatRequest request,
      List<AIFunctionCall> functionCalls
   ) {
      if (!chatSession.isClosed()) {
         List<AIMessage> messages = request.messages();
         AIDatabaseContext context = request.context();
         List<AIMessage> newMessages = new ArrayList<>(messages);
         // DMP: the job below runs on a fresh thread; re-bind the settings user captured
         // here so the follow-up generateTextStream() sees per-user AI settings.
         String settingsUserId = AISettingsUserContext.getCurrentUserId();
         RuntimeUtils.scheduleJob("Process AI function calls", monitor -> AISettingsUserContext.withUser(settingsUserId, () -> {
            for (AIFunctionCall fc : functionCalls) {
               AIFunctionDescriptor function = fc.getOrResolveFunction(this.getToolboxManager());
               if (function != null) {
                  if (functionContext.getFunctionCalls().size() >= 10) {
                     chatListener.error(new DBException("Too many AI function calls (10)"));
                     return;
                  }

                  fc.transformArguments(context, functionContext);
                  functionContext.addFunctionCall(fc);

                  try {
                     AIFunctionResult result;
                     if (function.getType() == AIFunctionType.ACTION && DBWorkbench.getPlatform().getApplication().isHeadlessMode()) {
                        result = new AIFunctionResult(AIFunctionType.ACTION, fc.getArguments());
                     } else {
                        result = this.callFunction(functionContext, fc);
                     }

                     AIMessage fcMessage = AIMessage.functionCall(fc, result);
                     chatListener.processFunctionCall(fcMessage);
                     if (function.getType() == AIFunctionType.INFORMATION || result.getException() != null) {
                        newMessages.add(fcMessage);
                     }
                  } catch (Exception var16) {
                     chatListener.error(var16);
                     conversation.promptProcessed(true);
                     return;
                  }
               } else {
                  log.warn("Invalid function call without function reference");
               }
            }

            if (!newMessages.equals(messages)) {
               try {
                  this.generateTextStream(monitor, chatSession, conversation, new AIChatRequest(context, newMessages, null), chatListener);
               } catch (Exception var15) {
                  chatListener.error(var15);
               }
            } else {
               conversation.promptProcessed(true);
            }
         }));
      }
   }

   @Override
   public boolean supportTranscription() {
      try {
         AIConfigurationProfile profile = AISettingsManager.getStaticSettings().getDefaultConfiguration();
         try (AIEngine<?> engine = this.createEngine(profile)) {
            return engine instanceof AIEngineAudio;
         }
      } catch (DBException e) {
         log.debug(e);
         return false;
      }
   }

   @Override
   public AITranscriptResult createSpeechTranscription(AIAudioStream audio) throws DBException {
      AIConfigurationProfile profile = AISettingsManager.getStaticSettings().getDefaultConfiguration();
      AIEngine<?> engine = this.createEngine(profile);

      AITranscriptResult var4;
      label40: {
         try {
            if (engine instanceof AIEngineAudio transcriber) {
               var4 = transcriber.createSpeechTranscription(audio);
               break label40;
            }
         } catch (Throwable var6) {
            if (engine != null) {
               try {
                  engine.close();
               } catch (Throwable var5) {
                  var6.addSuppressed(var5);
               }
            }

            throw var6;
         }

         if (engine != null) {
            engine.close();
         }

         throw new DBException("Transcription is not supported");
      }

      if (engine != null) {
         engine.close();
      }

      return var4;
   }

   private RAGResponse selectRelevantContext(
      DBRProgressMonitor monitor, AIConfigurationProfile profile, AIFunctionContext functionContext, List<AIMessage> messages
   ) {
      AIDatabaseContext originalContext = functionContext.getContext();
      if (originalContext == null || originalContext.getScope() == AIDatabaseScope.CUSTOM) {
         return RAGResponse.zero(originalContext);
      } else if (!AIUtilsPro.isRagEnabled()) {
         return RAGResponse.zero(originalContext);
      } else {
         try {
            AIEngine<?> engine = this.createEngine(profile);

            RAGResponse var8;
            label71: {
               label78: {
                  try {
                     if (engine instanceof AIEmbeddingGenerator generator) {
                        AIEngineDescriptor engineDescriptor = AIEngineRegistry.getInstance().getDescriptorByEngineClass(engine.getClass());
                        if (engineDescriptor == null) {
                           log.error("Engine descriptor not found for " + engine.getClass().getName());
                           var8 = RAGResponse.zero(originalContext);
                           break label78;
                        }

                        var8 = this.scopeSelectorFactory
                           .getScopeSelector()
                           .select(monitor, engineDescriptor.getId(), generator, (AIEnginePropertiesEmbedding)engine.getProperties(), originalContext, messages);
                        break label71;
                     }
                  } catch (Throwable var10) {
                     if (engine != null) {
                        try {
                           engine.close();
                        } catch (Throwable var9) {
                           var10.addSuppressed(var9);
                        }
                     }

                     throw var10;
                  }

                  if (engine != null) {
                     engine.close();
                  }

                  return RAGResponse.zero(originalContext);
               }

               if (engine != null) {
                  engine.close();
               }

               return var8;
            }

            if (engine != null) {
               engine.close();
            }

            return var8;
         } catch (Exception var11) {
            log.error("Error selecting relevant context", var11);
            return RAGResponse.zero(originalContext);
         }
      }
   }
}
