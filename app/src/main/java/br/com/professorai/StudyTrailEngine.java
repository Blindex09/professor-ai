package br.com.professorai;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class StudyTrailEngine {
    static final int[] DAILY_MINUTES_OPTIONS = { 15, 30, 45, 60 };
    static final String[] GOAL_KEYS = { "escola", "base", "prova" };
    static final String[] GOAL_LABELS = {
        "Acompanhar a escola",
        "Reforçar base",
        "Preparar para prova"
    };

    static final String STAGE_EXPLICACAO = "explicacao";
    static final String STAGE_PRATICA = "pratica";
    static final String STAGE_EXERCICIO = "exercicio";
    static final String STAGE_REVISAO = "revisao";

    static final String STATUS_PENDING = "pending";
    static final String STATUS_COMPLETED = "completed";
    static final String STATUS_NEEDS_REVIEW = "needs_review";

    static final class TrailStep {
        final String id;
        final int subjectIndex;
        final String subjectName;
        final String lessonTopic;
        final String stage;
        String status;
        final boolean isReview;

        TrailStep(String id, int subjectIndex, String subjectName,
                String lessonTopic, String stage, String status, boolean isReview) {
            this.id = id;
            this.subjectIndex = subjectIndex;
            this.subjectName = subjectName;
            this.lessonTopic = lessonTopic;
            this.stage = stage;
            this.status = status;
            this.isReview = isReview;
        }
    }

    static final class SubjectProgress {
        final String subjectName;
        final int completed;
        final int total;

        SubjectProgress(String subjectName, int completed, int total) {
            this.subjectName = subjectName;
            this.completed = completed;
            this.total = total;
        }
    }

    static final class TrailState {
        final int gradeIndex;
        final List<Integer> selectedSubjectIndices;
        final int dailyMinutes;
        final int goalIndex;
        final List<TrailStep> steps;
        private int reviewCounter;

        TrailState(int gradeIndex, List<Integer> selectedSubjectIndices,
                int dailyMinutes, int goalIndex, List<TrailStep> steps, int reviewCounter) {
            this.gradeIndex = gradeIndex;
            this.selectedSubjectIndices = new ArrayList<>(selectedSubjectIndices);
            this.dailyMinutes = normalizeDailyMinutes(dailyMinutes);
            this.goalIndex = clampGoalIndex(goalIndex);
            this.steps = new ArrayList<>(steps);
            this.reviewCounter = Math.max(0, reviewCounter);
        }

        TrailStep findStep(String stepId) {
            if (stepId == null || stepId.trim().isEmpty()) return null;
            for (TrailStep step : steps) {
                if (stepId.equals(step.id)) return step;
            }
            return null;
        }

        TrailStep previousStep(String stepId) {
            if (stepId == null || stepId.trim().isEmpty()) return null;
            for (int i = 0; i < steps.size(); i++) {
                if (stepId.equals(steps.get(i).id)) {
                    return i > 0 ? steps.get(i - 1) : null;
                }
            }
            return null;
        }

        TrailStep nextStep() {
            for (TrailStep step : steps) {
                if (step.isReview && STATUS_PENDING.equals(step.status)) {
                    return step;
                }
            }
            for (TrailStep step : steps) {
                if (STATUS_PENDING.equals(step.status)) {
                    return step;
                }
            }
            return null;
        }

        int activeSubjectIndex() {
            TrailStep next = nextStep();
            return next != null ? next.subjectIndex : -1;
        }

        String activeSubjectName() {
            TrailStep next = nextStep();
            return next != null ? next.subjectName : "";
        }

        boolean isSubjectCompleted(int subjectIndex) {
            boolean hasAny = false;
            for (TrailStep step : steps) {
                if (step.subjectIndex == subjectIndex) {
                    hasAny = true;
                    if (!STATUS_COMPLETED.equals(step.status)) {
                        return false;
                    }
                }
            }
            return hasAny;
        }

        boolean isSubjectUnlocked(int subjectIndex) {
            return isSubjectCompleted(subjectIndex) || subjectIndex == activeSubjectIndex();
        }

        boolean isStepUnlocked(String stepId) {
            TrailStep step = findStep(stepId);
            if (step == null) return false;
            if (STATUS_COMPLETED.equals(step.status) || STATUS_NEEDS_REVIEW.equals(step.status)) {
                return true;
            }
            TrailStep next = nextStep();
            return next != null && next.id.equals(step.id);
        }

        List<TrailStep> searchVisitedSteps(String query) {
            String normalizedQuery = normalizeText(query);
            TrailStep next = nextStep();
            List<TrailStep> matches = new ArrayList<>();
            for (TrailStep step : steps) {
                boolean visitedOrCurrent = STATUS_COMPLETED.equals(step.status)
                    || STATUS_NEEDS_REVIEW.equals(step.status)
                    || (next != null && next.id.equals(step.id));
                if (!visitedOrCurrent) continue;
                if (normalizedQuery.isEmpty()
                    || normalizeText(step.subjectName).contains(normalizedQuery)
                    || normalizeText(step.lessonTopic).contains(normalizedQuery)
                    || normalizeText(stageLabel(step.stage)).contains(normalizedQuery)) {
                    matches.add(step);
                }
            }
            return matches;
        }

        List<TrailStep> todayPlan() {
            int activeSubj = activeSubjectIndex();
            if (activeSubj < 0) return new ArrayList<>();
            int limit = stepsPerDay(dailyMinutes);
            List<TrailStep> plan = new ArrayList<>();
            for (TrailStep step : steps) {
                if (step.subjectIndex == activeSubj && step.isReview && STATUS_PENDING.equals(step.status)) {
                    plan.add(step);
                    if (plan.size() >= limit) return plan;
                }
            }
            for (TrailStep step : steps) {
                if (step.subjectIndex == activeSubj && !step.isReview && STATUS_PENDING.equals(step.status)) {
                    plan.add(step);
                    if (plan.size() >= limit) return plan;
                }
            }
            return plan;
        }

        boolean completeStep(String stepId) {
            TrailStep step = findStep(stepId);
            if (step == null) return false;
            step.status = STATUS_COMPLETED;
            if (step.isReview) {
                for (TrailStep other : steps) {
                    if (STATUS_NEEDS_REVIEW.equals(other.status)
                        && other.subjectIndex == step.subjectIndex
                        && other.lessonTopic.equals(step.lessonTopic)) {
                        other.status = STATUS_COMPLETED;
                    }
                }
            }
            return true;
        }

        TrailStep markDifficultyAndAdapt(String stepId) {
            int idx = indexOfStep(stepId);
            if (idx < 0) return null;
            TrailStep target = steps.get(idx);
            target.status = STATUS_NEEDS_REVIEW;

            for (TrailStep existing : steps) {
                if (existing.isReview
                    && STATUS_PENDING.equals(existing.status)
                    && existing.subjectIndex == target.subjectIndex
                    && existing.lessonTopic.equals(target.lessonTopic)) {
                    return existing;
                }
            }

            reviewCounter++;
            TrailStep reviewStep = new TrailStep(
                "rev-" + reviewCounter,
                target.subjectIndex,
                target.subjectName,
                target.lessonTopic,
                STAGE_REVISAO,
                STATUS_PENDING,
                true
            );
            steps.add(idx + 1, reviewStep);
            return reviewStep;
        }

        int completedCount() {
            int count = 0;
            for (TrailStep step : steps) {
                if (STATUS_COMPLETED.equals(step.status)) count++;
            }
            return count;
        }

        int totalCount() {
            return steps.size();
        }

        int progressPercent() {
            if (steps.isEmpty()) return 0;
            return Math.round((completedCount() * 100.0f) / steps.size());
        }

        List<SubjectProgress> subjectProgress() {
            Map<String, int[]> counts = new LinkedHashMap<>();
            for (TrailStep step : steps) {
                int[] pair = counts.get(step.subjectName);
                if (pair == null) {
                    pair = new int[2];
                    counts.put(step.subjectName, pair);
                }
                pair[1]++;
                if (STATUS_COMPLETED.equals(step.status)) {
                    pair[0]++;
                }
            }
            List<SubjectProgress> list = new ArrayList<>();
            for (Map.Entry<String, int[]> entry : counts.entrySet()) {
                list.add(new SubjectProgress(entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
            }
            return list;
        }

        List<String> completedTopics() {
            LinkedHashSet<String> topics = new LinkedHashSet<>();
            for (TrailStep step : steps) {
                if (STATUS_COMPLETED.equals(step.status)) {
                    topics.add(step.subjectName + ": " + step.lessonTopic);
                }
            }
            return new ArrayList<>(topics);
        }

        List<String> difficultyTopics() {
            LinkedHashSet<String> topics = new LinkedHashSet<>();
            for (TrailStep step : steps) {
                if (STATUS_NEEDS_REVIEW.equals(step.status)
                    || (step.isReview && STATUS_PENDING.equals(step.status))) {
                    topics.add(step.subjectName + ": " + step.lessonTopic);
                }
            }
            return new ArrayList<>(topics);
        }

        private int indexOfStep(String stepId) {
            if (stepId == null || stepId.trim().isEmpty()) return -1;
            for (int i = 0; i < steps.size(); i++) {
                if (stepId.equals(steps.get(i).id)) return i;
            }
            return -1;
        }

        String toJson() {
            JSONObject root = new JSONObject();
            try {
                root.put("gradeIndex", gradeIndex);
                root.put("dailyMinutes", dailyMinutes);
                root.put("goalIndex", goalIndex);
                root.put("reviewCounter", reviewCounter);

                JSONArray subjArr = new JSONArray();
                for (Integer idx : selectedSubjectIndices) {
                    subjArr.put(idx.intValue());
                }
                root.put("selectedSubjectIndices", subjArr);

                JSONArray stepsArr = new JSONArray();
                for (TrailStep step : steps) {
                    JSONObject obj = new JSONObject();
                    obj.put("id", step.id);
                    obj.put("subjectIndex", step.subjectIndex);
                    obj.put("subjectName", step.subjectName);
                    obj.put("lessonTopic", step.lessonTopic);
                    obj.put("stage", step.stage);
                    obj.put("status", step.status);
                    obj.put("isReview", step.isReview);
                    stepsArr.put(obj);
                }
                root.put("steps", stepsArr);
            } catch (JSONException ignored) {}
            return root.toString();
        }
    }

    private StudyTrailEngine() {}

    private static String normalizeText(String raw) {
        if (raw == null) return "";
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
            .toLowerCase(Locale.ROOT);
    }

    static int normalizeDailyMinutes(int minutes) {
        for (int option : DAILY_MINUTES_OPTIONS) {
            if (option == minutes) return option;
        }
        return 30;
    }

    static int stepsPerDay(int minutes) {
        switch (normalizeDailyMinutes(minutes)) {
            case 15: return 1;
            case 45: return 3;
            case 60: return 4;
            case 30:
            default: return 2;
        }
    }

    static int clampGoalIndex(int goalIndex) {
        if (goalIndex < 0 || goalIndex >= GOAL_KEYS.length) return 0;
        return goalIndex;
    }

    static String goalLabelAt(int goalIndex) {
        return GOAL_LABELS[clampGoalIndex(goalIndex)];
    }

    static String stageLabel(String stage) {
        if (STAGE_PRATICA.equals(stage)) return "Prática guiada";
        if (STAGE_EXERCICIO.equals(stage)) return "Exercício";
        if (STAGE_REVISAO.equals(stage)) return "Revisão guiada";
        return "Explicação";
    }

    static String promptForStep(TrailStep step) {
        if (step == null) return "";
        if (STAGE_PRATICA.equals(step.stage)) {
            return "Na trilha de " + step.subjectName + ", conduza agora a prática guiada sobre: "
                + step.lessonTopic + ".";
        }
        if (STAGE_EXERCICIO.equals(step.stage)) {
            return "Na trilha de " + step.subjectName + ", proponha um exercício de fixação sobre: "
                + step.lessonTopic + " e aguarde minha resposta.";
        }
        if (STAGE_REVISAO.equals(step.stage)) {
            return "Tive dificuldade antes em " + step.lessonTopic + " (" + step.subjectName
                + "). Faça uma revisão adaptativa bem simples, com outro exemplo do dia a dia e uma pergunta rápida.";
        }
        return "Inicie na trilha a explicação sobre: " + step.lessonTopic + ".";
    }

    static TrailState generate(int gradeIndex, List<Integer> subjectIndices,
            int dailyMinutes, int goalIndex) {
        SchoolCurriculum.Subject[] allSubjects = SchoolCurriculum.subjectsForGrade(gradeIndex);
        if (allSubjects.length == 0) {
            return null;
        }

        LinkedHashSet<Integer> validIndices = new LinkedHashSet<>();
        if (subjectIndices != null) {
            for (Integer idx : subjectIndices) {
                if (idx != null && idx >= 0 && idx < allSubjects.length) {
                    validIndices.add(idx);
                }
            }
        }
        if (validIndices.isEmpty()) {
            validIndices.add(0);
            if (allSubjects.length > 1) validIndices.add(1);
        }

        List<Integer> orderedSubjects = new ArrayList<>(validIndices);
        int safeGoal = clampGoalIndex(goalIndex);
        String goalKey = GOAL_KEYS[safeGoal];
        String[] stagesForGoal;
        if ("base".equals(goalKey)) {
            stagesForGoal = new String[] { STAGE_EXPLICACAO, STAGE_PRATICA, STAGE_REVISAO, STAGE_EXERCICIO };
        } else if ("prova".equals(goalKey)) {
            stagesForGoal = new String[] { STAGE_EXPLICACAO, STAGE_EXERCICIO };
        } else {
            stagesForGoal = new String[] { STAGE_EXPLICACAO, STAGE_PRATICA, STAGE_EXERCICIO };
        }

        int lessonCapPerSubject = orderedSubjects.size() == 1 ? 5 : 3;
        List<TrailStep> generated = new ArrayList<>();
        int stepCounter = 1;
        for (Integer subjIdx : orderedSubjects) {
            SchoolCurriculum.Subject subj = allSubjects[subjIdx];
            int cap = Math.min(subj.lessons.length, lessonCapPerSubject);
            for (int lessonPos = 0; lessonPos < cap; lessonPos++) {
                String topic = subj.lessons[lessonPos];
                for (String stage : stagesForGoal) {
                    generated.add(new TrailStep(
                        "step-" + (stepCounter++),
                        subjIdx,
                        subj.name,
                        topic,
                        stage,
                        STATUS_PENDING,
                        STAGE_REVISAO.equals(stage)
                    ));
                }
            }
        }

        return new TrailState(
            gradeIndex,
            orderedSubjects,
            normalizeDailyMinutes(dailyMinutes),
            safeGoal,
            generated,
            0
        );
    }

    static TrailState fromServerSteps(int gradeIndex, List<Integer> subjectIndices,
            int dailyMinutes, int goalIndex, JSONArray stepsArray) {
        SchoolCurriculum.Subject[] allSubjects = SchoolCurriculum.subjectsForGrade(gradeIndex);
        if (allSubjects.length == 0 || stepsArray == null || stepsArray.length() == 0) {
            return null;
        }

        LinkedHashSet<Integer> validIndices = new LinkedHashSet<>();
        if (subjectIndices != null) {
            for (Integer idx : subjectIndices) {
                if (idx != null && idx >= 0 && idx < allSubjects.length) {
                    validIndices.add(idx);
                }
            }
        }

        List<TrailStep> parsed = new ArrayList<>();
        int stepCounter = 1;
        for (int i = 0; i < stepsArray.length(); i++) {
            JSONObject obj = stepsArray.optJSONObject(i);
            if (obj == null) continue;
            String rawSubject = obj.optString("subjectName", obj.optString("subject", "")).trim();
            int matchedSubjectIdx = -1;
            for (int s = 0; s < allSubjects.length; s++) {
                if (allSubjects[s].name.equalsIgnoreCase(rawSubject)) {
                    matchedSubjectIdx = s;
                    break;
                }
            }
            if (matchedSubjectIdx < 0) continue;

            String topic = obj.optString("lessonTopic", obj.optString("topic", "")).trim();
            if (topic.isEmpty()) continue;

            String rawStage = obj.optString("stage", STAGE_EXPLICACAO).trim();
            String stage = STAGE_EXPLICACAO;
            if (STAGE_PRATICA.equalsIgnoreCase(rawStage)) stage = STAGE_PRATICA;
            else if (STAGE_EXERCICIO.equalsIgnoreCase(rawStage)) stage = STAGE_EXERCICIO;
            else if (STAGE_REVISAO.equalsIgnoreCase(rawStage)) stage = STAGE_REVISAO;

            validIndices.add(matchedSubjectIdx);
            parsed.add(new TrailStep(
                "step-" + (stepCounter++),
                matchedSubjectIdx,
                allSubjects[matchedSubjectIdx].name,
                topic,
                stage,
                STATUS_PENDING,
                STAGE_REVISAO.equals(stage)
            ));
        }

        if (parsed.isEmpty()) {
            return null;
        }

        List<Integer> orderedIndices = new ArrayList<>(validIndices);
        List<TrailStep> grouped = new ArrayList<>();
        int orderedCounter = 1;
        for (Integer subjIdx : orderedIndices) {
            for (TrailStep candidate : parsed) {
                if (candidate.subjectIndex == subjIdx.intValue()) {
                    grouped.add(new TrailStep(
                        "step-" + (orderedCounter++),
                        candidate.subjectIndex,
                        candidate.subjectName,
                        candidate.lessonTopic,
                        candidate.stage,
                        candidate.status,
                        candidate.isReview
                    ));
                }
            }
        }

        return new TrailState(
            gradeIndex,
            orderedIndices,
            normalizeDailyMinutes(dailyMinutes),
            clampGoalIndex(goalIndex),
            grouped,
            0
        );
    }

    static TrailState fromJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(raw);
            int gradeIndex = root.optInt("gradeIndex", -1);
            SchoolCurriculum.Subject[] allSubjects = SchoolCurriculum.subjectsForGrade(gradeIndex);
            if (allSubjects.length == 0) return null;

            int dailyMinutes = normalizeDailyMinutes(root.optInt("dailyMinutes", 30));
            int goalIndex = clampGoalIndex(root.optInt("goalIndex", 0));
            int reviewCounter = root.optInt("reviewCounter", 0);

            List<Integer> selected = new ArrayList<>();
            JSONArray subjArr = root.optJSONArray("selectedSubjectIndices");
            if (subjArr != null) {
                for (int i = 0; i < subjArr.length(); i++) {
                    int idx = subjArr.optInt(i, -1);
                    if (idx >= 0 && idx < allSubjects.length && !selected.contains(idx)) {
                        selected.add(idx);
                    }
                }
            }

            List<TrailStep> steps = new ArrayList<>();
            JSONArray stepsArr = root.optJSONArray("steps");
            if (stepsArr != null) {
                for (int i = 0; i < stepsArr.length(); i++) {
                    JSONObject obj = stepsArr.optJSONObject(i);
                    if (obj == null) continue;
                    int sIdx = obj.optInt("subjectIndex", -1);
                    if (sIdx < 0 || sIdx >= allSubjects.length) continue;
                    String id = obj.optString("id", "").trim();
                    String subjectName = allSubjects[sIdx].name;
                    String topic = obj.optString("lessonTopic", "").trim();
                    String stage = obj.optString("stage", STAGE_EXPLICACAO).trim();
                    String status = obj.optString("status", STATUS_PENDING).trim();
                    boolean isReview = obj.optBoolean("isReview", STAGE_REVISAO.equals(stage));
                    if (id.isEmpty() || topic.isEmpty()) continue;
                    steps.add(new TrailStep(id, sIdx, subjectName, topic, stage, status, isReview));
                }
            }
            if (steps.isEmpty()) return null;
            return new TrailState(gradeIndex, selected, dailyMinutes, goalIndex, steps, reviewCounter);
        } catch (JSONException ignored) {
            return null;
        }
    }
}
