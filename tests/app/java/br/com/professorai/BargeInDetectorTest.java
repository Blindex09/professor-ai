package br.com.professorai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BargeInDetectorTest {
    @Test
    public void calibrationIgnoresInitialSpeakerEchoAndSteadyFloorNeverTriggers() {
        BargeInDetector detector = new BargeInDetector(true);
        detector.reset(1000L);

        // First 500 ms calibrates on teacher audio echo (~800 RMS)
        for (long t = 1000L; t < 1500L; t += 40L) {
            assertFalse(detector.onAudioFrame(800.0, 40L, t));
        }
        assertTrue(detector.isCalibrated(1500L));
        // Ratio 1.85 * 800 = 1480 (> 900 floor)
        assertTrue(detector.currentThreshold() >= 1400.0);

        // Steady teacher echo below adaptive threshold never interrupts
        for (long t = 1500L; t <= 4000L; t += 40L) {
            assertFalse(detector.onAudioFrame(900.0, 40L, t));
        }
        assertFalse(detector.isTriggered());
    }

    @Test
    public void briefTransientNoiseDoesNotTriggerBargeIn() {
        BargeInDetector detector = new BargeInDetector(true);
        detector.reset(1000L);
        for (long t = 1000L; t < 1500L; t += 40L) {
            assertFalse(detector.onAudioFrame(300.0, 40L, t));
        }

        // Only 120 ms loud click/cough (< 400 ms sustained speech gate)
        assertFalse(detector.onAudioFrame(2200.0, 40L, 1520L));
        assertFalse(detector.onAudioFrame(2200.0, 40L, 1560L));
        assertFalse(detector.onAudioFrame(2200.0, 40L, 1600L));
        // Drops back below threshold
        assertFalse(detector.onAudioFrame(300.0, 40L, 1640L));
        assertFalse(detector.onAudioFrame(300.0, 40L, 1680L));
        assertFalse(detector.isTriggered());
    }

    @Test
    public void sustainedStudentVoiceTriggersWithAndWithoutAecAndRequiresResetToRetrigger() {
        BargeInDetector withAec = new BargeInDetector(true);
        withAec.reset(1000L);
        for (long t = 1000L; t < 1500L; t += 40L) {
            assertFalse(withAec.onAudioFrame(350.0, 40L, t));
        }

        boolean interrupted = false;
        for (int i = 0; i < 14; i++) {
            boolean hit = withAec.onAudioFrame(1800.0, 40L, 1520L + i * 40L);
            if (hit) {
                interrupted = true;
                break;
            }
        }
        assertTrue(interrupted);
        assertTrue(withAec.isTriggered());
        // Already triggered -> does not fire twice until reset()
        assertFalse(withAec.onAudioFrame(2500.0, 40L, 2000L));
        withAec.reset(3000L);
        assertFalse(withAec.isTriggered());

        BargeInDetector noAec = new BargeInDetector(false);
        noAec.reset(1000L);
        for (long t = 1000L; t < 1500L; t += 40L) {
            assertFalse(noAec.onAudioFrame(500.0, 40L, t));
        }
        // Moderate echo at 1000 RMS must NOT trigger without AEC (floor is 1400)
        for (long t = 1520L; t <= 1900L; t += 40L) {
            assertFalse(noAec.onAudioFrame(1000.0, 40L, t));
        }
        // Strong sustained student voice >= 400 ms DOES trigger without AEC
        boolean noAecHit = false;
        for (int i = 0; i < 14; i++) {
            if (noAec.onAudioFrame(2400.0, 40L, 1960L + i * 40L)) {
                noAecHit = true;
                break;
            }
        }
        assertTrue(noAecHit);
    }

    @Test
    public void computeRmsCalculatesAccurateAmplitude() {
        short[] samples = new short[] { 1000, -1000, 1000, -1000 };
        assertEquals(1000.0, BargeInDetector.computeRms(samples, samples.length), 0.01);
        assertEquals(0.0, BargeInDetector.computeRms(new short[0], 0), 0.01);
    }
}
