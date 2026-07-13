package org.dmp.ai.rag.storage.sqlite;

import org.dmp.ai.rag.storage.RAGDatabaseExtensionsInitializer;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.connection.DBPDriver;

public class RAGSQLiteExtensionsInitializer implements RAGDatabaseExtensionsInitializer {
   private final List<SQLiteExtension> extensions = List.of(new VecExtension());

   @Override
   public void initializeExtensions(DBPDriver driver, Connection connection) throws DBException {
      for (SQLiteExtension extension : this.extensions) {
         try {
            if (!extension.isLoaded(connection)) {
               extension.loadExtension(driver, connection);
            }
         } catch (DBException var6) {
            throw new DBException("Error loading SQLite extension: " + extension.name(), var6);
         }
      }
   }

   @Override
   public Map<Object, Object> getConnectionProperties(String driver) {
      return Map.of("enable_load_extension", "true");
   }
}
