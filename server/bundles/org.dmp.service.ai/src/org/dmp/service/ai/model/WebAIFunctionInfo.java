package org.dmp.service.ai.model;

import org.jkiss.dbeaver.model.ai.AIFunctionType;

public class WebAIFunctionInfo {
   private final String id;
   private final String name;
   private final AIFunctionType type;
   private final String description;
   private final String categoryId;
   private final String categoryName;
   private final boolean enabled;
   private final boolean enabledByDefault;

   public WebAIFunctionInfo(
      String id, String name, AIFunctionType type, String description, String categoryId, String categoryName, boolean enabled, boolean enabledByDefault
   ) {
      this.id = id;
      this.name = name;
      this.type = type;
      this.description = description;
      this.categoryId = categoryId;
      this.categoryName = categoryName;
      this.enabled = enabled;
      this.enabledByDefault = enabledByDefault;
   }

   public String getId() {
      return this.id;
   }

   public String getName() {
      return this.name;
   }

   public AIFunctionType getType() {
      return this.type;
   }

   public String getDescription() {
      return this.description;
   }

   public String getCategoryId() {
      return this.categoryId;
   }

   public String getCategoryName() {
      return this.categoryName;
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public boolean isEnabledByDefault() {
      return this.enabledByDefault;
   }
}
