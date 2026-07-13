package org.dmp.ai.rag.strategy;

import org.dmp.ai.rag.RAGEmbeddedRecord;
import org.dmp.ai.rag.RAGEmbeddingStorage;
import org.dmp.ai.rag.RAGObjectKey;
import org.dmp.ai.rag.RAGPrefixRelevantRecordFilter;
import org.dmp.ai.rag.RAGUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSEntityAssociation;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.virtual.DBVUtils;

public class GeneralSelectionStrategy implements SelectionStrategy {
   private static final int RETRIEVE_COUNT = 100;
   private final RAGEmbeddingStorage embeddingStorage;

   public GeneralSelectionStrategy(RAGEmbeddingStorage embeddingStorage) {
      this.embeddingStorage = embeddingStorage;
   }

   @Override
   public List<DBSObject> selectObjectsForScope(DBRProgressMonitor monitor, List<float[]> queryEmbeddings, AIDatabaseContext originalContext) throws DBException {
      DBPDataSource dataSource = originalContext.getExecutionContext().getDataSource();
      Map<RAGObjectKey, DBSEntity> entityKeyMap = RAGUtils.flattenContainers(monitor, List.of(originalContext.getScopeObject()))
         .stream()
         .collect(Collectors.toMap(obj -> RAGObjectKey.fromEntity(dataSource, obj), obj -> (DBSEntity)obj));
      originalContext.getScopeObject().cacheStructure(monitor, 4);
      Map<RAGObjectKey, DBSObject> result = new HashMap<>();

      for (float[] embedding : queryEmbeddings) {
         List<RAGEmbeddedRecord> relevantRecords = this.embeddingStorage
            .findRelevantRecords(new RAGPrefixRelevantRecordFilter(RAGObjectKey.fromEntity(dataSource, originalContext.getScopeObject()), embedding, 100));
         int selectionCount = 0;
         Iterator<RAGEmbeddedRecord> iterator = relevantRecords.iterator();

         while (selectionCount < 5 && iterator.hasNext()) {
            RAGEmbeddedRecord record = iterator.next();
            DBSEntity dbsEntity = entityKeyMap.get(record.key());
            if (dbsEntity != null) {
               extendWithReferences(monitor, dbsEntity).forEach(e -> result.putIfAbsent(RAGObjectKey.fromEntity(dataSource, e), e));
               selectionCount++;
            }
         }
      }

      return new ArrayList<>(result.values());
   }

   private static List<DBSEntity> extendWithReferences(DBRProgressMonitor monitor, DBSEntity entity) {
      List<DBSEntity> result = new ArrayList<>();
      DBVUtils.getAllReferences(monitor, entity)
         .stream()
         .<DBSEntity>map(DBSEntityAssociation::getAssociatedEntity)
         .filter(Objects::nonNull)
         .forEach(result::add);
      result.add(entity);
      return result;
   }
}
