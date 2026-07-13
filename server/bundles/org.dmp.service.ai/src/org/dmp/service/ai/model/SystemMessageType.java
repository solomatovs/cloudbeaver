package org.dmp.service.ai.model;

import java.util.Map;

public enum SystemMessageType {
   ERROR("sql-fix"),
   DESCRIBE("object-describe"),
   EXPLAIN_QUERY("sql-explain"),
   EXPLAIN_EXECUTION_PLAN("sql-plan-explain");

   private final String generatorId;
   private static final Map<String, SystemMessageType> GENERATOR_ID_TO_MESSAGE_TYPE;

   private SystemMessageType(String generatorId) {
      this.generatorId = generatorId;
   }

   public static SystemMessageType fromGeneratorId(String generatorId) {
      return GENERATOR_ID_TO_MESSAGE_TYPE.get(generatorId);
   }

   static {
      GENERATOR_ID_TO_MESSAGE_TYPE = Map.of(
         ERROR.generatorId,
         ERROR,
         DESCRIBE.generatorId,
         DESCRIBE,
         EXPLAIN_QUERY.generatorId,
         EXPLAIN_QUERY,
         EXPLAIN_EXECUTION_PLAN.generatorId,
         EXPLAIN_EXECUTION_PLAN
      );
   }
}
