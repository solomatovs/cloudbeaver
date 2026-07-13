package org.dmp.ai.rag.storage;

import java.sql.Connection;
import java.sql.SQLException;
import org.jkiss.dbeaver.model.impl.jdbc.JDBCUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.sql.schema.SQLSchemaVersionManager;
import org.jkiss.utils.CommonUtils;

public class RAGSchemaVersionManager implements SQLSchemaVersionManager {
   public int getCurrentSchemaVersion(DBRProgressMonitor monitor, Connection connection, String schemaName) {
      try {
         Object version = JDBCUtils.executeQuery(connection, "SELECT VERSION FROM {table_prefix}AI_DB_INFO", new Object[0]);
         return CommonUtils.toInt(version);
      } catch (SQLException var5) {
         return -1;
      }
   }

   public int getLatestSchemaVersion() {
      return RAGDatabase.SQL_SCHEMA_CONFIG.getSchemaVersionActual();
   }

   public void updateCurrentSchemaVersion(DBRProgressMonitor monitor, Connection connection, String schemaName, int version) throws SQLException {
      int updateCount = JDBCUtils.executeUpdate(
         connection, "UPDATE {table_prefix}AI_DB_INFO SET VERSION=?,UPDATE_TIME=CURRENT_TIMESTAMP", new Object[]{version}
      );
      if (updateCount <= 0) {
         JDBCUtils.executeSQL(connection, "INSERT INTO {table_prefix}AI_DB_INFO (VERSION,UPDATE_TIME) VALUES(?,CURRENT_TIMESTAMP)", new Object[]{version});
      }
   }
}
