package br.com.professorai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LessonSessionEngineTest {
    @Test
    public void preventsEarlyCompletionAndSupportsBackAndNextNavigationWithoutScreenJargon() {
        LessonSessionEngine.LessonSession session = LessonSessionEngine.LessonSession.start(
            0,
            2,
            "Ciências",
            "Fontes de energia",
            "step-1"
        );

        assertEquals(LessonSessionEngine.STAGE_EXPLICACAO, session.currentStage);
        assertEquals("Explicação", session.currentStageTitle());
        assertEquals("Próximo", session.nextStageActionLabel());
        assertFalse(session.canGoBackStage());
        assertFalse(session.canAdvanceToNextStage());
        assertFalse(session.canCompleteLesson());
        assertFalse(session.promptForCurrentStage().contains("Tela "));

        // Explicação entregue -> libera Próximo para Prática guiada
        session.recordTeacherReply();
        assertTrue(session.explanationDelivered);
        assertTrue(session.canAdvanceToNextStage());
        assertFalse(session.canCompleteLesson());
        assertTrue(session.stageGuidanceMessage().contains("Próximo"));
        assertFalse(session.stageGuidanceMessage().contains("Tela "));
        assertTrue(session.advanceStage());
        assertEquals(LessonSessionEngine.STAGE_PRATICA, session.currentStage);
        assertEquals("Prática guiada", session.currentStageTitle());
        assertTrue(session.canGoBackStage());
        assertEquals("Explicação", session.previousStageTitle());

        // Permite voltar para Explicação e retornar depois para Prática guiada
        assertTrue(session.previousStage());
        assertEquals(LessonSessionEngine.STAGE_EXPLICACAO, session.currentStage);
        assertFalse(session.previousStagePrompt().contains("Tela "));
        assertTrue(session.advanceStage());
        assertEquals(LessonSessionEngine.STAGE_PRATICA, session.currentStage);

        // Prática guiada: exige resposta do estudante e retorno do professor antes de Próximo
        session.recordTeacherReply();
        assertFalse(session.canAdvanceToNextStage());
        session.recordStudentInteraction();
        assertFalse(session.canAdvanceToNextStage());
        session.recordTeacherReply();
        assertTrue(session.practiceFeedbackReceived);
        assertTrue(session.canAdvanceToNextStage());
        assertTrue(session.stageGuidanceMessage().contains("Próximo"));
        assertFalse(session.canCompleteLesson());
        assertTrue(session.advanceStage());
        assertEquals(LessonSessionEngine.STAGE_EXERCICIO, session.currentStage);
        assertEquals("Exercício", session.currentStageTitle());

        // Exercício: enunciado, tentativa do aluno e correção
        session.recordTeacherReply();
        assertFalse(session.canAdvanceToNextStage());
        session.recordStudentInteraction();
        session.recordTeacherReply();
        assertTrue(session.exerciseFeedbackReceived);
        assertTrue(session.canAdvanceToNextStage());
        assertTrue(session.stageGuidanceMessage().contains("Próximo"));
        assertFalse(session.canCompleteLesson());
        assertTrue(session.advanceStage());
        assertEquals(LessonSessionEngine.STAGE_FECHAMENTO, session.currentStage);
        assertEquals("Resumo final", session.currentStageTitle());

        // Resumo final entregue -> aula pronta para avançar na trilha via Próximo
        assertFalse(session.canCompleteLesson());
        session.recordTeacherReply();
        assertTrue(session.closingDelivered);
        assertTrue(session.canCompleteLesson());
        assertTrue(session.stageGuidanceMessage().contains("Próximo"));
        assertFalse(session.stageGuidanceMessage().contains("Tela "));
        assertEquals(100, session.progressPercent());
    }

    @Test
    public void jsonRoundTripPreservesStageAndGateProgress() {
        LessonSessionEngine.LessonSession session = LessonSessionEngine.LessonSession.start(
            1,
            1,
            "Matemática",
            "Teorema de Pitágoras",
            "step-4"
        );
        session.recordTeacherReply();
        session.advanceStage();
        session.recordTeacherReply();
        session.recordStudentInteraction();
        session.recordTeacherReply();

        String json = session.toJson();
        LessonSessionEngine.LessonSession restored = LessonSessionEngine.fromJson(json);

        assertNotNull(restored);
        assertEquals(1, restored.gradeIndex);
        assertEquals("Matemática", restored.subjectName);
        assertEquals(LessonSessionEngine.STAGE_PRATICA, restored.currentStage);
        assertTrue(restored.explanationDelivered);
        assertTrue(restored.practiceFeedbackReceived);
        assertTrue(restored.canAdvanceToNextStage());
        assertFalse(restored.canCompleteLesson());
    }
}
