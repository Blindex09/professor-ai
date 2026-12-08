package br.com.professorai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LiveVoiceVadTest {
    @Test
    public void ignoresAmbientNoiseAndClicksThenDetectsSpeechAndWaitsFullPatience() {
        LiveVoiceVad vad = new LiveVoiceVad();
        vad.reset(4500L, 1000L);

        // >= 350 ms initial calibration on room noise (~120 RMS)
        for (long t = 1000L; t <= 1360L; t += 40L) {
            assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(120.0, 40L, t));
        }
        assertEquals(LiveVoiceVad.State.WAITING_FOR_SPEECH, vad.getState());
        assertFalse(vad.isSpeechStarted());

        // Normal room noise & 1 single 40 ms click must NOT start a speech turn
        assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(150.0, 40L, 1400L));
        assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(900.0, 40L, 1440L));
        assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(140.0, 40L, 1480L));
        assertFalse(vad.isSpeechStarted());

        // Sustained student speech >= 160 ms starts the turn
        LiveVoiceVad.Decision d = LiveVoiceVad.Decision.CONTINUE;
        for (int i = 0; i < 4; i++) {
            d = vad.onAudioFrame(850.0, 40L, 1520L + i * 40L);
            if (d == LiveVoiceVad.Decision.SPEECH_STARTED) break;
        }
        assertEquals(LiveVoiceVad.Decision.SPEECH_STARTED, d);
        assertTrue(vad.isSpeechStarted());

        // Student speaks more, pauses 2.0s (< 4.5s), then keeps speaking — never cut off!
        for (int i = 0; i < 10; i++) {
            assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(780.0, 40L, 1700L + i * 40L));
        }
        for (int i = 0; i < 50; i++) { // 50 * 40 ms = 2000 ms silence (< 4500 ms)
            assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(110.0, 40L, 2100L + i * 40L));
        }
        // Student resumes speaking -> silence counter resets!
        assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(820.0, 40L, 4120L));
        assertEquals(0L, vad.getSilenceMs());

        // Genuine 4.5s silence finally emits FINISH_TURN
        LiveVoiceVad.Decision endDecision = LiveVoiceVad.Decision.CONTINUE;
        for (int i = 0; i < 120; i++) {
            endDecision = vad.onAudioFrame(100.0, 40L, 4160L + i * 40L);
            if (endDecision == LiveVoiceVad.Decision.FINISH_TURN) break;
        }
        assertEquals(LiveVoiceVad.Decision.FINISH_TURN, endDecision);
        assertEquals(LiveVoiceVad.State.FINISHED, vad.getState());
    }

    @Test
    public void supportsSlow10SecondPresetAndValidWavHeaderEncoding() {
        LiveVoiceVad vad = new LiveVoiceVad();
        vad.reset(10000L, 1000L);
        for (long t = 1000L; t <= 1360L; t += 40L) {
            vad.onAudioFrame(90.0, 40L, t);
        }
        for (int i = 0; i < 4; i++) {
            vad.onAudioFrame(950.0, 40L, 1400L + i * 40L);
        }
        assertTrue(vad.isSpeechStarted());

        // Even 8.0 seconds of quiet thinking does NOT finish under the 10.0s preset
        for (int i = 0; i < 200; i++) {
            assertEquals(LiveVoiceVad.Decision.CONTINUE, vad.onAudioFrame(95.0, 40L, 1600L + i * 40L));
        }

        byte[] pcm = new byte[] { 1, 2, 3, 4, 5, 6 };
        byte[] wav = LiveVoiceVad.encodePcm16ToWav(pcm, 16000);
        assertEquals(50, wav.length);
        assertEquals('R', wav[0]);
        assertEquals('I', wav[1]);
        assertEquals('F', wav[2]);
        assertEquals('F', wav[3]);
        assertEquals('W', wav[8]);
        assertEquals('A', wav[9]);
        assertEquals('V', wav[10]);
        assertEquals('E', wav[11]);
    }

    @Test
    public void carriedNoiseFloorSkipsCalibrationSoContinuationStartIsNotLost() {
        LiveVoiceVad vad = new LiveVoiceVad();
        vad.reset(1000L, 1000L, 200.0);
        assertEquals(LiveVoiceVad.State.WAITING_FOR_SPEECH, vad.getState());
        LiveVoiceVad.Decision last = LiveVoiceVad.Decision.CONTINUE;
        for (long t = 1000L; t < 1400L && last != LiveVoiceVad.Decision.SPEECH_STARTED; t += 40L) {
            last = vad.onAudioFrame(3000.0, 40L, t);
        }
        assertEquals(LiveVoiceVad.Decision.SPEECH_STARTED, last);
    }
}
