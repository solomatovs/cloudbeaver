package org.dmp.ai.engine.prompt.dt;

import java.util.List;

public record DTTargetTableInfo(String schema, String name, List<DTTargetColumnInfo> columns) {
}
