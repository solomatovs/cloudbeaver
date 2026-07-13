package org.dmp.ai.engine.audio;

import org.jkiss.dbeaver.DBException;

public interface AIAssistantAudio {
   boolean supportTranscription() throws DBException;

   AITranscriptResult createSpeechTranscription(AIAudioStream var1) throws DBException;

   default void createTextPronounce() {
   }
}
