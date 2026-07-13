package org.dmp.ai.engine.impl;

import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.ai.impl.SimpleSqlFormatterImpl;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.sql.format.SQLFormatUtils;
import org.jkiss.dbeaver.runtime.DBWorkbench;

public class AdvancedSqlFormatter extends SimpleSqlFormatterImpl {
   public String formatGeneratedQuery(DBRProgressMonitor monitor, DBPDataSource dataSource, String completionText) {
      return DBWorkbench.getPlatform().getPreferenceStore().getBoolean("ai.formatSqlQuery")
         ? SQLFormatUtils.formatSQL(dataSource, completionText)
         : super.formatGeneratedQuery(monitor, dataSource, completionText);
   }
}
