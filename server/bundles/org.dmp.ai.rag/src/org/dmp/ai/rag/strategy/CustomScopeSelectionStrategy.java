package org.dmp.ai.rag.strategy;

import org.dmp.ai.rag.RAGEmbeddingStorage;
import org.dmp.ai.rag.RAGObjectKey;
import org.dmp.ai.rag.RAGRelevantRecordFilter;
import org.dmp.ai.rag.RAGUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;

public class CustomScopeSelectionStrategy implements SelectionStrategy {
   private final RAGEmbeddingStorage embeddingStorage;

   public CustomScopeSelectionStrategy(RAGEmbeddingStorage embeddingStorage) {
      this.embeddingStorage = embeddingStorage;
   }

   @Override
   public List<DBSObject> selectObjectsForScope(DBRProgressMonitor monitor, List<float[]> queryEmbeddings, AIDatabaseContext originalContext) throws DBException {
      List<DBSObject> customEntities = originalContext.getCustomEntities();
      if (customEntities != null && !customEntities.isEmpty()) {
         DBPDataSource dataSource = originalContext.getExecutionContext().getDataSource();
         Map<RAGObjectKey, DBSEntity> entityKeyMap = RAGUtils.flattenContainers(monitor, customEntities)
            .stream()
            .collect(Collectors.toMap(it -> RAGObjectKey.fromEntity(dataSource, it), obj -> (DBSEntity)obj));
         List<DBSObject> result = new ArrayList<>();

         for (float[] embedding : queryEmbeddings) {
            this.embeddingStorage
               .findRelevantRecords(new RAGRelevantRecordFilter(entityKeyMap.keySet(), embedding, 5))
               .forEach(r -> result.add((DBSObject)entityKeyMap.get(r.key())));
         }

         return result;
      } else {
         return Collections.emptyList();
      }
   }
}
