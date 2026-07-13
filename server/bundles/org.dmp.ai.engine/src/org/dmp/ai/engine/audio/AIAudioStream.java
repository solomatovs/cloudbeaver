package org.dmp.ai.engine.audio;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

public interface AIAudioStream {
   int WAV_HEADER_SIZE = 44;
   double MIN_AUDIO_SECONDS = 1.0;

   String mimeType();

   String fileName();

   InputStream stream() throws IOException;

   byte[] data() throws IOException;

   double lengthSeconds();

   static AIAudioStream fromBytes(AudioFormat format, String mimeType, byte[] data) {
      return new AIAudioStream.InMemoryAIAudioStream(format, mimeType, data);
   }

   static AIAudioStream fromFile(AudioFormat format, String mimeType, File file) {
      return new AIAudioStream.FileAIAudioStream(format, mimeType, file);
   }

   public static record FileAIAudioStream(AudioFormat format, String mimeType, File file) implements AIAudioStream {
      @Override
      public String fileName() {
         return this.file.getName();
      }

      @Override
      public InputStream stream() throws IOException {
         return new BufferedInputStream(new FileInputStream(this.file));
      }

      @Override
      public byte[] data() throws IOException {
         return Files.readAllBytes(this.file.toPath());
      }

      @Override
      public double lengthSeconds() {
         try {
            double var11;
            try (AudioInputStream ais = AudioSystem.getAudioInputStream(this.file)) {
               long frameLength = ais.getFrameLength();
               float frameRate = ais.getFormat().getFrameRate();
               if (frameLength != -1L && frameRate > 0.0F) {
                  return (double)frameLength / (double)frameRate;
               }

               long size = Files.size(this.file.toPath());
               int frameSize = this.format.getFrameSize();
               float rate = this.format.getFrameRate();
               if (frameSize <= 0 || rate <= 0.0F) {
                  throw new IllegalArgumentException("Invalid audio format: frameSize=" + frameSize + ", frameRate=" + rate);
               }

               long dataBytes = Math.max(0L, size - 44L);
               var11 = (double)dataBytes / ((double)frameSize * (double)rate);
            }

            return var11;
         } catch (UnsupportedAudioFileException var15) {
            throw new IllegalArgumentException("Unsupported audio format", var15);
         } catch (IOException var16) {
            throw new UncheckedIOException("Failed to read audio file", var16);
         }
      }
   }

   public static record InMemoryAIAudioStream(AudioFormat format, String mimeType, byte[] data) implements AIAudioStream {
      @Override
      public String fileName() {
         return "fake.wav";
      }

      @Override
      public InputStream stream() {
         return new ByteArrayInputStream(this.data);
      }

      @Override
      public double lengthSeconds() {
         int frameSize = this.format.getFrameSize();
         float frameRate = this.format.getFrameRate();
         if (frameSize > 0 && !(frameRate <= 0.0F)) {
            return (double)this.data.length / ((double)frameSize * (double)frameRate);
         } else {
            throw new IllegalArgumentException("Invalid audio format: frameSize=" + frameSize + ", frameRate=" + frameRate);
         }
      }
   }
}
