package br.com.professorai;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Lightweight microphone monitor active only while the teacher is speaking in
 * live voice mode. Uses AEC/NS when supported so the student can interrupt the
 * teacher naturally without speaker echo false positives.
 */
final class BargeInAudioMonitor {
    interface Listener {
        void onBargeInDetected();
    }

    private static final int SAMPLE_RATE_HZ = 16000;
    private static final int FRAME_SAMPLES = 640; // 40 ms at 16 kHz

    private final Object lock = new Object();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private AudioRecord audioRecord;
    private AcousticEchoCanceler echoCanceler;
    private NoiseSuppressor noiseSuppressor;
    private Thread workerThread;

    boolean start(final Listener listener) {
        stop();
        if (listener == null) {
            return false;
        }
        AudioRecord created = createAudioRecord();
        if (created == null) {
            return false;
        }

        AcousticEchoCanceler aec = null;
        NoiseSuppressor ns = null;
        boolean aecActive = false;
        try {
            int sessionId = created.getAudioSessionId();
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId);
                if (aec != null) {
                    aec.setEnabled(true);
                    aecActive = aec.getEnabled();
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId);
                if (ns != null) {
                    ns.setEnabled(true);
                }
            }
        } catch (RuntimeException ignored) {
            aecActive = false;
        }

        final BargeInDetector detector = new BargeInDetector(aecActive);
        detector.reset(SystemClock.elapsedRealtime());

        try {
            created.startRecording();
        } catch (RuntimeException err) {
            releaseFxQuietly(aec, ns);
            releaseRecordQuietly(created);
            return false;
        }

        final AudioRecord activeRecord = created;
        final AcousticEchoCanceler activeAec = aec;
        final NoiseSuppressor activeNs = ns;
        final Thread worker = new Thread(
            () -> runLoop(activeRecord, activeAec, activeNs, detector, listener),
            "ProfessorAI-BargeIn"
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

    void stop() {
        final AudioRecord recordToStop;
        final Thread threadToJoin;
        synchronized (lock) {
            running = false;
            recordToStop = audioRecord;
            threadToJoin = workerThread;
        }
        if (recordToStop != null) {
            try {
                if (recordToStop.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    recordToStop.stop();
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

    private void runLoop(
            AudioRecord activeRecord,
            AcousticEchoCanceler activeAec,
            NoiseSuppressor activeNs,
            BargeInDetector detector,
            Listener listener) {
        short[] frame = new short[FRAME_SAMPLES];
        boolean detected = false;
        while (running) {
            int read;
            try {
                read = activeRecord.read(frame, 0, frame.length);
            } catch (RuntimeException err) {
                break;
            }
            if (read <= 0) {
                continue;
            }
            long nowMs = SystemClock.elapsedRealtime();
            double rms = BargeInDetector.computeRms(frame, read);
            long frameMs = Math.max(10L, (read * 1000L) / SAMPLE_RATE_HZ);
            if (detector.onAudioFrame(rms, frameMs, nowMs)) {
                detected = true;
                running = false;
                break;
            }
        }
        if (detected) {
            try {
                if (activeRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    activeRecord.stop();
                }
            } catch (RuntimeException ignored) {}
            releaseSpecificResources(activeRecord, activeAec, activeNs);
            mainHandler.post(listener::onBargeInDetected);
        }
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
