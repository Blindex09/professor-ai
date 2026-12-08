package br.com.professorai;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SchoolCurriculumTest {
    private static final String[] HIGH_SCHOOL_ONLY = {
        "Biologia", "Física", "Química", "Filosofia", "Sociologia", "Redação"
    };

    private static Set<String> subjectNames(int gradeIndex) {
        Set<String> names = new HashSet<>();
        for (SchoolCurriculum.Subject subject : SchoolCurriculum.subjectsForGrade(gradeIndex)) {
            names.add(subject.name);
        }
        return names;
    }

    @Test
    public void hasAllEightSchoolPeriodsWithNonEmptyLessons() {
        assertEquals(8, SchoolCurriculum.GRADES.length);
        for (int g = 0; g < SchoolCurriculum.GRADES.length; g++) {
            SchoolCurriculum.Subject[] subjects = SchoolCurriculum.subjectsForGrade(g);
            assertTrue("Periodo sem materias: " + SchoolCurriculum.GRADES[g], subjects.length > 0);
            for (int s = 0; s < subjects.length; s++) {
                assertNotNull(subjects[s]);
                assertFalse(subjects[s].name.trim().isEmpty());
                assertTrue("Materia sem aulas: " + subjects[s].name, subjects[s].lessons.length > 0);
                for (String lesson : SchoolCurriculum.lessonsFor(g, s)) {
                    assertFalse(lesson.trim().isEmpty());
                }
            }
        }
    }

    @Test
    public void fundamentalGradesDoNotExposeHighSchoolSubjects() {
        for (int g = 0; g <= 4; g++) {
            Set<String> names = subjectNames(g);
            assertTrue(names.contains("Ciências"));
            if (g >= 1) {
                assertTrue(names.contains("Língua Espanhola"));
                assertTrue(names.contains("Língua Inglesa"));
            } else {
                assertEquals(7, names.size());
            }
            for (String forbidden : HIGH_SCHOOL_ONLY) {
                assertFalse(SchoolCurriculum.GRADES[g] + " nao deve ter " + forbidden, names.contains(forbidden));
            }
        }
    }

    @Test
    public void highSchoolGradesExposeSpecificSubjectsWithoutCiencias() {
        for (int g = 5; g <= 7; g++) {
            Set<String> names = subjectNames(g);
            assertFalse(SchoolCurriculum.GRADES[g] + " nao deve ter Ciências", names.contains("Ciências"));
            assertTrue(names.contains("Língua Espanhola"));
            for (String required : HIGH_SCHOOL_ONLY) {
                assertTrue(SchoolCurriculum.GRADES[g] + " deve ter " + required, names.contains(required));
            }
        }
    }

    @Test
    public void outOfBoundsIndicesReturnSafeDefaults() {
        assertEquals(0, SchoolCurriculum.subjectsForGrade(-1).length);
        assertEquals(0, SchoolCurriculum.subjectsForGrade(99).length);
        assertNull(SchoolCurriculum.subjectAt(0, -1));
        assertNull(SchoolCurriculum.subjectAt(0, 999));
        assertEquals(0, SchoolCurriculum.lessonsFor(-1, 0).length);
        assertEquals(0, SchoolCurriculum.lessonsFor(0, 999).length);
    }

    @Test
    public void detectSubjectIndexRoutesWithinGradeAndAvoidsEdFisicaCollision() {
        // Grade 0 = 5º ano EF, Grade 2 = 7º ano EF
        int sci5Idx = SchoolCurriculum.detectSubjectIndex(0, "ciclo hidrologico e estados fisicos da agua");
        assertEquals("Ciências", SchoolCurriculum.subjectAt(0, sci5Idx).name);

        int math7Idx = SchoolCurriculum.detectSubjectIndex(2, "regra de tres simples e equacoes do 1 grau");
        assertEquals("Matemática", SchoolCurriculum.subjectAt(2, math7Idx).name);

        // Grade 4 = 9º ano EF (has Ciências & Educação Física, NOT Física/Química)
        int cienciasIdx = SchoolCurriculum.detectSubjectIndex(4, "estou aprendendo genetica e hereditariedade hoje");
        assertEquals("Ciências", SchoolCurriculum.subjectAt(4, cienciasIdx).name);

        // Grade 3 = 8º ano EF
        int mathIdx = SchoolCurriculum.detectSubjectIndex(3, "nao entendi porcentagem e fracao geratriz");
        assertEquals("Matemática", SchoolCurriculum.subjectAt(3, mathIdx).name);

        // Grade 5 = 1ª serie EM (has both Física and Educação Física)
        int edFisicaIdx = SchoolCurriculum.detectSubjectIndex(5, "estamos vendo atletismo na educacao fisica");
        assertEquals("Educação Física", SchoolCurriculum.subjectAt(5, edFisicaIdx).name);

        int fisicaIdx = SchoolCurriculum.detectSubjectIndex(5, "tenho duvida em leis de newton e cinematica");
        assertEquals("Física", SchoolCurriculum.subjectAt(5, fisicaIdx).name);

        // Generic greeting does not guess a random subject
        assertEquals(-1, SchoolCurriculum.detectSubjectIndex(4, "oi professor tudo bem"));
    }

    @Test
    public void detectSubjectSwitchIndexSwitchesSubjectWhenClearAndAvoidsNarrativeFalseSwitch() {
        int portIdx = -1;
        int histIdx = -1;
        SchoolCurriculum.Subject[] grade8 = SchoolCurriculum.subjectsForGrade(3);
        for (int i = 0; i < grade8.length; i++) {
            if ("Língua Portuguesa".equals(grade8[i].name)) portIdx = i;
            if ("História".equals(grade8[i].name)) histIdx = i;
        }
        assertTrue(portIdx >= 0 && histIdx >= 0);

        assertEquals(histIdx, SchoolCurriculum.detectSubjectSwitchIndex(
            3, portIdx, "Professor, me explica a Independencia do Brasil em Historia?"));

        assertEquals(-1, SchoolCurriculum.detectSubjectSwitchIndex(
            3, portIdx, "Nao entendi a historia do conto na interpretacao de texto de portugues"));
    }
}
