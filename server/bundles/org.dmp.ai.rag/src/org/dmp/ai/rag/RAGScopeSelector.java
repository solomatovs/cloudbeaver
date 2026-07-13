package org.dmp.ai.rag;

import org.dmp.ai.rag.strategy.SelectionStrategy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPNamedObject;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.AIMessageType;
import org.jkiss.dbeaver.model.ai.AIUsage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;

public class RAGScopeSelector implements AIScopeSelector {
   private static final Log log = Log.getLog(RAGScopeSelector.class);
   private final RAGIndexBuilder indexBuilder;
   private final Map<AIDatabaseScope, SelectionStrategy> strategyMap;

   public RAGScopeSelector(RAGIndexBuilder indexBuilder, Map<AIDatabaseScope, SelectionStrategy> strategyMap) {
      this.indexBuilder = indexBuilder;
      this.strategyMap = strategyMap;
   }

   @Override
   public RAGResponse select(
      DBRProgressMonitor monitor,
      String engineId,
      AIEmbeddingGenerator embeddingGenerator,
      AIEnginePropertiesEmbedding propertiesEmbedding,
      AIDatabaseContext originalContext,
      List<AIMessage> messages
   ) throws DBException {
      Instant start = Instant.now();
      List<DBSObject> dbsObjects = originalContext.getScope() == AIDatabaseScope.CUSTOM
         ? Objects.requireNonNull(originalContext.getCustomEntities())
         : List.of(originalContext.getScopeObject());
      if (propertiesEmbedding.isLoggingEnabled()) {
         log.debug(". Collecting RAG entities for scope: " + originalContext.getScope());
      }

      List<DBSEntity> entities = RAGUtils.flattenContainers(monitor, dbsObjects);
      if (entities.isEmpty()) {
         if (propertiesEmbedding.isLoggingEnabled()) {
            log.debug(". No RAG entities found to index");
         }

         return RAGResponse.zero(originalContext);
      } else {
         if (propertiesEmbedding.isLoggingEnabled()) {
            log.debug(". Collected " + entities.size() + " RAG entities to index");
         }

         int indexTokens = this.updateIndex(monitor, embeddingGenerator, propertiesEmbedding, entities, originalContext);
         if (propertiesEmbedding.isLoggingEnabled()) {
            log.debug(". Compute embeddings for user messages");
         }

         List<String> userMessages = messages.stream().filter(it -> it.getRole() == AIMessageType.USER).<String>map(AIMessage::getContent).toList();
         AIEmbeddingResponse embeddingResponse = embeddingGenerator.embedTexts(monitor, new AIEmbeddingRequest(userMessages, AIEmbeddingPurpose.SEARCH_QUERY));
         if (propertiesEmbedding.isLoggingEnabled()) {
            log.debug(". Selecting relevant RAG scope for original scope: " + originalContext.getScope());
         }

         List<DBSObject> relevantObjects = this.strategyMap
            .get(originalContext.getScope())
            .selectObjectsForScope(monitor, embeddingResponse.vectors(), originalContext);
         if (propertiesEmbedding.isLoggingEnabled()) {
            log.debug(
               ". Selected " + relevantObjects.size() + " relevant RAG objects for scope: " + relevantObjects.stream().map(DBPNamedObject::getName).toList()
            );
         }

         AIDatabaseContext databaseContext = new Builder(originalContext.getDataSource())
            .setScope(AIDatabaseScope.CUSTOM)
            .setCustomEntities(relevantObjects)
            .setExecutionContext(originalContext.getExecutionContext())
            .build();
         return new RAGResponse(
            databaseContext,
            new AIMessageMeta(
               "embedding",
               engineId,
               propertiesEmbedding.getEmbeddingModelName(),
               new AIUsage(indexTokens + embeddingResponse.promptTokens(), 0, 0, 0),
               Duration.between(start, Instant.now()),
               0
            )
         );
      }
   }

   private int updateIndex(
      DBRProgressMonitor monitor,
      AIEmbeddingGenerator embeddingGenerator,
      AIEnginePropertiesEmbedding propertiesEmbedding,
      List<DBSEntity> dbsEntities,
      AIDatabaseContext ctx
   ) throws DBException {
      if (propertiesEmbedding.isLoggingEnabled()) {
         log.debug(". Updating RAG index with " + embeddingGenerator.getClass().getSimpleName());
      }

      CompletableFuture<Integer> indexAsyncFor = this.indexBuilder.updateIndexAsyncFor(monitor, embeddingGenerator, propertiesEmbedding, dbsEntities, ctx);

      try {
         return indexAsyncFor.whenComplete((result, error) -> {
            if (error != null) {
               log.error("Error updating RAG index", error);
            } else {
               log.debug("RAG index updated successfully");
            }
         }).get();
      } catch (Exception var8) {
         log.error("Error updating RAG index", var8);
         throw new DBException("Error updating RAG index", var8);
      }
   }
}
