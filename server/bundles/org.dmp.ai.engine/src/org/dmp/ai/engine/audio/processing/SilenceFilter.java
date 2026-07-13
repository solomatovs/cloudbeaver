package org.dmp.ai.engine.audio.processing;

import org.dmp.ai.engine.audio.AIAudioRecorder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.SubmissionPublisher;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Flow.Processor;
import java.util.concurrent.Flow.Subscription;
import java.util.concurrent.atomic.AtomicReference;
import javax.sound.sampled.AudioFormat;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.runtime.DBWorkbench;

public class SilenceFilter extends SubmissionPublisher<ByteBuffer> implements Processor<ByteBuffer, ByteBuffer> {
   private static final Log log = Log.getLog(SilenceFilter.class);
   private final int minSilentFrames;
   private final int trailingFrames;
   private final AudioFormat format;
   private final long maxSilenceInMillis;
   private final Runnable longSilenceAction;
   private final Queue<ByteBuffer> silenceBuffer = new ArrayDeque<>();
   private Subscription upstream;
   private final AtomicReference<SilenceFilter.State> state = new AtomicReference<>(SilenceFilter.State.SPEAKING);
   private int silenceFrames = 0;
   private final SilenceFilter.SilenceDetector detector;

   public SilenceFilter(float minSilentMillis, float trailingMillis, AudioFormat format, long maxSilenceInMillis, Runnable longSilenceAction, Executor executor) {
      super(executor, 4096);
      float frameRate = Math.max(1.0F, format.getFrameRate());
      this.minSilentFrames = Math.max(1, (int)Math.ceil((double)(minSilentMillis / 1000.0F * frameRate)));
      this.trailingFrames = Math.max(1, (int)Math.ceil((double)(trailingMillis / 1000.0F * frameRate)));
      this.format = format;
      this.maxSilenceInMillis = maxSilenceInMillis;
      this.longSilenceAction = longSilenceAction;
      this.detector = this.buildDetector(format);
   }

   private SilenceFilter.SilenceDetector buildDetector(AudioFormat format) {
      DBPPreferenceStore store = DBWorkbench.getPlatform().getPreferenceStore();
      double percent;
      if (store.contains("ai.transcript.silence.threshold")) {
         percent = store.getDouble("ai.transcript.silence.threshold");
      } else {
         percent = 0.3;
      }

      return new SilenceFilter.FixedSilenceDetector(
         SilenceFilter.SilenceDetector.percentToPcm16Amplitude(percent), format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN
      );
   }

   @Override
   public void onSubscribe(Subscription subscription) {
      this.upstream = subscription;
      subscription.request(Long.MAX_VALUE);
   }

   public void onNext(ByteBuffer item) {
      if (item == AIAudioRecorder.RESET_SIGNAL) {
         this.submitWithSilence(item);
         this.upstream.request(Long.MAX_VALUE);
      } else {
         if (this.detector.isSilent(item)) {
            this.silenceBuffer.add(item);
            this.silenceFrames = this.silenceFrames + this.framesIn(item);
            if (this.silenceFrames >= this.minSilentFrames && this.state.compareAndSet(SilenceFilter.State.SPEAKING, SilenceFilter.State.SILENT)) {
            }

            long silenceMillis = Math.round((double)((float)this.silenceFrames / this.format.getFrameRate()) * 1000.0);
            if (silenceMillis > this.maxSilenceInMillis) {
               this.silenceBuffer.clear();
               this.silenceFrames = 0;
               this.longSilenceAction.run();
            }
         } else {
            this.submitWithSilence(item);
         }

         this.upstream.request(Long.MAX_VALUE);
      }
   }

   private void submitWithSilence(ByteBuffer item) {
      if (this.state.get() == SilenceFilter.State.SILENT) {
         this.state.set(SilenceFilter.State.SPEAKING);
         int skipFrames = Math.max(0, this.silenceFrames - this.trailingFrames);

         for (ByteBuffer buf : this.silenceBuffer) {
            int f = this.framesIn(buf);
            if (skipFrames >= f) {
               skipFrames -= f;
            } else if (skipFrames > 0) {
               ByteBuffer tail = buf.slice();
               tail.position(tail.position() + skipFrames * this.format.getFrameSize());
               this.offerNonBlocking(tail.slice());
               skipFrames = 0;
            } else {
               this.offerNonBlocking(buf.slice());
            }
         }
      } else {
         while (!this.silenceBuffer.isEmpty()) {
            this.offerNonBlocking(this.silenceBuffer.poll().slice());
         }
      }

      this.silenceBuffer.clear();
      this.silenceFrames = 0;
      if (item == AIAudioRecorder.RESET_SIGNAL) {
         this.submit(item);
      } else {
         this.offerNonBlocking(item);
      }
   }

   private void offerNonBlocking(ByteBuffer buf) {
      ByteBuffer toSend = buf.isReadOnly() ? buf : buf.asReadOnlyBuffer();
      boolean ok = this.offer(toSend, 100L, TimeUnit.MILLISECONDS, (sub, el) -> false) >= 0;
      if (!ok) {
         log.warn("Dropping frame for subscriber: " + this.upstream);
      }
   }

   private int framesIn(ByteBuffer b) {
      return b.remaining() / this.format.getFrameSize();
   }

   @Override
   public void onError(Throwable throwable) {
      this.closeExceptionally(throwable);
   }

   @Override
   public void onComplete() {
   }

   public static record FixedSilenceDetector(int minSampleThreshold, ByteOrder order) implements SilenceFilter.SilenceDetector {
      @Override
      public boolean isSilent(ByteBuffer frame) {
         int maxAmplitude = SilenceFilter.SilenceDetector.maxAbsPcm16(frame, this.order);
         return maxAmplitude < this.minSampleThreshold;
      }
   }

   public interface SilenceDetector {
      boolean isSilent(ByteBuffer var1);

      private static int maxAbsPcm16(ByteBuffer frame, ByteOrder order) {
         ByteBuffer buf = frame.duplicate().order(order);
         int max = 0;

         for (int i = 0; i + 1 < buf.limit(); i += 2) {
            short s = buf.getShort(i);
            int a = Math.abs(s);
            if (a > max) {
               max = a;
            }
         }

         return max;
      }

      static int dbfsToPcm16Amplitude(double dbfs) {
         double ratio = Math.pow(10.0, dbfs / 20.0);
         return (int)Math.max(1L, Math.round(32767.0 * ratio));
      }

      static int percentToPcm16Amplitude(double percent) {
         if (percent <= 0.0) {
            return 1;
         } else {
            if (percent > 100.0) {
               percent = 100.0;
            }

            double ratio = percent / 100.0;
            return (int)Math.max(1L, Math.round(32767.0 * ratio));
         }
      }
   }

   private static enum State {
      SPEAKING,
      SILENT;
   }
}
