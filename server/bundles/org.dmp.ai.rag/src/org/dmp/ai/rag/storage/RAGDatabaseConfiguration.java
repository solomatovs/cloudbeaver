package org.dmp.ai.rag.storage;

import org.jkiss.api.CompositeObjectId;
import org.jkiss.dbeaver.model.connection.InternalDatabaseConfig;
import org.jkiss.dbeaver.model.connection.InternalDatabaseConfig.Pool;

public class RAGDatabaseConfiguration implements InternalDatabaseConfig {
   public static final String DEFAULT_SCHEMA = "ai";
   public static final CompositeObjectId POSTGRESQL_DRIVER_ID = CompositeObjectId.of("postgresql:postgres-jdbc");
   public static final CompositeObjectId SQLITE_DRIVER_ID = CompositeObjectId.of("sqlite-ee:sqlite_ee");
   private String driver;
   private String url;
   private String schema;
   private String user;
   private String password;

   public String getDriver() {
      return this.driver;
   }

   public void setDriver(String driver) {
      this.driver = driver;
   }

   public String getUrl() {
      return this.url == null ? "" : this.url;
   }

   public void setUrl(String url) {
      this.url = url;
   }

   public String getUser() {
      return this.user;
   }

   public void setUser(String user) {
      this.user = user;
   }

   public String getPassword() {
      return this.password;
   }

   public void setPassword(String password) {
      this.password = password;
   }

   public String getSchema() {
      return this.schema;
   }

   public Pool getPool() {
      return new Pool(1, 1, 1, "select 1");
   }

   public boolean isBackupEnabled() {
      return false;
   }

   public void setSchema(String schema) {
      this.schema = schema;
   }

   public RAGDatabaseConfiguration.DatabaseType getDatabaseType() {
      if (this.driver != null) {
         if (this.driver.contains("postgres")) {
            return RAGDatabaseConfiguration.DatabaseType.POSTGRESQL;
         }

         if (this.driver.contains("sqlite")) {
            return RAGDatabaseConfiguration.DatabaseType.SQLITE;
         }
      }

      return RAGDatabaseConfiguration.DatabaseType.NOT_SUPPORTED;
   }

   public static enum DatabaseType {
      POSTGRESQL,
      SQLITE,
      NOT_SUPPORTED;
   }
}
