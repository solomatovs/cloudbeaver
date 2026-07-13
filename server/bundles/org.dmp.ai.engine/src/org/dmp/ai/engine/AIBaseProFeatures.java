package org.dmp.ai.engine;

import org.jkiss.dbeaver.model.runtime.features.DBRFeature;

public interface AIBaseProFeatures {
   DBRFeature CATEGORY_AI_CHAT = DBRFeature.createCategory("AI Chat", "AI Chat features");
   String PARAM_ACTION_TYPE = "actionType";
   String MCP_ACTION_CONNECT = "connect";
   DBRFeature AI_MCP = DBRFeature.createFeature(CATEGORY_AI_CHAT, "MCP");
}
