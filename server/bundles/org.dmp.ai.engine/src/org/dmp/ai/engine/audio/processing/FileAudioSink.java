package org.dmp.ai.engine.audio.processing;

import org.dmp.ai.engine.audio.AIAudioStream;
import java.io.InputStream;
import java.nio.file.Path;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.AudioFileFormat.Type;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.runtime.VoidProgressMonitor;
import org.jkiss.dbeaver.runtime.DBWorkbench;

public class FileAudioSink extends InMemoryAudioSink {
   private static final Log log = Log.getLog(FileAudioSink.class);
   public static final String AUDIO_TEMP_FOLDER = "audio";
   public static final String AI_AUDIO_WAV = "ai_audio.wav";

   public FileAudioSink(AudioFormat format) {
      super(format);
   }

   @Override
   protected void persistBuffer() {
      AudioFormat format = this.getFormat();

      try {
         long frameCount = (long)(this.buffer.size() / format.getFrameSize());

         try (
            InputStream input = this.buffer.asInputStream();
            AudioInputStream pcmStream = new AudioInputStream(input, format, frameCount);
         ) {
            Path tempFolder = DBWorkbench.getPlatform().getTempFolder(new VoidProgressMonitor(), "audio");
            Path path = tempFolder.resolve("ai_audio.wav");
            AudioSystem.write(pcmStream, Type.WAVE, path.toFile());
            log.debug("Audio file %s is saved to %s".formatted(path.getFileName(), tempFolder.getFileName()));
            this.capturedAudio.complete(AIAudioStream.fromFile(format, "audio/wav", path.toFile()));
         }
      } catch (Exception var19) {
         this.capturedAudio.completeExceptionally(var19);
      } finally {
         this.reset();
      }
   }
}
