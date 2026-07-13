package org.dmp.ai.engine;

import org.dmp.ai.engine.audio.AIAssistantAudio;
import java.util.concurrent.CompletableFuture;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIAssistant;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public interface AIAssistantPro extends AIAssistant, AIAssistantAudio {
   CompletableFuture<AIChatConversation> generateTextStream(
      DBRProgressMonitor var1, AIChatSession var2, AIChatConversation var3, AIChatRequest var4, AIChatResponseConsumer var5
   ) throws DBException;
}
