package org.dmp.ai.rag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;

public final class RAGUtils {
   private RAGUtils() {
   }

   public static List<DBSEntity> flattenContainers(DBRProgressMonitor monitor, Collection<DBSObject> objects) throws DBException {
      List<DBSEntity> scopeObjects = new ArrayList<>();

      for (DBSObject dbsObject : objects) {
         for (DBSObject object : flattenContainer(monitor, dbsObject)) {
            if (object instanceof DBSEntity dbsEntity) {
               scopeObjects.add(dbsEntity);
            }
         }
      }

      return scopeObjects;
   }

   public static List<DBSObject> flattenContainer(DBRProgressMonitor monitor, DBSObject object) throws DBException {
      if (AIUtils.isExcludableObject(monitor, object)) {
         return List.of();
      } else {
         List<DBSObject> result = new ArrayList<>();
         if (object instanceof DBSObjectContainer container) {
            container.cacheStructure(monitor, 3);
            Collection<? extends DBSObject> children = container.getChildren(monitor);
            if (children == null) {
               return result;
            }

            for (DBSObject dbsObject : children) {
               result.addAll(flattenContainer(monitor, dbsObject));
            }
         } else {
            result.add(object);
         }

         return result;
      }
   }
}
