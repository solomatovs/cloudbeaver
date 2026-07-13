package org.dmp.ai.engine.auth;

import org.dmp.ai.engine.auth.model.AILocalCredentialsProvider;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIConfigurationProfile;
import org.jkiss.dbeaver.model.ai.engine.AICredentialsProvider;
import org.jkiss.dbeaver.model.ai.engine.AIEngineProperties;

public interface IAdvancedEngineProperties<CREDENTIALS> extends AIEngineProperties {
   AICredentialsProvider<CREDENTIALS> getCredentialsProvider();

   @Override
   default void saveSecrets(@NotNull AIConfigurationProfile profile) throws DBException {
      if (this.getCredentialsProvider() instanceof AILocalCredentialsProvider<CREDENTIALS> localAuthProvider) {
         localAuthProvider.saveSecrets();
      }
   }

   @Override
   default void resolveSecrets(@NotNull AIConfigurationProfile profile) throws DBException {
      this.getCredentialsProvider().resolveSecrets(profile);
   }

   @Override
   default void deleteSecrets(@NotNull AIConfigurationProfile profile) throws DBException {
   }

   void setAuthProvider(AICredentialsProvider<CREDENTIALS> var1);
}
