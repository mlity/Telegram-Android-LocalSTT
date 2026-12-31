package org.telegram.messenger;

import android.content.Context;
import android.content.res.AssetManager;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizerResult;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig;
import com.k2fsa.sherpa.onnx.SileroVadModelConfig;
import com.k2fsa.sherpa.onnx.SpeechSegment;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LocalPersianStt {
    public interface Callback {
        void onComplete(boolean ok, String textOrError);
    }

    private static final String ASSET_MODEL_DIR = "stt_models";
    private static final int SAMPLE_RATE = 16000;
    private static final int VAD_WINDOW_SIZE = 512;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LocalPersianSttThread");
        t.setDaemon(true);
        return t;
    });

    private static final Object LOCK = new Object();
    private static OfflineRecognizer recognizer;

    private LocalPersianStt() {
    }

    private static OfflineRecognizer ensureRecognizer(AssetManager assets) {
        if (recognizer != null) {
            return recognizer;
        }
        OfflineTransducerModelConfig transducer = new OfflineTransducerModelConfig();
        transducer.setEncoder(ASSET_MODEL_DIR + "/encoder.int8.onnx");
        transducer.setDecoder(ASSET_MODEL_DIR + "/decoder.int8.onnx");
        transducer.setJoiner(ASSET_MODEL_DIR + "/joiner.int8.onnx");

        OfflineModelConfig modelConfig = new OfflineModelConfig();
        modelConfig.setTransducer(transducer);
        modelConfig.setTokens(ASSET_MODEL_DIR + "/tokens.txt");
        modelConfig.setNumThreads(3);
        modelConfig.setProvider("cpu");
        modelConfig.setDebug(false);

        FeatureConfig featConfig = new FeatureConfig();
        featConfig.setSampleRate(SAMPLE_RATE);
        featConfig.setFeatureDim(80);

        OfflineRecognizerConfig config = new OfflineRecognizerConfig();
        config.setFeatConfig(featConfig);
        config.setModelConfig(modelConfig);
        config.setDecodingMethod("modified_beam_search");
        config.setMaxActivePaths(4);

        recognizer = new OfflineRecognizer(assets, config);
        return recognizer;
    }

    private static Vad createVad(AssetManager assets) {
        SileroVadModelConfig silero = new SileroVadModelConfig();
        silero.setModel(ASSET_MODEL_DIR + "/silero_vad.onnx");
        silero.setThreshold(0.5f);
        silero.setMinSilenceDuration(0.5f);
        silero.setMinSpeechDuration(0.25f);
        silero.setWindowSize(VAD_WINDOW_SIZE);
        silero.setMaxSpeechDuration(20.0f);

        VadModelConfig vadConfig = new VadModelConfig();
        vadConfig.setSileroVadModelConfig(silero);
        vadConfig.setSampleRate(SAMPLE_RATE);
        vadConfig.setNumThreads(1);
        vadConfig.setProvider("cpu");
        vadConfig.setDebug(false);

        return new Vad(assets, vadConfig);
    }

    private static String decodeChunk(OfflineRecognizer rec, float[] samples) {
        OfflineStream stream = rec.createStream();
        try {
            stream.acceptWaveform(samples, SAMPLE_RATE);
            rec.decode(stream);
            OfflineRecognizerResult res = rec.getResult(stream);
            String raw = res != null && res.getText() != null ? res.getText().trim() : "";
            if (raw.isEmpty()) {
                return "";
            }
            return PersianItn.itn(raw, true);
        } finally {
            stream.release();
        }
    }

    public static void transcribeFile(final String filePath, final Callback callback) {
        EXECUTOR.execute(() -> {
            try {
                Context ctx = ApplicationLoader.applicationContext;
                if (ctx == null) {
                    AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, "Application context unavailable"));
                    return;
                }
                AssetManager assets = ctx.getAssets();
                float[] samples = OggOpusDecoder.decodeTo16kMono(filePath);
                if (samples.length == 0) {
                    AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, "Empty audio"));
                    return;
                }

                String finalText;
                synchronized (LOCK) {
                    OfflineRecognizer rec = ensureRecognizer(assets);
                    Vad vad = createVad(assets);
                    try {
                        for (int offset = 0; offset < samples.length; offset += VAD_WINDOW_SIZE) {
                            int end = Math.min(samples.length, offset + VAD_WINDOW_SIZE);
                            float[] chunk;
                            if (end - offset < VAD_WINDOW_SIZE) {
                                chunk = new float[VAD_WINDOW_SIZE];
                                System.arraycopy(samples, offset, chunk, 0, end - offset);
                            } else {
                                chunk = Arrays.copyOfRange(samples, offset, end);
                            }
                            vad.acceptWaveform(chunk);
                        }
                        vad.flush();

                        StringBuilder sb = new StringBuilder();
                        while (!vad.empty()) {
                            SpeechSegment seg = vad.front();
                            if (seg != null && seg.getSamples() != null && seg.getSamples().length > 0) {
                                String part = decodeChunk(rec, seg.getSamples());
                                if (!part.isEmpty()) {
                                    if (sb.length() > 0) {
                                        sb.append(' ');
                                    }
                                    sb.append(part);
                                }
                            }
                            vad.pop();
                        }
                        finalText = sb.toString().trim();
                    } finally {
                        vad.release();
                    }
                }

                if (finalText.isEmpty()) {
                    AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, "No speech recognized"));
                } else {
                    AndroidUtilities.runOnUIThread(() -> callback.onComplete(true, finalText));
                }
            } catch (Throwable t) {
                FileLog.e(t);
                String msg = t.getMessage() != null ? t.getMessage() : "Local STT failed";
                AndroidUtilities.runOnUIThread(() -> callback.onComplete(false, msg));
            }
        });
    }
}
