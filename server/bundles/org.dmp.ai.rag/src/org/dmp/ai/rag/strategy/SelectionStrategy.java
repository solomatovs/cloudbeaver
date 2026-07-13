package org.dmp.ai.rag.strategy;

import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSObject;

public interface SelectionStrategy {
   int DEFAULT_TOP_K = 5;

   List<DBSObject> selectObjectsForScope(DBRProgressMonitor var1, List<float[]> var2, AIDatabaseContext var3) throws DBException;
}
