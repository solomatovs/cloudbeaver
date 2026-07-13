package org.dmp.ai.rag.storage.pg;

import org.dmp.ai.rag.storage.RAGDatabaseExtensionsInitializer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.connection.DBPDriver;

public class RAGPostgresExtensionsInitializer implements RAGDatabaseExtensionsInitializer {
   private final List<String> requiredExtensions = List.of("vector");

   @Override
   public void initializeExtensions(DBPDriver driver, Connection connection) throws DBException {
      for (String extension : this.requiredExtensions) {
         if (!this.isExtensionAvailable(connection, extension)) {
            throw new DBException(
               String.format(
                  "Postgres %s extension is not available on the PostgreSQL server. Please install the %s extension files on the server side to use RAG features.",
                  extension,
                  extension
               )
            );
         }

         this.installExtension(connection, extension);
      }
   }

   private boolean isExtensionAvailable(Connection connection, String extensionName) throws DBException {
      String sql = "SELECT EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = ?);";

      try {
         boolean var6;
         try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, extensionName);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
               return rs.getBoolean(1);
            }

            var6 = false;
         }

         return var6;
      } catch (Exception var9) {
         throw new DBException("Error checking PostgreSQL " + extensionName + " extension availability", var9);
      }
   }

   private void installExtension(Connection connection, String extensionName) throws DBException {
      String sql = String.format("CREATE EXTENSION IF NOT EXISTS %s;", extensionName);

      try {
         try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
         }
      } catch (Exception var9) {
         throw new DBException("Error installing PostgreSQL " + extensionName + " extension", var9);
      }
   }

   @Override
   public Map<Object, Object> getConnectionProperties(String driver) {
      return Map.of();
   }
}
