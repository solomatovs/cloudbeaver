package org.dmp.ai.engine.auth.model;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.engine.AICredentialsProvider;

public interface AILocalCredentialsProvider<CREDENTIALS> extends AICredentialsProvider<CREDENTIALS> {
   void saveSecrets() throws DBException;
}
