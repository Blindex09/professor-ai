package br.com.professorai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class TeacherFaculty {
    static final class TeacherProfile {
        final String id;
        final String name;
        final String subjectName;
        final String gender;
        final int voiceSlot;
        final float pitchOffset;
        final float rateMultiplier;
        final String styleSummary;

        TeacherProfile(String id, String name, String subjectName, String gender,
                int voiceSlot, float pitchOffset, float rateMultiplier, String styleSummary) {
            this.id = id;
            this.name = name;
            this.subjectName = subjectName;
            this.gender = gender;
            this.voiceSlot = voiceSlot;
            this.pitchOffset = pitchOffset;
            this.rateMultiplier = rateMultiplier;
            this.styleSummary = styleSummary;
        }
    }

    static final TeacherProfile FALLBACK = new TeacherProfile(
        "professor-ai",
        "Professor AI",
        "Estudos Escolares",
        "male",
        0,
        0.0f,
        1.0f,
        "Mediação escolar acolhedora e passo a passo."
    );

    private static final String[] FEMALE_HINTS = {
        "female", "maria", "luciana", "vitoria", "camila", "francisca", "fernanda", "raquel", "thalita", "pt-br-x-ptd", "pt-br-x-afs"
    };
    private static final String[] MALE_HINTS = {
        "male", "cadu", "edresson", "faber", "jeff", "facundia", "daniel", "ricardo", "felipe", "antonio", "pt-br-x-pte", "pt-br-x-ptf"
    };

    private static final Map<String, TeacherProfile> BY_SUBJECT;

    static {
        Map<String, TeacherProfile> map = new LinkedHashMap<>();
        register(map, new TeacherProfile(
            "helena", "Professora Helena", "Língua Portuguesa", "female", 0, 0.04f, 0.98f,
            "Leitura atenta, interpretação e clareza na língua."
        ));
        register(map, new TeacherProfile(
            "helena", "Professora Helena", "Língua Portuguesa e Literatura", "female", 0, 0.04f, 0.98f,
            "Leitura crítica, literatura e argumentação."
        ));
        register(map, new TeacherProfile(
            "renata", "Professora Renata", "Redação", "female", 1, 0.08f, 1.00f,
            "Estrutura dissertativa, repertório e revisão objetiva."
        ));
        register(map, new TeacherProfile(
            "carlos", "Professor Carlos", "Matemática", "male", 2, -0.10f, 0.96f,
            "Contas passo a passo e raciocínio lógico paciente."
        ));
        register(map, new TeacherProfile(
            "clara", "Professora Clara", "Ciências", "female", 3, 0.06f, 1.02f,
            "Descoberta científica ligada ao cotidiano."
        ));
        register(map, new TeacherProfile(
            "beatriz", "Professora Beatriz", "Biologia", "female", 4, 0.02f, 1.00f,
            "Processos da vida explicados com descrições claras."
        ));
        register(map, new TeacherProfile(
            "eduardo", "Professor Eduardo", "Física", "male", 5, -0.06f, 1.02f,
            "Fenômenos físicos práticos e unidades conferidas."
        ));
        register(map, new TeacherProfile(
            "marcelo", "Professor Marcelo", "Química", "male", 6, -0.12f, 0.97f,
            "Matéria e reações traduzidas em fala simples."
        ));
        register(map, new TeacherProfile(
            "antonio", "Professor Antônio", "História", "male", 7, -0.14f, 0.95f,
            "Contexto histórico narrado com análise de fatos."
        ));
        register(map, new TeacherProfile(
            "mariana", "Professora Mariana", "Geografia", "female", 8, 0.05f, 1.00f,
            "Território, mapas descritos e geopolítica atual."
        ));
        register(map, new TeacherProfile(
            "sergio", "Professor Sérgio", "Filosofia", "male", 9, -0.11f, 0.94f,
            "Diálogo socrático e reflexão ética."
        ));
        register(map, new TeacherProfile(
            "patricia", "Professora Patrícia", "Sociologia", "female", 10, 0.03f, 0.99f,
            "Sociedade, cultura e cidadania em debate."
        ));
        register(map, new TeacherProfile(
            "lucas", "Professor Lucas", "Língua Inglesa", "male", 11, -0.04f, 1.02f,
            "Prática comunicativa e leitura em inglês."
        ));
        register(map, new TeacherProfile(
            "camila", "Professora Camila", "Língua Espanhola", "female", 12, 0.10f, 1.02f,
            "Espanhol sem armadilhas de falsos cognatos."
        ));
        register(map, new TeacherProfile(
            "sofia", "Professora Sofia", "Arte", "female", 13, 0.09f, 0.97f,
            "Expressão artística com descrições sensoriais."
        ));
        register(map, new TeacherProfile(
            "bruno", "Professor Bruno", "Educação Física", "male", 14, -0.05f, 1.04f,
            "Movimento, saúde, esportes e inclusão."
        ));
        BY_SUBJECT = Collections.unmodifiableMap(map);
    }

    private TeacherFaculty() {}

    private static void register(Map<String, TeacherProfile> map, TeacherProfile profile) {
        map.put(profile.subjectName, profile);
    }

    static TeacherProfile forSubject(String subjectName) {
        if (subjectName == null || subjectName.trim().isEmpty()) {
            return FALLBACK;
        }
        TeacherProfile profile = BY_SUBJECT.get(subjectName.trim());
        return profile != null ? profile : FALLBACK;
    }

    static float effectivePitch(float basePitch, TeacherProfile teacher, boolean distinctVoices) {
        if (!distinctVoices || teacher == null) {
            return clamp(basePitch, 0.75f, 1.30f);
        }
        return clamp(basePitch + teacher.pitchOffset, 0.75f, 1.30f);
    }

    static float effectiveRate(float baseRate, TeacherProfile teacher, boolean distinctVoices) {
        if (!distinctVoices || teacher == null) {
            return clamp(baseRate, 0.75f, 1.70f);
        }
        return clamp(baseRate * teacher.rateMultiplier, 0.75f, 1.70f);
    }

    static boolean isHighQualityNetworkVoice(String voiceName) {
        if (voiceName == null || voiceName.isEmpty()) return false;
        String lower = voiceName.toLowerCase(Locale.ROOT);
        return lower.contains("network")
            || lower.contains("neural")
            || lower.contains("wavenet")
            || lower.contains("studio");
    }

    static int selectVoiceIndex(List<String> availableVoiceNames, TeacherProfile teacher) {
        if (availableVoiceNames == null || availableVoiceNames.isEmpty() || teacher == null) {
            return -1;
        }
        int total = availableVoiceNames.size();
        String[] hints = "female".equalsIgnoreCase(teacher.gender) ? FEMALE_HINTS : MALE_HINTS;
        List<Integer> networkPreferred = new ArrayList<>();
        List<Integer> networkAny = new ArrayList<>();
        List<Integer> preferredIndices = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            String raw = availableVoiceNames.get(i);
            if (raw == null) continue;
            String lower = raw.toLowerCase(Locale.ROOT);
            boolean isNetwork = isHighQualityNetworkVoice(lower);
            boolean matchesGender = false;
            for (String hint : hints) {
                if (lower.contains(hint)) {
                    matchesGender = true;
                    break;
                }
            }
            if (isNetwork && matchesGender) {
                networkPreferred.add(i);
            }
            if (isNetwork) {
                networkAny.add(i);
            }
            if (matchesGender) {
                preferredIndices.add(i);
            }
        }
        if (!networkPreferred.isEmpty()) {
            return networkPreferred.get(Math.abs(teacher.voiceSlot) % networkPreferred.size());
        }
        if (!networkAny.isEmpty()) {
            return networkAny.get(Math.abs(teacher.voiceSlot) % networkAny.size());
        }
        if (!preferredIndices.isEmpty()) {
            return preferredIndices.get(Math.abs(teacher.voiceSlot) % preferredIndices.size());
        }
        return Math.abs(teacher.voiceSlot) % total;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
