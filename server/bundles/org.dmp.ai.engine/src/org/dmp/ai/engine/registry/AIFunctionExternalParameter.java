package org.dmp.ai.engine.registry;

import org.jkiss.dbeaver.model.ai.AIFunctionParameter;

public record AIFunctionExternalParameter(String name, String type, String description, String defaultValue, String[] validValues, boolean required)
   implements AIFunctionParameter {
   public String getName() {
      return this.name;
   }

   public String getType() {
      return this.type;
   }

   public String getDescription() {
      return this.description;
   }

   public boolean isRequired() {
      return this.required;
   }

   public String getDefaultValue() {
      return this.defaultValue;
   }

   public String[] getValidValues() {
      return this.validValues;
   }
}
