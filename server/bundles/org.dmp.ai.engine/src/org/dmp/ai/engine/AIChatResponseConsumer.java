package org.dmp.ai.engine;

import java.util.List;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;

public interface AIChatResponseConsumer {
   void nextMessageChunk(String var1);

   /** Streamed reasoning (chain-of-thought) delta, shown separately from the answer. */
   default void nextReasoningChunk(String delta) {
   }

   void processFunctionCall(AIMessage var1);

   void warning(String var1);

   void error(Throwable var1);

   void complete(List<AIMessageMeta> var1, boolean var2);
}
