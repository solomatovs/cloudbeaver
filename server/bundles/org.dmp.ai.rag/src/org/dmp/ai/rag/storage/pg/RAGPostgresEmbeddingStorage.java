package org.dmp.ai.rag.storage.pg;

import org.dmp.ai.rag.RAGDataSourceKey;
import org.dmp.ai.rag.RAGEmbeddedRecord;
import org.dmp.ai.rag.RAGObjectKey;
import org.dmp.ai.rag.RAGPrefixRelevantRecordFilter;
import org.dmp.ai.rag.RAGRelevantRecordFilter;
import org.dmp.ai.rag.storage.RAGAbstractEmbeddingStorage;
import org.dmp.ai.rag.storage.RAGDatabase;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jkiss.dbeaver.DBException;

public class RAGPostgresEmbeddingStorage extends RAGAbstractEmbeddingStorage {
   public RAGPostgresEmbeddingStorage(RAGDatabase ragDatabase) {
      super(ragDatabase);
   }

   @Override
   public void save(Collection<RAGEmbeddedRecord> records) throws DBException {
      String sql = "INSERT INTO {table_prefix}ai_object_index (object_key, embedding, checksum, model_name)\nVALUES (?, ?::vector, ?, ?)\nON CONFLICT(object_key) DO UPDATE SET\n    embedding=excluded.embedding,\n    checksum=excluded.checksum,\n    model_name=excluded.model_name\n";

      try {
         try (
            Connection connection = this.getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
         ) {
            connection.setAutoCommit(false);
            int count = 0;

            for (RAGEmbeddedRecord record : records) {
               preparedStatement.setString(1, record.key().asString());
               preparedStatement.setString(2, toPgVectorLiteral(record.embedding()));
               preparedStatement.setLong(3, record.checksum());
               preparedStatement.setString(4, record.modelName());
               preparedStatement.addBatch();
               if (++count % 1000 == 0) {
                  preparedStatement.executeBatch();
               }
            }

            preparedStatement.executeBatch();
            connection.commit();
         }
      } catch (SQLException var12) {
         throw new DBException("Error saving RAG embedded records", var12);
      }
   }

   @Override
   protected List<RAGEmbeddedRecord> findRelevantRecords0(RAGRelevantRecordFilter filter) throws DBException {
      if (filter.objectKeys().isEmpty()) {
         return List.of();
      } else {
         String[] objectKeys = filter.objectKeys().stream().map(RAGObjectKey::asString).toArray(String[]::new);

         try {
            List var6;
            try (Connection connection = this.getConnection()) {
               PreparedStatement preparedStatement = connection.prepareStatement(
                  "SELECT object_key, checksum, model_name, embedding\nFROM {table_prefix}ai_object_index\nWHERE object_key = ANY(?)\nORDER BY embedding <-> ?::vector\nLIMIT ?\n"
               );
               preparedStatement.setArray(1, connection.createArrayOf("text", objectKeys));
               preparedStatement.setString(2, toPgVectorLiteral(filter.query()));
               preparedStatement.setInt(3, filter.topK());
               ResultSet resultSet = preparedStatement.executeQuery();
               var6 = this.extractRecords(resultSet);
            }

            return var6;
         } catch (SQLException var9) {
            throw new DBException("Error finding relevant records", var9);
         }
      }
   }

   @Override
   protected List<RAGEmbeddedRecord> findRelevantRecordsByPrefix0(RAGPrefixRelevantRecordFilter filter) throws DBException {
      try {
         List var5;
         try (Connection connection = this.getConnection()) {
            PreparedStatement preparedStatement = connection.prepareStatement(
               "SELECT object_key, checksum, model_name, embedding\nFROM {table_prefix}ai_object_index\nWHERE object_key LIKE ?\nORDER BY embedding <-> ?::vector\nLIMIT ?\n"
            );
            preparedStatement.setString(1, filter.objectKey().asString() + "/%");
            preparedStatement.setString(2, toPgVectorLiteral(filter.query()));
            preparedStatement.setInt(3, filter.topK());
            ResultSet resultSet = preparedStatement.executeQuery();
            var5 = this.extractRecords(resultSet);
         }

         return var5;
      } catch (SQLException var8) {
         throw new DBException("Error finding relevant records by prefix", var8);
      }
   }

   @Override
   public List<RAGDataSourceKey> findStaleDataSources(Instant olderThan) throws DBException {
      try {
         Object var6;
         try (Connection connection = this.getConnection()) {
            PreparedStatement preparedStatement = connection.prepareStatement(
               "SELECT datasource_key\nFROM {table_prefix}ai_datasource_stats\nWHERE last_query < ?\n"
            );
            preparedStatement.setTimestamp(1, Timestamp.from(olderThan));
            ResultSet resultSet = preparedStatement.executeQuery();
            List<RAGDataSourceKey> results = new ArrayList<>();

            while (resultSet.next()) {
               results.add(RAGDataSourceKey.fromString(resultSet.getString("datasource_key")));
            }

            var6 = results;
         }

         return (List<RAGDataSourceKey>)var6;
      } catch (SQLException var9) {
         throw new DBException("Error querying stale datasources", var9);
      }
   }

   @Override
   protected void updateDatasourceStats(RAGDataSourceKey datasourceKey) throws DBException {
      try {
         try (
            Connection connection = this.getConnection();
            PreparedStatement stmt = connection.prepareStatement(
               "INSERT INTO {table_prefix}ai_datasource_stats (datasource_key, last_query)\n   VALUES (?, NOW())\n   ON CONFLICT (datasource_key) DO UPDATE\n     SET last_query = EXCLUDED.last_query\n"
            );
         ) {
            stmt.setString(1, datasourceKey.asString());
            stmt.execute();
         }
      } catch (SQLException var10) {
         throw new DBException("Error updating datasource stats", var10);
      }
   }

   private static String toPgVectorLiteral(float[] v) {
      float[] normalizedVector = normalizeEmbedding(v);
      StringBuilder sb = new StringBuilder(normalizedVector.length * 8);
      sb.append('[');

      for (int i = 0; i < normalizedVector.length; i++) {
         if (!Float.isFinite(normalizedVector[i])) {
            throw new IllegalArgumentException("Non-finite value at " + i);
         }

         if (i > 0) {
            sb.append(',');
         }

         sb.append(normalizedVector[i]);
      }

      sb.append(']');
      return sb.toString();
   }

   private static float[] fromPgVectorLiteral(String s) {
      if (s.length() >= 2 && s.charAt(0) == '[' && s.charAt(s.length() - 1) == ']') {
         String[] parts = s.substring(1, s.length() - 1).split(",");
         float[] result = new float[parts.length];

         for (int i = 0; i < parts.length; i++) {
            result[i] = Float.parseFloat(parts[i]);
         }

         return result;
      } else {
         throw new IllegalArgumentException("Invalid vector literal: " + s);
      }
   }

   @Override
   protected RAGEmbeddedRecord extractRecord(ResultSet resultSet) throws SQLException {
      return new RAGEmbeddedRecord(
         RAGObjectKey.fromString(resultSet.getString("object_key")),
         resultSet.getLong("checksum"),
         resultSet.getString("model_name"),
         fromPgVectorLiteral(resultSet.getString("embedding"))
      );
   }
}
