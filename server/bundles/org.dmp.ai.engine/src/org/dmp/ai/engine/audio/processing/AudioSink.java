package org.dmp.ai.engine.audio.processing;

import org.dmp.ai.engine.audio.AIAudioStream;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow.Subscriber;
import javax.sound.sampled.AudioFormat;

public interface AudioSink extends Subscriber<ByteBuffer> {
   CompletableFuture<AIAudioStream> beginNewCapture();

   AudioFormat getFormat();
}
