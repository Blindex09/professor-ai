package br.com.professorai;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class LessonHistoryStore {
    private static final int MAX_RECORDS = 40;

    static final class LessonRecord {
        final int gradeIndex;
        final int subjectIndex;
        final String subjectName;
        final String lessonTopic;
        final String mode;
        final String lastQuestion;
        final String lastAnswer;
        final boolean fromTrail;
        final long updatedAtMs;

        LessonRecord(int gradeIndex, int subjectIndex, String subjectName,
                String lessonTopic, String mode, String lastQuestion,
                String lastAnswer, boolean fromTrail, long updatedAtMs) {
            this.gradeIndex = gradeIndex;
            this.subjectIndex = subjectIndex;
            this.subjectName = subjectName == null ? "" : subjectName.trim();
            this.lessonTopic = lessonTopic == null ? "" : lessonTopic.trim();
            this.mode = "aula".equals(mode) ? "aula" : "duvida";
            this.lastQuestion = lastQuestion == null ? "" : lastQuestion.trim();
            this.lastAnswer = lastAnswer == null ? "" : lastAnswer.trim();
            this.fromTrail = fromTrail;
            this.updatedAtMs = updatedAtMs;
        }
    }

    static final class CurriculumMatch {
        final int subjectIndex;
        final String subjectName;
        final String lessonTopic;

        CurriculumMatch(int subjectIndex, String subjectName, String lessonTopic) {
            this.subjectIndex = subjectIndex;
            this.subjectName = subjectName;
            this.lessonTopic = lessonTopic;
        }
    }

    private LessonHistoryStore() {}

    static String normalizeSearch(String raw) {
        if (raw == null) return "";
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
            .toLowerCase(Locale.ROOT);
    }

    static List<LessonRecord> record(List<LessonRecord> existing, LessonRecord entry) {
        List<LessonRecord> updated = new ArrayList<>();
        if (entry == null) {
            if (existing != null) updated.addAll(existing);
            return updated;
        }
        updated.add(entry);
        String entryTopicNorm = normalizeSearch(entry.lessonTopic);
        if (existing != null) {
            for (LessonRecord item : existing) {
                if (item == null) continue;
                boolean sameKey = item.gradeIndex == entry.gradeIndex
                    && item.subjectIndex == entry.subjectIndex
                    && normalizeSearch(item.lessonTopic).equals(entryTopicNorm);
                if (!sameKey) {
                    updated.add(item);
                    if (updated.size() >= MAX_RECORDS) break;
                }
            }
        }
        return updated;
    }

    static List<LessonRecord> search(List<LessonRecord> records, int gradeIndex, String query) {
        List<LessonRecord> matches = new ArrayList<>();
        if (records == null || gradeIndex < 0) return matches;
        String normQuery = normalizeSearch(query);
        for (LessonRecord item : records) {
            if (item == null || item.gradeIndex != gradeIndex) continue;
            if (normQuery.isEmpty()
                || normalizeSearch(item.subjectName).contains(normQuery)
                || normalizeSearch(item.lessonTopic).contains(normQuery)
                || normalizeSearch(item.lastQuestion).contains(normQuery)
                || normalizeSearch(item.lastAnswer).contains(normQuery)) {
                matches.add(item);
            }
        }
        return matches;
    }

    static List<CurriculumMatch> searchCurriculum(int gradeIndex, String query) {
        List<CurriculumMatch> matches = new ArrayList<>();
        SchoolCurriculum.Subject[] subjects = SchoolCurriculum.subjectsForGrade(gradeIndex);
        if (subjects.length == 0) return matches;
        String normQuery = normalizeSearch(query);
        if (normQuery.isEmpty()) return matches;

        for (int s = 0; s < subjects.length; s++) {
            SchoolCurriculum.Subject subj = subjects[s];
            String normSubject = normalizeSearch(subj.name);
            boolean isOnlyFisicaInEdFisica = "fisica".equals(normQuery) && "educacao fisica".equals(normSubject);
            boolean subjectMatched = !isOnlyFisicaInEdFisica && normSubject.contains(normQuery);
            for (String lesson : subj.lessons) {
                if (subjectMatched || normalizeSearch(lesson).contains(normQuery)) {
                    matches.add(new CurriculumMatch(s, subj.name, lesson));
                }
            }
        }
        return matches;
    }

    static String toJson(List<LessonRecord> records) {
        JSONArray array = new JSONArray();
        if (records == null) return array.toString();
        for (LessonRecord item : records) {
            if (item == null) continue;
            try {
                JSONObject obj = new JSONObject();
                obj.put("gradeIndex", item.gradeIndex);
                obj.put("subjectIndex", item.subjectIndex);
                obj.put("subjectName", item.subjectName);
                obj.put("lessonTopic", item.lessonTopic);
                obj.put("mode", item.mode);
                obj.put("lastQuestion", item.lastQuestion);
                obj.put("lastAnswer", item.lastAnswer);
                obj.put("fromTrail", item.fromTrail);
                obj.put("updatedAtMs", item.updatedAtMs);
                array.put(obj);
            } catch (JSONException ignored) {}
        }
        return array.toString();
    }

    static List<LessonRecord> fromJson(String raw) {
        List<LessonRecord> records = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return records;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                int gradeIdx = obj.optInt("gradeIndex", -1);
                int subjIdx = obj.optInt("subjectIndex", -1);
                SchoolCurriculum.Subject validSubject = SchoolCurriculum.subjectAt(gradeIdx, subjIdx);
                if (validSubject == null) continue;

                String topic = obj.optString("lessonTopic", "").trim();
                String mode = obj.optString("mode", "duvida").trim();
                String lastQuestion = obj.optString("lastQuestion", "").trim();
                String lastAnswer = obj.optString("lastAnswer", "").trim();
                boolean fromTrail = obj.optBoolean("fromTrail", false);
                long updatedAtMs = obj.optLong("updatedAtMs", 0L);

                if (lastQuestion.isEmpty() && lastAnswer.isEmpty() && topic.isEmpty()) {
                    continue;
                }
                records.add(new LessonRecord(
                    gradeIdx,
                    subjIdx,
                    validSubject.name,
                    topic,
                    mode,
                    lastQuestion,
                    lastAnswer,
                    fromTrail,
                    updatedAtMs
                ));
                if (records.size() >= MAX_RECORDS) break;
            }
        } catch (JSONException ignored) {
            return new ArrayList<>();
        }
        return records;
    }
}
