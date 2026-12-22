package br.com.professorai;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LearnerProfileEngineTest {
    @Test
    public void adaptsSpeechStyleAndVoicePreferenceFromStudentTurns() {
        LearnerProfileEngine.LearnerProfile profile = new LearnerProfileEngine.LearnerProfile();

        profile.recordStudentTurn("Mano, tipo assim, não entendi essa parte da fração", true, "Frações");
        profile.recordStudentTurn("Beleza cara, explica de novo bem simples", true, "Frações");

        assertEquals("equilibrado", profile.speechStyleKey());
        profile.recordDifficulty("Frações");
        assertEquals("reforco_calmo", profile.learningPaceKey());
        assertTrue(profile.prefersVoice());
        assertTrue(profile.struggleTopics.contains("Frações"));
        assertTrue(profile.difficultyCount >= 1);
    }

    @Test
    public void tracksShortDirectMessagesAndAcceleratedPaceAfterCompletedLessons() {
        LearnerProfileEngine.LearnerProfile profile = new LearnerProfileEngine.LearnerProfile();
        profile.recordStudentTurn("Entendi.", false, "Equações");
        profile.recordStudentTurn("Certo.", false, "Equações");
        profile.recordLessonCompleted("Matemática: Equações");
        profile.recordLessonCompleted("Matemática: Funções");
        profile.recordLessonCompleted("Ciências: Genética");
        profile.recordTeacherInsight("Aluno resolve cálculos mentais rápido.");

        assertEquals("curto_e_direto", profile.speechStyleKey());
        assertEquals("acelerado", profile.learningPaceKey());
        assertFalse(profile.prefersVoice());

        JSONObject serverPayload = profile.toServerJson();
        assertEquals("curto_e_direto", serverPayload.optString("speechStyleKey"));
        assertEquals("acelerado", serverPayload.optString("learningPaceKey"));
        assertEquals(3, serverPayload.optInt("completedLessonsCount"));

        LearnerProfileEngine.LearnerProfile restored = LearnerProfileEngine.fromJson(profile.toJson());
        assertNotNull(restored);
        assertEquals(3, restored.completedLessonsCount);
        assertEquals(1, restored.recentTeacherNotes.size());
    }
}
