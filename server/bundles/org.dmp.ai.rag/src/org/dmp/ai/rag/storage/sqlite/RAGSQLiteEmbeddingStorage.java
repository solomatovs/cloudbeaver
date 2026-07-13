package org.dmp.ai.rag.storage.sqlite;

import org.dmp.ai.rag.RAGDataSourceKey;
import org.dmp.ai.rag.RAGEmbeddedRecord;
import org.dmp.ai.rag.RAGObjectKey;
import org.dmp.ai.rag.RAGPrefixRelevantRecordFilter;
import org.dmp.ai.rag.RAGRelevantRecordFilter;
import org.dmp.ai.rag.storage.RAGAbstractEmbeddingStorage;
import org.dmp.ai.rag.storage.RAGDatabase;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;

public class RAGSQLiteEmbeddingStorage extends RAGAbstractEmbeddingStorage {
   private static final Log log = Log.getLog(RAGSQLiteEmbeddingStorage.class);
   private static final DateTimeFormatter TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

   protected RAGSQLiteEmbeddingStorage(RAGDatabase ragDatabase) {
      super(ragDatabase);
   }

   @Override
   public void save(Collection<RAGEmbeddedRecord> records) throws DBException {
      if (records.iterator().hasNext()) {
         List<String> keys = records.stream().map(recordx -> recordx.key().asString()).toList();
         String deleteSql = "DELETE FROM {table_prefix}ai_object_index WHERE object_key IN ("
            + keys.stream().map(k -> "?").collect(Collectors.joining(","))
            + ")";
         String insertSql = "INSERT INTO {table_prefix}ai_object_index (object_key, embedding, checksum, model_name)\nVALUES (?, vec_f32(?), ?, ?)\n";

         try {
            try (
               Connection connection = this.getConnection();
               PreparedStatement deleteStmt = connection.prepareStatement(deleteSql);
               PreparedStatement insertStmt = connection.prepareStatement(insertSql);
            ) {
               connection.setAutoCommit(false);

               for (int i = 0; i < keys.size(); i++) {
                  deleteStmt.setString(i + 1, keys.get(i));
               }

               deleteStmt.executeUpdate();
               int count = 0;

               for (RAGEmbeddedRecord record : records) {
                  insertStmt.setString(1, record.key().asString());
                  insertStmt.setBytes(2, f32ToBlob(record.embedding()));
                  insertStmt.setLong(3, record.checksum());
                  insertStmt.setString(4, record.modelName());
                  insertStmt.addBatch();
                  if (++count % 1000 == 0) {
                     insertStmt.executeBatch();
                  }
               }

               insertStmt.executeBatch();
               connection.commit();
            }
         } catch (SQLException var17) {
            throw new DBException("Error saving embedded records", var17);
         }
      }
   }

