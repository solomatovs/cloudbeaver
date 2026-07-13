package org.dmp.ai.rag.storage;

import org.dmp.ai.rag.RAGDataSourceKey;
import org.dmp.ai.rag.RAGEmbeddedRecord;
import org.dmp.ai.rag.RAGEmbeddingStorage;
import org.dmp.ai.rag.RAGObjectKey;
import org.dmp.ai.rag.RAGPrefixRelevantRecordFilter;
import org.dmp.ai.rag.RAGRelevantRecordFilter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;

public abstract class RAGAbstractEmbeddingStorage implements RAGEmbeddingStorage {
   protected static final int BATCH_SIZE = 1000;
   protected final RAGDatabase ragDatabase;

   protected RAGAbstractEmbeddingStorage(RAGDatabase ragDatabase) {
      this.ragDatabase = ragDatabase;
   }

   @Override
   public abstract void save(Collection<RAGEmbeddedRecord> var1) throws DBException;

   @Override
   public List<RAGEmbeddedRecord> findByKeys(Collection<RAGObjectKey> objectKeys) throws DBException {
      if (objectKeys.isEmpty()) {
         return List.of();
      } else {
         try {
            List var8;
            try (Connection connection = this.getConnection()) {
               StringBuilder placeholders = new StringBuilder();

               for (int i = 0; i < objectKeys.size(); i++) {
                  if (i > 0) {
                     placeholders.append(',');
                  }

                  placeholders.append('?');
               }

               String sql = String.format(
                  "SELECT object_key, checksum, model_name, embedding FROM {table_prefix}ai_object_index WHERE object_key IN (%s)", placeholders
               );

               try (PreparedStatement statement = connection.prepareStatement(sql)) {
                  Iterator<RAGObjectKey> iterator = objectKeys.iterator();

                  for (int i = 0; i < objectKeys.size(); i++) {
                     statement.setString(i + 1, iterator.next().asString());
                  }

                  try (ResultSet resultSet = statement.executeQuery()) {
                     var8 = this.extractRecords(resultSet);
                  }
               }
            }

            return var8;
         } catch (SQLException var16) {
            throw new DBException("Error finding records by keys", var16);
         }
      }
   }

   protected List<RAGEmbeddedRecord> extractRecords(ResultSet resultSet) throws SQLException {
      List<RAGEmbeddedRecord> records = new ArrayList<>();

      while (resultSet.next()) {
         records.add(this.extractRecord(resultSet));
      }

      return records;
   }

   protected static float[] normalizeEmbedding(float[] embedding) {
      return Arrays.copyOf(embedding, 1536);
   }

   @Override
   public List<RAGEmbeddedRecord> findRelevantRecords(RAGRelevantRecordFilter filter) throws DBException {
      Set<RAGDataSourceKey> datasourceKeys = filter.objectKeys().stream().map(RAGObjectKey::datasourceKey).collect(Collectors.toSet());
      if (datasourceKeys.isEmpty()) {
         return List.of();
      } else {
         for (RAGDataSourceKey datasourceKey : datasourceKeys) {
            this.updateDatasourceStats(datasourceKey);
         }

         return this.findRelevantRecords0(filter);
      }
   }

   protected abstract List<RAGEmbeddedRecord> findRelevantRecords0(RAGRelevantRecordFilter var1) throws DBException;

   @Override
   public List<RAGEmbeddedRecord> findRelevantRecords(RAGPrefixRelevantRecordFilter filter) throws DBException {
      this.updateDatasourceStats(filter.objectKey().datasourceKey());
      return this.findRelevantRecordsByPrefix0(filter);
   }

   protected abstract List<RAGEmbeddedRecord> findRelevantRecordsByPrefix0(RAGPrefixRelevantRecordFilter var1) throws DBException;

   @Override
   public abstract List<RAGDataSourceKey> findStaleDataSources(Instant var1) throws DBException;

   @Override
   public void deleteByDatasourceIds(Collection<RAGDataSourceKey> keys) throws DBException {
      if (!keys.isEmpty()) {
         try {
            try (Connection connection = this.getConnection()) {
               connection.setAutoCommit(false);

               try (
                  PreparedStatement deleteIndexStmt = connection.prepareStatement("DELETE FROM {table_prefix}ai_object_index\nWHERE object_key LIKE ?\n");
                  PreparedStatement deleteStatsStmt = connection.prepareStatement("DELETE FROM {table_prefix}ai_datasource_stats\nWHERE datasource_key = ?\n");
               ) {
                  for (RAGDataSourceKey key : keys) {
                     deleteIndexStmt.setString(1, key.asString() + "%");
                     deleteIndexStmt.addBatch();
                     deleteStatsStmt.setString(1, key.asString());
                     deleteStatsStmt.addBatch();
                  }

                  deleteIndexStmt.executeBatch();
                  deleteStatsStmt.executeBatch();
                  connection.commit();
               } catch (SQLException var12) {
                  connection.rollback();
                  throw var12;
               }
            }
         } catch (SQLException var14) {
            throw new DBException("Error deleting embeddings by datasource IDs", var14);
         }
      }
   }

   protected abstract void updateDatasourceStats(RAGDataSourceKey var1) throws DBException;

   protected abstract RAGEmbeddedRecord extractRecord(ResultSet var1) throws SQLException;

   protected Connection getConnection() throws DBException {
      return this.ragDatabase.getDatabaseConnection();
   }
}
