package org.dmp.ai.engine;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPEvaluationContext;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionContextDefaults;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.sql.SQLDialect;
import org.jkiss.dbeaver.model.sql.parser.SQLIdentifierDetector;
import org.jkiss.dbeaver.model.struct.DBSDataContainer;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSEntityAttribute;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.dbeaver.model.struct.rdb.DBSCatalog;
import org.jkiss.dbeaver.model.struct.rdb.DBSSchema;
import org.jkiss.dbeaver.registry.DataSourceDescriptor;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.CommonUtils;

public class AIUtilsPro {
   public static String getDatabaseObjectInfo(DBSObject dbsObject, boolean isPromptInfo) {
      String objectFullName = DBUtils.getObjectFullName(dbsObject, DBPEvaluationContext.DDL);
      String objectInfo;
      if (dbsObject instanceof DataSourceDescriptor) {
         objectInfo = isPromptInfo ? "database with following tables" : "listed database tables";
      } else if (dbsObject instanceof DBSSchema) {
         objectInfo = "schema '" + objectFullName + "'";
      } else if (dbsObject instanceof DBSEntity) {
         objectInfo = "table '" + objectFullName + "'";
      } else if (dbsObject instanceof DBSEntityAttribute) {
         objectInfo = "column '" + objectFullName + "' in the table '" + DBUtils.getObjectFullName(dbsObject.getParentObject(), DBPEvaluationContext.DDL) + "'";
      } else {
         objectInfo = DBUtils.getObjectTypeName(dbsObject) + " '" + objectFullName + "'";
      }

      return objectInfo;
   }

   public static DBSSchema findSchemaInContext(AIFunctionContext context, String schemaName) throws DBException {
      AIDatabaseContext dbContext = context.getContext();
      if (dbContext == null) {
         throw new DBException("Not connected to database");
      } else {
         DBCExecutionContext executionContext = dbContext.getExecutionContext();
         if (executionContext.getDataSource() instanceof DBSObjectContainer dsObjectContainer) {
            SQLDialect var14 = dsObjectContainer.getDataSource().getSQLDialect();
            DBCExecutionContextDefaults contextDefaults = executionContext.getContextDefaults();
            DBSCatalog defaultCatalog = null;
            if (contextDefaults != null) {
               defaultCatalog = contextDefaults.getDefaultCatalog();
            }

            String[] nameParts = schemaName.split("\\.");
            DBSObjectContainer searchContainer;
            String actualSchemaName;
            if (nameParts.length == 2) {
               String databaseName = nameParts[0];
               actualSchemaName = nameParts[1];
               if (!(dsObjectContainer.getChild(context.getMonitor(), databaseName) instanceof DBSObjectContainer databaseContainer)) {
                  throw new DBException("Database '" + databaseName + "' not found");
               }

               searchContainer = databaseContainer;
            } else {
               actualSchemaName = schemaName;
               searchContainer = (DBSObjectContainer)(defaultCatalog != null ? defaultCatalog : dsObjectContainer);
            }

            actualSchemaName = var14.getUnquotedIdentifier(actualSchemaName);
            DBSObject schema = searchContainer.getChild(context.getMonitor(), actualSchemaName);
            if (schema == null) {
               throw new DBException("Cannot find schema '" + schemaName + "' in current scope");
            } else if (schema instanceof DBSSchema) {
               return (DBSSchema)schema;
            } else {
               throw new DBException("Schema '" + schemaName + "' is not a valid schema object");
            }
         } else {
            throw new DBException("Cannot determine object container in data source " + executionContext.getDataSource());
         }
      }
   }

   public static DBSDataContainer findTableInContext(AIFunctionContext context, String tableName) throws DBException {
      return findTableInContext(context, null, null, tableName);
   }

   public static DBSDataContainer findTableInContext(AIFunctionContext context, String catalogName, String schemaName, String tableName) throws DBException {
      AIDatabaseContext dbContext = context.getContext();
      if (dbContext == null) {
         throw new DBException("Not connected to database");
      } else {
         DBCExecutionContext executionContext = dbContext.getExecutionContext();
         DBPDataSource dataSource = executionContext.getDataSource();
         if (dataSource instanceof DBSObjectContainer dsObjectContainer) {
            SQLDialect dialect = dataSource.getSQLDialect();
            SQLIdentifierDetector wordDetector = new SQLIdentifierDetector(dialect);
            String[] nameParts = wordDetector.splitIdentifier(tableName);
            if (nameParts.length == 1) {
               if (!CommonUtils.isEmpty(schemaName)) {
                  if (!CommonUtils.isEmpty(catalogName)) {
                     nameParts = new String[]{catalogName, schemaName, nameParts[0]};
                  } else {
                     nameParts = new String[]{schemaName, nameParts[0]};
                  }
               } else if (!CommonUtils.isEmpty(catalogName)) {
                  nameParts = new String[]{catalogName, nameParts[0]};
               }
            }

            DBSObject table = findObjectByFQN(context.getMonitor(), executionContext, dsObjectContainer, nameParts);
            if (table == null) {
               throw new DBException("Table '" + tableName + "' not found");
            } else if (table instanceof DBSDataContainer) {
               return (DBSDataContainer)table;
            } else {
               throw new DBException("Table '" + tableName + "' is not a data container (" + table + ")");
            }
         } else {
            throw new DBException("Cannot determine object container in data source " + dataSource);
         }
      }
   }

   public static DBSObject findObjectByFQN(
      DBRProgressMonitor monitor, DBCExecutionContext executionContext, DBSObjectContainer rootContainer, String[] nameParts
   ) throws DBException {
      SQLDialect dialect = executionContext.getDataSource().getSQLDialect();
      DBCExecutionContextDefaults<?, ?> contextDefaults = executionContext.getContextDefaults();
      boolean supportsSchemas = contextDefaults != null && (contextDefaults.getDefaultSchema() != null || contextDefaults.supportsSchemaChange());
      String objectName = DBUtils.getUnQuotedNormalizedIdentifier(dialect, nameParts[nameParts.length - 1]);
      String schemaName = null;
      String catalogName = null;
      if (nameParts.length > 2) {
         catalogName = DBUtils.getUnQuotedNormalizedIdentifier(dialect, nameParts[nameParts.length - 3]);
         schemaName = DBUtils.getUnQuotedNormalizedIdentifier(dialect, nameParts[nameParts.length - 2]);
      } else if (nameParts.length > 1) {
         String parentName = DBUtils.getUnQuotedNormalizedIdentifier(dialect, nameParts[nameParts.length - 2]);
         if (supportsSchemas) {
            schemaName = parentName;
         } else {
            catalogName = parentName;
         }
      }

      return DBUtils.getObjectByPath(monitor, executionContext, rootContainer, catalogName, schemaName, objectName, true);
   }

   public static boolean useStreamMode() {
      // Stream by default so the chat renders tokens incrementally. In the headless
      // CloudBeaver server the preference-default initializer may not run, and
      // getBoolean() on an unset preference returns false — only honor an explicit value.
      DBPPreferenceStore store = DBWorkbench.getPlatform().getPreferenceStore();
      if (store.contains(AIConstantsPro.AI_USE_STREAM_MODE)) {
         return store.getBoolean(AIConstantsPro.AI_USE_STREAM_MODE);
      }
      return true;
   }

   public static boolean isRagEnabled() {
      return false;
   }
}
