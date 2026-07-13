package org.dmp.ai.engine.engine.openai.client;

import java.util.List;

public record CreateEmbeddings(List<String> input, String model, int dimension, CreateEmbeddings.Encoding encodingFormat) {
   public static enum Encoding {
      FLOAT,
      BASE64;
   }
}
