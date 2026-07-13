package org.dmp.ai.mcp.http;

import java.io.IOException;
import java.io.Reader;

public interface McpHttpTransportRequest {
   String getRequestURI();

   String getHeader(String var1);

   Reader getReader() throws IOException;

   String getRemoteAddr();

   Object getAttribute(String var1);

   String requestId();
}
