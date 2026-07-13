package org.dmp.ai.engine.audio;

import java.io.IOException;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.jkiss.dbeaver.Log;
import org.jkiss.utils.CommonUtils;

public class AIAudioUtils {
   private static final Log log = Log.getLog(AIAudioUtils.class);

   public static String detectAudioMime(Path audioFile) {
      String mime = null;

      try {
         mime = Files.probeContentType(audioFile);
      } catch (IOException var3) {
         log.debug("Cannot get file content type", var3);
      }

      if (CommonUtils.isEmpty(mime) || "application/octet-stream".equalsIgnoreCase(mime)) {
         mime = URLConnection.guessContentTypeFromName(audioFile.getFileName().toString());
      }

      mime = normalizeMime(mime);
      return !CommonUtils.isEmpty(mime) && !"application/octet-stream".equalsIgnoreCase(mime) ? mime : guessByExtension(audioFile.getFileName().toString());
   }

   public static String guessByExtension(String fileName) {
      String ext = fileName.substring(fileName.lastIndexOf(46) + 1).toLowerCase(Locale.ROOT);

      return switch (ext) {
         case "wav" -> "audio/wav";
         case "mp3" -> "audio/mpeg";
         case "m4a" -> "audio/mp4";
         case "flac" -> "audio/flac";
         case "ogg" -> "audio/ogg";
         default -> "application/octet-stream";
      };
   }

   private static String normalizeMime(String mime) {
      if (mime == null) {
         return null;
      } else {
         String var1 = mime.toLowerCase(Locale.ROOT);

         return switch (var1) {
            case "audio/vnd.wave", "audio/x-wav" -> "audio/wav";
            case "audio/x-flac" -> "audio/flac";
            case "audio/x-m4a" -> "audio/mp4";
            case "audio/x-ogg" -> "audio/ogg";
            default -> mime;
         };
      }
   }
}
