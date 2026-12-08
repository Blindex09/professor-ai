package br.com.professorai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GenerousVoiceSessionTest {
    @Test
    public void slowSpeakerWithMultiplePausesAccumulatesSegmentsWithoutCuttingOff() {
        GenerousVoiceSession session = new GenerousVoiceSession();
        session.start("", 4500L, 1000L);
        assertTrue(session.isActive());

        // Student pauses to think before speaking (less than initial 9s window)
        assertFalse(session.isReadyToFinishBySilence(5000L));

        // Starts speaking slowly and updates partial results
        session.markSpeechStarted(5200L);
        String live1 = session.updatePartial("eu estou estudando", 5800L);
        assertEquals("eu estou estudando", live1);

        // Android recognizer ends segment early; pause is only 2.0s (< 4.5s patience), so keep listening!
        String afterSeg1 = session.commitSegment("eu estou estudando equacoes", 6000L);
        assertEquals("eu estou estudando equacoes", afterSeg1);
        assertFalse(session.isReadyToFinishBySilence(8000L));
        assertTrue(session.shouldRestartSegmentOnEnd(8000L));

        // Student resumes speaking slowly after a 3s pause
        String live2 = session.updatePartial("do segundo grau", 9000L);
        assertEquals("eu estou estudando equacoes do segundo grau", live2);
        String afterSeg2 = session.commitSegment("do segundo grau na escola", 9500L);
        assertEquals("eu estou estudando equacoes do segundo grau na escola", afterSeg2);

        // Still within 4.5s window at 13.0s
        assertFalse(session.isReadyToFinishBySilence(13000L));
        // After 4.5s of genuine silence (9500 + 4500 = 14000), ready to send!
        assertTrue(session.isReadyToFinishBySilence(14000L));

        String completed = session.finishNow();
        assertEquals("eu estou estudando equacoes do segundo grau na escola", completed);
        assertFalse(session.isActive());
    }

    @Test
    public void manualFinishIncludesLivePartialAndPreservesExistingPrefix() {
        GenerousVoiceSession session = new GenerousVoiceSession();
        session.start("Oi professor,", 7000L, 1000L);
        session.updatePartial("preciso de ajuda em ciencias", 2500L);

        String result = session.finishNow();
        assertEquals("Oi professor, preciso de ajuda em ciencias", result);
        assertFalse(session.isActive());
    }

    @Test
    public void liveModeKeepsListeningThroughExtendedSilenceBeforeFirstWord() {
        GenerousVoiceSession live = new GenerousVoiceSession();
        live.start("", 4500L, 1000L, true);
        assertTrue(live.isLiveMode());

        // Even after 25s with no speech yet, live mode waits patiently without shutting down
        assertFalse(live.isReadyToFinishBySilence(26000L));
        assertTrue(live.shouldRestartSegmentOnEnd(26000L));
        assertFalse(live.shouldAutoSubmitOnSilence(26000L));

        // Once the student speaks, silence grace (4.5s) triggers auto-send
        live.markSpeechStarted(27000L);
        live.commitSegment("fale sobre historia do brasil", 28000L);
        assertFalse(live.shouldAutoSubmitOnSilence(31000L));
        assertTrue(live.shouldAutoSubmitOnSilence(32500L));
        assertEquals("fale sobre historia do brasil", live.finishNow());
    }

    @Test
    public void continuationCuesAndSlowCadenceProtectVerySlowSpeakers() {
        GenerousVoiceSession session = new GenerousVoiceSession();
        session.start("", 4500L, 1000L, true);

        session.markSpeechStarted(2000L);
        session.commitSegment("professora então", 3000L);

        // Two-word dangling cue adds continuation (+2500) + micro-start (+2000) -> 9000 ms
        assertEquals(9000L, session.effectivePatienceMs());
        assertFalse(session.isReadyToFinishBySilence(8000L));

        // Low ambient room RMS (~4.5 dB) does NOT freeze silence countdown once user stopped speaking
        GenerousVoiceSession roomCheck = new GenerousVoiceSession();
        roomCheck.start("", 4500L, 1000L, true);
        roomCheck.markSpeechStarted(2000L);
        roomCheck.commitSegment("oi professora tudo bem", 2500L);
        assertEquals(4500L, roomCheck.effectivePatienceMs());
        roomCheck.markVoiceEnergy(4.5f, 6000L);
        assertTrue(roomCheck.isReadyToFinishBySilence(7000L));

        // Active loud vocal energy (>= 7.2 dB) keeps extending the turn while thinking aloud slowly
        session.markVoiceEnergy(8.5f, 9500L);
        assertFalse(session.isReadyToFinishBySilence(14000L));

        // Next segment arrives 4.0s after seg1 (>= 3200 ms) -> slow cadence detected (+2500)
        session.commitSegment("eu queria entender porque", 13500L);
        assertTrue(session.isSlowCadenceDetected());
        // Trailing "porque" (+2500) + slow cadence (+2500) = 9500 ms
        assertEquals(9500L, session.effectivePatienceMs());
        assertFalse(session.isReadyToFinishBySilence(20000L));
        assertTrue(session.isReadyToFinishBySilence(23000L));
        assertEquals("professora então eu queria entender porque", session.finishNow());
    }

    @Test
    public void standaloneShortReplyDoesNotGetExtraMicroStartDelay() {
        GenerousVoiceSession session = new GenerousVoiceSession();
        session.start("", 4500L, 1000L, true);
        session.markSpeechStarted(1500L);
        session.commitSegment("sim", 2000L);

        assertEquals(4500L, session.effectivePatienceMs());
        assertTrue(session.isReadyToFinishBySilence(6500L));
    }

    @Test
    public void endsWithContinuationCueRecognizesDanglingPortuguesePhrases() {
        assertTrue(GenerousVoiceSession.endsWithContinuationCue("eu acho que..."));
        assertTrue(GenerousVoiceSession.endsWithContinuationCue("deixa eu pensar"));
        assertFalse(GenerousVoiceSession.endsWithContinuationCue("oi professora"));
        assertFalse(GenerousVoiceSession.endsWithContinuationCue("tudo bem professor"));
        assertFalse(GenerousVoiceSession.endsWithContinuationCue("é assim"));
        assertFalse(GenerousVoiceSession.endsWithContinuationCue("terminei a conta de dividir"));

        // Natural greetings and statements ending with professor/professora/assim remain CLEAR
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("Oi professora", 0.9f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("Tudo bem professor", 0.9f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("Entendi assim!", 0.9f, false)
        );
    }

    @Test
    public void unintelligibleSoundsLowConfidenceAndHalfSpokenTriggerClarificationQuestions() {
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND,
            GenerousVoiceSession.classifyUtterance("hum ah é", 0.9f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND,
            GenerousVoiceSession.classifyUtterance("...", -1f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND,
            GenerousVoiceSession.classifyUtterance("aaaa", -1f, true)
        );

        assertEquals(
            GenerousVoiceSession.UtteranceClarity.LOW_CONFIDENCE,
            GenerousVoiceSession.classifyUtterance("fração mista", 0.25f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("fração mista", 0.85f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("sim", 0.30f, false)
        );

        assertEquals(
            GenerousVoiceSession.UtteranceClarity.HALF_SPOKEN,
            GenerousVoiceSession.classifyUtterance("professora eu queria saber porque", 0.92f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("professora eu queria saber porque", 0.92f, true)
        );

        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("b", -1f, false)
        );
        assertEquals(
            GenerousVoiceSession.UtteranceClarity.CLEAR,
            GenerousVoiceSession.classifyUtterance("42", -1f, false)
        );

        GenerousVoiceSession noiseSession = new GenerousVoiceSession();
        noiseSession.start("", 4500L, 1000L, true);
        noiseSession.markVoiceEnergy(8.5f, 1500L);
        assertTrue(noiseSession.hadUnintelligibleAudioOnly());
        noiseSession.recordConfidence(0.8f);
        noiseSession.recordConfidence(0.31f);
        assertEquals(0.31f, noiseSession.getLowestConfidence(), 0.001f);

        assertTrue(GenerousVoiceSession.isAffirmativeConfirmation("sim"));
        assertTrue(GenerousVoiceSession.isAffirmativeConfirmation("Era isso mesmo."));
        assertFalse(GenerousVoiceSession.isAffirmativeConfirmation("não era isso"));

        String qNoise = GenerousVoiceSession.buildClarificationQuestion(
            GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND, "hum");
        String qConf = GenerousVoiceSession.buildClarificationQuestion(
            GenerousVoiceSession.UtteranceClarity.LOW_CONFIDENCE, "fração mista");
        String qHalf = GenerousVoiceSession.buildClarificationQuestion(
            GenerousVoiceSession.UtteranceClarity.HALF_SPOKEN, "eu queria saber porque");
        assertTrue(qNoise.contains("não consegui entender"));
        assertTrue(qConf.contains("fração mista") && qConf.contains("Era isso mesmo"));
        assertTrue(qHalf.contains("eu queria saber porque") && qHalf.contains("Pode continuar"));
        assertTrue(GenerousVoiceSession.endsUnfinished("Eu queria saber sobre fração, e"));
        assertTrue(GenerousVoiceSession.endsUnfinished("Então..."));
        assertTrue(GenerousVoiceSession.endsUnfinished("Quero entender porque"));
        assertFalse(GenerousVoiceSession.endsUnfinished("O que é uma fração?"));
        assertFalse(GenerousVoiceSession.endsUnfinished("Explica a fotossíntese"));
        assertFalse(GenerousVoiceSession.endsUnfinished(""));
        assertTrue(GenerousVoiceSession.shouldHoldTranscript("a fração", 1));
        assertTrue(GenerousVoiceSession.shouldHoldTranscript("Eu queria entender a soma de frações", 2));
        assertFalse(GenerousVoiceSession.shouldHoldTranscript("Eu queria entender a soma de frações", 1));
        assertFalse(GenerousVoiceSession.shouldHoldTranscript("Sim.", 3));
        assertTrue(GenerousVoiceSession.shouldHoldTranscript("Professor?", 1));
        assertTrue(GenerousVoiceSession.shouldHoldTranscript("Professor, é.", 1));
        assertFalse(GenerousVoiceSession.shouldHoldTranscript("O que é MRU?", 3));
        assertFalse(GenerousVoiceSession.shouldHoldTranscript("", 3));
        assertTrue(UiAccessibilityHelper.voiceEndpointMsAt(1) < UiAccessibilityHelper.voiceHoldMsAt(1));
    }
}
