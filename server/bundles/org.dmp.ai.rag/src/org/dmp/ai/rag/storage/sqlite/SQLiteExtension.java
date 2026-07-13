package org.dmp.ai.rag.storage.sqlite;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.eclipse.core.runtime.Platform;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.connection.DBPDriver;
import org.jkiss.dbeaver.model.connection.DBPDriverLibrary;
import org.jkiss.dbeaver.utils.RuntimeUtils;

public interface SQLiteExtension {
   String name();

   boolean isLoaded(Connection var1) throws DBException;

   default void loadExtension(DBPDriver driver, Connection connection) throws DBException {
      String extensionPath = this.extensionFilePath(driver).toAbsolutePath().toString().replace("\\", "\\\\");
      String loadExtensionSQL = "SELECT load_extension('" + extensionPath + "')";

      try {
         try (Statement statement = connection.createStatement()) {
            statement.execute(loadExtensionSQL);
         }
      } catch (Exception var10) {
         throw new DBException("Error loading SQLite extension from " + extensionPath, var10);
      }
   }

   default Path extensionFilePath(DBPDriver driver) throws DBException {
      Path sqLiteDriver = driver.getDriverLibraries()
         .stream()
         .<Path>map(DBPDriverLibrary::getLocalFile)
         .filter(Objects::nonNull)
         .findFirst()
         .orElseThrow(() -> new DBException("SQLite extension library not found"));
      Path extensionsFolder = sqLiteDriver.getParent().resolve("extensions").resolve(this.name());
      if (Files.notExists(extensionsFolder)) {
         throw new DBException("SQLite extension folder not found: " + extensionsFolder);
      } else {
         AtomicReference<Path> finalPath = new AtomicReference<>(extensionsFolder);
         Stream.of(Platform.getOS(), RuntimeUtils.isWindows() ? null : Platform.getOSArch())
            .filter(Objects::nonNull)
            .forEach(part -> finalPath.set(finalPath.get().resolve(part)));

         try {
            Path var6;
            try (Stream<Path> stream = Files.list(finalPath.get())) {
               var6 = stream.filter(it -> {
                  try {
                     return !Files.isHidden(it);
                  } catch (IOException var2x) {
                     return false;
                  }
               }).findFirst().orElseThrow(() -> new DBException("SQLite extension file not found in: " + finalPath.get()));
            }

            return var6;
         } catch (IOException var10) {
            throw new DBException("Error accessing SQLite extension folder: " + finalPath.get(), var10);
         }
      }
   }
}
