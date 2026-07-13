package org.dmp.ai.engine.registry.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import java.time.Duration;
import org.jkiss.dbeaver.Log;

public class McpClientFactory {
   private static final Log log = Log.getLog(McpClientFactory.class);
   private static final Duration MCP_HTTP_TIMEOUT = Duration.ofSeconds(5L);

   public McpSyncClient buildHttpClient(HttpClientConfiguration clientConfiguration) {
      HttpClientStreamableHttpTransport mcpHttpClient = HttpClientStreamableHttpTransport.builder(clientConfiguration.url())
         .httpRequestCustomizer((builder, method, endpoint, body, context) -> {
            builder.timeout(MCP_HTTP_TIMEOUT);
            clientConfiguration.headers().forEach(builder::header);
         })
         .build();
      return McpClient.sync(mcpHttpClient).loggingConsumer(loggingMessageNotification -> {
         switch (loggingMessageNotification.level()) {
            case ERROR:
               log.error(loggingMessageNotification.data());
               break;
            case WARNING:
               log.warn(loggingMessageNotification.data());
               break;
            case INFO:
               log.info(loggingMessageNotification.data());
               break;
            default:
               log.debug(loggingMessageNotification.data());
         }
      }).progressConsumer(progressNotification -> log.debug(progressNotification.message())).build();
   }
}
