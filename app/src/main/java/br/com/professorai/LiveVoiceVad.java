package br.com.professorai;

/**
 * Pure-Java Voice Activity Detector (VAD) for silent continuous live voice
 * capture without Android's beeping SpeechRecognizer restart loop.
 */
final class LiveVoiceVad {
    enum State {
        CALIBRATING,
        WAITING_FOR_SPEECH,
        SPEAKING,
        FINISHED
    }

    enum Decision {
        CONTINUE,
        SPEECH_STARTED,
        FINISH_TURN
    }

    static final long CALIBRATION_MS = 350L;
    static final double MIN_SPEECH_RMS = 420.0;
    static final double SPEECH_RATIO = 2.15;
    static final double CONTINUE_RATIO = 0.80;
    static final long ONSET_SPEECH_MS = 160L;
    static final long MIN_VALID_SPEECH_MS = 280L;
    static final long MAX_TURN_MS = 60000L;

    private State state = State.CALIBRATING;
    private long startMs;
    private long silencePatienceMs = 4500L;
    private double noiseFloorRms;
    private int calibrationSamples;
    private long onsetMs;
    private long totalSpeechMs;
    private long silenceMs;
    private long elapsedTurnMs;

    synchronized void reset(long patienceWindowMs, long nowMs) {
        reset(patienceWindowMs, nowMs, 0.0);
    }

    /**
     * @param carriedNoiseFloor noise floor learned in the previous turn (0 = calibrate from scratch).
     *        Keeping it makes capture behave like one continuous stream, so the start of a
     *        continuation is not eaten by a new calibration window.
     */
    synchronized void reset(long patienceWindowMs, long nowMs, double carriedNoiseFloor) {
        state = State.CALIBRATING;
        startMs = nowMs;
        silencePatienceMs = Math.max(500L, Math.min(12000L, patienceWindowMs));
        noiseFloorRms = 0.0;
        calibrationSamples = 0;
        onsetMs = 0L;
        totalSpeechMs = 0L;
        silenceMs = 0L;
        elapsedTurnMs = 0L;
        if (carriedNoiseFloor > 0.0 && carriedNoiseFloor < 1500.0) {
            noiseFloorRms = carriedNoiseFloor;
            state = State.WAITING_FOR_SPEECH;
        }
    }

    synchronized double getNoiseFloor() {
        return noiseFloorRms;
    }

    synchronized Decision onAudioFrame(double rms, long frameDurationMs, long nowMs) {
        if (state == State.FINISHED) {
            return Decision.CONTINUE;
        }
        double safeRms = Math.max(0.0, rms);
        long safeFrameMs = Math.max(10L, frameDurationMs);

        if (state == State.CALIBRATING) {
            calibrationSamples++;
            if (calibrationSamples == 1) {
                noiseFloorRms = safeRms;
            } else {
                noiseFloorRms += (safeRms - noiseFloorRms) / calibrationSamples;
            }
            if ((nowMs - startMs) >= CALIBRATION_MS) {
                state = State.WAITING_FOR_SPEECH;
            }
            return Decision.CONTINUE;
        }

        double threshold = speechThreshold();
        if (state == State.WAITING_FOR_SPEECH) {
            if (safeRms >= threshold) {
                onsetMs += safeFrameMs;
                if (onsetMs >= ONSET_SPEECH_MS) {
                    state = State.SPEAKING;
                    totalSpeechMs = onsetMs;
                    silenceMs = 0L;
                    elapsedTurnMs = onsetMs;
                    return Decision.SPEECH_STARTED;
                }
            } else {
                onsetMs = Math.max(0L, onsetMs - safeFrameMs / 2L);
                noiseFloorRms = noiseFloorRms * 0.95 + safeRms * 0.05;
            }
            return Decision.CONTINUE;
        }

        // State.SPEAKING
        elapsedTurnMs += safeFrameMs;
        if (safeRms >= threshold * CONTINUE_RATIO) {
            totalSpeechMs += safeFrameMs;
            silenceMs = 0L;
        } else {
            silenceMs += safeFrameMs;
        }

        if (silenceMs >= silencePatienceMs || elapsedTurnMs >= MAX_TURN_MS) {
            state = State.FINISHED;
            return Decision.FINISH_TURN;
        }
        return Decision.CONTINUE;
    }

    synchronized double speechThreshold() {
        return Math.max(MIN_SPEECH_RMS, noiseFloorRms * SPEECH_RATIO);
    }

    synchronized State getState() {
        return state;
    }

    synchronized boolean isSpeechStarted() {
        return state == State.SPEAKING || state == State.FINISHED;
    }

    synchronized long getTotalSpeechMs() {
        return totalSpeechMs;
    }

    synchronized long getSilenceMs() {
        return silenceMs;
    }

    static byte[] encodePcm16ToWav(byte[] pcmLittleEndian, int sampleRateHz) {
        int safeRate = Math.max(8000, sampleRateHz);
        int dataLen = pcmLittleEndian == null ? 0 : pcmLittleEndian.length;
        int totalLen = 44 + dataLen;
        byte[] out = new byte[totalLen];
        int byteRate = safeRate * 2; // mono 16-bit

        // RIFF header
        out[0] = 'R';
        out[1] = 'I';
        out[2] = 'F';
        out[3] = 'F';
        writeIntLe(out, 4, 36 + dataLen);
        out[8] = 'W';
        out[9] = 'A';
        out[10] = 'V';
        out[11] = 'E';

        // fmt subchunk
        out[12] = 'f';
        out[13] = 'm';
        out[14] = 't';
        out[15] = ' ';
        writeIntLe(out, 16, 16); // PCM subchunk size
        writeShortLe(out, 20, 1); // PCM format
        writeShortLe(out, 22, 1); // Mono
        writeIntLe(out, 24, safeRate);
        writeIntLe(out, 28, byteRate);
        writeShortLe(out, 32, 2); // Block align
        writeShortLe(out, 34, 16); // Bits per sample

        // data subchunk
        out[36] = 'd';
        out[37] = 'a';
        out[38] = 't';
        out[39] = 'a';
        writeIntLe(out, 40, dataLen);

        if (dataLen > 0) {
            System.arraycopy(pcmLittleEndian, 0, out, 44, dataLen);
        }
        return out;
    }

    private static void writeIntLe(byte[] dst, int offset, int value) {
        dst[offset] = (byte) (value & 0xFF);
        dst[offset + 1] = (byte) ((value >> 8) & 0xFF);
        dst[offset + 2] = (byte) ((value >> 16) & 0xFF);
        dst[offset + 3] = (byte) ((value >> 24) & 0xFF);
    }

    private static void writeShortLe(byte[] dst, int offset, int value) {
        dst[offset] = (byte) (value & 0xFF);
        dst[offset + 1] = (byte) ((value >> 8) & 0xFF);
    }
}
