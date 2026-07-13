package org.dmp.ai.engine;

import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;

public interface AIChatContextProvider {
   DBCExecutionContext getExecutionContext(DBPDataSourceContainer var1);
}
