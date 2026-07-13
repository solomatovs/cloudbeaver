package org.dmp.ai.mcp.http;

import io.modelcontextprotocol.spec.McpStreamableServerTransport;
import java.io.IOException;
import java.io.PrintWriter;

public interface McpHttpTransportResponse {
   void setStatus(int var1);

   void setHeader(String var1, String var2);

   void setContentType(String var1);

   void setCharacterEncoding(String var1);

   PrintWriter getWriter() throws IOException;

   void sendError(int var1, String var2) throws IOException;

   void sendError(int var1) throws IOException;

   McpStreamableServerTransport createStreamableTransport(String var1) throws IOException;
}
