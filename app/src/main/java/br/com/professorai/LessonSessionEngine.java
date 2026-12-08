package br.com.professorai;

import org.json.JSONException;
import org.json.JSONObject;

final class LessonSessionEngine {
    static final int STAGE_EXPLICACAO = 0;
    static final int STAGE_PRATICA = 1;
    static final int STAGE_EXERCICIO = 2;
    static final int STAGE_FECHAMENTO = 3;

    static final String[] STAGE_KEYS = {
        "explicacao",
        "pratica",
        "exercicio",
        "fechamento"
    };

    static final String[] STAGE_SHORT_LABELS = {
        "Explicação",
        "Prática",
        "Exercício",
        "Resumo"
    };

    static final String[] STAGE_FULL_TITLES = {
        "Explicação",
        "Prática guiada",
        "Exercício",
        "Resumo final"
    };

    static final class LessonSession {
        final int gradeIndex;
        final int subjectIndex;
        final String subjectName;
        final String lessonTopic;
        final String trailStepId;
        int currentStage;
        boolean explanationDelivered;
        boolean practicePromptDelivered;
        int practiceStudentReplies;
        boolean practiceFeedbackReceived;
        boolean exercisePromptDelivered;
        int exerciseStudentReplies;
        boolean exerciseFeedbackReceived;
        boolean closingDelivered;

        LessonSession(int gradeIndex, int subjectIndex, String subjectName,
                String lessonTopic, String trailStepId, int currentStage,
                boolean explanationDelivered, boolean practicePromptDelivered,
                int practiceStudentReplies, boolean practiceFeedbackReceived,
                boolean exercisePromptDelivered, int exerciseStudentReplies,
                boolean exerciseFeedbackReceived, boolean closingDelivered) {
            this.gradeIndex = gradeIndex;
            this.subjectIndex = subjectIndex;
            this.subjectName = subjectName == null ? "" : subjectName;
            this.lessonTopic = lessonTopic == null ? "" : lessonTopic;
            this.trailStepId = trailStepId == null ? "" : trailStepId;
            this.currentStage = clampStage(currentStage);
            this.explanationDelivered = explanationDelivered;
            this.practicePromptDelivered = practicePromptDelivered;
            this.practiceStudentReplies = Math.max(0, practiceStudentReplies);
            this.practiceFeedbackReceived = practiceFeedbackReceived;
            this.exercisePromptDelivered = exercisePromptDelivered;
            this.exerciseStudentReplies = Math.max(0, exerciseStudentReplies);
            this.exerciseFeedbackReceived = exerciseFeedbackReceived;
            this.closingDelivered = closingDelivered;
        }

        static LessonSession start(int gradeIndex, int subjectIndex, String subjectName,
                String lessonTopic, String trailStepId) {
            return new LessonSession(
                gradeIndex,
                subjectIndex,
                subjectName,
                lessonTopic,
                trailStepId,
                STAGE_EXPLICACAO,
                false,
                false,
                0,
                false,
                false,
                0,
                false,
                false
            );
        }

        String currentStageKey() {
            return STAGE_KEYS[clampStage(currentStage)];
        }

        String currentStageTitle() {
            return STAGE_FULL_TITLES[clampStage(currentStage)];
        }

        void recordStudentInteraction() {
            if (currentStage == STAGE_PRATICA) {
                practiceStudentReplies++;
            } else if (currentStage == STAGE_EXERCICIO) {
                exerciseStudentReplies++;
            }
        }

        void recordTeacherReply() {
            if (currentStage == STAGE_EXPLICACAO) {
                explanationDelivered = true;
            } else if (currentStage == STAGE_PRATICA) {
                practicePromptDelivered = true;
                if (practiceStudentReplies > 0) {
                    practiceFeedbackReceived = true;
                }
            } else if (currentStage == STAGE_EXERCICIO) {
                exercisePromptDelivered = true;
                if (exerciseStudentReplies > 0) {
                    exerciseFeedbackReceived = true;
                }
            } else if (currentStage == STAGE_FECHAMENTO) {
                closingDelivered = true;
            }
        }

