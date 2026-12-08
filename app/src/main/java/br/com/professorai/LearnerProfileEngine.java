package br.com.professorai;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class LearnerProfileEngine {
    private static final int MAX_STRUGGLE_TOPICS = 10;
    private static final int MAX_MASTERED_TOPICS = 15;
    private static final int MAX_NOTES = 5;

    private static final Pattern INFORMAL_PATTERN = Pattern.compile(
        "\\b(mano|tipo|ne|ta|beleza|massa|show|cara|vc|pq|blz|uai|como assim|pra caramba)\\b"
    );
    private static final Pattern FORMAL_PATTERN = Pattern.compile(
        "\\b(poderia|gostaria|portanto|conforme|entretanto|prezado|solicitaria)\\b"
    );
    private static final Pattern CONFUSION_PATTERN = Pattern.compile(
        "(nao entendi|confus[oa]|dificil|explica de novo|travou|perdid[oa]|nao consegui)"
    );

    static final class LearnerProfile {
        int totalMessages;
        int dictatedMessages;
        int informalHits;
        int formalHits;
        int totalWords;
        int difficultyCount;
        int completedLessonsCount;
        final List<String> struggleTopics;
        final List<String> masteredTopics;
        final List<String> recentTeacherNotes;

        LearnerProfile() {
            this(0, 0, 0, 0, 0, 0, 0,
                new ArrayList<String>(),
                new ArrayList<String>(),
                new ArrayList<String>());
        }

        LearnerProfile(int totalMessages, int dictatedMessages, int informalHits, int formalHits,
                int totalWords, int difficultyCount, int completedLessonsCount,
                List<String> struggleTopics, List<String> masteredTopics,
                List<String> recentTeacherNotes) {
            this.totalMessages = Math.max(0, totalMessages);
            this.dictatedMessages = Math.max(0, dictatedMessages);
            this.informalHits = Math.max(0, informalHits);
            this.formalHits = Math.max(0, formalHits);
            this.totalWords = Math.max(0, totalWords);
            this.difficultyCount = Math.max(0, difficultyCount);
            this.completedLessonsCount = Math.max(0, completedLessonsCount);
            this.struggleTopics = new ArrayList<>(struggleTopics);
            this.masteredTopics = new ArrayList<>(masteredTopics);
            this.recentTeacherNotes = new ArrayList<>(recentTeacherNotes);
        }

        void recordStudentTurn(String message, boolean dictated, String topic) {
            if (message == null || message.trim().isEmpty()) return;
            totalMessages++;
            if (dictated) dictatedMessages++;

            String norm = normalize(message);
            String[] words = norm.split("\\s+");
            totalWords += words.length;

            if (INFORMAL_PATTERN.matcher(norm).find()) {
                informalHits++;
            }
            if (FORMAL_PATTERN.matcher(norm).find()) {
                formalHits++;
            }
            if (CONFUSION_PATTERN.matcher(norm).find()) {
                difficultyCount++;
                if (topic != null && !topic.trim().isEmpty()) {
                    addBoundedUnique(struggleTopics, topic.trim(), MAX_STRUGGLE_TOPICS);
                }
            }
        }

        void recordDifficulty(String topic) {
            difficultyCount++;
            if (topic != null && !topic.trim().isEmpty()) {
                addBoundedUnique(struggleTopics, topic.trim(), MAX_STRUGGLE_TOPICS);
            }
        }

        void recordLessonCompleted(String topic) {
            completedLessonsCount++;
            if (topic != null && !topic.trim().isEmpty()) {
                String clean = topic.trim();
                addBoundedUnique(masteredTopics, clean, MAX_MASTERED_TOPICS);
                struggleTopics.remove(clean);
            }
        }

        void recordTeacherInsight(String note) {
            if (note == null || note.trim().isEmpty()) return;
            addBoundedUnique(recentTeacherNotes, note.trim(), MAX_NOTES);
        }

        boolean prefersVoice() {
            return totalMessages >= 2 && (dictatedMessages * 2) >= totalMessages;
        }

        String speechStyleKey() {
            if (informalHits > formalHits && informalHits >= 1) {
                return "descontraido_cotidiano";
            }
            if (totalMessages > 0) {
                double avgWords = totalWords / (double) totalMessages;
                if (avgWords <= 7.0) {
                    return "curto_e_direto";
                }
                if (avgWords >= 22.0) {
                    return "detalhado_reflexivo";
                }
            }
            return "equilibrado";
        }

        String speechStyleDescription() {
            String key = speechStyleKey();
            if ("descontraido_cotidiano".equals(key)) {
                return "Descontraído e cotidiano (espere acolhimento leve e exemplos próximos do dia a dia)";
            }
            if ("curto_e_direto".equals(key)) {
                return "Objetivo e direto (prefere explicações enxutas e perguntas rápidas)";
            }
            if ("detalhado_reflexivo".equals(key)) {
                return "Detalhado e reflexivo (gosta de argumentar e explorar o porquê das ideias)";
            }
            return "Equilibrado (linguagem escolar clara e dialogada)";
        }

        String learningPaceKey() {
            if (difficultyCount > completedLessonsCount && difficultyCount >= 1) {
                return "reforco_calmo";
            }
            if (completedLessonsCount >= 3 && difficultyCount == 0) {
                return "acelerado";
            }
            return "ritmo_regular";
        }

        String learningPaceDescription() {
            String key = learningPaceKey();
            if ("reforco_calmo".equals(key)) {
                return "Reforço calmo (dar passos bem pequenos, mais analogias e confirmar cada etapa)";
            }
            if ("acelerado".equals(key)) {
                return "Ritmo consistente (avança bem dentro do mesmo ano escolar, respeitando a série atual)";
            }
            return "Ritmo regular (explicação passo a passo com prática mediada)";
        }

        JSONObject toServerJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("speechStyleKey", speechStyleKey());
                obj.put("speechStyleDescription", speechStyleDescription());
                obj.put("learningPaceKey", learningPaceKey());
                obj.put("learningPaceDescription", learningPaceDescription());
                obj.put("prefersVoice", prefersVoice());
                obj.put("completedLessonsCount", completedLessonsCount);
                obj.put("difficultyCount", difficultyCount);
                obj.put("struggleTopics", new JSONArray(struggleTopics));
                obj.put("masteredTopics", new JSONArray(masteredTopics));
                obj.put("recentTeacherNotes", new JSONArray(recentTeacherNotes));
            } catch (JSONException ignored) {}
            return obj;
        }

        String toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("totalMessages", totalMessages);
                obj.put("dictatedMessages", dictatedMessages);
                obj.put("informalHits", informalHits);
                obj.put("formalHits", formalHits);
                obj.put("totalWords", totalWords);
                obj.put("difficultyCount", difficultyCount);
                obj.put("completedLessonsCount", completedLessonsCount);
                obj.put("struggleTopics", new JSONArray(struggleTopics));
                obj.put("masteredTopics", new JSONArray(masteredTopics));
                obj.put("recentTeacherNotes", new JSONArray(recentTeacherNotes));
            } catch (JSONException ignored) {}
            return obj.toString();
        }
    }

    private LearnerProfileEngine() {}

    static LearnerProfile fromJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return new LearnerProfile();
        try {
            JSONObject obj = new JSONObject(raw);
            return new LearnerProfile(
                obj.optInt("totalMessages", 0),
                obj.optInt("dictatedMessages", 0),
                obj.optInt("informalHits", 0),
                obj.optInt("formalHits", 0),
                obj.optInt("totalWords", 0),
                obj.optInt("difficultyCount", 0),
                obj.optInt("completedLessonsCount", 0),
                readStringList(obj.optJSONArray("struggleTopics"), MAX_STRUGGLE_TOPICS),
                readStringList(obj.optJSONArray("masteredTopics"), MAX_MASTERED_TOPICS),
                readStringList(obj.optJSONArray("recentTeacherNotes"), MAX_NOTES)
            );
        } catch (JSONException ignored) {
            return new LearnerProfile();
        }
    }

    private static List<String> readStringList(JSONArray arr, int cap) {
        List<String> list = new ArrayList<>();
        if (arr == null) return list;
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            String item = arr.optString(i, "").trim();
            if (!item.isEmpty() && seen.add(item)) {
                list.add(item);
                if (list.size() >= cap) break;
            }
        }
        return list;
    }

    private static void addBoundedUnique(List<String> target, String item, int cap) {
        target.remove(item);
        target.add(0, item);
        while (target.size() > cap) {
            target.remove(target.size() - 1);
        }
    }

    private static String normalize(String raw) {
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
            .toLowerCase(Locale.ROOT);
    }
}
