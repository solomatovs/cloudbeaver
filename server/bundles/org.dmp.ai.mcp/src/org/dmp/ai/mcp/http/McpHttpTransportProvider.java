package org.dmp.ai.mcp.http;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.server.McpTransportContextExtractor;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpStreamableServerSession;
import io.modelcontextprotocol.spec.McpStreamableServerTransport;
import io.modelcontextprotocol.spec.McpStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.InitializeRequest;
import io.modelcontextprotocol.spec.McpSchema.InitializeResult;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCMessage;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCNotification;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCRequest;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse;
import io.modelcontextprotocol.spec.McpStreamableServerSession.Factory;
import io.modelcontextprotocol.spec.McpStreamableServerSession.McpStreamableServerSessionInit;
import io.modelcontextprotocol.util.Assert;
import io.modelcontextprotocol.util.KeepAliveScheduler;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.jkiss.dbeaver.Log;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class McpHttpTransportProvider implements McpStreamableServerTransportProvider {
   private static final Log logger = Log.getLog(McpHttpTransportProvider.class);
   private static final String ACCEPT = "Accept";
   public static final String UTF_8 = "UTF-8";
   public static final String TEXT_EVENT_STREAM = "text/event-stream";
   protected final String mcpEndpoint;
   protected final boolean disallowDelete;
   protected final McpJsonMapper jsonMapper;
   protected Factory sessionFactory;
   protected final ConcurrentHashMap<String, McpStreamableServerSession> sessions = new ConcurrentHashMap<>();
   protected final McpTransportContextExtractor<McpHttpTransportRequest> contextExtractor;
   protected volatile boolean isClosing = false;
   protected KeepAliveScheduler keepAliveScheduler;
   // Commercial adaptation: SMSessionProvider (CE-absent) replaced by the minimal McpSessionIdProvider.
   protected final McpSessionIdProvider sessionProvider;

   public McpHttpTransportProvider(
      McpJsonMapper jsonMapper,
      String mcpEndpoint,
      boolean disallowDelete,
      McpTransportContextExtractor<McpHttpTransportRequest> contextExtractor,
      Duration keepAliveInterval,
      McpSessionIdProvider sessionProvider
   ) {
      Assert.notNull(jsonMapper, "JsonMapper must not be null");
      Assert.notNull(mcpEndpoint, "MCP endpoint must not be null");
      Assert.notNull(contextExtractor, "Context extractor must not be null");
      Assert.notNull(sessionProvider, "Session ID provider must not be null");
      this.jsonMapper = jsonMapper;
      this.mcpEndpoint = mcpEndpoint;
      this.disallowDelete = disallowDelete;
      this.contextExtractor = contextExtractor;
      this.sessionProvider = sessionProvider;
      if (keepAliveInterval != null) {
         this.keepAliveScheduler = KeepAliveScheduler.builder(() -> this.isClosing ? Flux.empty() : Flux.fromIterable(this.sessions.values()))
            .initialDelay(keepAliveInterval)
            .interval(keepAliveInterval)
            .build();
         this.keepAliveScheduler.start();
      }
   }

   public List<String> protocolVersions() {
      return List.of("2024-11-05", "2025-03-26", "2025-06-18");
   }

   public void setSessionFactory(Factory sessionFactory) {
      this.sessionFactory = sessionFactory;
   }

   public Mono<Void> notifyClients(String method, Object params) {
      if (this.sessions.isEmpty()) {
         logger.debug("No active sessions to broadcast message to");
         return Mono.empty();
      } else {
         logger.debug("Attempting to broadcast message to " + this.sessions.size() + " active sessions");
         return Mono.fromRunnable(() -> this.sessions.values().parallelStream().forEach(session -> {
               try {
                  session.sendNotification(method, params).block();
               } catch (Exception var4) {
                  logger.error("Failed to send message to session " + session.getId() + ": " + var4.getMessage());
               }
            }));
      }
   }

   public Mono<Void> closeGracefully() {
      return Mono.fromRunnable(() -> {
         this.isClosing = true;
         logger.debug("Initiating graceful shutdown with " + this.sessions.size() + " active sessions");
         this.sessions.values().parallelStream().forEach(session -> {
            try {
               session.closeGracefully().block();
            } catch (Exception var2) {
               logger.error("Failed to close session " + session.getId() + ": " + var2.getMessage());
            }
         });
         this.sessions.clear();
      }).then().doOnSuccess(v -> {
         this.sessions.clear();
         logger.debug("Graceful shutdown completed");
         if (this.keepAliveScheduler != null) {
            this.keepAliveScheduler.shutdown();
         }
      });
   }

   public void processGet(McpHttpTransportRequest request, McpHttpTransportResponse response) throws IOException {
      String requestURI = request.getRequestURI();
      if (!requestURI.endsWith(this.mcpEndpoint)) {
         response.sendError(404);
      } else if (this.isClosing) {
         response.sendError(503, "Server is shutting down");
      } else {
         List<String> badRequestErrors = new ArrayList<>();
         String accept = request.getHeader("Accept");
         if (accept == null || !accept.contains("text/event-stream")) {
            badRequestErrors.add("text/event-stream required in Accept header");
         }

         String sessionId = request.getHeader("Mcp-Session-Id");
         if (sessionId == null || sessionId.isBlank()) {
            badRequestErrors.add("Session ID required in mcp-session-id header");
         }

         if (!badRequestErrors.isEmpty()) {
            String combinedMessage = String.join("; ", badRequestErrors);
            this.responseError(response, 400, McpError.builder(400).message(combinedMessage).build());
         } else {
            McpStreamableServerSession mcpSession = this.sessions.get(sessionId);
            if (mcpSession == null) {
               response.sendError(401);
            } else {
               logger.debug("Handling GET request for session: " + sessionId);
               McpTransportContext transportContext = this.contextExtractor.extract(request);

               try {
                  response.setContentType("text/event-stream");
                  response.setCharacterEncoding("UTF-8");
                  response.setHeader("Cache-Control", "no-cache");
                  response.setHeader("Connection", "keep-alive");
                  response.setHeader("Access-Control-Allow-Origin", "*");
                  McpStreamableServerTransport sessionTransport = response.createStreamableTransport(sessionId);
                  if (request.getHeader("Last-Event-ID") != null) {
                     String lastId = request.getHeader("Last-Event-ID");

                     try {
                        mcpSession.replay(lastId).contextWrite(ctx -> ctx.put("MCP_TRANSPORT_CONTEXT", transportContext)).toIterable().forEach(message -> {
                           try {
                              sessionTransport.sendMessage(message).contextWrite(ctx -> ctx.put("MCP_TRANSPORT_CONTEXT", transportContext)).block();
                           } catch (Exception var4x) {
                              logger.error("Failed to replay message: " + var4x.getMessage());
                              sessionTransport.close();
                           }
                        });
                     } catch (Exception var12) {
                        logger.error("Failed to replay messages: " + var12.getMessage());
                        sessionTransport.close();
                     }
                  } else {
                     mcpSession.listeningStream(sessionTransport);
                  }
               } catch (Exception var13) {
                  logger.error("Failed to handle GET request for session " + sessionId + ": " + var13.getMessage());
                  response.sendError(500);
               }
            }
         }
      }
   }

   public void processPost(McpHttpTransportRequest request, McpHttpTransportResponse response) throws IOException {
      if (this.isClosing) {
         response.sendError(503, "Server is shutting down");
      } else {
         List<String> badRequestErrors = new ArrayList<>();
         String accept = request.getHeader("Accept");
         if (accept == null || !accept.contains("text/event-stream")) {
            badRequestErrors.add("text/event-stream required in Accept header");
         }

         if (accept == null || !accept.contains("application/json")) {
            badRequestErrors.add("application/json required in Accept header");
         }

         McpTransportContext transportContext = this.contextExtractor.extract(request);

         try {
            StringBuilder body = new StringBuilder();
            BufferedReader reader = new BufferedReader(request.getReader());

            String line;
            try {
               while ((line = reader.readLine()) != null) {
                  body.append(line);
               }
            } catch (Throwable var19) {
               try {
                  reader.close();
               } catch (Throwable var17) {
                  var19.addSuppressed(var17);
               }

               throw var19;
            }

            reader.close();
            JSONRPCMessage message = McpSchema.deserializeJsonRpcMessage(this.jsonMapper, body.toString());
            if (message instanceof JSONRPCRequest rpcReq) {
               logger.debug("MCP > " + rpcReq.method() + (rpcReq.params() == null ? "" : " " + rpcReq.params()));
            }

            if (message instanceof JSONRPCRequest jsonrpcRequest && jsonrpcRequest.method().equals("initialize")) {
               if (!badRequestErrors.isEmpty()) {
                  String combinedMessage = String.join("; ", badRequestErrors);
                  this.responseError(response, 400, McpError.builder(400).message(combinedMessage).build());
                  return;
               }

               InitializeRequest initializeRequest = (InitializeRequest)this.jsonMapper
                  .convertValue(jsonrpcRequest.params(), new TypeRef<InitializeRequest>() {
                  });
               McpStreamableServerSessionInit init = this.sessionFactory.startSession(initializeRequest);
               String sessionId = this.sessionProvider.getSessionId();
               this.sessions.put(sessionId, init.session());

               try {
                  InitializeResult initResult = (InitializeResult)init.initResult().block();
                  response.setContentType("application/json");
                  response.setCharacterEncoding("UTF-8");
                  response.setHeader("Mcp-Session-Id", sessionId);
                  response.setStatus(200);
                  String jsonResponse = this.jsonMapper.writeValueAsString(new JSONRPCResponse("2.0", jsonrpcRequest.id(), initResult, null));
                  PrintWriter writer = response.getWriter();
                  writer.write(jsonResponse);
                  writer.flush();
                  return;
               } catch (Exception var16) {
                  logger.error("Failed to initialize session: " + var16.getMessage());
                  this.responseError(response, 500, McpError.builder(500).message("Failed to initialize session: " + var16.getMessage()).build());
                  return;
               }
            }

            line = request.getHeader("Mcp-Session-Id");
            if (line == null || line.isBlank()) {
               badRequestErrors.add("Session ID required in mcp-session-id header");
            }

            if (!badRequestErrors.isEmpty()) {
               String combinedMessage = String.join("; ", badRequestErrors);
               this.responseError(response, 400, McpError.builder(400).message(combinedMessage).build());
               return;
            }

            McpStreamableServerSession mcpSession = this.sessions.get(line);
            if (mcpSession == null) {
               this.responseError(response, 404, McpError.builder(404).message("Session not found: " + line).build());
               return;
            }

            if (message instanceof JSONRPCResponse jsonrpcResponse) {
               mcpSession.accept(jsonrpcResponse).contextWrite(ctx -> ctx.put("MCP_TRANSPORT_CONTEXT", transportContext)).block();
               response.setStatus(202);
            } else if (message instanceof JSONRPCNotification jsonrpcNotification) {
               mcpSession.accept(jsonrpcNotification).contextWrite(ctx -> ctx.put("MCP_TRANSPORT_CONTEXT", transportContext)).block();
               response.setStatus(202);
            } else if (message instanceof JSONRPCRequest jsonrpcRequest) {
               response.setContentType("text/event-stream");
               response.setCharacterEncoding("UTF-8");
               response.setHeader("Cache-Control", "no-cache");
               response.setHeader("Connection", "keep-alive");
               response.setHeader("Access-Control-Allow-Origin", "*");
               McpStreamableServerTransport sessionTransport = response.createStreamableTransport(line);

               try {
                  mcpSession.responseStream(jsonrpcRequest, sessionTransport).contextWrite(ctx -> ctx.put("MCP_TRANSPORT_CONTEXT", transportContext)).block();
               } catch (Exception var18) {
                  logger.error("Failed to handle request stream: " + var18.getMessage());
                  sessionTransport.close();
               }
            } else {
               this.responseError(response, 500, McpError.builder(500).message("Unknown message type").build());
            }
         } catch (IOException | IllegalArgumentException var20) {
            logger.error("Failed to deserialize message: " + var20.getMessage());
            this.responseError(response, 400, McpError.builder(400).message("Invalid message format: " + var20.getMessage()).build());
         } catch (Exception var21) {
            Exception e = var21;
            logger.error("Error handling message: " + var21.getMessage());

            try {
               this.responseError(response, 500, McpError.builder(500).message("Error processing message: " + e.getMessage()).build());
            } catch (IOException var15) {
               logger.error("Failed to send error response: " + var15.getMessage());
               response.sendError(500, "Error processing message");
            }
         }
      }
   }

   public void processDelete(McpHttpTransportRequest request, McpHttpTransportResponse response) throws IOException {
      String requestURI = request.getRequestURI();
      if (!requestURI.endsWith(this.mcpEndpoint)) {
         response.sendError(404);
      } else if (this.isClosing) {
         response.sendError(503, "Server is shutting down");
      } else if (this.disallowDelete) {
         response.sendError(405);
      } else {
         McpTransportContext transportContext = this.contextExtractor.extract(request);
         if (request.getHeader("Mcp-Session-Id") == null) {
            this.responseError(response, 400, McpError.builder(400).message("Session ID required in mcp-session-id header").build());
         } else {
            String sessionId = request.getHeader("Mcp-Session-Id");
            McpStreamableServerSession mcpSession = this.sessions.get(sessionId);
            if (mcpSession == null) {
               response.sendError(404);
            } else {
               try {
                  mcpSession.delete().contextWrite(ctx -> ctx.put("MCP_TRANSPORT_CONTEXT", transportContext)).block();
                  this.sessions.remove(sessionId);
                  response.setStatus(200);
               } catch (Exception var10) {
                  Exception e = var10;
                  logger.error("Failed to delete session " + sessionId + ": " + var10.getMessage());

                  try {
                     this.responseError(response, 500, McpError.builder(500).message("Error deleting session: " + e.getMessage()).build());
                  } catch (IOException var9) {
                     logger.error("Failed to send error response: " + var9.getMessage());
                     response.sendError(500, "Error deleting session");
                  }
               }
            }
         }
      }
   }

   public void responseError(McpHttpTransportResponse response, int httpCode, McpError mcpError) throws IOException {
      response.setContentType("application/json");
      response.setCharacterEncoding("UTF-8");
      response.setStatus(httpCode);
      String jsonError = this.jsonMapper.writeValueAsString(mcpError);
      PrintWriter writer = response.getWriter();
      writer.write(jsonError);
      writer.flush();
   }

   public static class Builder {
      private McpJsonMapper jsonMapper;
      private String mcpEndpoint = "/mcp";
      private boolean disallowDelete = false;
      private McpTransportContextExtractor<McpHttpTransportRequest> contextExtractor = serverRequest -> McpTransportContext.EMPTY;
      private Duration keepAliveInterval;
      // Commercial adaptation: SMSessionProvider (CE-absent) replaced by the minimal McpSessionIdProvider.
      private McpSessionIdProvider sessionProvider;

      public McpHttpTransportProvider.Builder jsonMapper(McpJsonMapper jsonMapper) {
         this.jsonMapper = jsonMapper;
         return this;
      }

      public McpHttpTransportProvider.Builder mcpEndpoint(String mcpEndpoint) {
         this.mcpEndpoint = mcpEndpoint;
         return this;
      }

      public McpHttpTransportProvider.Builder disallowDelete(boolean disallowDelete) {
         this.disallowDelete = disallowDelete;
         return this;
      }

      public McpHttpTransportProvider.Builder contextExtractor(McpTransportContextExtractor<McpHttpTransportRequest> contextExtractor) {
         this.contextExtractor = contextExtractor;
         return this;
      }

      public McpHttpTransportProvider.Builder keepAliveInterval(Duration keepAliveInterval) {
         this.keepAliveInterval = keepAliveInterval;
         return this;
      }

      public McpHttpTransportProvider.Builder sessionIdProvider(McpSessionIdProvider provider) {
         this.sessionProvider = provider;
         return this;
      }

      public McpHttpTransportProvider build() {
         return new McpHttpTransportProvider(
            this.jsonMapper, this.mcpEndpoint, this.disallowDelete, this.contextExtractor, this.keepAliveInterval, this.sessionProvider
         );
      }
   }
}
