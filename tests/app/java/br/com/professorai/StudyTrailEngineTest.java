package br.com.professorai;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class StudyTrailEngineTest {
    @Test
    public void generatesContiguousSubjectBlocksAndRestrictsTodayPlanToActiveSubject() {
        // 8ª série EF: index 1 = Matemática, index 0 = Língua Portuguesa
        StudyTrailEngine.TrailState state = StudyTrailEngine.generate(
            0,
            Arrays.asList(1, 0),
            30,
            0
        );

        assertNotNull(state);
        assertEquals(0, state.gradeIndex);
        assertEquals(30, state.dailyMinutes);
        // 3 lessons * 3 stages each * 2 subjects = 18 steps
        assertEquals(18, state.totalCount());
        assertEquals(0, state.completedCount());

        // All 9 steps of Matemática must appear contiguously before Língua Portuguesa starts
        for (int i = 0; i < 9; i++) {
            assertEquals("Matemática", state.steps.get(i).subjectName);
            assertEquals(1, state.steps.get(i).subjectIndex);
        }
        for (int i = 9; i < 18; i++) {
            assertEquals("Língua Portuguesa", state.steps.get(i).subjectName);
            assertEquals(0, state.steps.get(i).subjectIndex);
        }
        assertEquals(StudyTrailEngine.STAGE_EXPLICACAO, state.steps.get(0).stage);
        assertEquals(StudyTrailEngine.STAGE_PRATICA, state.steps.get(1).stage);
        assertEquals(StudyTrailEngine.STAGE_EXERCICIO, state.steps.get(2).stage);

        List<StudyTrailEngine.TrailStep> today = state.todayPlan();
        assertEquals(2, today.size());
        assertEquals("Matemática", today.get(0).subjectName);
        assertEquals("Matemática", today.get(1).subjectName);
        assertEquals(1, state.activeSubjectIndex());
    }

    @Test
    public void markDifficultyAutomaticallySchedulesPrioritizedReviewStep() {
        StudyTrailEngine.TrailState state = StudyTrailEngine.generate(
            0,
            Collections.singletonList(2), // Ciências
            45,
            0
        );
        assertNotNull(state);
        int initialTotal = state.totalCount();

        StudyTrailEngine.TrailStep first = state.nextStep();
        assertNotNull(first);
        assertTrue(state.completeStep(first.id));

        StudyTrailEngine.TrailStep second = state.nextStep();
        assertNotNull(second);
        StudyTrailEngine.TrailStep review = state.markDifficultyAndAdapt(second.id);

        assertNotNull(review);
        assertTrue(review.isReview);
        assertEquals(StudyTrailEngine.STAGE_REVISAO, review.stage);
        assertEquals(second.lessonTopic, review.lessonTopic);
        assertEquals(initialTotal + 1, state.totalCount());

        // Next step immediately prioritizes the newly inserted review
        assertEquals(review.id, state.nextStep().id);
        assertEquals(review.id, state.todayPlan().get(0).id);
    }

    @Test
    public void strictSequentialLockRequiresFinishingCurrentSubjectAndExcludesFutureStepsFromSearch() throws Exception {
        JSONArray serverSteps = new JSONArray();
        serverSteps.put(new JSONObject()
            .put("subjectName", "Ciências")
            .put("lessonTopic", "Fontes de energia")
            .put("stage", "explicacao"));
        serverSteps.put(new JSONObject()
            .put("subjectName", "Matemática")
            .put("lessonTopic", "Porcentagens e dízimas periódicas (fração geratriz)")
            .put("stage", "explicacao"));
        serverSteps.put(new JSONObject()
            .put("subjectName", "Ciências")
            .put("lessonTopic", "Fontes de energia")
            .put("stage", "exercicio"));

        // Grade 3 = 8ª série EF; ordered subjects [2 (Ciências), 1 (Matemática)]
        StudyTrailEngine.TrailState state = StudyTrailEngine.fromServerSteps(
            3,
            Arrays.asList(2, 1),
            30,
            0,
            serverSteps
        );
        assertNotNull(state);
        assertEquals(3, state.totalCount());
        assertEquals("Ciências", state.steps.get(0).subjectName);
        assertEquals("Ciências", state.steps.get(1).subjectName);
        assertEquals("Matemática", state.steps.get(2).subjectName);

        // Matemática (index 1) and future Ciências step (index 1 in list) are locked initially
        assertTrue(state.isSubjectUnlocked(2));
        assertFalse(state.isSubjectUnlocked(1));
        assertTrue(state.isStepUnlocked(state.steps.get(0).id));
        assertFalse(state.isStepUnlocked(state.steps.get(1).id));
        assertFalse(state.isStepUnlocked(state.steps.get(2).id));

        // searchVisitedSteps must expose current/visited steps only, never locked future Matemática step
        assertEquals(0, state.searchVisitedSteps("Matemática").size());
        assertEquals(1, state.searchVisitedSteps("energia").size());

        // Mark difficulty on step 0, then finish inserted review step -> clears step 0 too
        StudyTrailEngine.TrailStep review = state.markDifficultyAndAdapt(state.steps.get(0).id);
        assertNotNull(review);
        assertTrue(state.completeStep(review.id));
        assertFalse(state.isSubjectCompleted(2));
        assertFalse(state.isSubjectUnlocked(1));

        // Complete remaining step of Ciências -> now Ciências is complete and Matemática unlocks
        StudyTrailEngine.TrailStep lastCiencias = state.nextStep();
        assertNotNull(lastCiencias);
        assertEquals(2, lastCiencias.subjectIndex);
        assertTrue(state.completeStep(lastCiencias.id));

        assertTrue(state.isSubjectCompleted(2));
        assertTrue(state.isSubjectUnlocked(1));
        assertEquals(1, state.activeSubjectIndex());
        assertEquals(1, state.searchVisitedSteps("Matemática").size());
    }

    @Test
    public void jsonPersistenceRoundTripPreservesProgressAndSubjectCounts() {
        StudyTrailEngine.TrailState original = StudyTrailEngine.generate(
            4, // 9ª série EF
            Arrays.asList(1, 3), // Matemática, História
            60,
            1 // Reforçar base
        );
        assertNotNull(original);
        original.completeStep(original.steps.get(0).id);
        original.markDifficultyAndAdapt(original.steps.get(1).id);

        String serialized = original.toJson();
        StudyTrailEngine.TrailState restored = StudyTrailEngine.fromJson(serialized);

        assertNotNull(restored);
        assertEquals(original.gradeIndex, restored.gradeIndex);
        assertEquals(original.dailyMinutes, restored.dailyMinutes);
        assertEquals(original.totalCount(), restored.totalCount());
        assertEquals(original.completedCount(), restored.completedCount());
        assertEquals(original.nextStep().id, restored.nextStep().id);
        assertEquals(2, restored.subjectProgress().size());

        assertNull(StudyTrailEngine.fromJson("{invalid"));
        assertNull(StudyTrailEngine.generate(-1, Collections.singletonList(0), 30, 0));
    }

    @Test
    public void fromServerStepsFiltersOutOfGradeSubjectsAndExportsProgressHistory() throws Exception {
        JSONArray serverSteps = new JSONArray();
        serverSteps.put(new JSONObject()
            .put("subjectName", "Matemática")
            .put("lessonTopic", "Equações do 2º grau (Bhaskara e soma e produto)")
            .put("stage", "revisao"));
        serverSteps.put(new JSONObject()
            .put("subjectName", "Física")
            .put("lessonTopic", "Leis de Newton")
            .put("stage", "explicacao"));
        serverSteps.put(new JSONObject()
            .put("subjectName", "Ciências")
            .put("lessonTopic", "Hereditariedade e leis de Mendel")
            .put("stage", "explicacao"));

        // Grade 1 = 9ª série do Ensino Fundamental
        StudyTrailEngine.TrailState aiTrail = StudyTrailEngine.fromServerSteps(
            1,
            Arrays.asList(1, 2),
            30,
            1,
            serverSteps
        );
        assertNotNull(aiTrail);
        assertEquals(2, aiTrail.totalCount());
        assertEquals("Matemática", aiTrail.steps.get(0).subjectName);
        assertTrue(aiTrail.steps.get(0).isReview);
        assertEquals("Ciências", aiTrail.steps.get(1).subjectName);

        aiTrail.completeStep(aiTrail.steps.get(1).id);
        List<String> completed = aiTrail.completedTopics();
        List<String> difficulties = aiTrail.difficultyTopics();
        assertEquals(1, completed.size());
        assertEquals("Ciências: Hereditariedade e leis de Mendel", completed.get(0));
        assertEquals(1, difficulties.size());
        assertEquals("Matemática: Equações do 2º grau (Bhaskara e soma e produto)", difficulties.get(0));
        assertNull(aiTrail.previousStep(aiTrail.steps.get(0).id));
        assertEquals(aiTrail.steps.get(0).id, aiTrail.previousStep(aiTrail.steps.get(1).id).id);
    }
}
