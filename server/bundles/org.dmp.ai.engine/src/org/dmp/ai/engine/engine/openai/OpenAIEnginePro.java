package org.dmp.ai.engine.engine.openai;

import org.dmp.ai.engine.audio.AIAudioStream;
import org.dmp.ai.engine.audio.AIEngineAudio;
import org.dmp.ai.engine.audio.AITranscriptResult;
import org.dmp.ai.engine.engine.openai.client.EmbeddingObject;
import org.dmp.ai.engine.engine.openai.client.EmbeddingObjectList;
import org.dmp.ai.engine.engine.openai.client.OpenAIClientPro;
import org.dmp.ai.rag.AIEmbeddingGenerator;
import org.dmp.ai.rag.AIEmbeddingRequest;
import org.dmp.ai.rag.AIEmbeddingResponse;
import java.util.List;
import java.util.concurrent.ExecutionException;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIClientResponses;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIEngine;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIRequestFilter;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class OpenAIEnginePro<PROPERTIES extends OpenAIBaseProProperties> extends OpenAIEngine<PROPERTIES> implements AIEngineAudio, AIEmbeddingGenerator {
   public OpenAIEnginePro(PROPERTIES properties) {
      super(properties);
   }

   @Override
   public AITranscriptResult createSpeechTranscription(AIAudioStream audio) throws DBException {
      try {
         return this.createTranscriber().transcribe(audio).get();
      } catch (InterruptedException var3) {
         Thread.currentThread().interrupt();
         throw new DBException("Transcription was interrupted", var3);
      } catch (ExecutionException var4) {
         throw new DBException("Error transcribing audio: " + var4.getMessage(), var4);
      }
   }

   public AIEmbeddingResponse embedTexts(DBRProgressMonitor monitor, AIEmbeddingRequest request) throws DBException {
      OpenAIClientPro clientPro = (OpenAIClientPro)this.openAiService.getInstance();
      EmbeddingObjectList floats = clientPro.embedTexts(
         monitor,
         request.texts(),
         ((OpenAIBaseProProperties)this.properties).getEmbeddingModelName(),
         ((OpenAIBaseProProperties)this.properties).getEmbeddingDimension()
      );
      return new AIEmbeddingResponse(
         floats.data().stream().map(EmbeddingObject::embedding).toList(),
         floats.usage().promptTokens(),
         ((OpenAIBaseProProperties)this.properties).getEmbeddingModelName()
      );
   }

   protected OpenAITranscriber<OpenAIBaseProProperties> createTranscriber() throws DBException {
      return new OpenAITranscriber<>(this.createClient(), (OpenAIBaseProProperties)this.properties);
   }

   protected OpenAIClientResponses createClient() throws DBException {
      String token = ((OpenAIBaseProProperties)this.properties).getToken();
      if (token != null && !token.isEmpty()) {
         String baseUrl = ((OpenAIBaseProProperties)this.properties).getBaseUrl();
         if (baseUrl == null || baseUrl.isEmpty()) {
            baseUrl = "https://api.openai.com/v1/";
         }

         return new OpenAIClientPro(baseUrl, List.of(new OpenAIRequestFilter(token)));
      } else {
         throw new DBException("OpenAI API token is not set");
      }
   }
}
