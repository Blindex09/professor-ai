package br.com.professorai;

final class UiAccessibilityHelper {
    static final String WELCOME_DISCLAIMER =
        "Importante: o Professor AI é uma inteligência artificial de reforço escolar. "
        + "Ele não substitui a escola nem os seus professores.";

    static final String WELCOME_SPEECH =
        "Olá! Seja bem-vindo ao Professor AI. Eu sou uma inteligência artificial de reforço "
        + "escolar para ajudar nas matérias da sua turma, dar aulas passo a passo e tirar "
        + "dúvidas por voz ou texto. Lembre-se: este aplicativo é um reforço e não substitui "
        + "a escola nem os seus professores. Primeiro, me diga se você é cego, tem baixa visão "
        + "ou enxerga normalmente para eu adaptar sozinho as aulas, descrições, imagens e vídeos "
        + "para você. Depois, vou pedir permissão para o microfone e conferir sua conta Google.";

    static final int VISION_MODE_BLIND = 0;
    static final int VISION_MODE_LOW_VISION = 1;
    static final int VISION_MODE_SIGHTED = 2;

    static final String[] VISION_MODE_KEYS = {
        "cego",
        "baixa_visao",
        "vidente"
    };

    static final String[] VISION_MODE_LABELS = {
        "Sou cego (voz, TalkBack e audiodescrição)",
        "Tenho baixa visão (alto contraste, letra grande e voz)",
        "Enxergo normalmente (lousa visual, imagens e vídeos)"
    };

    static final String[] VISION_MODE_SHORT_LABELS = {
        "Estudante cego (audiodescrição)",
        "Baixa visão (alto contraste + voz)",
        "Estudante vidente (visual + multimídia)"
    };

    static final class VisionPreset {
        final boolean autoRead;
        final boolean highContrastDark;
        final int textScaleIndex;
        final boolean hapticEnabled;
        final boolean distinctTeacherVoices;
        final boolean autoGenerateVisuals;
        final boolean includeAudioDescriptionInMedia;
        final String confirmationMessage;

        VisionPreset(boolean autoRead, boolean highContrastDark, int textScaleIndex,
                boolean hapticEnabled, boolean distinctTeacherVoices,
                boolean autoGenerateVisuals, boolean includeAudioDescriptionInMedia,
                String confirmationMessage) {
            this.autoRead = autoRead;
            this.highContrastDark = highContrastDark;
            this.textScaleIndex = textScaleIndex;
            this.hapticEnabled = hapticEnabled;
            this.distinctTeacherVoices = distinctTeacherVoices;
            this.autoGenerateVisuals = autoGenerateVisuals;
            this.includeAudioDescriptionInMedia = includeAudioDescriptionInMedia;
            this.confirmationMessage = confirmationMessage;
        }
    }

    static final String[] TAB_TITLES = {
        "Aula",
        "Trilha",
        "Matérias",
        "Ajustes"
    };

    static final float[] SPEECH_RATES = {
        0.85f,
        1.0f,
        1.25f,
        1.5f
    };

    static final String[] SPEECH_RATE_LABELS = {
        "Lenta",
        "Normal",
        "Rápida",
        "Muito rápida"
    };

    static final float[] VOICE_PITCHES = {
        0.9f,
        1.0f,
        1.1f
    };

    static final String[] VOICE_PITCH_LABELS = {
        "Grave",
        "Normal",
        "Agudo"
    };

    static final float[] TEXT_SCALES = {
        1.0f,
        1.2f,
        1.4f
    };

    static final String[] TEXT_SCALE_LABELS = {
        "Normal",
        "Grande",
        "Extra grande"
    };

    static final String[] EXPLANATION_STYLE_KEYS = {
        "passo-a-passo",
        "analogias",
        "direto",
        "socratico"
    };

    static final String[] EXPLANATION_STYLE_LABELS = {
        "Passo a passo",
        "Simples com exemplos",
        "Direto ao ponto",
        "Com pistas (Socrático)"
    };

    static final String[] RESPONSE_LENGTH_KEYS = {
        "curta",
        "media",
        "detalhada"
    };

    static final String[] RESPONSE_LENGTH_LABELS = {
        "Curta",
        "Média",
        "Detalhada"
    };

