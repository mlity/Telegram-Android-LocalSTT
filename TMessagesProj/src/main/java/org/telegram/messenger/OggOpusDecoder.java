package org.telegram.messenger;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

public final class OggOpusDecoder {
    private static final int TARGET_SAMPLE_RATE = 16000;
    private static final long TIMEOUT_US = 10000L;

    private OggOpusDecoder() {
    }

    public static float[] decodeTo16kMono(String filePath) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(filePath);
            int trackIndex = -1;
            MediaFormat inputFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    inputFormat = fmt;
                    break;
                }
            }
            if (trackIndex < 0 || inputFormat == null) {
                throw new IOException("No audio track found in: " + filePath);
            }
            extractor.selectTrack(trackIndex);
            String mime = inputFormat.getString(MediaFormat.KEY_MIME);
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(inputFormat, null, null, 0);
            codec.start();

            int sampleRate = inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                ? inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                : 48000;
            int channels = inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                ? inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                : 1;
            int pcmEncoding = AudioFormat.ENCODING_PCM_16BIT;

            ByteArrayOutputStream pcmFloatStream = new ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;

            while (!outputDone) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(TIMEOUT_US);
                    if (inIndex >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIndex);
                        int sampleSize = extractor.readSampleData(inBuf, 0);
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            long pts = extractor.getSampleTime();
                            codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0);
                            extractor.advance();
                        }
                    }
                }

                int outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFmt = codec.getOutputFormat();
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                } else if (outIndex >= 0) {
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                    ByteBuffer outBuf = codec.getOutputBuffer(outIndex);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        appendMonoFloatBytes(outBuf, channels, pcmEncoding, pcmFloatStream);
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                }
            }

            byte[] rawFloats = pcmFloatStream.toByteArray();
            int count = rawFloats.length / 4;
            float[] mono = new float[count];
            ByteBuffer.wrap(rawFloats).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(mono);
            return resampleLinear(mono, sampleRate, TARGET_SAMPLE_RATE);
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Throwable ignored) {
                }
                try {
                    codec.release();
                } catch (Throwable ignored) {
                }
            }
            try {
                extractor.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void appendMonoFloatBytes(
            ByteBuffer buf,
            int channels,
            int pcmEncoding,
            ByteArrayOutputStream out) {
        int ch = Math.max(1, channels);
        ByteBuffer tmp = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            FloatBuffer fb = buf.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            int frames = fb.remaining() / ch;
            for (int i = 0; i < frames; i++) {
                float sum = 0f;
                for (int c = 0; c < ch; c++) {
                    sum += fb.get();
                }
                tmp.clear();
                tmp.putFloat(sum / ch);
                out.write(tmp.array(), 0, 4);
            }
        } else {
            ShortBuffer sb = buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            int frames = sb.remaining() / ch;
            for (int i = 0; i < frames; i++) {
                float sum = 0f;
                for (int c = 0; c < ch; c++) {
                    sum += sb.get() / 32768.0f;
                }
                tmp.clear();
                tmp.putFloat(sum / ch);
                out.write(tmp.array(), 0, 4);
            }
        }
    }

    private static float[] resampleLinear(float[] in, int srcRate, int dstRate) {
        if (in.length == 0 || srcRate <= 0 || srcRate == dstRate) {
            return in;
        }
        double ratio = (double) srcRate / (double) dstRate;
        int outLen = Math.max(1, (int) Math.floor(in.length / ratio));
        float[] out = new float[outLen];
        for (int i = 0; i < outLen; i++) {
            double srcPos = i * ratio;
            int idx = (int) srcPos;
            double frac = srcPos - idx;
            float a = in[Math.min(idx, in.length - 1)];
            float b = in[Math.min(idx + 1, in.length - 1)];
            out[i] = (float) (a + (b - a) * frac);
        }
        return out;
    }
}
