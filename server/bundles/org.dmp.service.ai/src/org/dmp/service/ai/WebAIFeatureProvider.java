package org.dmp.service.ai;

import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.navigator.DBWFeatureProvider;
import io.cloudbeaver.utils.ServletAppUtils;
import java.util.ArrayList;
import java.util.List;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.navigator.DBNDatabaseNode;
import org.jkiss.dbeaver.model.navigator.DBNNode;

public class WebAIFeatureProvider implements DBWFeatureProvider {
   public static final String AI_FEATURE_ID = "ai";
   private static final String FEATURE_CAN_DESCRIBE_OBJECT = "canDescribeObject";

   public List<String> getNodeFeatures(WebSession webSession, DBNNode node) {
      List<String> features = new ArrayList<>();
      if (!ServletAppUtils.getServletApplication().getAppConfiguration().isFeatureEnabled("ai")) {
         return features;
      } else {
         if (node instanceof DBNDatabaseNode element && AIUtils.isEligible(element.getObject())) {
            features.add("canDescribeObject");
         }

         return features;
      }
   }
}
