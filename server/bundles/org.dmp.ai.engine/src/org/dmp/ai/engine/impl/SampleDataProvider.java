package org.dmp.ai.engine.impl;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.JDBCType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPNamedObject;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.data.DBDAttributeBinding;
import org.jkiss.dbeaver.model.data.DBDAttributeBindingMeta;
import org.jkiss.dbeaver.model.data.DBDContentStorage;
import org.jkiss.dbeaver.model.data.DBDDataReceiver;
import org.jkiss.dbeaver.model.data.DBDDisplayFormat;
import org.jkiss.dbeaver.model.exec.DBCAttributeMetaData;
import org.jkiss.dbeaver.model.exec.DBCException;
import org.jkiss.dbeaver.model.exec.DBCResultSet;
import org.jkiss.dbeaver.model.exec.DBCSession;
import org.jkiss.dbeaver.model.exec.DBExecUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSDataContainer;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSEntityAttribute;
import org.jkiss.dbeaver.tools.transfer.stream.IStreamDataExporterSite;
import org.jkiss.dbeaver.tools.transfer.stream.exporter.DataExporterSQL;

public class SampleDataProvider {
   private static final Log log = Log.getLog(SampleDataProvider.class);
   private static final Set<JDBCType> EXCLUSIONS = Set.of(
      JDBCType.ARRAY, JDBCType.BINARY, JDBCType.VARBINARY, JDBCType.LONGVARBINARY, JDBCType.BLOB, JDBCType.CLOB, JDBCType.NCLOB, JDBCType.SQLXML
   );
   private final Map<String, String> tablesData = new ConcurrentHashMap<>();
   private final Map<String, Long> tablesChecksum = new ConcurrentHashMap<>();

   public String getSampleData(DBRProgressMonitor monitor, DBSDataContainer dataContainer, int rowCount) throws DBException {
      String tableName = dataContainer.getName();
      long checksum = 0L;
      if (dataContainer instanceof DBSEntity entity) {
         checksum = computeChecksum(entity, monitor);
      }

      Long previous = this.tablesChecksum.get(tableName);
      if (previous != null && previous == checksum) {
         return this.tablesData.get(tableName);
      } else {
         String sampleData = fetchSampleData(monitor, dataContainer, rowCount);
         this.tablesData.put(tableName, sampleData);
         this.tablesChecksum.put(tableName, checksum);
         return sampleData;
      }
   }

   private static String fetchSampleData(DBRProgressMonitor monitor, DBSDataContainer dataContainer, int rowCount) throws DBException {
      SampleDataProvider.SampleDataCollector dataReceiver = new SampleDataProvider.SampleDataCollector(dataContainer);

      String var4;
      try {
         DBExecUtils.tryExecuteRecover(monitor, dataContainer.getDataSource(), param -> {
            DBCSession session = DBUtils.openUtilSession(monitor, dataContainer, "Fetch sample data");

            try {
               dataContainer.readData(null, session, dataReceiver, null, 0L, (long)rowCount, 0L, 100);
            } catch (Throwable var9) {
               if (session != null) {
                  try {
                     session.close();
                  } catch (Throwable var8) {
                     var9.addSuppressed(var8);
                  }
               }

               throw var9;
            }

            if (session != null) {
               session.close();
            }
         });
         var4 = dataReceiver.getSampleData();
      } catch (Throwable var7) {
         try {
            dataReceiver.close();
         } catch (Throwable var6) {
            var7.addSuppressed(var6);
         }

         throw var7;
      }

      dataReceiver.close();
      return var4;
   }

   private static long computeChecksum(DBSEntity entity, DBRProgressMonitor monitor) throws DBException {
      List<? extends DBSEntityAttribute> attributes = entity.getAttributes(monitor);
      if (attributes != null && !attributes.isEmpty()) {
         CRC32 crc32 = new CRC32();

         for (DBSEntityAttribute attribute : attributes) {
            if (!DBUtils.isHiddenObject(attribute)) {
               crc32.update(attribute.getName().getBytes(StandardCharsets.UTF_8));
               crc32.update(attribute.getTypeID());
            }
         }

         return crc32.getValue();
      } else {
         return 0L;
      }
   }