    static final class Palette {
        final int background;
        final int cardBackground;
        final int cardBorder;
        final int railBackground;
        final int divider;
        final int badgeBg;
        final int badgeText;
        final int textPrimary;
        final int textSecondary;
        final int primaryButtonBg;
        final int primaryButtonText;
        final int secondaryButtonBg;
        final int secondaryButtonText;
        final int activeTabBg;
        final int activeTabText;
        final int inactiveTabBg;
        final int inactiveTabText;
        final int inputBg;
        final int inputBorder;
        final int boardBg;
        final int boardBorder;
        final int boardText;
        final int boardAccent;
        final int progressTrack;
        final int progressFill;
        final int controlBorder;
        final int studentBubbleBg;
        final int teacherBubbleBg;
        final int switchThumbOn;
        final int switchTrackOn;
        final int switchThumbOff;
        final int switchTrackOff;

        private Palette(int background, int cardBackground, int cardBorder,
                int railBackground, int divider,
                int badgeBg, int badgeText,
                int textPrimary, int textSecondary,
                int primaryButtonBg, int primaryButtonText,
                int secondaryButtonBg, int secondaryButtonText,
                int activeTabBg, int activeTabText,
                int inactiveTabBg, int inactiveTabText,
                int inputBg, int inputBorder,
                int boardBg, int boardBorder, int boardText, int boardAccent,
                int progressTrack, int progressFill,
                int controlBorder, int studentBubbleBg, int teacherBubbleBg,
                int switchThumbOn, int switchTrackOn, int switchThumbOff, int switchTrackOff) {
            this.background = background;
            this.cardBackground = cardBackground;
            this.cardBorder = cardBorder;
            this.railBackground = railBackground;
            this.divider = divider;
            this.badgeBg = badgeBg;
            this.badgeText = badgeText;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.primaryButtonBg = primaryButtonBg;
            this.primaryButtonText = primaryButtonText;
            this.secondaryButtonBg = secondaryButtonBg;
            this.secondaryButtonText = secondaryButtonText;
            this.activeTabBg = activeTabBg;
            this.activeTabText = activeTabText;
            this.inactiveTabBg = inactiveTabBg;
            this.inactiveTabText = inactiveTabText;
            this.inputBg = inputBg;
            this.inputBorder = inputBorder;
            this.boardBg = boardBg;
            this.boardBorder = boardBorder;
            this.boardText = boardText;
            this.boardAccent = boardAccent;
            this.progressTrack = progressTrack;
            this.progressFill = progressFill;
            this.controlBorder = controlBorder;
            this.studentBubbleBg = studentBubbleBg;
            this.teacherBubbleBg = teacherBubbleBg;
            this.switchThumbOn = switchThumbOn;
            this.switchTrackOn = switchTrackOn;
            this.switchThumbOff = switchThumbOff;
            this.switchTrackOff = switchTrackOff;
        }
    }

    private static final Palette LIGHT = new Palette(
        0xFFF2F6FA,
        0xFFFFFFFF,
        0xFFC5D5E4,
        0xFFE4EDF5,
        0xFF9FB3C6,
        0xFFE0F2EF,
        0xFF064B43,
        0xFF0F2438,
        0xFF2B465E,
        0xFF075A50,
        0xFFFFFFFF,
        0xFFDCE7F0,
        0xFF0F2438,
        0xFF075A50,
        0xFFFFFFFF,
        0xFFFFFFFF,
        0xFF0F2438,
        0xFFFFFFFF,
        0xFF526A80,
        0xFF123524,
        0xFF2D6A4F,
        0xFFF8FAFC,
        0xFFFDE047,
        0xFFD4E2EE,
        0xFF075A50,
        0xFF5A738A,
        0xFFE6F2F0,
        0xFFFFFFFF,
        0xFF075A50,
        0xFF80CBC4,
        0xFF475F75,
        0xFFB8CADB
    );

    private static final Palette DARK_HIGH_CONTRAST = new Palette(
        0xFF000000,
        0xFF101010,
        0xFFFFD600,
        0xFF121212,
        0xFFFFD600,
        0xFFFFD600,
        0xFF000000,
        0xFFFFFFFF,
        0xFFE0E0E0,
        0xFFFFD600,
        0xFF000000,
        0xFF1F1F1F,
        0xFFFFFFFF,
        0xFFFFD600,
        0xFF000000,
        0xFF1F1F1F,
        0xFFFFFFFF,
        0xFF161616,
        0xFFFFD600,
        0xFF000000,
        0xFFFFD600,
        0xFFFFFFFF,
        0xFFFFD600,
        0xFF2A2A2A,
        0xFFFFD600,
        0xFFFFD600,
        0xFF1A1A00,
        0xFF101010,
        0xFFFFD600,
        0xFF8C7600,
        0xFFE0E0E0,
        0xFF555555
    );

