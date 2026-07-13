package org.dmp.ai.engine;

import org.jkiss.dbeaver.model.ai.AIContextSettings;

public interface AIChatListener {
   default void messageAdded(AIChatConversation conversation, AIChatMessage message) {
   }

   default void messageRemoved(AIChatConversation conversation, AIChatMessage message) {
   }

   default void conversationChanged(AIChatConversation conversation) {
   }

   default void settingsChanged(AIContextSettings settings) {
   }

   default void conversationRenamed(AIChatConversation conversation, String newName) {
   }

   default void busyChanged(boolean busy) {
   }

   default void messageChunkReceived(AIChatConversation conversation, AIChatMessage message, String chunk) {
   }
}
