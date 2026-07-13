package org.dmp.ai.rag.storage;

import java.sql.Connection;
import java.sql.Driver;
import java.util.List;
import java.util.Properties;
import javax.sql.DataSource;
import org.apache.commons.dbcp2.DriverConnectionFactory;
import org.apache.commons.dbcp2.PoolableConnection;
import org.apache.commons.dbcp2.PoolableConnectionFactory;
import org.apache.commons.dbcp2.PoolingDataSource;
import org.apache.commons.pool2.impl.GenericObjectPool;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.connection.DBPDriver;
import org.jkiss.dbeaver.model.exec.DBCException;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.runtime.LoggingProgressMonitor;
import org.jkiss.dbeaver.model.sql.db.InternalDB;
import org.jkiss.dbeaver.model.sql.schema.SQLSchemaConfig;
import org.jkiss.dbeaver.registry.DataSourceProviderRegistry;

public class RAGDatabase extends InternalDB<RAGDatabaseConfiguration> {
   private static final Log log = Log.getLog(RAGDatabase.class);
   private static final String SCHEMA_ID = "RAG";
   static final SQLSchemaConfig SQL_SCHEMA_CONFIG = new SQLSchemaConfig(
      "RAG", "db/rag_create", "", 1, 0, new RAGSchemaVersionManager(), RAGDatabase.class.getClassLoader()
   );
   private final RAGDatabaseExtensionsInitializer extensionsInitializer;

   public RAGDatabase(RAGDatabaseConfiguration dbConfiguration, RAGDatabaseExtensionsInitializer extensionsInitializer) {
      super("RAG DB", dbConfiguration, List.of(SQL_SCHEMA_CONFIG));
      this.extensionsInitializer = extensionsInitializer;
   }

   public void init() throws DBException {
      log.debug("Initiate RAG database");
      DBPDriver driver = this.getDriver();
      LoggingProgressMonitor monitor = new LoggingProgressMonitor(log);
      driver = driver.createOriginalCopy();
      this.dataSource = this.initConnectionPool((Driver)driver.getDefaultDriverLoader().getDriverInstance(monitor), driver.getFullName());

      try (Connection connection = this.getDatabaseConnection()) {
         this.dialect = driver.getScriptDialect().createInstance();
         this.initSchema(monitor, connection);
      } catch (Exception var8) {
         throw new DBException("Error updating management database schema", var8);
      }

      log.debug("\tManagement database connection established");
   }

   public synchronized Connection getDatabaseConnection() throws DBCException {
      Connection connection = super.getDatabaseConnection();

      try {
         this.extensionsInitializer.initializeExtensions(this.getDriver(), connection);
         return connection;
      } catch (DBException var3) {
         throw new DBCException("Error initializing database extensions", var3);
      }
   }

   protected void initializeSchema(DBRProgressMonitor monitor, Connection connection) throws Exception {
      if (connection == null) {
         throw new DBException("No database connection established");
      } else {
         this.createSchemaIfNotExists(connection);
         this.updateSchema(monitor, connection);
      }
   }

   protected DataSource initConnectionPool(Driver driverInstance, String fullName) {
      String dbURL = ((RAGDatabaseConfiguration)this.databaseConfig).getUrl();
      log.debug("\tInitiate connection pool with management database (" + fullName + "; " + dbURL + ")");
      DriverConnectionFactory conFactory = new DriverConnectionFactory(driverInstance, dbURL, this.getProperties());
      PoolableConnectionFactory pcf = new PoolableConnectionFactory(conFactory, null);
      pcf.setValidationQuery(((RAGDatabaseConfiguration)this.databaseConfig).getPool().getValidationQuery());
      GenericObjectPoolConfig<PoolableConnection> config = new GenericObjectPoolConfig();
      config.setMinIdle(((RAGDatabaseConfiguration)this.databaseConfig).getPool().getMinIdleConnections());
      config.setMaxIdle(((RAGDatabaseConfiguration)this.databaseConfig).getPool().getMaxIdleConnections());
      config.setMaxTotal(((RAGDatabaseConfiguration)this.databaseConfig).getPool().getMaxConnections());
      GenericObjectPool<PoolableConnection> connectionPool = new GenericObjectPool(pcf, config);
      pcf.setPool(connectionPool);
      return new PoolingDataSource(connectionPool);
   }

   protected Properties getProperties() {
      Properties properties = super.getProperties();
      properties.putAll(this.extensionsInitializer.getConnectionProperties(((RAGDatabaseConfiguration)this.databaseConfig).getDriver()));
      return properties;
   }

   public DBPDriver getDriver() throws DBException {
      return this.getDatabaseDriver(DataSourceProviderRegistry.getInstance());
   }
}
