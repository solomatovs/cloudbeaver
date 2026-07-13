package org.dmp.ai.mcp;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class McpUtils {
   private static final Pattern URL_PATTERN = Pattern.compile(".*/projects/([^/]+)/datasources/([^/]+)(?:/.*)?$");

   public static McpServerId extractServerId(String uri) {
      Matcher m = URL_PATTERN.matcher(uri);
      return !m.matches() ? null : new McpServerId(m.group(1), m.group(2));
   }

   public static Throwable findRootCause(Throwable exception) {
      Throwable rootCause = exception;

      while (rootCause.getCause() != null) {
         rootCause = rootCause.getCause();
      }

      return rootCause;
   }
}
