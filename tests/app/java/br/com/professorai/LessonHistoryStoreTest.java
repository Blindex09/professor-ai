package br.com.professorai;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LessonHistoryStoreTest {
    @Test
    public void recordsDeduplicateKeepNewestFirstAndRoundTripJson() {
        List<LessonHistoryStore.LessonRecord> list = Collections.emptyList();
        list = LessonHistoryStore.record(list, new LessonHistoryStore.LessonRecord(
            1, // 9ª série EF
            1, // Matemática
            "Matemática",
            "Teorema de Pitágoras",
            "aula",
            "Inicie a aula",
            "Explicação inicial sobre catetos e hipotenusa.",
            true,
            1000L
        ));
        list = LessonHistoryStore.record(list, new LessonHistoryStore.LessonRecord(
            1,
            2, // Ciências
            "Ciências",
            "Hereditariedade e leis de Mendel",
            "duvida",
            "O que são alelos?",
            "Alelos são formas de um mesmo gene.",
            false,
            2000L
        ));
        list = LessonHistoryStore.record(list, new LessonHistoryStore.LessonRecord(
            1,
            1,
            "Matemática",
            "Teorema de Pitágoras",
            "duvida",
            "Qual a hipotenusa de 3 e 4?",
            "A hipotenusa é 5.",
            true,
            3000L
        ));

        assertEquals(2, list.size());
        assertEquals("Teorema de Pitágoras", list.get(0).lessonTopic);
        assertEquals("Qual a hipotenusa de 3 e 4?", list.get(0).lastQuestion);

        String serialized = LessonHistoryStore.toJson(list);
        List<LessonHistoryStore.LessonRecord> restored = LessonHistoryStore.fromJson(serialized);
        assertEquals(2, restored.size());
        assertEquals("A hipotenusa é 5.", restored.get(0).lastAnswer);
        assertTrue(restored.get(0).fromTrail);
        assertFalse(restored.get(1).fromTrail);
    }

    @Test
    public void searchIsolatesCurrentGradeAndIgnoresAccentsOrCase() {
        List<LessonHistoryStore.LessonRecord> list = Collections.emptyList();
        list = LessonHistoryStore.record(list, new LessonHistoryStore.LessonRecord(
            4, // 9ª série EF
            1, // Matemática
            "Matemática",
            "Equações do 2º grau (Bhaskara e soma e produto)",
            "aula",
            "Como aplicar Bhaskara?",
            "Comece calculando o delta.",
            true,
            1000L
        ));
        list = LessonHistoryStore.record(list, new LessonHistoryStore.LessonRecord(
            5, // 1º ano EM
            4, // Física
            "Física",
            "Leis de Newton",
            "aula",
            "O que diz a inércia?",
            "Primeira lei de Newton.",
            true,
            2000L
        ));

        List<LessonHistoryStore.LessonRecord> grade9All = LessonHistoryStore.search(list, 4, "");
        assertEquals(1, grade9All.size());
        assertEquals("Matemática", grade9All.get(0).subjectName);

        // Accent-insensitive and case-insensitive match in 9ª série
        List<LessonHistoryStore.LessonRecord> deltaMatches = LessonHistoryStore.search(list, 4, "equacoes");
        assertEquals(1, deltaMatches.size());

        // Seeking Física or Química while in 9ª série returns zero results from history or curriculum
        assertEquals(0, LessonHistoryStore.search(list, 4, "Newton").size());
        // A busca é literal: na 9ª série "Física" só encontra Educação Física
        for (LessonHistoryStore.CurriculumMatch m : LessonHistoryStore.searchCurriculum(4, "Física")) {
            assertEquals("Educação Física", m.subjectName);
        }
        assertEquals(0, LessonHistoryStore.searchCurriculum(4, "Química").size());
        assertTrue(LessonHistoryStore.searchCurriculum(5, "Física").size() > 0);

        // Educação Física IS present in 9ª série curriculum search
        List<LessonHistoryStore.CurriculumMatch> edFisica = LessonHistoryStore.searchCurriculum(4, "educacao fisica");
        assertTrue(edFisica.size() > 0);
        assertEquals("Educação Física", edFisica.get(0).subjectName);
    }
}
