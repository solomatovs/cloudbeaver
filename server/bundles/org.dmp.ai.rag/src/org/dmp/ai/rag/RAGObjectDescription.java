package org.dmp.ai.rag;

import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

public record RAGObjectDescription(RAGObjectKey key, String schema) {
   public long checksum() {
      CRC32 crc = new CRC32();
      crc.update(this.schema.getBytes(StandardCharsets.UTF_8));
      return crc.getValue();
   }
}