    private UiAccessibilityHelper() {}

    static Palette palette(boolean highContrastDark) {
        return highContrastDark ? DARK_HIGH_CONTRAST : LIGHT;
    }

    static String tabContentDescription(int index, String title, int total) {
        int safeTotal = Math.max(1, total);
        int safePos = Math.max(1, Math.min(index + 1, safeTotal));
        String safeTitle = title == null ? "" : title.trim();
        return "Aba " + safePos + " de " + safeTotal + ": " + safeTitle;
    }

    static String tabStateDescription(boolean selected) {
        return selected ? "Selecionada" : "Não selecionada";
    }

    static int clampIndex(int index, int length, int fallback) {
        if (index < 0 || index >= length) {
            return fallback;
        }
        return index;
    }

    static int clampSpeechRateIndex(int index) {
        return clampIndex(index, SPEECH_RATES.length, 1);
    }

    static float speechRateAt(int index) {
        return SPEECH_RATES[clampSpeechRateIndex(index)];
    }

    static String speechRateLabelAt(int index) {
        return SPEECH_RATE_LABELS[clampSpeechRateIndex(index)];
    }

    static float voicePitchAt(int index) {
        return VOICE_PITCHES[clampIndex(index, VOICE_PITCHES.length, 1)];
    }

    static String voicePitchLabelAt(int index) {
        return VOICE_PITCH_LABELS[clampIndex(index, VOICE_PITCH_LABELS.length, 1)];
    }

    static float textScaleAt(int index) {
        return TEXT_SCALES[clampIndex(index, TEXT_SCALES.length, 0)];
    }

    static String textScaleLabelAt(int index) {
        return TEXT_SCALE_LABELS[clampIndex(index, TEXT_SCALE_LABELS.length, 0)];
    }

    static String explanationStyleKeyAt(int index) {
        return EXPLANATION_STYLE_KEYS[clampIndex(index, EXPLANATION_STYLE_KEYS.length, 0)];
    }

    static String explanationStyleLabelAt(int index) {
        return EXPLANATION_STYLE_LABELS[clampIndex(index, EXPLANATION_STYLE_LABELS.length, 0)];
    }

    static String responseLengthKeyAt(int index) {
        return RESPONSE_LENGTH_KEYS[clampIndex(index, RESPONSE_LENGTH_KEYS.length, 1)];
    }

    static String responseLengthLabelAt(int index) {
        return RESPONSE_LENGTH_LABELS[clampIndex(index, RESPONSE_LENGTH_LABELS.length, 1)];
    }

    static int clampVisionModeIndex(int index) {
        return clampIndex(index, VISION_MODE_KEYS.length, VISION_MODE_BLIND);
    }

    static String visionModeKeyAt(int index) {
        return VISION_MODE_KEYS[clampVisionModeIndex(index)];
    }

    static String visionModeLabelAt(int index) {
        return VISION_MODE_LABELS[clampVisionModeIndex(index)];
    }

    static String visionModeShortLabelAt(int index) {
        return VISION_MODE_SHORT_LABELS[clampVisionModeIndex(index)];
    }

    static VisionPreset presetForVisionMode(int index) {
        int safe = clampVisionModeIndex(index);
        if (safe == VISION_MODE_LOW_VISION) {
            return new VisionPreset(
                true,
                true,
                2,
                true,
                true,
                true,
                true,
                "Modo Baixa visão ativado: alto contraste, letra extra grande, voz e esquemas visuais com audiodescrição."
            );
        }
        if (safe == VISION_MODE_SIGHTED) {
            return new VisionPreset(
                false,
                false,
                0,
                true,
                true,
                true,
                false,
                "Modo Vidente ativado: lousa visual, imagens de esquema e vídeos automáticos configurados."
            );
        }
        return new VisionPreset(
            true,
            false,
            0,
            true,
            true,
            false,
            true,
            "Modo Cego ativado: leitura em voz alta, descrições detalhadas em aulas e audiodescrição nos vídeos."
        );
    }