        boolean canAdvanceToNextStage() {
            if (currentStage == STAGE_EXPLICACAO) {
                return explanationDelivered;
            }
            if (currentStage == STAGE_PRATICA) {
                return practiceStudentReplies >= 1 && practiceFeedbackReceived;
            }
            if (currentStage == STAGE_EXERCICIO) {
                return exerciseStudentReplies >= 1 && exerciseFeedbackReceived;
            }
            return false;
        }

        boolean advanceStage() {
            if (!canAdvanceToNextStage()) {
                return false;
            }
            currentStage++;
            return true;
        }

        boolean canGoBackStage() {
            return currentStage > STAGE_EXPLICACAO;
        }

        boolean previousStage() {
            if (!canGoBackStage()) {
                return false;
            }
            currentStage--;
            return true;
        }

        String previousStageTitle() {
            return canGoBackStage() ? STAGE_FULL_TITLES[clampStage(currentStage - 1)] : "";
        }

        String previousStagePrompt() {
            if (currentStage == STAGE_EXPLICACAO) {
                return "Vamos voltar para a explicação sobre " + lessonTopic
                    + ". Revise os pontos principais de forma simples e acolhedora.";
            }
            if (currentStage == STAGE_PRATICA) {
                return "Vamos voltar para a prática guiada sobre " + lessonTopic
                    + ". Faça mais uma pergunta guiada curta para eu treinar.";
            }
            if (currentStage == STAGE_EXERCICIO) {
                return "Vamos voltar para o exercício sobre " + lessonTopic
                    + ". Apresente ou retome um exercício para eu praticar.";
            }
            return promptForCurrentStage();
        }

        boolean canCompleteLesson() {
            return currentStage == STAGE_FECHAMENTO
                && explanationDelivered
                && practiceStudentReplies >= 1
                && practiceFeedbackReceived
                && exerciseStudentReplies >= 1
                && exerciseFeedbackReceived
                && closingDelivered;
        }

        String nextStageActionLabel() {
            return "Próximo";
        }

        String nextStageContentDescription() {
            if (currentStage == STAGE_EXPLICACAO) {
                return "Próximo: Prática guiada";
            }
            if (currentStage == STAGE_PRATICA) {
                return "Próximo: Exercício";
            }
            if (currentStage == STAGE_EXERCICIO) {
                return "Próximo: Resumo final";
            }
            return "Próximo: concluir aula e ir para a próxima";
        }

        String remainingRequirementMessage() {
            if (currentStage == STAGE_EXPLICACAO && !explanationDelivered) {
                return "Aguarde o professor concluir a explicação antes de ir para o próximo passo.";
            }
            if (currentStage == STAGE_PRATICA && (practiceStudentReplies < 1 || !practiceFeedbackReceived)) {
                return "Responda à prática guiada do professor por voz ou texto e receba o retorno antes de tocar em Próximo.";
            }
            if (currentStage == STAGE_EXERCICIO && (exerciseStudentReplies < 1 || !exerciseFeedbackReceived)) {
                return "Envie sua resposta ao exercício e aguarde a correção do professor antes de tocar em Próximo.";
            }
            if (currentStage == STAGE_FECHAMENTO && !closingDelivered) {
                return "Aguarde o resumo final do professor para concluir esta aula.";
            }
            if (!canCompleteLesson()) {
                return "Conclua explicação, prática, exercício e resumo final para avançar na trilha.";
            }
            return "";
        }

        String stageGuidanceMessage() {
            if (canCompleteLesson()) {
                return "Aula concluída! Toque em Próximo para seguir na trilha.";
            }
            if (canAdvanceToNextStage()) {
                if (currentStage == STAGE_EXPLICACAO) {
                    return "Explicação pronta! Toque em Próximo para praticar.";
                }
                if (currentStage == STAGE_PRATICA) {
                    return "Prática concluída! Toque em Próximo para o exercício.";
                }
                if (currentStage == STAGE_EXERCICIO) {
                    return "Exercício corrigido! Toque em Próximo para o resumo final.";
                }
            }
            return remainingRequirementMessage();
        }

