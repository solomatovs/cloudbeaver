package org.dmp.ai.rag.storage;

import java.sql.Connection;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.connection.DBPDriver;

public interface RAGDatabaseExtensionsInitializer {
   void initializeExtensions(DBPDriver var1, Connection var2) throws DBException;

   Map<Object, Object> getConnectionProperties(String var1);
}
