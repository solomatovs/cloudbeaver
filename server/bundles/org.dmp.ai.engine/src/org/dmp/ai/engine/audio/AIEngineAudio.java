package org.dmp.ai.engine.audio;

import org.jkiss.dbeaver.DBException;

public interface AIEngineAudio {
   AITranscriptResult createSpeechTranscription(AIAudioStream var1) throws DBException;
}