   @Override
   protected List<RAGEmbeddedRecord> findRelevantRecords0(RAGRelevantRecordFilter filter) throws DBException {
      if (filter.objectKeys().isEmpty()) {
         return List.of();
      } else {
         List<String> objectKeys = filter.objectKeys().stream().map(RAGObjectKey::asString).toList();

         try {
            ArrayList var10;
            try (Connection connection = this.getConnection()) {
               StringBuilder placeholders = new StringBuilder();

               for (int i = 0; i < objectKeys.size(); i++) {
                  if (i > 0) {
                     placeholders.append(',');
                  }

                  placeholders.append('?');
               }

               String sql = String.format(
                  "SELECT object_key, checksum, model_name, embedding\nFROM {table_prefix}ai_object_index\nWHERE object_key IN (%s)\nAND embedding MATCH vec_f32(?) AND k = ?\nORDER BY distance\n",
                  placeholders
               );

               try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                  int index = 1;

                  for (String key : objectKeys) {
                     pstmt.setString(index++, key);
                  }

                  pstmt.setBytes(index++, f32ToBlob(filter.query()));
                  pstmt.setInt(index, filter.topK());

                  try (ResultSet rs = pstmt.executeQuery()) {
                     ArrayList<RAGEmbeddedRecord> results = new ArrayList<>();

                     while (rs.next()) {
                        results.add(this.extractRecord(rs));
                     }

                     var10 = results;
                  }
               }
            }

            return var10;
         } catch (SQLException var17) {
            throw new DBException("Error searching for relevant embedded records", var17);
         }
      }
   }

   @Override
   protected List<RAGEmbeddedRecord> findRelevantRecordsByPrefix0(RAGPrefixRelevantRecordFilter filter) throws DBException {
      try {
         ArrayList var15;
         try (Connection connection = this.getConnection()) {
            String sql = "SELECT object_key,\n       checksum,\n       model_name,\n       embedding,\n       distance\nFROM (\n    SELECT object_key,\n           checksum,\n           model_name,\n           embedding,\n           vec_distance_cosine(embedding, vec_f32(?)) AS distance\n    FROM {table_prefix}ai_object_index\n    WHERE object_key LIKE ?\n) t\nORDER BY t.distance\nLIMIT ?\n";

            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
               pstmt.setBytes(1, f32ToBlob(filter.query()));
               pstmt.setString(2, filter.objectKey().asString() + "/%");
               pstmt.setInt(3, 20);

               try (ResultSet rs = pstmt.executeQuery()) {
                  ArrayList<RAGEmbeddedRecord> results = new ArrayList<>();

                  while (rs.next()) {
                     RAGEmbeddedRecord e = this.extractRecord(rs);
                     log.debug("Found relevant record: " + e + " with distance " + rs.getDouble("distance"));
                     results.add(e);
                  }

                  var15 = results;
               }
            }
         }

         return var15;
      } catch (SQLException var14) {
         throw new DBException("Error searching for relevant embedded records by prefix", var14);
      }
   }

   @Override
   public List<RAGDataSourceKey> findStaleDataSources(Instant olderThan) throws DBException {
      try {
         Object var6;
         try (Connection connection = this.getConnection()) {
            PreparedStatement preparedStatement = connection.prepareStatement(
               "SELECT datasource_key\nFROM {table_prefix}ai_datasource_stats\n    WHERE last_query < ?\n"
            );
            preparedStatement.setString(1, TIMESTAMP_FMT.format(olderThan));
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
      String now = TIMESTAMP_FMT.format(Instant.now());

      try {
         try (Connection connection = this.getConnection()) {
            PreparedStatement stmt = connection.prepareStatement(
               "INSERT INTO {table_prefix}ai_datasource_stats (datasource_key, last_query)\n   VALUES (?, ?)\n   ON CONFLICT (datasource_key) DO UPDATE\n     SET last_query = ?\n"
            );
            stmt.setString(1, datasourceKey.asString());
            stmt.setString(2, now);
            stmt.setString(3, now);
            stmt.execute();
         }
      } catch (SQLException var8) {
         throw new DBException("Error updating datasource stats", var8);
      }
   }

   @Override
   protected RAGEmbeddedRecord extractRecord(ResultSet resultSet) throws SQLException {
      return new RAGEmbeddedRecord(
         RAGObjectKey.fromString(resultSet.getString("object_key")),
         resultSet.getLong("checksum"),
         resultSet.getString("model_name"),
         blobToF32(resultSet.getBytes("embedding"))
      );
   }

   private static byte[] f32ToBlob(float[] v) {
      float[] normalizedVector = normalizeEmbedding(v);
      ByteBuffer bb = ByteBuffer.allocate(normalizedVector.length * 4).order(ByteOrder.LITTLE_ENDIAN);

      for (float f : normalizedVector) {
         bb.putFloat(f);
      }

      return bb.array();
   }

   private static float[] blobToF32(byte[] b) {
      ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
      float[] out = new float[b.length / 4];

      for (int i = 0; i < out.length; i++) {
         out[i] = bb.getFloat();
      }

      return out;
   }
}
