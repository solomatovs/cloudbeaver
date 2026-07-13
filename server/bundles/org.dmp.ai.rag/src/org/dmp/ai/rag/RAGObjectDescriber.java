package org.dmp.ai.rag;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AISchemaGenerationOptions;
import org.jkiss.dbeaver.model.ai.AISchemaGenerator;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;

public class RAGObjectDescriber {
   private static final AISchemaGenerationOptions OPTIONS = AISchemaGenerationOptions.builder()
      .withSendColumnTypes(false)
      .withSendObjectComment(true)
      .withSendConstraints(false)
      .withSendForeignKeys(false)
      .build();
   private final AISchemaGenerator schemaGenerator;

   public RAGObjectDescriber(AISchemaGenerator schemaGenerator) {
      this.schemaGenerator = schemaGenerator;
   }

   public RAGObjectDescription describe(DBRProgressMonitor monitor, DBSEntity entity, AIDatabaseContext ctx) throws DBException {
      String schemaDescription = this.schemaGenerator.generateSchema(monitor, ctx.getExecutionContext(), ctx.getSchemaGenerationOptions(), entity);
      return new RAGObjectDescription(RAGObjectKey.fromEntity(ctx.getExecutionContext().getDataSource(), entity), schemaDescription);
   }
}
