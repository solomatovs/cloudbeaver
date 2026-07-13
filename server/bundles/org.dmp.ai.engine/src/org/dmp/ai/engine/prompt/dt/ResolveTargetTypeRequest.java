package org.dmp.ai.engine.prompt.dt;

import java.util.List;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;

public record ResolveTargetTypeRequest(DBPDataSource sourceContainer, List<DTTContainer> tablesToTransfer, DBSObjectContainer targetContainer) {
}
