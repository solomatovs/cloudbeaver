package org.dmp.ai.engine.engine.ollama;

import com.google.gson.annotations.SerializedName;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.model.ai.AIConfigurationProfile;
import org.jkiss.dbeaver.model.ai.engine.AIEngineProperties;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.meta.Property;
import org.jkiss.utils.CommonUtils;

public class OllamaProperties implements AIEngineProperties {
   private static final String OLLAMA_HOSTNAME = "ollama.hostname";
   private static final String OLLAMA_MODEL = "ollama.model";
   private static final String OLLAMA_CONTEXT_SIZE = "ollama.context.size";
   private static final String GPT_MODEL_TEMPERATURE = "gpt.model.temperature";
   private static final String GPT_LOG_QUERY = "gpt.log.query";
   @SerializedName("ollama.hostname")
   private String hostname;
   @SerializedName("ollama.model")
   private String model;
   @SerializedName("ollama.context.size")
   private int contextSize = 3000;
   @SerializedName("gpt.model.temperature")
   private double temperature;
   @SerializedName("gpt.log.query")
   private boolean loggingEnabled;

   @Property(
      order = 1,
      required = true
   )
   public String getHostname() {
      return this.hostname;
   }

   public void setHostname(String hostname) {
      this.hostname = hostname;
   }

   @Property(
      order = 2,
      required = true
   )
   public String getModel() {
      return this.model;
   }

   public void setModel(String model) {
      this.model = model;
   }

   @Property(
      order = 3
   )
   public Integer getContextWindowSize() {
      return this.contextSize;
   }

   public void setContextWindowSize(int contextSize) {
      this.contextSize = contextSize;
   }

   @Property(
      order = 4
   )
   public double getTemperature() {
      return AIUtils.normalizeTemperature(this.temperature);
   }

   public void setTemperature(double temperature) {
      this.temperature = AIUtils.normalizeTemperature(temperature);
   }

   @Property(
      order = 5
   )
   public boolean isLoggingEnabled() {
      return this.loggingEnabled;
   }

   public void setLoggingEnabled(boolean loggingEnabled) {
      this.loggingEnabled = loggingEnabled;
   }

   @Override
   public void resolveSecrets(@NotNull AIConfigurationProfile profile) {
   }

   @Override
   public void saveSecrets(@NotNull AIConfigurationProfile profile) {
   }

   @Override
   public void deleteSecrets(@NotNull AIConfigurationProfile profile) {
   }

   public boolean isValidConfiguration() {
      return !CommonUtils.isEmpty(this.getHostname()) && !CommonUtils.isEmpty(this.getModel()) && this.getContextWindowSize() > 0;
   }
}
