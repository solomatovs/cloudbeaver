package org.dmp.ai.mcp;

import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.spec.McpServerTransportProviderBase;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.utils.DisposableLazyValue;
import org.jkiss.utils.IOUtils;

public class McpServerInstance<T extends McpServerTransportProviderBase> implements AutoCloseable {
   private final McpSyncServer server;
   private final T transportProvider;
   private final DisposableLazyValue<AIDatabaseContext, DBException> lazyDataSource;

   public McpServerInstance(McpSyncServer server, T transportProvider, DisposableLazyValue<AIDatabaseContext, DBException> lazyDataSource) {
      this.server = server;
      this.transportProvider = transportProvider;
      this.lazyDataSource = lazyDataSource;
   }

   public T getTransportProvider() {
      return this.transportProvider;
   }

   @Override
   public void close() {
      IOUtils.closeQuietly(new AutoCloseable[]{this.server::closeGracefully, this.lazyDataSource::dispose});
   }
}
