package org.dmp.ai.engine.impl;

import org.jkiss.dbeaver.model.ai.impl.AIEngineRequestFactory;
import org.jkiss.dbeaver.model.ai.impl.TokenCounter;

public class AIEngineRequestFactoryPro extends AIEngineRequestFactory {
   public AIEngineRequestFactoryPro(TokenCounter tokenCounter) {
      super(tokenCounter);
   }
}