   private static class SampleDataCollector implements DBDDataReceiver {
      private final DataExporterSQL dataExporter = new DataExporterSQL();
      private final StringWriter stringWriter = new StringWriter();
      private final AtomicInteger sampleCount = new AtomicInteger(0);
      private final DBSDataContainer dataContainer;

      public SampleDataCollector(DBSDataContainer dataContainer) {
         this.dataContainer = dataContainer;
      }

      public String getSampleData() {
         return this.sampleCount.get() <= 0 ? "" : this.stringWriter.toString();
      }

      public void fetchStart(DBCSession session, DBCResultSet resultSet, long offset, long maxRows) throws DBCException {
         List<? extends DBCAttributeMetaData> attributes = resultSet.getMeta().getAttributes();
         DBDAttributeBinding[] attributeBindings = attributes.stream()
            .map(it -> new DBDAttributeBindingMeta(this.dataContainer, session, it))
            .toArray(DBDAttributeBinding[]::new);

         try {
            this.dataExporter
               .init(new SampleDataProvider.SampleDataExporterSite(this.dataContainer, attributeBindings, new PrintWriter(this.stringWriter, true)));
            this.dataExporter.exportHeader(session);
         } catch (Exception var10) {
            SampleDataProvider.log.error("Error initializing data exporter", var10);
            throw new DBCException("Error initializing data exporter", var10);
         }
      }

      public void fetchRow(DBCSession session, DBCResultSet resultSet) throws DBCException {
         try {
            List<? extends DBCAttributeMetaData> attributes = resultSet.getMeta().getAttributes();
            Object[] row = new Object[attributes.size()];
            boolean shouldBeSkipped = true;

            for (int i = 0; i < attributes.size(); i++) {
               DBCAttributeMetaData attr = attributes.get(i);

               JDBCType type;
               try {
                  type = JDBCType.valueOf(attr.getTypeID());
               } catch (Throwable var10) {
                  type = null;
               }

               if (type != null && SampleDataProvider.EXCLUSIONS.contains(type)) {
                  row[i] = null;
               } else {
                  row[i] = resultSet.getAttributeValue(attr.getName());
                  shouldBeSkipped = false;
               }
            }

            if (!shouldBeSkipped) {
               this.sampleCount.incrementAndGet();
               this.dataExporter.exportRow(session, resultSet, row);
            }
         } catch (Exception var11) {
            SampleDataProvider.log.error("Error exporting row", var11);
            throw new DBCException("Error exporting row", var11);
         }
      }

      public void fetchEnd(DBCSession session, DBCResultSet resultSet) throws DBCException {
         this.dataExporter.exportFooter(session.getProgressMonitor());
      }

      public void close() {
         try {
            this.dataExporter.dispose();
         } catch (java.io.IOException e) {
            SampleDataProvider.log.error("Error disposing data exporter", e);
         }
      }
   }

   private static class SampleDataExporterSite implements IStreamDataExporterSite {
      private final DBPNamedObject source;
      private final DBDAttributeBinding[] attributes;
      private final PrintWriter writer;

      private SampleDataExporterSite(DBPNamedObject source, DBDAttributeBinding[] attributes, PrintWriter writer) {
         this.source = source;
         this.attributes = attributes;
         this.writer = writer;
      }

      public DBPNamedObject getSource() {
         return this.source;
      }

      public DBDDisplayFormat getExportFormat() {
         return DBDDisplayFormat.NATIVE;
      }

      public Map<String, Object> getProperties() {
         return Map.of("identifierCase", "as is", "rowsInStatement", 10, "nativeFormat", true);
      }

      public DBDAttributeBinding[] getAttributes() {
         return this.attributes;
      }

      public OutputStream getOutputStream() {
         return null;
      }

      public Path getOutputFile() {
         return null;
      }

      public PrintWriter getWriter() {
         return this.writer;
      }

      public void flush() throws IOException {
         this.writer.flush();
      }

      public void writeBinaryData(DBDContentStorage cs) throws IOException {
      }

      public String getOutputEncoding() {
         return StandardCharsets.UTF_8.displayName();
      }
   }
}
