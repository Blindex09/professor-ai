package br.com.professorai;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class TutorClient {
    static final String DEFAULT_SERVER_URL = "http://127.0.0.1:8787";

    static final class Turn {
        final String role;
        final String text;
        final String speaker;

        Turn(String role, String text) {
            this(role, text, "");
        }

        Turn(String role, String text, String speaker) {
            this.role = role;
            this.text = text;
            this.speaker = speaker == null ? "" : speaker;
        }
    }

    static final class Result {
        final boolean ok;
        final String text;
        final String error;
        final String teacherName;
        final String classroomPhaseLabel;
        final String nextAction;
        final String nextActionLabel;
        final boolean shouldAdvanceTrail;
        final String suggestedVideoTitle;
        final String suggestedVideoScenesJson;
        final String boardTitle;
        final List<String> boardPoints;
        final String boardHighlight;
        final String learnerInsight;
        final String imageSuggestionJson;
        final String imageAudioDescription;
        /** Trechos em outro idioma marcados pelo modelo: texto -> código do idioma (WCAG 3.1.2). */
        final java.util.Map<String, String> foreignPhrases = new java.util.LinkedHashMap<>();
        final String detectedSubject;
        final String detectedLessonTopic;
        final String switchedFromSubject;
        final boolean needsSubjectClarification;
        final boolean autoShowVideo;
        final String exerciseTitle;
        final String exercisePrompt;
        final String exerciseHint;
        final List<String> exerciseOptions;
        final boolean guestSpecialist;
        final String guestSubject;
        final String hostSubject;
        final String hostTeacherName;
        final String hostReturnMessage;
        final String knowledgeStatus;
        final String knowledgeUpdatedAt;
        final int activeApostilasCount;

        private Result(boolean ok, String text, String error, String teacherName,
                String classroomPhaseLabel, String nextAction, String nextActionLabel,
                boolean shouldAdvanceTrail, String suggestedVideoTitle,
                String suggestedVideoScenesJson, String boardTitle,
                List<String> boardPoints, String boardHighlight, String learnerInsight,
                String imageSuggestionJson, String imageAudioDescription,
                String detectedSubject, String detectedLessonTopic,
                String switchedFromSubject, boolean needsSubjectClarification,
                boolean autoShowVideo, String exerciseTitle, String exercisePrompt,
                String exerciseHint, List<String> exerciseOptions,
                boolean guestSpecialist, String guestSubject, String hostSubject,
                String hostTeacherName, String hostReturnMessage,
                String knowledgeStatus, String knowledgeUpdatedAt, int activeApostilasCount) {
            this.ok = ok;
            this.text = text;
            this.error = error;
            this.teacherName = teacherName == null ? "" : teacherName;
            this.classroomPhaseLabel = classroomPhaseLabel == null ? "" : classroomPhaseLabel;
            this.nextAction = nextAction == null ? "" : nextAction;
            this.nextActionLabel = nextActionLabel == null ? "" : nextActionLabel;
            this.shouldAdvanceTrail = shouldAdvanceTrail;
            this.suggestedVideoTitle = suggestedVideoTitle == null ? "" : suggestedVideoTitle;
            this.suggestedVideoScenesJson = suggestedVideoScenesJson == null ? "" : suggestedVideoScenesJson;
            this.boardTitle = boardTitle == null ? "" : boardTitle;
            this.boardPoints = boardPoints == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(boardPoints));
            this.boardHighlight = boardHighlight == null ? "" : boardHighlight;
            this.learnerInsight = learnerInsight == null ? "" : learnerInsight;
            this.imageSuggestionJson = imageSuggestionJson == null ? "" : imageSuggestionJson;
            this.imageAudioDescription = imageAudioDescription == null ? "" : imageAudioDescription;
            this.detectedSubject = detectedSubject == null ? "" : detectedSubject;
            this.detectedLessonTopic = detectedLessonTopic == null ? "" : detectedLessonTopic;
            this.switchedFromSubject = switchedFromSubject == null ? "" : switchedFromSubject;
            this.needsSubjectClarification = needsSubjectClarification;
            this.autoShowVideo = autoShowVideo;
            this.exerciseTitle = exerciseTitle == null ? "" : exerciseTitle;
            this.exercisePrompt = exercisePrompt == null ? "" : exercisePrompt;
            this.exerciseHint = exerciseHint == null ? "" : exerciseHint;
            this.exerciseOptions = exerciseOptions == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(exerciseOptions));
            this.guestSpecialist = guestSpecialist;
            this.guestSubject = guestSubject == null ? "" : guestSubject;
            this.hostSubject = hostSubject == null ? "" : hostSubject;
            this.hostTeacherName = hostTeacherName == null ? "" : hostTeacherName;
            this.hostReturnMessage = hostReturnMessage == null ? "" : hostReturnMessage;
            this.knowledgeStatus = knowledgeStatus == null ? "" : knowledgeStatus;
            this.knowledgeUpdatedAt = knowledgeUpdatedAt == null ? "" : knowledgeUpdatedAt;
            this.activeApostilasCount = Math.max(0, activeApostilasCount);
        }

        static Result success(String text) {
            return new Result(true, text, "", "", "", "", "", false, "", "",
                "", Collections.<String>emptyList(), "", "", "", "", "", "", "", false,
                false, "", "", "", Collections.<String>emptyList(),
                false, "", "", "", "", "", "", 0);
        }

        static Result successWithMeta(String text, String teacherName, String classroomPhaseLabel,
                String nextAction, String nextActionLabel, boolean shouldAdvanceTrail,
                String suggestedVideoTitle, String suggestedVideoScenesJson,
                String boardTitle, List<String> boardPoints, String boardHighlight,
                String learnerInsight, String imageSuggestionJson, String imageAudioDescription) {
            return new Result(true, text, "", teacherName, classroomPhaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, suggestedVideoTitle, suggestedVideoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight,
                imageSuggestionJson, imageAudioDescription, "", "", "", false,
                false, "", "", "", Collections.<String>emptyList(),
                false, "", "", "", "", "", "", 0);
        }

        static Result successWithMeta(String text, String teacherName, String classroomPhaseLabel,
                String nextAction, String nextActionLabel, boolean shouldAdvanceTrail,
                String suggestedVideoTitle, String suggestedVideoScenesJson,
                String boardTitle, List<String> boardPoints, String boardHighlight,
                String learnerInsight, String imageSuggestionJson, String imageAudioDescription,
                String detectedSubject, String detectedLessonTopic, boolean needsSubjectClarification) {
            return new Result(true, text, "", teacherName, classroomPhaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, suggestedVideoTitle, suggestedVideoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight,
                imageSuggestionJson, imageAudioDescription, detectedSubject, detectedLessonTopic,
                "", needsSubjectClarification, false, "", "", "", Collections.<String>emptyList(),
                false, "", "", "", "", "", "", 0);
        }

        static Result successWithMeta(String text, String teacherName, String classroomPhaseLabel,
                String nextAction, String nextActionLabel, boolean shouldAdvanceTrail,
                String suggestedVideoTitle, String suggestedVideoScenesJson,
                String boardTitle, List<String> boardPoints, String boardHighlight,
                String learnerInsight, String imageSuggestionJson, String imageAudioDescription,
                String detectedSubject, String detectedLessonTopic, String switchedFromSubject,
                boolean needsSubjectClarification) {
            return new Result(true, text, "", teacherName, classroomPhaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, suggestedVideoTitle, suggestedVideoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight,
                imageSuggestionJson, imageAudioDescription, detectedSubject, detectedLessonTopic,
                switchedFromSubject, needsSubjectClarification,
                false, "", "", "", Collections.<String>emptyList(),
                false, "", "", "", "", "", "", 0);
        }

        static Result successWithMeta(String text, String teacherName, String classroomPhaseLabel,
                String nextAction, String nextActionLabel, boolean shouldAdvanceTrail,
                String suggestedVideoTitle, String suggestedVideoScenesJson,
                String boardTitle, List<String> boardPoints, String boardHighlight,
                String learnerInsight, String imageSuggestionJson, String imageAudioDescription,
                String detectedSubject, String detectedLessonTopic, String switchedFromSubject,
                boolean needsSubjectClarification, boolean autoShowVideo, String exerciseTitle,
                String exercisePrompt, String exerciseHint, List<String> exerciseOptions) {
            return successWithMeta(text, teacherName, classroomPhaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, suggestedVideoTitle, suggestedVideoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight, imageSuggestionJson,
                imageAudioDescription, detectedSubject, detectedLessonTopic, switchedFromSubject,
                needsSubjectClarification, autoShowVideo, exerciseTitle, exercisePrompt,
                exerciseHint, exerciseOptions, false, "", "", "", "");
        }

        static Result successWithMeta(String text, String teacherName, String classroomPhaseLabel,
                String nextAction, String nextActionLabel, boolean shouldAdvanceTrail,
                String suggestedVideoTitle, String suggestedVideoScenesJson,
                String boardTitle, List<String> boardPoints, String boardHighlight,
                String learnerInsight, String imageSuggestionJson, String imageAudioDescription,
                String detectedSubject, String detectedLessonTopic, String switchedFromSubject,
                boolean needsSubjectClarification, boolean autoShowVideo, String exerciseTitle,
                String exercisePrompt, String exerciseHint, List<String> exerciseOptions,
                boolean guestSpecialist, String guestSubject, String hostSubject,
                String hostTeacherName, String hostReturnMessage) {
            return new Result(true, text, "", teacherName, classroomPhaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, suggestedVideoTitle, suggestedVideoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight,
                imageSuggestionJson, imageAudioDescription, detectedSubject, detectedLessonTopic,
                switchedFromSubject, needsSubjectClarification,
                autoShowVideo, exerciseTitle, exercisePrompt, exerciseHint, exerciseOptions,
                guestSpecialist, guestSubject, hostSubject, hostTeacherName, hostReturnMessage,
                "", "", 0);
        }

        static Result successWithMeta(String text, String teacherName, String classroomPhaseLabel,
                String nextAction, String nextActionLabel, boolean shouldAdvanceTrail,
                String suggestedVideoTitle, String suggestedVideoScenesJson,
                String boardTitle, List<String> boardPoints, String boardHighlight,
                String learnerInsight, String imageSuggestionJson, String imageAudioDescription,
                String detectedSubject, String detectedLessonTopic, String switchedFromSubject,
                boolean needsSubjectClarification, boolean autoShowVideo, String exerciseTitle,
                String exercisePrompt, String exerciseHint, List<String> exerciseOptions,
                boolean guestSpecialist, String guestSubject, String hostSubject,
                String hostTeacherName, String hostReturnMessage,
                String knowledgeStatus, String knowledgeUpdatedAt, int activeApostilasCount) {
            return new Result(true, text, "", teacherName, classroomPhaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, suggestedVideoTitle, suggestedVideoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight,
                imageSuggestionJson, imageAudioDescription, detectedSubject, detectedLessonTopic,
                switchedFromSubject, needsSubjectClarification,
                autoShowVideo, exerciseTitle, exercisePrompt, exerciseHint, exerciseOptions,
                guestSpecialist, guestSubject, hostSubject, hostTeacherName, hostReturnMessage,
                knowledgeStatus, knowledgeUpdatedAt, activeApostilasCount);
        }

        static Result failure(String error) {
            return new Result(false, "", error, "", "", "", "", false, "", "",
                "", Collections.<String>emptyList(), "", "", "", "", "", "", "", false,
                false, "", "", "", Collections.<String>emptyList(),
                false, "", "", "", "", "", "", 0);
        }
    }

    static final class ApostilaEntry {
        final String id;
        final String title;
        final String source;
        final String fileName;
        final int pagesTotal;
        final int pagesExtracted;
        final boolean ocrUsed;
        final int academicYear;
        final String scope;
        final String updatedAt;

        ApostilaEntry(String id, String title, String source, String fileName,
                int pagesTotal, int pagesExtracted, boolean ocrUsed,
                int academicYear, String scope, String updatedAt) {
            this.id = id == null ? "" : id;
            this.title = title == null ? "" : title;
            this.source = source == null ? "" : source;
            this.fileName = fileName == null ? "" : fileName;
            this.pagesTotal = Math.max(0, pagesTotal);
            this.pagesExtracted = Math.max(0, pagesExtracted);
            this.ocrUsed = ocrUsed;
            this.academicYear = academicYear;
            this.scope = scope == null ? "student" : scope;
            this.updatedAt = updatedAt == null ? "" : updatedAt;
        }
    }

    static final class KnowledgeStateResult {
        final boolean ok;
        final String knowledgeStatus;
        final String updatedAt;
        final int academicYear;
        final List<ApostilaEntry> studentApostilas;
        final List<ApostilaEntry> officialApostilas;
        final String error;

        KnowledgeStateResult(boolean ok, String knowledgeStatus, String updatedAt, int academicYear,
                List<ApostilaEntry> studentApostilas, List<ApostilaEntry> officialApostilas, String error) {
            this.ok = ok;
            this.knowledgeStatus = knowledgeStatus == null ? "missing" : knowledgeStatus;
            this.updatedAt = updatedAt == null ? "" : updatedAt;
            this.academicYear = academicYear;
            this.studentApostilas = studentApostilas == null
                ? Collections.<ApostilaEntry>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(studentApostilas));
            this.officialApostilas = officialApostilas == null
                ? Collections.<ApostilaEntry>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(officialApostilas));
            this.error = error == null ? "" : error;
        }

        static KnowledgeStateResult failure(String error) {
            return new KnowledgeStateResult(false, "missing", "", 0,
                Collections.<ApostilaEntry>emptyList(), Collections.<ApostilaEntry>emptyList(), error);
        }
    }

    static final class UploadApostilaResult {
        final boolean ok;
        final ApostilaEntry entry;
        final boolean aiFallbackUsed;
        final String message;
        final String error;

        UploadApostilaResult(boolean ok, ApostilaEntry entry, boolean aiFallbackUsed,
                String message, String error) {
            this.ok = ok;
            this.entry = entry;
            this.aiFallbackUsed = aiFallbackUsed;
            this.message = message == null ? "" : message;
            this.error = error == null ? "" : error;
        }

        static UploadApostilaResult failure(String error) {
            return new UploadApostilaResult(false, null, false, "", error);
        }
    }

    static final class RefreshKnowledgeResult {
        final boolean ok;
        final boolean refreshed;
        final String knowledgeStatus;
        final String updatedAt;
        final String message;
        final String error;

        RefreshKnowledgeResult(boolean ok, boolean refreshed, String knowledgeStatus,
                String updatedAt, String message, String error) {
            this.ok = ok;
            this.refreshed = refreshed;
            this.knowledgeStatus = knowledgeStatus == null ? "" : knowledgeStatus;
            this.updatedAt = updatedAt == null ? "" : updatedAt;
            this.message = message == null ? "" : message;
            this.error = error == null ? "" : error;
        }

        static RefreshKnowledgeResult failure(String error) {
            return new RefreshKnowledgeResult(false, false, "", "", "", error);
        }
    }

    static final class ImageResult {
        final boolean ok;
        final String imageUrl;
        final String title;
        final String altText;
        final String audioDescription;
        final String error;

        private ImageResult(boolean ok, String imageUrl, String title,
                String altText, String audioDescription, String error) {
            this.ok = ok;
            this.imageUrl = imageUrl == null ? "" : imageUrl;
            this.title = title == null ? "" : title;
            this.altText = altText == null ? "" : altText;
            this.audioDescription = audioDescription == null ? "" : audioDescription;
            this.error = error == null ? "" : error;
        }

        static ImageResult success(String imageUrl, String title, String altText, String audioDescription) {
            return new ImageResult(true, imageUrl, title, altText, audioDescription, "");
        }

        static ImageResult failure(String error) {
            return new ImageResult(false, "", "", "", "", error);
        }
    }

    static final class VideoResult {
        final boolean ok;
        final String videoUrl;
        final String title;
        final String teacherName;
        final double durationSeconds;
        final String transcript;
        final String error;

        private VideoResult(boolean ok, String videoUrl, String title, String teacherName,
                double durationSeconds, String transcript, String error) {
            this.ok = ok;
            this.videoUrl = videoUrl == null ? "" : videoUrl;
            this.title = title == null ? "" : title;
            this.teacherName = teacherName == null ? "" : teacherName;
            this.durationSeconds = durationSeconds;
            this.transcript = transcript == null ? "" : transcript;
            this.error = error == null ? "" : error;
        }

        static VideoResult success(String videoUrl, String title, String teacherName,
                double durationSeconds, String transcript) {
            return new VideoResult(true, videoUrl, title, teacherName, durationSeconds, transcript, "");
        }

        static VideoResult failure(String error) {
            return new VideoResult(false, "", "", "", 0.0, "", error);
        }
    }

    static final class TrailResult {
        final boolean ok;
        final StudyTrailEngine.TrailState trail;
        final String error;

        private TrailResult(boolean ok, StudyTrailEngine.TrailState trail, String error) {
            this.ok = ok;
            this.trail = trail;
            this.error = error;
        }

        static TrailResult success(StudyTrailEngine.TrailState trail) {
            return new TrailResult(true, trail, "");
        }

        static TrailResult failure(String error) {
            return new TrailResult(false, null, error);
        }
    }

    static final class AuthStatus {
        final boolean reachable;
        final boolean cliReady;
        final boolean authenticated;
        final String accountEmail;
        final String message;

        AuthStatus(boolean reachable, boolean cliReady, boolean authenticated,
                String accountEmail, String message) {
            this.reachable = reachable;
            this.cliReady = cliReady;
            this.authenticated = authenticated;
            this.accountEmail = accountEmail == null ? "" : accountEmail;
            this.message = message == null ? "" : message;
        }
    }

    private TutorClient() {}

    static String normalizeUrl(String rawUrl) {
        if (rawUrl == null) return null;
        String value = rawUrl.trim();
        if (value.isEmpty()) return null;
        if (!value.contains("://")) {
            value = "http://" + value;
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        try {
            URL parsed = new URL(value);
            String protocol = parsed.getProtocol();
            String host = parsed.getHost();
            if ((!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol))
                || host == null || host.trim().isEmpty()) {
                return null;
            }
            return value;
        } catch (MalformedURLException error) {
            return null;
        }
    }

    static Result checkHealth(String baseUrl) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return Result.failure("Endereço inválido. Use algo como http://192.168.0.10:8787 ou http://127.0.0.1:8787.");
        }
        HttpResult response = request("GET", normalized + "/health", null, 6000, 8000);
        if (!response.transportOk) {
            return Result.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return Result.failure(extractError(response.body,
                "O servidor respondeu com erro (" + response.statusCode + ")."));
        }
        try {
            JSONObject json = new JSONObject(response.body);
            boolean ok = json.optBoolean("ok", false);
            boolean cliReady = json.optBoolean("cliReady", false);
            if (!ok) {
                return Result.failure("O servidor respondeu, mas não está pronto.");
            }
            if (!cliReady) {
                return Result.failure("Servidor conectado, mas o Gemini CLI não foi encontrado no computador.");
            }
            return Result.success("Conexão concluída. Servidor e Gemini CLI encontrados.");
        } catch (JSONException error) {
            return Result.failure("O endereço respondeu, mas não é o servidor do Professor AI.");
        }
    }

    static AuthStatus parseAuthStatusJson(String body) {
        if (body == null || body.trim().isEmpty()) {
            return new AuthStatus(true, false, false, "",
                "Resposta vazia do servidor ao verificar sua conta Google.");
        }
        try {
            JSONObject json = new JSONObject(body);
            boolean cliReady = json.optBoolean("cliReady", false);
            boolean authenticated = json.optBoolean("authenticated", false);
            String email = json.isNull("accountEmail")
                ? ""
                : json.optString("accountEmail", "").trim();
            String message = json.isNull("message")
                ? ""
                : json.optString("message", "").trim();
            if (message.isEmpty()) {
                message = authenticated
                    ? "Conta Google conectada. Pode entrar direto."
                    : "Entre com sua conta Google no computador para usar sua assinatura do Gemini.";
            }
            return new AuthStatus(true, cliReady, authenticated, email, message);
        } catch (JSONException error) {
            return new AuthStatus(true, false, false, "",
                "O endereço respondeu, mas não retornou o status esperado da conta Google.");
        }
    }

    static AuthStatus checkAuthStatus(String baseUrl) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return new AuthStatus(false, false, false, "",
                "Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        HttpResult response = request("GET", normalized + "/api/auth/status", null, 6000, 8000);
        if (!response.transportOk) {
            return new AuthStatus(false, false, false, "", response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return new AuthStatus(true, false, false, "", extractError(response.body,
                "Erro ao verificar conta Google (" + response.statusCode + ")."));
        }
        return parseAuthStatusJson(response.body);
    }

    static Result startGoogleLogin(String baseUrl) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return Result.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        HttpResult response = request("POST", normalized + "/api/auth/start", "{}", 6000, 10000);
        if (!response.transportOk) {
            return Result.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return Result.failure(extractError(response.body,
                "Não foi possível iniciar o login com sua conta Google (" + response.statusCode + ")."));
        }
        try {
            JSONObject json = new JSONObject(response.body);
            boolean already = json.optBoolean("alreadyAuthenticated", false);
            String message = json.isNull("message")
                ? "Login iniciado no computador."
                : json.optString("message", "").trim();
            return Result.success((already ? "ALREADY:" : "") + message);
        } catch (JSONException error) {
            return Result.failure("Resposta inválida ao iniciar o login com sua conta Google.");
        }
    }

    static Result ask(String baseUrl, String grade, String subject, String mode,
            String lessonTopic, String question, List<Turn> history) {
        return ask(baseUrl, grade, subject, mode, lessonTopic, "passo-a-passo", "media", question, history);
    }

    static Result ask(String baseUrl, String grade, String subject, String mode,
            String lessonTopic, String explanationStyle, String responseLength,
            String question, List<Turn> history) {
        return ask(baseUrl, grade, subject, mode, lessonTopic, "",
            explanationStyle, responseLength, question, history);
    }

    static Result ask(String baseUrl, String grade, String subject, String mode,
            String lessonTopic, String trailStage, String explanationStyle, String responseLength,
            String question, List<Turn> history) {
        return ask(baseUrl, grade, subject, mode, lessonTopic, trailStage,
            "", "", null, explanationStyle, responseLength, question, history);
    }

    static Result ask(String baseUrl, String grade, String subject, String mode,
            String lessonTopic, String trailStage, String lessonStage, String lessonStageTitle,
            JSONObject learnerProfile, String explanationStyle, String responseLength,
            String question, List<Turn> history) {
        return ask(baseUrl, grade, subject, mode, lessonTopic, trailStage,
            lessonStage, lessonStageTitle, learnerProfile, "cego",
            explanationStyle, responseLength, question, history);
    }

    static Result ask(String baseUrl, String grade, String subject, String mode,
            String lessonTopic, String trailStage, String lessonStage, String lessonStageTitle,
            JSONObject learnerProfile, String visionMode, String explanationStyle,
            String responseLength, String question, List<Turn> history) {
        return ask(baseUrl, grade, subject, mode, lessonTopic, trailStage,
            lessonStage, lessonStageTitle, learnerProfile, visionMode, explanationStyle,
            responseLength, true, question, history);
    }

    static Result ask(String baseUrl, String grade, String subject, String mode,
            String lessonTopic, String trailStage, String lessonStage, String lessonStageTitle,
            JSONObject learnerProfile, String visionMode, String explanationStyle,
            String responseLength, boolean allowSubjectSwitch, String question, List<Turn> history) {
        return ask(baseUrl, "", grade, subject, mode, lessonTopic, trailStage,
            lessonStage, lessonStageTitle, learnerProfile, visionMode, explanationStyle,
            responseLength, allowSubjectSwitch, question, history);
    }

    static Result ask(String baseUrl, String studentId, String grade, String subject, String mode,
            String lessonTopic, String trailStage, String lessonStage, String lessonStageTitle,
            JSONObject learnerProfile, String visionMode, String explanationStyle,
            String responseLength, boolean allowSubjectSwitch, String question, List<Turn> history) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return Result.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        JSONObject payload = new JSONObject();
        try {
            if (studentId != null && !studentId.trim().isEmpty()) {
                payload.put("studentId", studentId.trim());
            }
            payload.put("grade", grade == null ? "" : grade);
            payload.put("subject", subject == null ? "" : subject);
            payload.put("mode", "aula".equals(mode) ? "aula" : "duvida");
            payload.put("lessonTopic", lessonTopic == null ? "" : lessonTopic);
            payload.put("allowSubjectSwitch", allowSubjectSwitch);
            if (trailStage != null && !trailStage.trim().isEmpty()) {
                payload.put("trailStage", trailStage.trim());
            }
            if (lessonStage != null && !lessonStage.trim().isEmpty()) {
                payload.put("lessonStage", lessonStage.trim());
            }
            if (lessonStageTitle != null && !lessonStageTitle.trim().isEmpty()) {
                payload.put("lessonStageTitle", lessonStageTitle.trim());
            }
            if (learnerProfile != null) {
                payload.put("learnerProfile", learnerProfile);
            }
            if (visionMode != null && !visionMode.trim().isEmpty()) {
                payload.put("visionMode", visionMode.trim());
            }
            payload.put("explanationStyle",
                explanationStyle == null || explanationStyle.trim().isEmpty()
                    ? "passo-a-passo"
                    : explanationStyle.trim());
            payload.put("responseLength",
                responseLength == null || responseLength.trim().isEmpty()
                    ? "media"
                    : responseLength.trim());
            payload.put("question", question == null ? "" : question);
            JSONArray historyArray = new JSONArray();
            if (history != null) {
                for (Turn turn : history) {
                    if (turn == null || turn.text == null || turn.text.trim().isEmpty()) continue;
                    JSONObject item = new JSONObject();
                    item.put("role", "assistant".equals(turn.role) ? "assistant" : "user");
                    item.put("text", turn.text);
                    if (turn.speaker != null && !turn.speaker.trim().isEmpty()) {
                        item.put("speaker", turn.speaker.trim());
                    }
                    historyArray.put(item);
                }
            }
            payload.put("history", historyArray);
        } catch (JSONException error) {
            return Result.failure("Não foi possível preparar sua pergunta.");
        }

        HttpResult response = request("POST", normalized + "/api/ask", payload.toString(), 10000, 150000);
        if (!response.transportOk) {
            return Result.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return Result.failure(extractError(response.body,
                "Erro do servidor (" + response.statusCode + ")."));
        }
        return parseAskResponse(response.body);
    }

    /** Lê o JSON do /api/ask (também usado pela voz rápida, que recebe a mesma resposta pela ponte). */
    static Result parseAskResponse(String body) {
        try {
            JSONObject json = new JSONObject(body);
            String answer = sanitizePlainText(json.optString("answer", ""));
            if (answer.isEmpty()) {
                return Result.failure("O Gemini CLI não retornou nenhuma resposta.");
            }
            JSONObject teacherObj = json.optJSONObject("teacher");
            String teacherName = teacherObj != null ? teacherObj.optString("name", "").trim() : "";

            JSONObject classroomObj = json.optJSONObject("classroom");
            String phaseLabel = classroomObj != null ? classroomObj.optString("phaseLabel", "").trim() : "";
            String nextAction = classroomObj != null ? classroomObj.optString("nextAction", "").trim() : "";
            String nextActionLabel = classroomObj != null ? classroomObj.optString("nextActionLabel", "").trim() : "";
            boolean shouldAdvanceTrail = classroomObj != null && classroomObj.optBoolean("shouldAdvanceTrail", false);
            String learnerInsight = classroomObj != null
                ? sanitizePlainText(classroomObj.optString("learnerInsight", "")).trim()
                : "";

            String boardTitle = "";
            List<String> boardPoints = new ArrayList<>();
            String boardHighlight = "";
            if (classroomObj != null) {
                JSONObject boardObj = classroomObj.optJSONObject("boardNotes");
                if (boardObj != null) {
                    boardTitle = sanitizePlainText(boardObj.optString("title", "")).trim();
                    boardHighlight = sanitizePlainText(boardObj.optString("highlight", "")).trim();
                    JSONArray pts = boardObj.optJSONArray("points");
                    if (pts != null) {
                        for (int i = 0; i < pts.length(); i++) {
                            String cleanPt = sanitizePlainText(pts.optString(i, "")).trim();
                            if (!cleanPt.isEmpty()) {
                                boardPoints.add(cleanPt);
                            }
                        }
                    }
                }
            }

            String imageSuggestionJson = "";
            String imageAudioDescription = "";
            if (classroomObj != null) {
                JSONObject imgObj = classroomObj.optJSONObject("imageSuggestion");
                if (imgObj != null) {
                    imageSuggestionJson = imgObj.toString();
                    imageAudioDescription = sanitizePlainText(imgObj.optString("audioDescription", "")).trim();
                }
            }

            String videoTitle = "";
            String videoScenesJson = "";
            boolean autoShowVideo = classroomObj != null && classroomObj.optBoolean("autoShowVideo", false);
            if (classroomObj != null) {
                JSONObject videoObj = classroomObj.optJSONObject("videoSuggestion");
                if (videoObj != null) {
                    videoTitle = videoObj.optString("title", "").trim();
                    if (videoObj.optBoolean("autoPlay", false)) {
                        autoShowVideo = true;
                    }
                    JSONArray scenesArr = videoObj.optJSONArray("scenes");
                    if (scenesArr != null && scenesArr.length() > 0) {
                        videoScenesJson = scenesArr.toString();
                    }
                }
            }
            String exerciseTitle = "";
            String exercisePrompt = "";
            String exerciseHint = "";
            List<String> exerciseOptions = new ArrayList<>();
            if (classroomObj != null) {
                JSONObject exObj = classroomObj.optJSONObject("exerciseCard");
                if (exObj != null) {
                    exerciseTitle = sanitizePlainText(exObj.optString("title", "")).trim();
                    exercisePrompt = sanitizePlainText(exObj.optString("prompt", "")).trim();
                    exerciseHint = sanitizePlainText(exObj.optString("hint", "")).trim();
                    JSONArray optArr = exObj.optJSONArray("options");
                    if (optArr != null) {
                        for (int i = 0; i < optArr.length(); i++) {
                            String opt = sanitizePlainText(optArr.optString(i, "")).trim();
                            if (!opt.isEmpty()) {
                                exerciseOptions.add(opt);
                            }
                        }
                    }
                }
            }
            String detectedSubject = sanitizePlainText(json.optString("detectedSubject", "")).trim();
            String detectedLessonTopic = sanitizePlainText(json.optString("detectedLessonTopic", "")).trim();
            String switchedFromSubject = sanitizePlainText(json.optString("switchedFromSubject", "")).trim();
            boolean needsSubjectClarification = json.optBoolean("needsSubjectClarification", false);
            boolean guestSpecialist = json.optBoolean("guestSpecialist", false);
            String guestSubject = sanitizePlainText(json.optString("guestSubject", "")).trim();
            String hostSubject = sanitizePlainText(json.optString("hostSubject", "")).trim();
            String hostTeacherName = sanitizePlainText(json.optString("hostTeacherName", "")).trim();
            String hostReturnMessage = sanitizePlainText(json.optString("hostReturnMessage", "")).trim();
            JSONObject freshObj = json.optJSONObject("knowledgeFreshness");
            String knowledgeStatus = freshObj != null ? freshObj.optString("status", "").trim() : "";
            String knowledgeUpdatedAt = freshObj != null ? freshObj.optString("updatedAt", "").trim() : "";
            int activeApostilasCount = freshObj != null ? freshObj.optInt("activeApostilasCount", 0) : 0;
            Result parsed = Result.successWithMeta(answer, teacherName, phaseLabel, nextAction,
                nextActionLabel, shouldAdvanceTrail, videoTitle, videoScenesJson,
                boardTitle, boardPoints, boardHighlight, learnerInsight,
                imageSuggestionJson, imageAudioDescription, detectedSubject,
                detectedLessonTopic, switchedFromSubject, needsSubjectClarification,
                autoShowVideo, exerciseTitle, exercisePrompt, exerciseHint, exerciseOptions,
                guestSpecialist, guestSubject, hostSubject, hostTeacherName, hostReturnMessage,
                knowledgeStatus, knowledgeUpdatedAt, activeApostilasCount);
            JSONArray foreign = classroomObj != null ? classroomObj.optJSONArray("foreignPhrases") : null;
            for (int i = 0; foreign != null && i < foreign.length(); i++) {
                JSONObject f = foreign.optJSONObject(i);
                if (f == null) continue;
                String phrase = sanitizePlainText(f.optString("text", "")).trim();
                if (!phrase.isEmpty()) parsed.foreignPhrases.put(phrase, f.optString("lang", ""));
            }
            return parsed;
        } catch (JSONException error) {
            return Result.failure("Resposta inválida recebida do servidor.");
        }
    }

    static VideoResult generateVideo(String baseUrl, String grade, String subject,
            String lessonTopic, String title, String contextText, String scenesJson) {
        return generateVideo(baseUrl, grade, subject, lessonTopic, title, "cego", contextText, scenesJson);
    }

    static VideoResult generateVideo(String baseUrl, String grade, String subject,
            String lessonTopic, String title, String visionMode, String contextText, String scenesJson) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return VideoResult.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("grade", grade == null ? "" : grade);
            payload.put("subject", subject == null ? "" : subject);
            payload.put("lessonTopic", lessonTopic == null ? "" : lessonTopic);
            payload.put("title", title == null ? "" : title);
            payload.put("visionMode", visionMode == null || visionMode.trim().isEmpty() ? "cego" : visionMode.trim());
            payload.put("contextText", contextText == null ? "" : contextText);
            if (scenesJson != null && !scenesJson.trim().isEmpty()) {
                payload.put("scenes", new JSONArray(scenesJson));
            }
        } catch (JSONException error) {
            return VideoResult.failure("Não foi possível preparar o pedido de vídeo.");
        }

        HttpResult response = request("POST", normalized + "/api/video/generate", payload.toString(), 10000, 300000);
        if (!response.transportOk) {
            return VideoResult.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return VideoResult.failure(extractError(response.body,
                "Erro ao gerar vídeo educativo (" + response.statusCode + ")."));
        }

        try {
            JSONObject json = new JSONObject(response.body);
            String rawPath = json.optString("videoUrl", "").trim();
            if (rawPath.isEmpty()) {
                return VideoResult.failure("O servidor não retornou o endereço do vídeo gerado.");
            }
            String fullUrl = rawPath.startsWith("http://") || rawPath.startsWith("https://")
                ? rawPath
                : normalized + (rawPath.startsWith("/") ? rawPath : "/" + rawPath);
            String videoTitle = sanitizePlainText(json.optString("title", lessonTopic));
            String teacherName = json.optString("teacherName", "").trim();
            double durationSeconds = json.optDouble("durationSeconds", 0.0);
            String transcript = sanitizePlainText(json.optString("transcript", ""));
            return VideoResult.success(fullUrl, videoTitle, teacherName, durationSeconds, transcript);
        } catch (JSONException error) {
            return VideoResult.failure("Resposta inválida recebida ao gerar o vídeo.");
        }
    }

    static ImageResult generateImage(String baseUrl, String grade, String subject,
            String lessonTopic, String title, String visionMode,
            String contextText, String imageSuggestionJson) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return ImageResult.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("grade", grade == null ? "" : grade);
            payload.put("subject", subject == null ? "" : subject);
            payload.put("lessonTopic", lessonTopic == null ? "" : lessonTopic);
            payload.put("title", title == null ? "" : title);
            payload.put("visionMode", visionMode == null || visionMode.trim().isEmpty() ? "vidente" : visionMode.trim());
            payload.put("contextText", contextText == null ? "" : contextText);
            if (imageSuggestionJson != null && !imageSuggestionJson.trim().isEmpty()) {
                JSONObject sug = new JSONObject(imageSuggestionJson);
                if (!sug.optString("title", "").trim().isEmpty()) {
                    payload.put("title", sug.optString("title", "").trim());
                }
                if (!sug.optString("diagramType", "").trim().isEmpty()) {
                    payload.put("diagramType", sug.optString("diagramType", "").trim());
                }
                if (!sug.optString("audioDescription", "").trim().isEmpty()) {
                    payload.put("audioDescription", sug.optString("audioDescription", "").trim());
                }
                JSONArray els = sug.optJSONArray("elements");
                if (els != null && els.length() > 0) {
                    payload.put("elements", els);
                }
            }
        } catch (JSONException error) {
            return ImageResult.failure("Não foi possível preparar o pedido da imagem educativa.");
        }

        HttpResult response = request("POST", normalized + "/api/image/generate", payload.toString(), 10000, 150000);
        if (!response.transportOk) {
            return ImageResult.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return ImageResult.failure(extractError(response.body,
                "Erro ao gerar esquema visual (" + response.statusCode + ")."));
        }

        try {
            JSONObject json = new JSONObject(response.body);
            String rawPath = json.optString("imageUrl", "").trim();
            if (rawPath.isEmpty()) {
                return ImageResult.failure("O servidor não retornou o endereço da imagem.");
            }
            String fullUrl = rawPath.startsWith("http://") || rawPath.startsWith("https://")
                ? rawPath
                : normalized + (rawPath.startsWith("/") ? rawPath : "/" + rawPath);
            String imgTitle = sanitizePlainText(json.optString("title", lessonTopic));
            String altText = sanitizePlainText(json.optString("altText", imgTitle));
            String audioDesc = sanitizePlainText(json.optString("audioDescription", ""));
            return ImageResult.success(fullUrl, imgTitle, altText, audioDesc);
        } catch (JSONException error) {
            return ImageResult.failure("Resposta inválida recebida ao gerar imagem.");
        }
    }

    static String trimSpeechAtSentenceBoundary(String text, int maxChars) {
        if (text == null) return "";
        String str = text.trim();
        if (maxChars <= 0) return "";
        if (str.length() <= maxChars) return str;
        int minCut = (int) Math.floor(maxChars * 0.6);
        String window = str.substring(0, Math.min(str.length(), maxChars + 1));
        int cutIdx = -1;
        String[] delimiters = new String[] { "\n\n", ".\n", "!\n", "?\n", ". ", "! ", "? ", "\n" };
        for (String delim : delimiters) {
            int pos = window.lastIndexOf(delim);
            if (pos >= minCut) {
                int candidate = delim.startsWith("\n") ? pos : pos + 1;
                if (candidate > cutIdx) cutIdx = candidate;
            }
        }
        if (cutIdx < minCut) {
            int lastSpace = window.lastIndexOf(' ');
            cutIdx = lastSpace >= minCut ? lastSpace : maxChars;
        }
        return str.substring(0, cutIdx).trim();
    }

    static byte[] synthesizeSpeech(String baseUrl, String text, String subject, float rate) {
        String normalized = normalizeUrl(baseUrl);
        String cleanText = sanitizePlainText(text).trim();
        if (normalized == null || cleanText.isEmpty()) {
            return null;
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("text", trimSpeechAtSentenceBoundary(cleanText, 6000));
            payload.put("subject", subject == null ? "" : subject.trim());
            payload.put("rate", rate);
        } catch (JSONException ignored) {
            return null;
        }

        HttpURLConnection connection = null;
        try {
            URL url = new URL(normalized + "/api/tts");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(28000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bodyBytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bodyBytes.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(bodyBytes);
            }
            if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) {
                return null;
            }
            try (InputStream stream = connection.getInputStream()) {
                if (stream == null) return null;
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = stream.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                byte[] audioBytes = buffer.toByteArray();
                return audioBytes.length > 256 ? audioBytes : null;
            }
        } catch (IOException ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // ---- Voz rápida (ver server/agente-voz.js) ----

    static final class VoiceHttp {
        final boolean ok;
        final int status;
        final JSONObject json;
        final String error;

        VoiceHttp(boolean ok, int status, JSONObject json, String error) {
            this.ok = ok;
            this.status = status;
            this.json = json;
            this.error = error == null ? "" : error;
        }
    }

    static boolean voiceAvailable(String baseUrl) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) return false;
        HttpResult r = request("GET", normalized + "/api/voz/status", null, 4000, 6000);
        if (!r.transportOk || r.statusCode != 200) return false;
        try {
            return new JSONObject(r.body).optBoolean("disponivel", false);
        } catch (JSONException e) {
            return false;
        }
    }

    static VoiceHttp voiceOpen(String baseUrl, JSONObject context) {
        return voiceJson(baseUrl, "POST", "/api/voz/abrir", context == null ? "{}" : context.toString(), 15000);
    }

    static VoiceHttp voiceEvents(String baseUrl, String id, int after) {
        return voiceJson(baseUrl, "GET", "/api/voz/" + id + "/eventos?depois=" + after, null, 25000);
    }

    static VoiceHttp voiceContext(String baseUrl, String id, String text) {
        JSONObject body = new JSONObject();
        try { body.put("texto", text == null ? "" : text); } catch (JSONException ignored) { }
        return voiceJson(baseUrl, "POST", "/api/voz/" + id + "/contexto", body.toString(), 6000);
    }

    static VoiceHttp voiceClose(String baseUrl, String id) {
        return voiceJson(baseUrl, "POST", "/api/voz/" + id + "/fechar", "{}", 4000);
    }

    private static VoiceHttp voiceJson(String baseUrl, String method, String path, String body, int readTimeoutMs) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) return new VoiceHttp(false, 0, null, "Endereço do servidor inválido.");
        HttpResult r = request(method, normalized + path, body, 8000, readTimeoutMs);
        if (!r.transportOk) return new VoiceHttp(false, 0, null, r.error);
        JSONObject json = null;
        try { json = r.body == null || r.body.isEmpty() ? null : new JSONObject(r.body); } catch (JSONException ignored) { }
        boolean ok = r.statusCode >= 200 && r.statusCode < 300;
        return new VoiceHttp(ok, r.statusCode, json, ok ? "" : extractError(r.body, "Erro do servidor (" + r.statusCode + ")."));
    }

    /** Manda um pedaço de áudio PCM 16 bits, 16 kHz, mono, do microfone para a conversa por voz. */
    /** Devolve o status HTTP (200 = ok, 404 = o servidor perdeu a conversa) ou 0 se não conseguiu falar com o servidor. */
    static int voiceSendAudio(String baseUrl, String id, byte[] pcm) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null || id == null || id.isEmpty() || pcm == null) return 0;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(normalized + "/api/voz/" + id + "/audio").openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(5000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/octet-stream");
            connection.setFixedLengthStreamingMode(pcm.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(pcm);
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            readStream(stream);
            return status;
        } catch (IOException e) {
            return 0;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static byte[] downloadBytes(String urlString) {
        if (urlString == null || urlString.trim().isEmpty()) return null;
        HttpURLConnection connection = null;
        try {
            URL url = new URL(urlString);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(20000);
            if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) {
                return null;
            }
            try (InputStream stream = connection.getInputStream()) {
                if (stream == null) return null;
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = stream.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                return buffer.toByteArray();
            }
        } catch (IOException ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    static TrailResult generateTrail(String baseUrl, int gradeIndex, List<Integer> selectedSubjectIndices,
            int dailyMinutes, int goalIndex, List<String> completedTopics, List<String> difficultyTopics) {
        return generateTrail(baseUrl, gradeIndex, selectedSubjectIndices,
            dailyMinutes, goalIndex, completedTopics, difficultyTopics, null);
    }

    static TrailResult generateTrail(String baseUrl, int gradeIndex, List<Integer> selectedSubjectIndices,
            int dailyMinutes, int goalIndex, List<String> completedTopics,
            List<String> difficultyTopics, JSONObject learnerProfile) {
        return generateTrail(baseUrl, "", gradeIndex, selectedSubjectIndices,
            dailyMinutes, goalIndex, completedTopics, difficultyTopics, learnerProfile);
    }

    static TrailResult generateTrail(String baseUrl, String studentId, int gradeIndex,
            List<Integer> selectedSubjectIndices, int dailyMinutes, int goalIndex,
            List<String> completedTopics, List<String> difficultyTopics, JSONObject learnerProfile) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return TrailResult.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        if (gradeIndex < 0 || gradeIndex >= SchoolCurriculum.GRADES.length) {
            return TrailResult.failure("Selecione seu período escolar antes de montar a trilha.");
        }
        SchoolCurriculum.Subject[] allSubjects = SchoolCurriculum.subjectsForGrade(gradeIndex);
        JSONArray subjectNames = new JSONArray();
        if (selectedSubjectIndices != null) {
            for (Integer idx : selectedSubjectIndices) {
                if (idx != null && idx >= 0 && idx < allSubjects.length) {
                    subjectNames.put(allSubjects[idx].name);
                }
            }
        }
        if (subjectNames.length() == 0) {
            return TrailResult.failure("Selecione pelo menos uma matéria válida do seu ano escolar.");
        }

        int safeMinutes = StudyTrailEngine.normalizeDailyMinutes(dailyMinutes);
        int safeGoal = StudyTrailEngine.clampGoalIndex(goalIndex);
        String goalKey = StudyTrailEngine.GOAL_KEYS[safeGoal];

        JSONObject payload = new JSONObject();
        try {
            if (studentId != null && !studentId.trim().isEmpty()) {
                payload.put("studentId", studentId.trim());
            }
            payload.put("grade", SchoolCurriculum.GRADES[gradeIndex]);
            payload.put("subjects", subjectNames);
            payload.put("dailyMinutes", safeMinutes);
            payload.put("goal", goalKey);

            JSONArray completedArr = new JSONArray();
            if (completedTopics != null) {
                for (String topic : completedTopics) {
                    if (topic != null && !topic.trim().isEmpty()) {
                        completedArr.put(topic.trim());
                    }
                }
            }
            payload.put("completedTopics", completedArr);

            JSONArray difficultyArr = new JSONArray();
            if (difficultyTopics != null) {
                for (String topic : difficultyTopics) {
                    if (topic != null && !topic.trim().isEmpty()) {
                        difficultyArr.put(topic.trim());
                    }
                }
            }
            payload.put("difficultyTopics", difficultyArr);
            if (learnerProfile != null) {
                payload.put("learnerProfile", learnerProfile);
            }
        } catch (JSONException error) {
            return TrailResult.failure("Não foi possível preparar os dados para montar a trilha.");
        }

        HttpResult response = request("POST", normalized + "/api/trail/generate", payload.toString(), 10000, 95000);
        if (!response.transportOk) {
            return TrailResult.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return TrailResult.failure(extractError(response.body,
                "Erro ao montar trilha com a IA (" + response.statusCode + ")."));
        }

        try {
            JSONObject json = new JSONObject(response.body);
            JSONArray stepsArr = json.optJSONArray("steps");
            StudyTrailEngine.TrailState parsed = StudyTrailEngine.fromServerSteps(
                gradeIndex, selectedSubjectIndices, safeMinutes, safeGoal, stepsArr);
            if (parsed == null) {
                return TrailResult.failure("A IA não retornou aulas válidas para o seu ano escolar.");
            }
            return TrailResult.success(parsed);
        } catch (JSONException error) {
            return TrailResult.failure("Resposta inválida recebida ao montar a trilha.");
        }
    }

    private static ApostilaEntry parseApostilaEntry(JSONObject obj) {
        if (obj == null) return null;
        return new ApostilaEntry(
            obj.optString("id", "").trim(),
            sanitizePlainText(obj.optString("title", "")).trim(),
            sanitizePlainText(obj.optString("source", "")).trim(),
            obj.optString("fileName", "").trim(),
            obj.optInt("pagesTotal", 0),
            obj.optInt("pagesExtracted", 0),
            obj.optBoolean("ocrUsed", false),
            obj.optInt("academicYear", 0),
            obj.optString("scope", "student").trim(),
            obj.optString("updatedAt", "").trim()
        );
    }

    static KnowledgeStateResult parseKnowledgeStateJson(String body) {
        if (body == null || body.trim().isEmpty()) {
            return KnowledgeStateResult.failure("Resposta vazia ao consultar apostilas e atualizações.");
        }
        try {
            JSONObject json = new JSONObject(body);
            JSONObject freshObj = json.optJSONObject("knowledgeFreshness");
            String status = freshObj != null ? freshObj.optString("status", "missing").trim() : "missing";
            String updatedAt = freshObj != null ? freshObj.optString("updatedAt", "").trim() : "";
            int academicYear = json.optInt("academicYear",
                freshObj != null ? freshObj.optInt("academicYear", 0) : 0);

            List<ApostilaEntry> studentList = new ArrayList<>();
            JSONArray sArr = json.optJSONArray("studentApostilas");
            if (sArr != null) {
                for (int i = 0; i < sArr.length(); i++) {
                    ApostilaEntry e = parseApostilaEntry(sArr.optJSONObject(i));
                    if (e != null && !e.id.isEmpty()) studentList.add(e);
                }
            }

            List<ApostilaEntry> officialList = new ArrayList<>();
            JSONArray oArr = json.optJSONArray("officialApostilas");
            if (oArr != null) {
                for (int i = 0; i < oArr.length(); i++) {
                    ApostilaEntry e = parseApostilaEntry(oArr.optJSONObject(i));
                    if (e != null && !e.id.isEmpty()) officialList.add(e);
                }
            }

            return new KnowledgeStateResult(true, status, updatedAt, academicYear,
                studentList, officialList, "");
        } catch (JSONException error) {
            return KnowledgeStateResult.failure("Resposta inválida ao ler apostilas da matéria.");
        }
    }

    static UploadApostilaResult parseUploadApostilaJson(String body) {
        if (body == null || body.trim().isEmpty()) {
            return UploadApostilaResult.failure("Resposta vazia ao enviar apostila.");
        }
        try {
            JSONObject json = new JSONObject(body);
            ApostilaEntry entry = parseApostilaEntry(json.optJSONObject("entry"));
            boolean fallback = json.optBoolean("aiFallbackUsed", false);
            String message = sanitizePlainText(json.optString("message", "")).trim();
            if (entry == null || entry.id.isEmpty()) {
                return UploadApostilaResult.failure("O servidor não confirmou os dados da apostila.");
            }
            return new UploadApostilaResult(true, entry, fallback, message, "");
        } catch (JSONException error) {
            return UploadApostilaResult.failure("Resposta inválida após enviar apostila.");
        }
    }

    static RefreshKnowledgeResult parseRefreshKnowledgeJson(String body) {
        if (body == null || body.trim().isEmpty()) {
            return RefreshKnowledgeResult.failure("Resposta vazia ao atualizar conhecimento da matéria.");
        }
        try {
            JSONObject json = new JSONObject(body);
            boolean refreshed = json.optBoolean("refreshed", false);
            JSONObject freshObj = json.optJSONObject("freshness");
            String status = freshObj != null ? freshObj.optString("status", "").trim() : "";
            String updatedAt = freshObj != null ? freshObj.optString("updatedAt", "").trim() : "";
            String message = sanitizePlainText(json.optString("message", "")).trim();
            return new RefreshKnowledgeResult(true, refreshed, status, updatedAt, message, "");
        } catch (JSONException error) {
            return RefreshKnowledgeResult.failure("Resposta inválida ao atualizar matéria.");
        }
    }

    static KnowledgeStateResult fetchApostilasAndKnowledge(String baseUrl, String studentId,
            String grade, String subject) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return KnowledgeStateResult.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        String query = normalized + "/api/apostilas?grade=" + urlEncode(grade)
            + "&subject=" + urlEncode(subject)
            + "&studentId=" + urlEncode(studentId);
        HttpResult response = request("GET", query, null, 8000, 12000);
        if (!response.transportOk) {
            return KnowledgeStateResult.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return KnowledgeStateResult.failure(extractError(response.body,
                "Erro ao consultar apostilas (" + response.statusCode + ")."));
        }
        return parseKnowledgeStateJson(response.body);
    }

    static UploadApostilaResult uploadApostila(String baseUrl, String studentId, String grade,
            String subject, String title, String source, String pages,
            String fileName, String mimeType, byte[] data) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return UploadApostilaResult.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        if (data == null || data.length == 0) {
            return UploadApostilaResult.failure("O arquivo selecionado está vazio.");
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("studentId", studentId == null ? "" : studentId.trim());
            payload.put("grade", grade == null ? "" : grade.trim());
            payload.put("subject", subject == null ? "" : subject.trim());
            if (title != null && !title.trim().isEmpty()) payload.put("title", title.trim());
            if (source != null && !source.trim().isEmpty()) payload.put("source", source.trim());
            if (pages != null && !pages.trim().isEmpty()) payload.put("pages", pages.trim());
            payload.put("fileName", fileName == null ? "apostila.pdf" : fileName.trim());
            payload.put("mimeType", mimeType == null ? "" : mimeType.trim());
            payload.put("dataBase64", encodeBase64(data));
            payload.put("mode", "ai");
        } catch (JSONException error) {
            return UploadApostilaResult.failure("Não foi possível preparar o arquivo para envio.");
        }

        HttpResult response = request("POST", normalized + "/api/apostilas/upload",
            payload.toString(), 15000, 130000);
        if (!response.transportOk) {
            return UploadApostilaResult.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return UploadApostilaResult.failure(extractError(response.body,
                "Erro ao processar apostila (" + response.statusCode + ")."));
        }
        return parseUploadApostilaJson(response.body);
    }

    static Result deleteApostila(String baseUrl, String studentId, String entryId) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return Result.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("studentId", studentId == null ? "" : studentId.trim());
            payload.put("entryId", entryId == null ? "" : entryId.trim());
        } catch (JSONException error) {
            return Result.failure("Não foi possível preparar a remoção da apostila.");
        }
        HttpResult response = request("POST", normalized + "/api/apostilas/delete",
            payload.toString(), 8000, 12000);
        if (!response.transportOk) {
            return Result.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return Result.failure(extractError(response.body,
                "Erro ao remover apostila (" + response.statusCode + ")."));
        }
        return Result.success("Apostila removida dos seus estudos.");
    }

    static RefreshKnowledgeResult refreshSubjectKnowledge(String baseUrl, String grade,
            String subject, boolean force) {
        String normalized = normalizeUrl(baseUrl);
        if (normalized == null) {
            return RefreshKnowledgeResult.failure("Endereço do servidor inválido. Abra Configurar servidor para corrigir.");
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("grade", grade == null ? "" : grade.trim());
            payload.put("subject", subject == null ? "" : subject.trim());
            payload.put("force", force);
        } catch (JSONException error) {
            return RefreshKnowledgeResult.failure("Não foi possível preparar a atualização da matéria.");
        }
        HttpResult response = request("POST", normalized + "/api/skills/refresh",
            payload.toString(), 10000, 120000);
        if (!response.transportOk) {
            return RefreshKnowledgeResult.failure(response.error);
        }
        if (response.statusCode < 200 || response.statusCode >= 300) {
            return RefreshKnowledgeResult.failure(extractError(response.body,
                "Erro ao atualizar matéria (" + response.statusCode + ")."));
        }
        return parseRefreshKnowledgeJson(response.body);
    }

    static String encodeBase64(byte[] data) {
        if (data == null || data.length == 0) return "";
        final char[] alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuilder sb = new StringBuilder(((data.length + 2) / 3) * 4);
        for (int i = 0; i < data.length; i += 3) {
            int b0 = data[i] & 0xFF;
            int b1 = (i + 1 < data.length) ? (data[i + 1] & 0xFF) : 0;
            int b2 = (i + 2 < data.length) ? (data[i + 2] & 0xFF) : 0;
            sb.append(alphabet[b0 >> 2]);
            sb.append(alphabet[((b0 & 0x03) << 4) | (b1 >> 4)]);
            sb.append(i + 1 < data.length ? alphabet[((b1 & 0x0F) << 2) | (b2 >> 6)] : '=');
            sb.append(i + 2 < data.length ? alphabet[b2 & 0x3F] : '=');
        }
        return sb.toString();
    }

    private static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value.trim(), "UTF-8");
        } catch (UnsupportedEncodingException ignored) {
            return "";
        }
    }

    static String sanitizePlainText(String raw) {
        if (raw == null) return "";
        String text = raw.replace("\r\n", "\n");
        text = text.replaceAll("(?is)\\[\\[PROFESSOR_META:.*?\\]\\]", "");
        text = text.replaceAll("(?is)\\[\\[PROFESSOR_META.*$", "");
        text = text.replaceAll("!\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        text = text.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1");
        text = text.replaceAll("```[a-zA-Z0-9_-]*\\n?", "");
        text = text.replace("```", "");
        text = text.replaceAll("\\[[0-9,\\s]+\\]", "");
        text = text.replaceAll("(?m)^\\s*\\|?[\\s:-]+\\|[\\s|:-]*$", "");
        text = text.replaceAll("(?m)^\\s*([-*_])\\s*\\1\\s*\\1[\\s\\-*_]*$", "");
        text = text.replace("|", ", ");
        text = text.replaceAll("(?m)^\\s*#{1,6}\\s+", "");
        text = text.replaceAll("(?m)^\\s*>\\s?", "");
        text = text.replaceAll("(?m)^\\s*[*+\\-•]\\s+", "");
        text = text.replaceAll("\\*\\*([^*]*)\\*\\*", "$1");
        text = text.replaceAll("__([^_]*)__", "$1");
        text = text.replaceAll("~~([^~]*)~~", "$1");
        text = text.replaceAll("`([^`]+)`", "$1");
        text = text.replaceAll("[*_#`~|^\\\\<>\\[\\]{}$]", "");
        String[] lines = text.split("\n", -1);
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) cleaned.append('\n');
            cleaned.append(lines[i].replaceAll("[ \\t]{2,}", " ").trim());
        }
        return cleaned.toString().replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static String extractError(String body, String fallback) {
        if (body == null || body.trim().isEmpty()) return fallback;
        try {
            JSONObject json = new JSONObject(body);
            String msg = json.optString("error", "").trim();
            return msg.isEmpty() ? fallback : msg;
        } catch (JSONException error) {
            return fallback;
        }
    }

    private static final class HttpResult {
        final boolean transportOk;
        final int statusCode;
        final String body;
        final String error;

        HttpResult(boolean transportOk, int statusCode, String body, String error) {
            this.transportOk = transportOk;
            this.statusCode = statusCode;
            this.body = body;
            this.error = error;
        }
    }

    private static HttpResult request(String method, String urlString, String jsonBody,
            int connectTimeoutMs, int readTimeoutMs) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(urlString);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(connectTimeoutMs);
            connection.setReadTimeout(readTimeoutMs);
            connection.setRequestProperty("Accept", "application/json");
            if (jsonBody != null) {
                byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = readStream(stream);
            return new HttpResult(true, status, body, "");
        } catch (SocketTimeoutException error) {
            return new HttpResult(false, 0, "",
                "Tempo esgotado ao falar com o servidor. Confira se o computador e o Gemini CLI estão ativos.");
        } catch (ConnectException | UnknownHostException error) {
            return new HttpResult(false, 0, "",
                "Não foi possível conectar ao servidor em " + urlString
                    + ". Inicie o servidor no computador e confira o endereço em Configurar servidor.");
        } catch (IOException error) {
            return new HttpResult(false, 0, "",
                "Falha de rede ao consultar o servidor: " + error.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readStream(InputStream stream) throws IOException {
        if (stream == null) return "";
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read;
        while ((read = stream.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
