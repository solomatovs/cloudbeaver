package org.dmp.ai.rag.storage.sqlite;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.connection.DBPDriver;

public class VecExtension implements SQLiteExtension {
   @Override
   public String name() {
      return "sqlite-vec";
   }

   @Override
   public boolean isLoaded(Connection connection) throws DBException {
      String query = "SELECT 1 FROM pragma_function_list() WHERE name='vec_add'";

      try {
         boolean var5;
         try (Statement statement = connection.createStatement()) {
            ResultSet resultSet = statement.executeQuery(query);
            var5 = resultSet.next();
         }

         return var5;
      } catch (SQLException var8) {
         throw new DBException("Error checking if vec extension is loaded", var8);
      }
   }

   @Override
   public Path extensionFilePath(DBPDriver driver) throws DBException {
      return SQLiteExtension.super.extensionFilePath(driver);
   }
}
