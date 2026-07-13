package org.dmp.ai.engine.audio.processing;

import org.dmp.ai.engine.audio.AIAudioRecorder;
import org.dmp.ai.engine.audio.AIAudioStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow.Subscription;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.AudioFileFormat.Type;

public class InMemoryAudioSink implements AudioSink {
   private final AudioFormat format;
   protected volatile CompletableFuture<AIAudioStream> capturedAudio;
   protected final InMemoryAudioSink.GrowableBuffer buffer = new InMemoryAudioSink.GrowableBuffer();
   private Subscription subscription;

   public InMemoryAudioSink(AudioFormat format) {
      this.format = format;
   }

   @Override
   public void onSubscribe(Subscription subscription) {
      this.subscription = subscription;
      subscription.request(1L);
   }

   public void onNext(ByteBuffer item) {
      if (item == AIAudioRecorder.RESET_SIGNAL) {
         this.persistBuffer();
      } else {
         this.buffer.write(item.duplicate());
      }

      this.subscription.request(1L);
   }

   @Override
   public void onError(Throwable throwable) {
      this.capturedAudio.completeExceptionally(throwable);
   }

   @Override
   public void onComplete() {
      this.persistBuffer();
   }

   @Override
   public CompletableFuture<AIAudioStream> beginNewCapture() {
      this.capturedAudio = new CompletableFuture<>();
      return this.capturedAudio;
   }

   protected void persistBuffer() {
      try {
         long frameCount = (long)(this.buffer.size() / this.format.getFrameSize());

         try (
            InputStream input = this.buffer.asInputStream();
            AudioInputStream pcmStream = new AudioInputStream(input, this.format, frameCount);
            ByteArrayOutputStream wavOut = new ByteArrayOutputStream(this.buffer.size() + 44);
         ) {
            AudioSystem.write(pcmStream, Type.WAVE, wavOut);
            this.capturedAudio.complete(AIAudioStream.fromBytes(this.format, "audio/wav", wavOut.toByteArray()));
         }
      } catch (Exception var23) {
         this.capturedAudio.completeExceptionally(var23);
      } finally {
         this.reset();
      }
   }

   @Override
   public AudioFormat getFormat() {
      return this.format;
   }

   protected void reset() {
      this.buffer.reset();
   }

   public static final class GrowableBuffer extends OutputStream {
      private static final int DEFAULT_CAPACITY = 8192;
      private byte[] buffer;
      private int count;

      public GrowableBuffer() {
         this(8192);
      }

      public GrowableBuffer(int initialSize) {
         this.buffer = new byte[initialSize <= 0 ? 8192 : initialSize];
      }

      @Override
      public void write(int b) {
         this.ensureCapacity(this.count + 1);
         this.buffer[this.count++] = (byte)b;
      }

      @Override
      public void write(byte[] b, int off, int len) {
         Objects.checkFromIndexSize(off, len, b.length);
         this.ensureCapacity(Math.addExact(this.count, len));
         System.arraycopy(b, off, this.buffer, this.count, len);
         this.count += len;
      }

      public void write(ByteBuffer src) {
         int len = src.remaining();
         if (len > 0) {
            this.ensureCapacity(Math.addExact(this.count, len));
            if (src.hasArray() && !src.isReadOnly()) {
               int off = src.arrayOffset() + src.position();
               System.arraycopy(src.array(), off, this.buffer, this.count, len);
               src.position(src.position() + len);
            } else {
               src.get(this.buffer, this.count, len);
            }

            this.count += len;
         }
      }

      public int size() {
         return this.count;
      }

      public void reset() {
         this.count = 0;
      }

      public InputStream asInputStream() {
         return new ByteArrayInputStream(this.buffer, 0, this.count);
      }

      private void ensureCapacity(int minCapacity) {
         if (minCapacity > this.buffer.length) {
            int newCapacity = Math.max(this.buffer.length << 1, minCapacity);
            this.buffer = Arrays.copyOf(this.buffer, newCapacity);
         }
      }
   }
}
