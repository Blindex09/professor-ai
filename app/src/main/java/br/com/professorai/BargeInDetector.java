package br.com.professorai;

/**
 * Pure-Java adaptive voice barge-in detector used while the teacher is speaking.
 * Calibrates on the initial speaker echo floor and only triggers when sustained
 * student speech clearly rises above that baseline.
 */
final class BargeInDetector {
    static final long CALIBRATION_MS = 500L;
    static final double MIN_ABS_RMS_AEC = 900.0;
    static final double RATIO_AEC = 1.85;
    static final double MIN_ABS_RMS_NO_AEC = 1400.0;
    static final double RATIO_NO_AEC = 2.2;
    static final long SUSTAINED_SPEECH_MS = 400L;
    static final long MAX_DIP_MS = 160L;

    private final double minAbsRms;
    private final double ratio;

    private long startMs;
    private double baselineRms;
    private int calibrationSamples;
    private long speechStreakMs;
    private long dipMs;
    private boolean triggered;

    BargeInDetector(boolean echoCancelerActive) {
        this.minAbsRms = echoCancelerActive ? MIN_ABS_RMS_AEC : MIN_ABS_RMS_NO_AEC;
        this.ratio = echoCancelerActive ? RATIO_AEC : RATIO_NO_AEC;
    }

    static double computeRms(short[] samples, int length) {
        if (samples == null || length <= 0) {
            return 0.0;
        }
        int safeLen = Math.min(length, samples.length);
        double sumSquares = 0.0;
        for (int i = 0; i < safeLen; i++) {
            double s = samples[i];
            sumSquares += s * s;
        }
        return Math.sqrt(sumSquares / safeLen);
    }

    synchronized void reset(long nowMs) {
        startMs = nowMs;
        baselineRms = 0.0;
        calibrationSamples = 0;
        speechStreakMs = 0L;
        dipMs = 0L;
        triggered = false;
    }

    synchronized boolean onAudioFrame(double rms, long frameDurationMs, long nowMs) {
        if (triggered) {
            return false;
        }
        double safeRms = Math.max(0.0, rms);
        long safeDuration = Math.max(1L, frameDurationMs);

        if ((nowMs - startMs) < CALIBRATION_MS) {
            calibrationSamples++;
            if (calibrationSamples == 1) {
                baselineRms = safeRms;
            } else {
                baselineRms += (safeRms - baselineRms) / calibrationSamples;
            }
            return false;
        }

        double threshold = currentThreshold();
        if (safeRms >= threshold) {
            speechStreakMs += safeDuration;
            dipMs = 0L;
            if (speechStreakMs >= SUSTAINED_SPEECH_MS) {
                triggered = true;
                return true;
            }
            return false;
        }

        if (speechStreakMs == 0L) {
            baselineRms = baselineRms * 0.96 + safeRms * 0.04;
        } else {
            dipMs += safeDuration;
            if (dipMs > MAX_DIP_MS) {
                speechStreakMs = 0L;
                dipMs = 0L;
            }
        }
        return false;
    }

    synchronized double currentThreshold() {
        return Math.max(minAbsRms, baselineRms * ratio);
    }

    synchronized boolean isCalibrated(long nowMs) {
        return (nowMs - startMs) >= CALIBRATION_MS;
    }

    synchronized boolean isTriggered() {
        return triggered;
    }
}