        String promptForCurrentStage() {
            if (currentStage == STAGE_PRATICA) {
                return "Vamos agora para a prática guiada sobre " + lessonTopic
                    + ". Conduza um passo prático comigo e faça uma pergunta curta para eu participar.";
            }
            if (currentStage == STAGE_EXERCICIO) {
                return "Vamos agora para o exercício sobre " + lessonTopic
                    + ". Proponha um exercício de fixação adequado ao meu ano escolar e aguarde minha resposta.";
            }
            if (currentStage == STAGE_FECHAMENTO) {
                return "Vamos agora para o resumo final da aula sobre " + lessonTopic
                    + ". Faça um resumo claro do que aprendemos hoje e um breve fechamento escolar.";
            }
            return "Inicie a explicação da aula sobre: " + lessonTopic + ".";
        }

        int progressPercent() {
            if (canCompleteLesson()) return 100;
            if (currentStage == STAGE_FECHAMENTO) return 90;
            if (currentStage == STAGE_EXERCICIO) return 75;
            if (currentStage == STAGE_PRATICA) return 50;
            return explanationDelivered ? 25 : 10;
        }

        String toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("gradeIndex", gradeIndex);
                obj.put("subjectIndex", subjectIndex);
                obj.put("subjectName", subjectName);
                obj.put("lessonTopic", lessonTopic);
                obj.put("trailStepId", trailStepId);
                obj.put("currentStage", currentStage);
                obj.put("explanationDelivered", explanationDelivered);
                obj.put("practicePromptDelivered", practicePromptDelivered);
                obj.put("practiceStudentReplies", practiceStudentReplies);
                obj.put("practiceFeedbackReceived", practiceFeedbackReceived);
                obj.put("exercisePromptDelivered", exercisePromptDelivered);
                obj.put("exerciseStudentReplies", exerciseStudentReplies);
                obj.put("exerciseFeedbackReceived", exerciseFeedbackReceived);
                obj.put("closingDelivered", closingDelivered);
            } catch (JSONException ignored) {}
            return obj.toString();
        }
    }

    private LessonSessionEngine() {}

    static int clampStage(int stage) {
        if (stage < STAGE_EXPLICACAO) return STAGE_EXPLICACAO;
        if (stage > STAGE_FECHAMENTO) return STAGE_FECHAMENTO;
        return stage;
    }

    static LessonSession fromJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            JSONObject obj = new JSONObject(raw);
            int gradeIndex = obj.optInt("gradeIndex", -1);
            int subjectIndex = obj.optInt("subjectIndex", -1);
            String subjectName = obj.optString("subjectName", "").trim();
            String lessonTopic = obj.optString("lessonTopic", "").trim();
            if (gradeIndex < 0 || subjectIndex < 0 || subjectName.isEmpty() || lessonTopic.isEmpty()) {
                return null;
            }
            return new LessonSession(
                gradeIndex,
                subjectIndex,
                subjectName,
                lessonTopic,
                obj.optString("trailStepId", "").trim(),
                obj.optInt("currentStage", STAGE_EXPLICACAO),
                obj.optBoolean("explanationDelivered", false),
                obj.optBoolean("practicePromptDelivered", false),
                obj.optInt("practiceStudentReplies", 0),
                obj.optBoolean("practiceFeedbackReceived", false),
                obj.optBoolean("exercisePromptDelivered", false),
                obj.optInt("exerciseStudentReplies", 0),
                obj.optBoolean("exerciseFeedbackReceived", false),
                obj.optBoolean("closingDelivered", false)
            );
        } catch (JSONException ignored) {
            return null;
        }
    }
}
