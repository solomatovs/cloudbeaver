package org.dmp.ai.rag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.impl.DummyTokenCounter;
import org.jkiss.dbeaver.model.ai.impl.TokenCounter;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;

public class RAGIndexBuilder {
   private static final Log log = Log.getLog(RAGIndexBuilder.class);
   private final RAGEmbeddingStorage embeddingStorage;
   private final RAGObjectDescriber objectDescriber;
   private final TokenCounter tokenCounter = new DummyTokenCounter();
   private final ExecutorService executor;

   public RAGIndexBuilder(RAGEmbeddingStorage embeddingStorage, RAGObjectDescriber objectDescriber, ExecutorService executor) {
      this.embeddingStorage = embeddingStorage;
      this.objectDescriber = objectDescriber;
      this.executor = executor;
   }

   public CompletableFuture<Integer> updateIndexAsyncFor(
      DBRProgressMonitor monitor,
      AIEmbeddingGenerator embeddingGenerator,
      AIEnginePropertiesEmbedding propertiesEmbedding,
      List<DBSEntity> dbsObjects,
      AIDatabaseContext ctx
   ) {
      if (dbsObjects.isEmpty()) {
         return CompletableFuture.completedFuture(0);
      } else {
         List<List<DBSEntity>> batchedObjects = this.batchObjects(dbsObjects, propertiesEmbedding.getEmbeddingBatchSize());
         List<CompletableFuture<Integer>> futures = new ArrayList<>();

         for (List<DBSEntity> batch : batchedObjects) {
            futures.add(CompletableFuture.supplyAsync(() -> {
               try {
                  return this.updateIndexFor(monitor, embeddingGenerator, propertiesEmbedding, batch, ctx);
               } catch (DBException var7x) {
                  throw new RuntimeException(var7x);
               }
            }, this.executor));
         }

         return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
            .thenApply(v -> futures.stream().map(CompletableFuture::join).reduce(0, Integer::sum));
      }
   }

   private Integer updateIndexFor(
      DBRProgressMonitor monitor,
      AIEmbeddingGenerator embeddingGenerator,
      AIEnginePropertiesEmbedding propertiesEmbedding,
      Collection<DBSEntity> dbsObjects,
      AIDatabaseContext ctx
   ) throws DBException {
      List<RAGObjectDescription> objectsToIndex = this.findObjectsToIndex(monitor, propertiesEmbedding.getEmbeddingModelName(), dbsObjects, ctx);
      if (objectsToIndex.isEmpty()) {
         return 0;
      } else {
         if (propertiesEmbedding.isLoggingEnabled()) {
            log.debug(". Found " + objectsToIndex.size() + " objects to index");
         }

         AIEmbeddingResponse vectorEmbeddings = this.computeEmbeddings(monitor, embeddingGenerator, propertiesEmbedding, objectsToIndex);
         List<RAGEmbeddedRecord> recordsToSave = buildEmbeddedRecords(propertiesEmbedding.getEmbeddingModelName(), objectsToIndex, vectorEmbeddings.vectors());
         this.embeddingStorage.save(recordsToSave);
         return vectorEmbeddings.promptTokens();
      }
   }

   private static List<RAGEmbeddedRecord> buildEmbeddedRecords(String modelName, List<RAGObjectDescription> objectsToIndex, List<float[]> vectorEmbeddings) {
      List<RAGEmbeddedRecord> recordsToSave = new ArrayList<>();

      for (int i = 0; i < objectsToIndex.size(); i++) {
         RAGObjectDescription description = objectsToIndex.get(i);
         RAGEmbeddedRecord record = new RAGEmbeddedRecord(description.key(), description.checksum(), modelName, vectorEmbeddings.get(i));
         recordsToSave.add(record);
      }

      return recordsToSave;
   }

   private List<RAGObjectDescription> findObjectsToIndex(
      DBRProgressMonitor monitor, String embeddingModelName, Collection<DBSEntity> dbsObjects, AIDatabaseContext dbContext
   ) throws DBException {
      Map<RAGObjectKey, DBSEntity> entitiesByKey = dbsObjects.stream()
         .collect(Collectors.toMap(it -> RAGObjectKey.fromEntity(dbContext.getExecutionContext().getDataSource(), it), it -> (DBSEntity)it));
      Map<RAGObjectKey, RAGEmbeddedRecord> storedVectors = this.embeddingStorage
         .findByKeys(entitiesByKey.keySet())
         .stream()
         .collect(Collectors.toMap(RAGEmbeddedRecord::key, it -> (RAGEmbeddedRecord)it));
      List<RAGObjectDescription> objectsToUpdate = new ArrayList<>();

      for (Entry<RAGObjectKey, DBSEntity> entry : entitiesByKey.entrySet()) {
         RAGObjectDescription description = this.objectDescriber.describe(monitor, entry.getValue(), dbContext);
         boolean checksumMatches = Optional.ofNullable(storedVectors.get(description.key())).map(r -> r.checksum() == description.checksum()).orElse(false);
         boolean modelMatches = Optional.ofNullable(storedVectors.get(description.key())).map(r -> embeddingModelName.equals(r.modelName())).orElse(false);
         if (!modelMatches || !checksumMatches) {
            objectsToUpdate.add(description);
         }
      }

      return objectsToUpdate;
   }

   private AIEmbeddingResponse computeEmbeddings(
      DBRProgressMonitor monitor,
      AIEmbeddingGenerator embeddingGenerator,
      AIEnginePropertiesEmbedding propertiesEmbedding,
      List<RAGObjectDescription> objectsToIndex
   ) throws DBException {
      List<float[]> vectors = new ArrayList<>();
      int totalTokens = 0;
      int currentContextTokens = 0;
      List<String> textsBatch = new ArrayList<>();

      for (RAGObjectDescription toIndex : objectsToIndex) {
         String text = this.tokenCounter.truncateToTokenLimit(toIndex.schema(), propertiesEmbedding.getEmbeddingContextLimit());
         int objectTokens = this.tokenCounter.count(text);
         if (currentContextTokens + objectTokens > propertiesEmbedding.getEmbeddingContextLimit() && !textsBatch.isEmpty()) {
            AIEmbeddingResponse embeddingResponse = embeddingGenerator.embedTexts(
               monitor, new AIEmbeddingRequest(textsBatch, AIEmbeddingPurpose.SEARCH_DOCUMENT)
            );
            vectors.addAll(embeddingResponse.vectors());
            totalTokens += embeddingResponse.promptTokens();
            textsBatch.clear();
            currentContextTokens = 0;
         }

         textsBatch.add(text);
         currentContextTokens += objectTokens;
      }

      if (!textsBatch.isEmpty()) {
         AIEmbeddingResponse embeddingResponse = embeddingGenerator.embedTexts(monitor, new AIEmbeddingRequest(textsBatch, AIEmbeddingPurpose.SEARCH_DOCUMENT));
         vectors.addAll(embeddingResponse.vectors());
         totalTokens += embeddingResponse.promptTokens();
      }

      return new AIEmbeddingResponse(vectors, totalTokens, propertiesEmbedding.getEmbeddingModelName());
   }

   private List<List<DBSEntity>> batchObjects(List<DBSEntity> dbsObjects, int batchSize) {
      List<List<DBSEntity>> batches = new ArrayList<>();
      int total = dbsObjects.size();
      int i = 0;

      while (i < total) {
         int toIndex = Math.min(i + batchSize, total);
         batches.add(new ArrayList<>(dbsObjects.subList(i, toIndex)));
         i += batchSize;
      }

      return batches;
   }
}
