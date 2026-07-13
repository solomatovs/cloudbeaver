package org.dmp.ai.engine.internal;

import org.eclipse.core.runtime.Plugin;
import org.jkiss.dbeaver.model.impl.preferences.BundlePreferenceStore;
import org.osgi.framework.BundleContext;

public class AIActivatorPro extends Plugin {
   private static AIActivatorPro instance;
   private BundlePreferenceStore preferences;

   public void start(BundleContext context) throws Exception {
      super.start(context);
      instance = this;
      this.preferences = new BundlePreferenceStore(this.getBundle());
   }

   public void stop(BundleContext context) throws Exception {
      super.stop(context);
      instance = null;
      this.preferences = null;
   }

   public static AIActivatorPro getInstance() {
      return instance;
   }

   public BundlePreferenceStore getPreferences() {
      return this.preferences;
   }
}
