package org.dmp.ai.engine.registry;

import org.jkiss.dbeaver.model.DBPImage;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionAllowMode;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionParameter;
import org.jkiss.dbeaver.model.ai.AIFunctionPurpose;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.AIToolbox;

public class AIFunctionExternalDescriptor implements AIFunctionDescriptor {
   private final AIToolbox toolbox;
   private final String functionId;
   private final String functionName;
   private final String categoryId;
   private final String description;
   private final AIFunctionParameter[] parameters;
   private final AIFunction instance;

   public AIFunctionExternalDescriptor(
      AIToolbox toolbox, String functionId, String functionName, String categoryId, String description, AIFunctionParameter[] parameters, AIFunction instance
   ) {
      this.toolbox = toolbox;
      this.functionId = functionId;
      this.functionName = functionName;
      this.categoryId = categoryId;
      this.description = description;
      this.parameters = parameters;
      this.instance = instance;
   }

   public AIToolbox getToolbox() {
      return this.toolbox;
   }

   public String getId() {
      return this.functionId;
   }

   public String getName() {
      return this.functionName;
   }

   public DBPImage getIcon() {
      return null;
   }

   public AIFunctionType getType() {
      return AIFunctionType.INFORMATION;
   }

   public AIFunctionPurpose getPurpose() {
      return AIFunctionPurpose.ALL;
   }

   public String getCategoryId() {
      return this.categoryId;
   }

   public String getAiDescription() {
      return this.description;
   }

   public boolean isUI() {
      return false;
   }

   public boolean isSystem() {
      return false;
   }

   public boolean isEnabledByDefault() {
      return true;
   }

   public AIFunctionAllowMode getDefaultAllowMode() {
      return AIFunctionAllowMode.ASK;
   }

   public AIFunctionParameter[] getParameters() {
      return this.parameters;
   }

   public AIFunctionParameter getParameter(String name) {
      return null;
   }

   public String[] getDependsOn() {
      return new String[0];
   }

   public AIFunction getInstance() {
      return this.instance;
   }
}
