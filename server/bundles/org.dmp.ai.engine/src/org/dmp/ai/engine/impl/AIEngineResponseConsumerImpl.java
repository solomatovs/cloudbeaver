package org.dmp.ai.engine.impl;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatResponseConsumer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.AIUsage;
import org.jkiss.dbeaver.model.ai.engine.AIEngine;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseChunk;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseConsumer;
import org.jkiss.dbeaver.model.ai.registry.AIEngineDescriptor;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

class AIEngineResponseConsumerImpl implements AIEngineResponseConsumer {
   private static final Log log = Log.getLog(AIEngineResponseConsumerImpl.class);
   private boolean logResponses;
   private final AIChatResponseConsumer chatListener;
   private final DBRProgressMonitor monitor;
   private final AIEngine<?> engine;
   private final AIChatConversation conversation;
   private final AIEngineDescriptor engineDescriptor;
   private boolean closed = false;
   private final AtomicReference<AIUsage> usageRef = new AtomicReference<>();
   private final Instant startTime = Instant.now();
   private final AtomicInteger systemPromptLength = new AtomicInteger(0);
   private final List<AIFunctionCall> functionCalls = new ArrayList<>();
   private final Consumer<List<AIFunctionCall>> functionCallConsumer;

   public AIEngineResponseConsumerImpl(
      AIChatResponseConsumer chatListener,
      DBRProgressMonitor monitor,
      AIEngine<?> engine,
      AIChatConversation conversation,
      AIEngineDescriptor engineDescriptor,
      Consumer<List<AIFunctionCall>> fcConsumer
   ) {
      this.chatListener = chatListener;
      this.monitor = monitor;
      this.engine = engine;
      this.conversation = conversation;
      this.engineDescriptor = engineDescriptor;
      this.functionCallConsumer = fcConsumer;
   }

   void setLogResponses(boolean logResponses) {
      this.logResponses = logResponses;
   }

   public void nextChunk(AIEngineResponseChunk chunk) {
      if (!this.monitor.isCanceled() && this.conversation.isActive()) {
         if (chunk.getReasoning() != null) {
            this.chatListener.nextReasoningChunk(chunk.getReasoning());
         } else if (chunk.getFunctionCall() != null) {
            if (this.logResponses) {
               System.err.println("AI function call " + chunk.getFunctionCall());
            }

            this.functionCalls.add(chunk.getFunctionCall());
         } else {
            List<String> choices = chunk.getChoices();
            if (!CommonUtils.isEmpty(choices)) {
               if (this.logResponses) {
                  System.err.print(choices);
               }

               this.chatListener.nextMessageChunk(choices.getFirst());
            }
         }
      } else {
         this.close(true);
      }
   }

   public void error(Throwable throwable) {
      if (this.logResponses) {
         throwable.printStackTrace(System.err);
      }

      this.chatListener.error(throwable);
      this.close(true);
   }

   public void completeBlock() {
      boolean hasFunctions = !this.functionCalls.isEmpty();
      this.close(!hasFunctions);
      if (hasFunctions) {
         this.functionCallConsumer.accept(this.functionCalls);
      }
   }

   public void usage(AIUsage usage) {
      this.usageRef.set(usage);
   }

   public void systemPromptLength(int length) {
      this.systemPromptLength.set(length);
   }

   public void warning(String message) {
      this.chatListener.warning(message);
   }

   private void close(boolean finishConversation) {
      if (!this.closed) {
         AIUsage usage = this.usageRef.get() != null ? this.usageRef.get() : new AIUsage(0, 0, 0, 0);
         AIMessageMeta messageMeta = new AIMessageMeta(
            "prompt",
            this.engineDescriptor.getId(),
            this.engine.getProperties().getModel(),
            usage,
            Duration.between(this.startTime, Instant.now()),
            this.systemPromptLength.get()
         );
         this.chatListener.complete(List.of(messageMeta), finishConversation);

         try {
            this.engine.close();
         } catch (Exception var5) {
            log.error(var5);
         }

         this.closed = true;
      }
   }
}
