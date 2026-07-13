package org.dmp.ai.engine.prompt;

import org.dmp.ai.engine.AIUtilsPro;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptAbstract;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSourceSupplier;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSEntityElement;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.dbeaver.model.struct.DBStructUtils;
import org.jkiss.dbeaver.registry.DataSourceDescriptor;
import org.jkiss.utils.CommonUtils;

public class AIPromptObjectDescribe extends AIPromptAbstract {
   private static final Log log = Log.getLog(AIPromptObjectDescribe.class);
   public static final String AI_OBJECT_DESCRIBE_GENERATOR_ID = "object-describe";
   public static final String[] DESCRIBE_SCHEMA_INSTRUCTIONS = new String[]{
      "Help users to understand the purpose of specified database schema.",
      "Provide information about existing tables, columns, schemas, procedures, etc.",
      "Do not describe each schema object individually, give a general overview."
   };
   public static final String[] DESCRIBE_GENERIC_INSTRUCTIONS = new String[]{
      "Help users to describe database schema objects.",
      "Take into consideration all existing tables and their constraints, foreign keys, columns and data types if needed. But do not just list hem - give a purpose overview."
   };
   public static final String[] DESCRIBE_TABLE_INSTRUCTIONS = new String[]{
      "Help users to understand purpose of the table in the database.",
      "Take into consideration all existing constraints, foreign keys, columns and data types if needed. But do not just list hem - give a table purpose overview."
   };
   public static final String[] DESCRIBE_TABLES_INSTRUCTIONS = new String[]{
      "Help users to understand purpose of specified tables in the database.",
      "Take into consideration all existing constraints, foreign keys, columns and data types if needed. But do not just list hem - give a tables purposes overview."
   };
   private List<DBSObject> dbsObjects;

   public static AIMessage createDescribeMessage(List<DBSObject> dbsObjects) {
      String objectNames = dbsObjects.stream().map(o -> AIUtilsPro.getDatabaseObjectInfo(o, true)).collect(Collectors.joining(", "));
      String uiMessage = "Describe " + objectNames;
      String goal;
      if (dbsObjects.size() == 1) {
         goal = "Describe " + objectNames + " and its connections.";
      } else {
         goal = "Describe following objects and how they connected with each other: " + objectNames + ".";
      }

      return AIMessage.userAutoMessage(goal, uiMessage);
   }

   public static AIDatabaseContext createDatabaseContext(DBRProgressMonitor monitor, List<DBSObject> dbsObjects) throws DBException {
      if (dbsObjects.isEmpty()) {
         throw new DBException("Empty list of objects");
      } else {
         DBSObject firstObject = dbsObjects.getFirst();
         DBPDataSource dataSource = firstObject.getDataSource();
         if (dataSource == null) {
            throw new DBException("Object '" + firstObject + "' is not connected");
         } else {
            for (int i = 1; i < dbsObjects.size(); i++) {
               if (dbsObjects.get(i).getDataSource() != dataSource) {
                  throw new DBException("Object from different data sources cannot be described together");
               }

               if (dbsObjects.get(i).getClass() != firstObject.getClass()) {
                  throw new DBException("Object of different types cannot be described together");
               }
            }

            Set<DBSObject> allEntities = new LinkedHashSet<>();

            for (DBSObject dbsObject : dbsObjects) {
               List<DBSObject> dbsEntities = new ArrayList<>();
               String objectDDL = AIUtils.getObjectDDL(dbsObject, monitor);
               if (dbsObject instanceof DataSourceDescriptor) {
                  dbsEntities = DBStructUtils.getRelatedDBSEntities(monitor, dbsObject);
               } else if (dbsObject instanceof DBSObjectContainer) {
                  dbsEntities = DBStructUtils.getRelatedDBSEntities(monitor, dbsObject);
               } else if ((objectDDL != null || dbsObject instanceof DBSEntity) && dbsObject.getParentObject() != null) {
                  dbsEntities = DBStructUtils.getRelatedDBSEntities(monitor, dbsObject.getParentObject());
               } else if (dbsObject instanceof DBSEntityElement) {
                  dbsEntities = DBStructUtils.getRelatedDBSEntities(monitor, dbsObject.getParentObject());
               }

               allEntities.addAll(dbsEntities);
            }

            AIDatabaseScope scope;
            if (!allEntities.isEmpty()) {
               scope = AIDatabaseScope.CUSTOM;
            } else {
               scope = AIDatabaseScope.CURRENT_DATASOURCE;
            }

            DBSLogicalDataSource logicalDataSource = new DBSLogicalDataSource(dataSource.getContainer());
            logicalDataSource.setCurrentSchema(DBStructUtils.getObjectSchemaName(firstObject));
            logicalDataSource.setCurrentCatalog(DBStructUtils.getObjectCatalogName(firstObject));
            Builder contextBuilder = new Builder(logicalDataSource).setScope(scope);
            if (!CommonUtils.isEmpty(allEntities)) {
               contextBuilder.setCustomEntities(new ArrayList<>(allEntities));
            }

            DBCExecutionContext defaultContext = DBUtils.getDefaultContext(firstObject, true);
            if (defaultContext != null) {
               contextBuilder.setExecutionContext(defaultContext);
            }

            return contextBuilder.build();
         }
      }
   }

   public String generatorId() {
      return "object-describe";
   }

   public AIPromptObjectDescribe() {
   }

   public AIPromptObjectDescribe(DBSLogicalDataSourceSupplier dataSource, List<DBSObject> dbsObjects) {
      this.dbsObjects = dbsObjects;
   }

   private void buildPrompt(DBSLogicalDataSource logicalDataSource) {
      if (logicalDataSource != null) {
         this.addContexts(AIPromptUtils.describeDataSourceInfo(logicalDataSource));
      } else {
         log.debug("No datasource info was passed to object describe");
      }

      this.addInstructions(AIPromptUtils.createGeneralRulesInstructions());
      if (this.dbsObjects != null && !this.dbsObjects.isEmpty()) {
         DBSObject dbsObject = this.dbsObjects.getFirst();
         if (dbsObject instanceof DBSObjectContainer) {
            this.addInstructions(DESCRIBE_SCHEMA_INSTRUCTIONS);
         } else if (dbsObject instanceof DBSEntity) {
            this.addInstructions(this.dbsObjects.size() == 1 ? DESCRIBE_TABLE_INSTRUCTIONS : DESCRIBE_TABLES_INSTRUCTIONS);
         } else {
            this.addInstructions(DESCRIBE_GENERIC_INSTRUCTIONS);
         }
      } else {
         this.addInstructions(DESCRIBE_GENERIC_INSTRUCTIONS);
      }
   }

   protected void initializePrompt(AIDatabaseContext context) {
      if (context != null) {
         this.buildPrompt(context.getDataSource());
      }
   }

   public Builder configureDatabaseContext(Builder contextBuilder) {
      if (this.dbsObjects != null && !this.dbsObjects.isEmpty()) {
         DBSObject firstObject = this.dbsObjects.getFirst();
         DBCExecutionContext defaultContext = DBUtils.getDefaultContext(firstObject, true);
         if (defaultContext != null) {
            contextBuilder.setExecutionContext(defaultContext);
         }
      }

      return super.configureDatabaseContext(contextBuilder);
   }
}
