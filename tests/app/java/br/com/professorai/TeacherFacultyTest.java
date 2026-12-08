package br.com.professorai;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class TeacherFacultyTest {
    @Test
    public void everyCurriculumSubjectHasDedicatedTeacherProfile() {
        for (int g = 0; g < SchoolCurriculum.GRADES.length; g++) {
            SchoolCurriculum.Subject[] subjects = SchoolCurriculum.subjectsForGrade(g);
            for (SchoolCurriculum.Subject subj : subjects) {
                TeacherFaculty.TeacherProfile profile = TeacherFaculty.forSubject(subj.name);
                assertNotNull(profile);
                assertNotEquals("professor-ai", profile.id);
                assertTrue(profile.name.startsWith("Professor"));
            }
        }
    }

    @Test
    public void effectiveVoiceParametersDifferByTeacherAndClampSafely() {
        TeacherFaculty.TeacherProfile carlos = TeacherFaculty.forSubject("Matemática");
        TeacherFaculty.TeacherProfile camila = TeacherFaculty.forSubject("Língua Espanhola");

        float pitchCarlos = TeacherFaculty.effectivePitch(1.0f, carlos, true);
        float pitchCamila = TeacherFaculty.effectivePitch(1.0f, camila, true);
        assertTrue(pitchCarlos < pitchCamila);
        assertTrue(pitchCarlos >= 0.75f && pitchCarlos <= 1.30f);
        assertTrue(pitchCamila >= 0.75f && pitchCamila <= 1.30f);

        // Disabled flag preserves exact user pitch and rate
        assertEquals(1.0f, TeacherFaculty.effectivePitch(1.0f, carlos, false), 0.0001f);
        assertEquals(1.25f, TeacherFaculty.effectiveRate(1.25f, carlos, false), 0.0001f);
    }

    @Test
    public void selectVoiceIndexMatchesGenderHintsAndDistributesFallback() {
        List<String> mixedVoices = Arrays.asList(
            "pt-br-maria-female",
            "pt-br-carlos-male",
            "pt-br-vitoria-female"
        );
        TeacherFaculty.TeacherProfile clara = TeacherFaculty.forSubject("Ciências");
        TeacherFaculty.TeacherProfile antonio = TeacherFaculty.forSubject("História");

        int claraIdx = TeacherFaculty.selectVoiceIndex(mixedVoices, clara);
        int antonioIdx = TeacherFaculty.selectVoiceIndex(mixedVoices, antonio);
        assertTrue(claraIdx == 0 || claraIdx == 2);
        assertEquals(1, antonioIdx);

        // Generic voice names still assign deterministically
        List<String> generic = Arrays.asList("voice-a", "voice-b", "voice-c");
        int slotA = TeacherFaculty.selectVoiceIndex(generic, TeacherFaculty.forSubject("Arte"));
        assertTrue(slotA >= 0 && slotA < generic.size());
    }

    @Test
    public void selectVoiceIndexPrioritizesGoogleNetworkNeuralVoicesOverLocal() {
        List<String> voices = Arrays.asList(
            "pt-br-x-ptd-local",
            "pt-br-x-pte-local",
            "pt-br-x-ptd-network",
            "pt-br-x-pte-network"
        );
        TeacherFaculty.TeacherProfile clara = TeacherFaculty.forSubject("Ciências");
        TeacherFaculty.TeacherProfile antonio = TeacherFaculty.forSubject("História");

        assertEquals(2, TeacherFaculty.selectVoiceIndex(voices, clara));
        assertEquals(3, TeacherFaculty.selectVoiceIndex(voices, antonio));
        assertTrue(TeacherFaculty.isHighQualityNetworkVoice("pt-br-x-ptd-network"));
    }
}
