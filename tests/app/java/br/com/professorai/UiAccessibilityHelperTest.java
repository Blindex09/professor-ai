package br.com.professorai;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class UiAccessibilityHelperTest {
    @Test
    public void welcomeTextClearlyStatesReinforcementAndSchoolDisclaimer() {
        String disclaimer = UiAccessibilityHelper.WELCOME_DISCLAIMER.toLowerCase();
        String speech = UiAccessibilityHelper.WELCOME_SPEECH.toLowerCase();

        assertTrue(disclaimer.contains("reforço"));
        assertTrue(disclaimer.contains("não substitui a escola"));
        assertTrue(speech.contains("reforço"));
        assertTrue(speech.contains("não substitui a escola"));
    }
    @Test
    public void rightEdgeTabsMatchConciseLabels() {
        assertArrayEquals(
            new String[] { "Aula", "Trilha", "Matérias", "Ajustes" },
            UiAccessibilityHelper.TAB_TITLES
        );
    }

    @Test
    public void tabDescriptionsAreConciseAndIncludePositionWithoutRedundantRole() {
        String desc = UiAccessibilityHelper.tabContentDescription(0, "Aula", 4);
        assertEquals("Aba 1 de 4: Aula", desc);
        assertFalse(desc.toLowerCase().contains("botão"));
        assertEquals("Aba 4 de 4: Ajustes", UiAccessibilityHelper.tabContentDescription(3, "Ajustes", 4));
    }

    @Test
    public void tabStateDescriptionsCoverSelectedAndUnselected() {
        assertEquals("Selecionada", UiAccessibilityHelper.tabStateDescription(true));
        assertEquals("Não selecionada", UiAccessibilityHelper.tabStateDescription(false));
    }

    @Test
    public void speechRatesVoicePitchAndTextScaleClampSafely() {
        assertEquals(1, UiAccessibilityHelper.clampSpeechRateIndex(-1));
        assertEquals(1, UiAccessibilityHelper.clampSpeechRateIndex(99));
        assertEquals(0.85f, UiAccessibilityHelper.speechRateAt(0), 0.001f);
        assertEquals(1.0f, UiAccessibilityHelper.speechRateAt(1), 0.001f);
        assertEquals(1.5f, UiAccessibilityHelper.speechRateAt(3), 0.001f);
        assertEquals("Normal", UiAccessibilityHelper.speechRateLabelAt(1));
        assertEquals("Rápida", UiAccessibilityHelper.speechRateLabelAt(2));

        assertEquals(0.9f, UiAccessibilityHelper.voicePitchAt(0), 0.001f);
        assertEquals(1.0f, UiAccessibilityHelper.voicePitchAt(99), 0.001f);
        assertEquals("Agudo", UiAccessibilityHelper.voicePitchLabelAt(2));

        assertEquals(1.0f, UiAccessibilityHelper.textScaleAt(-5), 0.001f);
        assertEquals(1.4f, UiAccessibilityHelper.textScaleAt(2), 0.001f);
        assertEquals("Extra grande", UiAccessibilityHelper.textScaleLabelAt(2));
    }

    @Test
    public void explanationStylesAndResponseLengthsMapToServerKeys() {
        assertEquals("passo-a-passo", UiAccessibilityHelper.explanationStyleKeyAt(-1));
        assertEquals("socratico", UiAccessibilityHelper.explanationStyleKeyAt(3));
        assertEquals("Com pistas (Socrático)", UiAccessibilityHelper.explanationStyleLabelAt(3));

        assertEquals("media", UiAccessibilityHelper.responseLengthKeyAt(-1));
        assertEquals("curta", UiAccessibilityHelper.responseLengthKeyAt(0));
        assertEquals("Detalhada", UiAccessibilityHelper.responseLengthLabelAt(2));
    }

    @Test
    public void lightAndDarkHighContrastPalettesHaveDistinctCardAndBadgeColors() {
        UiAccessibilityHelper.Palette light = UiAccessibilityHelper.palette(false);
        UiAccessibilityHelper.Palette dark = UiAccessibilityHelper.palette(true);

        assertNotEquals(light.background, light.textPrimary);
        assertNotEquals(dark.background, dark.textPrimary);
        assertNotEquals(light.background, dark.background);
        assertNotEquals(light.cardBackground, light.cardBorder);
        assertNotEquals(dark.cardBackground, dark.cardBorder);
        assertNotEquals(light.badgeBg, light.badgeText);
        assertNotEquals(dark.badgeBg, dark.badgeText);
        assertNotEquals(dark.activeTabBg, dark.activeTabText);
        assertNotEquals(light.activeTabBg, light.activeTabText);
    }

    @Test
    public void visionModePresetsConfigureAccessibilityAndMediaAutomatically() {
        UiAccessibilityHelper.VisionPreset blind = UiAccessibilityHelper.presetForVisionMode(
            UiAccessibilityHelper.VISION_MODE_BLIND);
        assertTrue(blind.autoRead);
        assertFalse(blind.highContrastDark);
        assertFalse(blind.autoGenerateVisuals);
        assertTrue(blind.includeAudioDescriptionInMedia);
        assertEquals("cego", UiAccessibilityHelper.visionModeKeyAt(UiAccessibilityHelper.VISION_MODE_BLIND));

        UiAccessibilityHelper.VisionPreset lowVision = UiAccessibilityHelper.presetForVisionMode(
            UiAccessibilityHelper.VISION_MODE_LOW_VISION);
        assertTrue(lowVision.autoRead);
        assertTrue(lowVision.highContrastDark);
        assertEquals(2, lowVision.textScaleIndex);
        assertTrue(lowVision.autoGenerateVisuals);
        assertTrue(lowVision.includeAudioDescriptionInMedia);

        UiAccessibilityHelper.VisionPreset sighted = UiAccessibilityHelper.presetForVisionMode(
            UiAccessibilityHelper.VISION_MODE_SIGHTED);
        assertFalse(sighted.autoRead);
        assertFalse(sighted.highContrastDark);
        assertTrue(sighted.autoGenerateVisuals);
        assertFalse(sighted.includeAudioDescriptionInMedia);
    }

    @Test
    public void voicePatiencePresetsExposeGenerousSilenceWindows() {
        assertEquals(3000L, UiAccessibilityHelper.voicePatienceMsAt(-1));
        assertEquals(4500L, UiAccessibilityHelper.voicePatienceMsAt(1));
        assertEquals(7000L, UiAccessibilityHelper.voicePatienceMsAt(2));
        assertEquals(10000L, UiAccessibilityHelper.voicePatienceMsAt(3));
        assertEquals(10000L, UiAccessibilityHelper.voicePatienceMsAt(99));
        assertTrue(UiAccessibilityHelper.voicePatienceLabelAt(2).contains("7,0"));
        assertTrue(UiAccessibilityHelper.voicePatienceLabelAt(3).contains("10,0"));
    }

    @Test
    public void splitReadableParagraphsSeparatesBlocksAndNumberedStepsCleanly() {
        String sample = "Olá estudante!\n\n\nPrimeiro passo:\n1. Faça a leitura.\n2. Confira o sinal.\n\nVamos praticar?";
        java.util.List<String> parts = UiAccessibilityHelper.splitReadableParagraphs(sample);
        assertEquals(5, parts.size());
        assertEquals("Olá estudante!", parts.get(0));
        assertEquals("Primeiro passo:", parts.get(1));
        assertEquals("1. Faça a leitura.", parts.get(2));
        assertEquals("2. Confira o sinal.", parts.get(3));
        assertEquals("Vamos praticar?", parts.get(4));
    }

    @Test
    public void classroomStateLabelReflectsClearNonClutteredStates() {
        assertEquals("Aguardando resposta",
            UiAccessibilityHelper.classroomStateLabel(true, true, true, true));
        assertEquals("Ouvindo você ao vivo",
            UiAccessibilityHelper.classroomStateLabel(false, true, true, false));
        assertEquals("Conversa ao vivo ativa",
            UiAccessibilityHelper.classroomStateLabel(false, true, false, false));
        assertEquals("Exercício ativo",
            UiAccessibilityHelper.classroomStateLabel(false, false, false, true));
        assertEquals("Pronto para a aula",
            UiAccessibilityHelper.classroomStateLabel(false, false, false, false));
    }

    @Test
    public void palettesMeetWcagAaAndAaaContrastRequirements() {
        UiAccessibilityHelper.Palette light = UiAccessibilityHelper.palette(false);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.textPrimary, light.cardBackground) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.textSecondary, light.cardBackground) >= 4.5);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.primaryButtonText, light.primaryButtonBg) >= 4.5);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.badgeText, light.badgeBg) >= 4.5);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.boardText, light.boardBg) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.boardAccent, light.boardBg) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.inputBorder, light.inputBg) >= 3.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.controlBorder, light.cardBackground) >= 3.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.controlBorder, light.secondaryButtonBg) >= 3.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(light.textPrimary, light.studentBubbleBg) >= 7.0);

        UiAccessibilityHelper.Palette dark = UiAccessibilityHelper.palette(true);
        assertTrue(UiAccessibilityHelper.contrastRatio(dark.textPrimary, dark.cardBackground) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(dark.textSecondary, dark.cardBackground) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(dark.primaryButtonText, dark.primaryButtonBg) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(dark.inputBorder, dark.inputBg) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(dark.controlBorder, dark.secondaryButtonBg) >= 7.0);
        assertTrue(UiAccessibilityHelper.contrastRatio(dark.textPrimary, dark.studentBubbleBg) >= 7.0);
    }

    @Test
    public void expandableSelectionAndSchoolSubjectHelpersProduceAccessibleLabels() {
        assertEquals("Expandido", UiAccessibilityHelper.expandableStateDescription(true));
        assertEquals("Recolhido", UiAccessibilityHelper.expandableStateDescription(false));
        assertEquals("Selecionado", UiAccessibilityHelper.selectionStateDescription(true));
        assertEquals("Não selecionado", UiAccessibilityHelper.selectionStateDescription(false));
        assertEquals("✓ Sou cego", UiAccessibilityHelper.selectableOptionLabel("Sou cego", true));
        assertEquals("✓ Sou cego", UiAccessibilityHelper.selectableOptionLabel("✓ Sou cego", true));
        assertEquals("Sou cego", UiAccessibilityHelper.selectableOptionLabel("✓ Sou cego", false));

        assertEquals("Linguagens", UiAccessibilityHelper.subjectAreaBadge("Educação Física"));
        assertEquals("Ciências da Natureza", UiAccessibilityHelper.subjectAreaBadge("Física"));
        assertEquals("Matemática", UiAccessibilityHelper.subjectAreaBadge("Matemática"));
        assertEquals("Ciências Humanas", UiAccessibilityHelper.subjectAreaBadge("História"));
        assertEquals("Humanas", UiAccessibilityHelper.subjectAreaShortLabel("História"));
        assertEquals("Natureza", UiAccessibilityHelper.subjectAreaShortLabel("Ciências"));
        assertEquals("Exatas", UiAccessibilityHelper.subjectAreaShortLabel("Matemática"));

        String[] sampleSubjects = { "Língua Portuguesa", "Matemática", "Ciências", "História", "Educação Física", "Física" };
        for (String subj : sampleSubjects) {
            int lightAccent = UiAccessibilityHelper.subjectAccentColor(subj, false);
            assertTrue(UiAccessibilityHelper.contrastRatio(lightAccent, 0xFFFFFFFF) >= 4.5);
            int darkAccent = UiAccessibilityHelper.subjectAccentColor(subj, true);
            assertEquals(0xFFFFD600, darkAccent);
        }
    }

    @Test
    public void boardAccessibilityHelpersFormatLabelsPointsSpeechAndAnnouncementsCleanly() {
        assertEquals("Resumo da lousa (anotações da aula)",
            UiAccessibilityHelper.boardHeaderLabel(UiAccessibilityHelper.VISION_MODE_BLIND));
        assertEquals("Lousa da aula",
            UiAccessibilityHelper.boardHeaderLabel(UiAccessibilityHelper.VISION_MODE_SIGHTED));

        assertEquals("Abrir resumo da lousa (3 pontos)",
            UiAccessibilityHelper.boardDrawerButtonLabel(UiAccessibilityHelper.VISION_MODE_BLIND, false, 3, true));
        assertEquals("Ocultar resumo da lousa",
            UiAccessibilityHelper.boardDrawerButtonLabel(UiAccessibilityHelper.VISION_MODE_BLIND, true, 3, true));
        assertEquals("Ver lousa e esquema da aula (1 ponto)",
            UiAccessibilityHelper.boardDrawerButtonLabel(UiAccessibilityHelper.VISION_MODE_LOW_VISION, false, 1, false));
        assertEquals("Abrir resumo da lousa (com audiodescrição)",
            UiAccessibilityHelper.boardDrawerButtonLabel(UiAccessibilityHelper.VISION_MODE_BLIND, false, 0, true));

        assertEquals("Ponto 2 de 3: Velocidade média igual a distância sobre tempo",
            UiAccessibilityHelper.boardPointContentDescription(1, 3, "• Velocidade média igual a distância sobre tempo"));

        String announcement = UiAccessibilityHelper.boardOpenedAnnouncement("Cinemática", 2, true);
        assertTrue(announcement.contains("Cinemática"));
        assertTrue(announcement.contains("2 pontos-chave"));
        assertTrue(announcement.contains("audiodescrição"));

        java.util.List<String> pts = java.util.Arrays.asList("• Primeiro passo", "- Segundo passo");
        String formatted = UiAccessibilityHelper.formatBoardForSpeechAndCopy("Equação do 1º grau", pts, "Isole x");
        assertEquals("Equação do 1º grau\n1. Primeiro passo\n2. Segundo passo\nDestaque: Isole x", formatted);
        assertFalse(formatted.contains("•"));
        assertFalse(formatted.contains("*"));
    }
}