    static final long[] VOICE_PATIENCE_MS = { 3000L, 4500L, 7000L, 10000L };
    static final String[] VOICE_PATIENCE_LABELS = {
        "Rápida (3,0 segundos)",
        "Confortável (4,5 segundos)",
        "Mais tempo (7,0 segundos)",
        "Bem devagar (10,0 segundos)"
    };

    static int clampVoicePatienceIndex(int index) {
        if (index < 0) return 0;
        if (index >= VOICE_PATIENCE_MS.length) return VOICE_PATIENCE_MS.length - 1;
        return index;
    }

    /** Short silence that closes an audio chunk for transcription (the decision to wait more is semantic). */
    static final long[] VOICE_ENDPOINT_MS = { 700L, 1000L, 1400L, 1900L };
    /** How long a possibly-unfinished utterance is held waiting for the student to continue. */
    static final long[] VOICE_HOLD_MS = { 3500L, 5500L, 8000L, 11000L };

    static long voiceEndpointMsAt(int index) {
        return VOICE_ENDPOINT_MS[clampVoicePatienceIndex(index)];
    }

    static long voiceHoldMsAt(int index) {
        return VOICE_HOLD_MS[clampVoicePatienceIndex(index)];
    }

    static long voicePatienceMsAt(int index) {
        return VOICE_PATIENCE_MS[clampVoicePatienceIndex(index)];
    }

    static String voicePatienceLabelAt(int index) {
        return VOICE_PATIENCE_LABELS[clampVoicePatienceIndex(index)];
    }

    static java.util.List<String> splitReadableParagraphs(String text) {
        java.util.List<String> paragraphs = new java.util.ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return paragraphs;
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        String[] blocks = normalized.split("\\n\\s*\\n");
        for (String block : blocks) {
            String trimmedBlock = block.trim();
            if (trimmedBlock.isEmpty()) continue;
            String[] lines = trimmedBlock.split("\\n");
            StringBuilder current = new StringBuilder();
            for (String line : lines) {
                String cleanLine = line.trim();
                if (cleanLine.isEmpty()) continue;
                boolean startsNumbered = cleanLine.matches("^\\d+[.)]\\s+.*");
                if (startsNumbered && current.length() > 0) {
                    paragraphs.add(current.toString());
                    current.setLength(0);
                } else if (current.length() > 0) {
                    current.append(' ');
                }
                current.append(cleanLine);
            }
            if (current.length() > 0) {
                paragraphs.add(current.toString());
            }
        }
        return paragraphs;
    }

    static String classroomStateLabel(boolean loading, boolean liveVoiceMode,
            boolean listeningNow, boolean hasActiveExercise) {
        if (loading) {
            return "Aguardando resposta";
        }
        if (listeningNow) {
            return "Ouvindo você ao vivo";
        }
        if (liveVoiceMode) {
            return "Conversa ao vivo ativa";
        }
        if (hasActiveExercise) {
            return "Exercício ativo";
        }
        return "Pronto para a aula";
    }

