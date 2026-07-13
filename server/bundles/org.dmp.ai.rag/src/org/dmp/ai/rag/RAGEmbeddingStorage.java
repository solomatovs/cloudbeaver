package org.dmp.ai.rag;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.jkiss.dbeaver.DBException;

public interface RAGEmbeddingStorage {
   void save(Collection<RAGEmbeddedRecord> var1) throws DBException;

   List<RAGEmbeddedRecord> findByKeys(Collection<RAGObjectKey> var1) throws DBException;

   List<RAGEmbeddedRecord> findRelevantRecords(RAGRelevantRecordFilter var1) throws DBException;

   List<RAGEmbeddedRecord> findRelevantRecords(RAGPrefixRelevantRecordFilter var1) throws DBException;

   List<RAGDataSourceKey> findStaleDataSources(Instant var1) throws DBException;

   void deleteByDatasourceIds(Collection<RAGDataSourceKey> var1) throws DBException;
}
