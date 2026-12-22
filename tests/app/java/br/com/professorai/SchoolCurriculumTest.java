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

}