    static double contrastRatio(int fgColor, int bgColor) {
        double l1 = relativeLuminance(fgColor);
        double l2 = relativeLuminance(bgColor);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static double relativeLuminance(int argbColor) {
        double r = linearizeChannel(((argbColor >> 16) & 0xFF) / 255.0);
        double g = linearizeChannel(((argbColor >> 8) & 0xFF) / 255.0);
        double b = linearizeChannel((argbColor & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearizeChannel(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    static String expandableStateDescription(boolean expanded) {
        return expanded ? "Expandido" : "Recolhido";
    }

    static String selectionStateDescription(boolean selected) {
        return selected ? "Selecionado" : "Não selecionado";
    }

    static String selectableOptionLabel(String label, boolean selected) {
        String safe = label == null ? "" : label.trim();
        if (safe.startsWith("✓ ")) {
            safe = safe.substring(2).trim();
        }
        return selected ? ("✓ " + safe) : safe;
    }

    static String subjectAreaBadge(String subjectName) {
        String lower = subjectName == null ? "" : subjectName.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("matemática") || lower.contains("matematica")) {
            return "Matemática";
        }
        if (lower.contains("educação física") || lower.contains("educacao fisica")) {
            return "Linguagens";
        }
        if (lower.contains("ciências") || lower.contains("ciencias")
                || lower.contains("biologia")
                || lower.contains("física") || lower.contains("fisica")
                || lower.contains("química") || lower.contains("quimica")) {
            return "Ciências da Natureza";
        }
        if (lower.contains("história") || lower.contains("historia")
                || lower.contains("geografia")
                || lower.contains("filosofia")
                || lower.contains("sociologia")) {
            return "Ciências Humanas";
        }
        return "Linguagens";
    }

    static String subjectAreaShortLabel(String subjectName) {
        String area = subjectAreaBadge(subjectName);
        if ("Ciências da Natureza".equals(area)) return "Natureza";
        if ("Ciências Humanas".equals(area)) return "Humanas";
        if ("Matemática".equals(area)) return "Exatas";
        return area;
    }

    static int subjectAccentColor(String subjectName, boolean highContrastDark) {
        if (highContrastDark) {
            return 0xFFFFD600;
        }
        String area = subjectAreaBadge(subjectName);
        if ("Matemática".equals(area)) {
            return 0xFF1E40AF;
        }
        if ("Ciências da Natureza".equals(area)) {
            return 0xFF166534;
        }
        if ("Ciências Humanas".equals(area)) {
            return 0xFF92400E;
        }
        return 0xFF075A50;
    }

    static String boardHeaderLabel(int visionModeIndex) {
        return clampIndex(visionModeIndex, VISION_MODE_KEYS.length, VISION_MODE_BLIND) == VISION_MODE_BLIND
            ? "Resumo da lousa (anotações da aula)"
            : "Lousa da aula";
    }

    static String boardDrawerButtonLabel(int visionModeIndex, boolean expanded, int pointsCount,
            boolean hasIllustration) {
        boolean isBlind = clampIndex(visionModeIndex, VISION_MODE_KEYS.length, VISION_MODE_BLIND)
            == VISION_MODE_BLIND;
        if (expanded) {
            return isBlind ? "Ocultar resumo da lousa" : "Ocultar lousa e esquema da aula";
        }
        String base = isBlind ? "Abrir resumo da lousa" : "Ver lousa e esquema da aula";
        if (pointsCount > 0) {
            return base + " (" + pointsCount + (pointsCount == 1 ? " ponto)" : " pontos)");
        }
        if (hasIllustration) {
            return base + " (com audiodescrição)";
        }
        return base;
    }

    static String boardOpenedAnnouncement(String title, int pointsCount, boolean hasIllustration) {
        String safeTitle = title == null || title.trim().isEmpty() ? "Anotações da aula" : title.trim();
        StringBuilder sb = new StringBuilder("Resumo da lousa aberto: ").append(safeTitle).append(". ");
        if (pointsCount > 0) {
            sb.append(pointsCount).append(pointsCount == 1 ? " ponto-chave." : " pontos-chave.");
        }
        if (hasIllustration) {
            if (pointsCount > 0) sb.append(' ');
            sb.append("Inclui esquema com audiodescrição.");
        }
        return sb.toString().trim();
    }

    static String boardPointContentDescription(int index, int total, String pointText) {
        int safeTotal = Math.max(1, total);
        int safePos = Math.max(1, Math.min(index + 1, safeTotal));
        String clean = pointText == null ? "" : pointText.trim().replaceFirst("^[•\\-*]+\\s*", "");
        return "Ponto " + safePos + " de " + safeTotal + ": " + clean;
    }

    static String formatBoardForSpeechAndCopy(String title, java.util.List<String> points, String highlight) {
        StringBuilder sb = new StringBuilder();
        String safeTitle = title == null || title.trim().isEmpty() ? "Resumo na lousa" : title.trim();
        sb.append(safeTitle);
        if (points != null && !points.isEmpty()) {
            int n = 1;
            for (String p : points) {
                if (p == null) continue;
                String clean = p.trim().replaceFirst("^[•\\-*]+\\s*", "");
                if (clean.isEmpty()) continue;
                sb.append('\n').append(n++).append(". ").append(clean);
            }
        }
        if (highlight != null && !highlight.trim().isEmpty()) {
            sb.append("\nDestaque: ").append(highlight.trim());
        }
        return sb.toString().trim();
    }
}
