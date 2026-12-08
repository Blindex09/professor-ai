package br.com.professorai;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;

/**
 * Silent continuous PCM microphone recorder with VAD and 400 ms pre-roll buffer.
 * Replaces Android SpeechRecognizer beeps during live voice conversations.
 */
final class LiveVoiceTurnRecorder {
    interface Listener {
        void onSpeechStarted();
        void onTurnCaptured(byte[] wavBytes, long speechDurationMs, boolean manualFinish);
        void onRecorderUnavailable();
    }

    static final int SAMPLE_RATE_HZ = 16000;
    private static final int FRAME_SAMPLES = 640; // 40 ms at 16 kHz
    private static final int PRE_ROLL_FRAMES = 10; // ~400 ms ring buffer

    private final Object lock = new Object();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private volatile boolean cancelled;
    private volatile boolean finishRequested;
    private volatile boolean speechStarted;
    private volatile double carriedNoiseFloor;

    private AudioRecord audioRecord;
    private AcousticEchoCanceler echoCanceler;
    private NoiseSuppressor noiseSuppressor;
    private Thread workerThread;

    boolean start(long silencePatienceMs, final Listener listener) {
        cancel();
        if (listener == null) {
            return false;
        }
        AudioRecord created = createAudioRecord();
        if (created == null) {
            return false;
        }

        AcousticEchoCanceler aec = null;
        NoiseSuppressor ns = null;
        try {
            int sessionId = created.getAudioSessionId();
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId);
                if (aec != null) {
                    aec.setEnabled(true);
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId);
                if (ns != null) {
                    ns.setEnabled(true);
                }
            }
        } catch (RuntimeException ignored) {}

        try {
            created.startRecording();
        } catch (RuntimeException err) {
            releaseFxQuietly(aec, ns);
            releaseRecordQuietly(created);
            return false;
        }

        final LiveVoiceVad vad = new LiveVoiceVad();
        vad.reset(silencePatienceMs, SystemClock.elapsedRealtime(), carriedNoiseFloor);

        final AudioRecord activeRecord = created;
        final AcousticEchoCanceler activeAec = aec;
        final NoiseSuppressor activeNs = ns;
        cancelled = false;
        finishRequested = false;
        speechStarted = false;

        final Thread worker = new Thread(
            () -> runLoop(activeRecord, activeAec, activeNs, vad, listener),
            "ProfessorAI-LiveTurn"
        );
        worker.setDaemon(true);

        synchronized (lock) {
            audioRecord = activeRecord;
            echoCanceler = activeAec;
            noiseSuppressor = activeNs;
            workerThread = worker;
            running = true;
        }
        worker.start();
        return true;
    }

    void finishNow() {
        final AudioRecord recToStop;
        synchronized (lock) {
            if (!running) return;
            finishRequested = true;
            running = false;
            recToStop = audioRecord;
        }
        if (recToStop != null) {
            try {
                if (recToStop.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    recToStop.stop();
                }
            } catch (RuntimeException ignored) {}
        }
    }

    void cancel() {
        final AudioRecord recToStop;
        final Thread threadToJoin;
        synchronized (lock) {
            cancelled = true;
            finishRequested = false;
            running = false;
            speechStarted = false;
            recToStop = audioRecord;
            threadToJoin = workerThread;
        }
        if (recToStop != null) {
            try {
                if (recToStop.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    recToStop.stop();
                }
            } catch (RuntimeException ignored) {}
        }
        if (threadToJoin != null && threadToJoin != Thread.currentThread()) {
            try {
                threadToJoin.join(250L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        releaseStoredResources();
    }

    boolean isRunning() {
        return running;
    }

    boolean hasCapturedSpeech() {
        return speechStarted;
    }

    private void runLoop(
            AudioRecord activeRecord,
            AcousticEchoCanceler activeAec,
            NoiseSuppressor activeNs,
            LiveVoiceVad vad,
            Listener listener) {
        short[] frame = new short[FRAME_SAMPLES];
        ArrayDeque<byte[]> preRoll = new ArrayDeque<>(PRE_ROLL_FRAMES + 1);
        ByteArrayOutputStream capturedPcm = new ByteArrayOutputStream(32768);
        boolean startedNotified = false;
        boolean failed = false;

        while (running) {
            int read;
            try {
                read = activeRecord.read(frame, 0, frame.length);
            } catch (RuntimeException err) {
                failed = !finishRequested && !cancelled;
                break;
            }
            if (read <= 0) {
                if (!running || finishRequested || cancelled) break;
                continue;
            }
            byte[] pcmBytes = shortsToLittleEndianBytes(frame, read);
            long nowMs = SystemClock.elapsedRealtime();
            double rms = BargeInDetector.computeRms(frame, read);
            long frameMs = Math.max(10L, (read * 1000L) / SAMPLE_RATE_HZ);

            LiveVoiceVad.Decision decision = vad.onAudioFrame(rms, frameMs, nowMs);
            if (!startedNotified && vad.isSpeechStarted()) {
                startedNotified = true;
                speechStarted = true;
                for (byte[] prior : preRoll) {
                    capturedPcm.write(prior, 0, prior.length);
                }
                preRoll.clear();
                capturedPcm.write(pcmBytes, 0, pcmBytes.length);
                mainHandler.post(() -> {
                    if (!cancelled) listener.onSpeechStarted();
                });
            } else if (startedNotified) {
                capturedPcm.write(pcmBytes, 0, pcmBytes.length);
            } else {
                if (preRoll.size() >= PRE_ROLL_FRAMES) {
                    preRoll.removeFirst();
                }
                preRoll.addLast(pcmBytes);
            }

            if (decision == LiveVoiceVad.Decision.FINISH_TURN) {
                running = false;
                break;
            }
        }

        try {
            if (activeRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                activeRecord.stop();
            }
        } catch (RuntimeException ignored) {}
        releaseSpecificResources(activeRecord, activeAec, activeNs);

        double learnedFloor = vad.getNoiseFloor();
        if (learnedFloor > 0.0) {
            carriedNoiseFloor = learnedFloor;
        }
        if (cancelled) {
            return;
        }
        if (failed && capturedPcm.size() == 0) {
            mainHandler.post(listener::onRecorderUnavailable);
            return;
        }

        final boolean wasManual = finishRequested;
        final long speechMs = vad.getTotalSpeechMs();
        final byte[] rawPcm = capturedPcm.toByteArray();
        final byte[] wavBytes = rawPcm.length > 0 && (wasManual || speechMs >= LiveVoiceVad.MIN_VALID_SPEECH_MS)
            ? LiveVoiceVad.encodePcm16ToWav(rawPcm, SAMPLE_RATE_HZ)
            : new byte[0];

        mainHandler.post(() -> {
            if (!cancelled) {
                listener.onTurnCaptured(wavBytes, speechMs, wasManual);
            }
        });
    }

    private void releaseStoredResources() {
        final AudioRecord rec;
        final AcousticEchoCanceler aec;
        final NoiseSuppressor ns;
        synchronized (lock) {
            running = false;
            workerThread = null;
            rec = audioRecord;
            aec = echoCanceler;
            ns = noiseSuppressor;
            audioRecord = null;
            echoCanceler = null;
            noiseSuppressor = null;
        }
        releaseFxQuietly(aec, ns);
        releaseRecordQuietly(rec);
    }

    private void releaseSpecificResources(
            AudioRecord expectedRecord,
            AcousticEchoCanceler expectedAec,
            NoiseSuppressor expectedNs) {
        boolean ownsStored;
        synchronized (lock) {
            ownsStored = audioRecord == expectedRecord;
            if (ownsStored) {
                running = false;
                workerThread = null;
                audioRecord = null;
                echoCanceler = null;
                noiseSuppressor = null;
            }
        }
        if (ownsStored) {
            releaseFxQuietly(expectedAec, expectedNs);
            releaseRecordQuietly(expectedRecord);
        }
    }

    private static byte[] shortsToLittleEndianBytes(short[] samples, int count) {
        int len = Math.min(count, samples.length);
        byte[] bytes = new byte[len * 2];
        for (int i = 0; i < len; i++) {
            short s = samples[i];
            bytes[i * 2] = (byte) (s & 0xFF);
            bytes[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
        return bytes;
    }

    private static AudioRecord createAudioRecord() {
        int minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        );
        if (minBuf <= 0) {
            minBuf = FRAME_SAMPLES * 4;
        }
        int bufferBytes = Math.max(minBuf, FRAME_SAMPLES * 4);
        int[] sources = {
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        };
        for (int source : sources) {
            AudioRecord candidate = null;
            try {
                candidate = new AudioRecord(
                    source,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                );
                if (candidate.getState() == AudioRecord.STATE_INITIALIZED) {
                    return candidate;
                }
            } catch (SecurityException | IllegalArgumentException err) {
                if (candidate != null) {
                    releaseRecordQuietly(candidate);
                }
                return null;
            } catch (RuntimeException ignored) {}
            releaseRecordQuietly(candidate);
        }
        return null;
    }

    private static void releaseFxQuietly(AcousticEchoCanceler aec, NoiseSuppressor ns) {
        if (aec != null) {
            try {
                aec.release();
            } catch (RuntimeException ignored) {}
        }
        if (ns != null) {
            try {
                ns.release();
            } catch (RuntimeException ignored) {}
        }
    }

    private static void releaseRecordQuietly(AudioRecord record) {
        if (record != null) {
            try {
                record.release();
            } catch (RuntimeException ignored) {}
        }
    }
}
