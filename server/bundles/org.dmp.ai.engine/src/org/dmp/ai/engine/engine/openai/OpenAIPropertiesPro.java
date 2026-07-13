package org.dmp.ai.engine.engine.openai;

import com.google.gson.annotations.SerializedName;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIProperties;
import org.jkiss.dbeaver.model.meta.Property;

public class OpenAIPropertiesPro extends OpenAIProperties implements OpenAIBaseProProperties {
   public static final String DEFAULT_TRANSCRIBE_MODEL = "whisper-1";
   @SerializedName("transcribe.model")
   private String transcribeModel;
   @SerializedName("embedding.model")
   private String embeddingModelName;
   @SerializedName("embedding.dimension")
   private Integer embeddingDimension;

   @Override
   public String getTranscribeModel() {
      return this.transcribeModel != null ? this.transcribeModel : "whisper-1";
   }

   public void setTranscribeModel(String transcribeModel) {
      this.transcribeModel = transcribeModel;
   }

   @Property(
      order = 7
   )
   public String getEmbeddingModelName() {
      return this.embeddingModelName != null ? this.embeddingModelName : "text-embedding-3-small";
   }

   public void setEmbeddingModelName(String embeddingModelName) {
      this.embeddingModelName = embeddingModelName;
   }

   @Property(
      order = 8,
      required = true
   )
   public int getEmbeddingDimension() {
      return this.embeddingDimension != null ? this.embeddingDimension : 1536;
   }

   public void setEmbeddingDimension(Integer embeddingDimension) {
      this.embeddingDimension = embeddingDimension;
   }
}
