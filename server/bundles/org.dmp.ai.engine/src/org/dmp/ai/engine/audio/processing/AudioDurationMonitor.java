package org.dmp.ai.engine.audio.processing;

import org.dmp.ai.engine.audio.AIAudioRecorder;
import java.nio.ByteBuffer;
import java.util.concurrent.Flow.Subscriber;
import java.util.concurrent.Flow.Subscription;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioFormat;

public class AudioDurationMonitor implements Subscriber<ByteBuffer> {
   private final Runnable onThresholdReached;
   private final int bytesPerFrame;
   private final AtomicBoolean fired = new AtomicBoolean(false);
   private final long thresholdFrames;
   private Subscription subscription;
   private long processedFrames;

   public AudioDurationMonitor(AudioFormat format, long thresholdMillis, Runnable onThresholdReached) {
      this.onThresholdReached = onThresholdReached;
      this.bytesPerFrame = Math.max(1, format.getFrameSize());
      this.thresholdFrames = Math.round((double)thresholdMillis / 1000.0 * (double)format.getFrameRate());
   }

   @Override
   public void onSubscribe(Subscription subscription) {
      this.subscription = subscription;
      subscription.request(Long.MAX_VALUE);
   }

   public void onNext(ByteBuffer item) {
      try {
         if (item == AIAudioRecorder.RESET_SIGNAL) {
            this.reset();
         } else {
            this.processedFrames = this.processedFrames + (long)this.framesIn(item);
            this.checkThreshold();
         }
      } finally {
         this.subscription.request(Long.MAX_VALUE);
      }
   }

   @Override
   public void onError(Throwable throwable) {
   }

   @Override
   public void onComplete() {
   }

   public void reset() {
      this.processedFrames = 0L;
      this.fired.set(false);
   }

   private int framesIn(ByteBuffer buf) {
      return buf.remaining() / this.bytesPerFrame;
   }

   private void checkThreshold() {
      if (this.processedFrames >= this.thresholdFrames && this.fired.compareAndSet(false, true)) {
         this.onThresholdReached.run();
      }
   }
}
