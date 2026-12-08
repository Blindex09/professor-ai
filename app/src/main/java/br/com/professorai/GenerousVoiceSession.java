package br.com.professorai;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class GenerousVoiceSession {
    enum UtteranceClarity {
        CLEAR,
        UNINTELLIGIBLE_SOUND,
        LOW_CONFIDENCE,
        HALF_SPOKEN
    }

    static final long DEFAULT_INITIAL_IDLE_MS = 9000L;
    static final long CONTINUATION_CUE_BONUS_MS = 2500L;
    static final long MICRO_START_BONUS_MS = 2000L;
    static final long SLOW_CADENCE_BONUS_MS = 2500L;
    static final long SLOW_CADENCE_GAP_MS = 3200L;
    static final long MAX_EFFECTIVE_PATIENCE_MS = 15000L;
    static final float MIN_ACTIVE_VOICE_RMS_DB = 7.2f;
    static final float LOW_CONFIDENCE_THRESHOLD = 0.42f;

    private static final Set<String> CONTINUATION_WORDS = new HashSet<>(Arrays.asList(
        "e", "ou", "mas", "porque", "porquê", "que", "então", "entao",
        "para", "pra", "com", "sobre", "de", "do", "da", "dos", "das",
        "no", "na", "nos", "nas", "em", "se", "espera", "calma"
    ));

    private static boolean isShortCompleteAnswer(String text) {
        String w = text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L} ]", "").trim();
        return w.equals("sim") || w.equals("não") || w.equals("nao") || w.equals("ok")
            || w.equals("isso") || w.equals("certo") || w.equals("pode") || w.equals("claro")
            || w.equals("obrigado") || w.equals("obrigada") || w.equals("tá") || w.equals("ta")
            || w.equals("entendi") || w.equals("continua") || w.equals("próximo") || w.equals("proximo");
    }

    /** Decides whether a live transcript should be held back waiting for the student to continue. */
    static boolean shouldHoldTranscript(String text, int patienceIndex) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        if (endsUnfinished(t)) return true;
        boolean terminal = t.endsWith(".") || t.endsWith("?") || t.endsWith("!");
        int words = t.split("\\s+").length;
        if (!terminal && words <= 3) return true;
        if (words <= 2 && !isShortCompleteAnswer(t)) return true;
        return !terminal && patienceIndex >= 2;
    }

    /** True when a transcript clearly stops mid-thought (trailing connector, comma, ellipsis, dash). */
    static boolean endsUnfinished(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        if (t.endsWith(",") || t.endsWith("...") || t.endsWith("…") || t.endsWith("-")
                || t.endsWith(":") || t.endsWith(";")) {
            return true;
        }
        if (t.endsWith(".") || t.endsWith("?") || t.endsWith("!")) return false;
        String[] words = t.toLowerCase(Locale.ROOT).split("[^\\p{L}]+");
        if (words.length == 0) return false;
        return CONTINUATION_WORDS.contains(words[words.length - 1]);
    }

    private static final String[] CONTINUATION_PHRASES = {
        "deixa eu pensar",
        "deixa pensar",
        "como que",
        "eu acho que",
        "eu quero",
        "só um segundo",
        "so um segundo",
        "um momento",
        "pera aí",
        "peraí"
    };

    private static final Set<String> STANDALONE_SHORT_REPLIES = new HashSet<>(Arrays.asList(
        "sim", "não", "nao", "ok", "certo", "entendi", "próximo", "proximo",
        "voltar", "repita", "repete", "obrigado", "obrigada", "tchau", "parar",
        "exemplo", "dica", "continuar", "continua"
    ));

    private static final Set<String> NOISE_ONLY_WORDS = new HashSet<>(Arrays.asList(
        "ah", "ãh", "ahn", "eh", "éh", "ih", "oh", "uh",
        "hum", "humm", "hummm", "hmm", "hm", "hã", "ham",
        "é", "éé", "ééé", "sss", "shh", "shhh", "psiu",
        "tsk", "cof", "uff", "pff", "zzz", "bla", "blá"
    ));

    private static final Set<String> AFFIRMATIVE_CONFIRMATIONS = new HashSet<>(Arrays.asList(
        "sim", "isso", "isso mesmo", "era isso", "era isso mesmo",
        "exato", "exatamente", "é isso", "e isso", "correto",
        "pode responder", "sim professora", "sim professor"
    ));

    private boolean active;
    private long patienceMs = 4500L;
    private long initialIdleMs = DEFAULT_INITIAL_IDLE_MS;
    private long sessionStartedMs;
    private long lastActivityMs;
    private long lastSegmentEndMs;
    private boolean slowCadenceDetected;
    private int completedSegmentsCount;
    private String baseText = "";
    private final StringBuilder committedSegments = new StringBuilder();
    private String livePartial = "";
    private boolean userSpokeAnything;
    private boolean heardSpeechAudio;
    private float lowestConfidence = -1f;
    private float ambientRmsDb = 3.5f;
    private boolean liveMode;

    synchronized void start(String existingInputText, long patienceWindowMs, long nowMs) {
        start(existingInputText, patienceWindowMs, nowMs, false);
    }

    synchronized void start(String existingInputText, long patienceWindowMs, long nowMs,
            boolean liveConversationMode) {
        active = true;
        liveMode = liveConversationMode;
        patienceMs = Math.max(1500L, patienceWindowMs);
        initialIdleMs = Math.max(patienceMs * 2L, DEFAULT_INITIAL_IDLE_MS);
        sessionStartedMs = nowMs;
        lastActivityMs = nowMs;
        lastSegmentEndMs = 0L;
        slowCadenceDetected = false;
        completedSegmentsCount = 0;
        baseText = existingInputText == null ? "" : existingInputText.trim();
        committedSegments.setLength(0);
        livePartial = "";
        userSpokeAnything = false;
        heardSpeechAudio = false;
        lowestConfidence = -1f;
        ambientRmsDb = 3.5f;
    }

    synchronized boolean isActive() {
        return active;
    }

    synchronized boolean isLiveMode() {
        return active && liveMode;
    }

    synchronized long getPatienceMs() {
        return patienceMs;
    }

    synchronized boolean isSlowCadenceDetected() {
        return slowCadenceDetected;
    }

    synchronized void recordConfidence(float score) {
        if (!active || score < 0f) return;
        lowestConfidence = lowestConfidence < 0f ? score : Math.min(lowestConfidence, score);
    }

    synchronized float getLowestConfidence() {
        return lowestConfidence;
    }

    synchronized boolean hadUnintelligibleAudioOnly() {
        return heardSpeechAudio && newlySpokenText().isEmpty();
    }

    synchronized void markSpeechStarted(long nowMs) {
        if (!active) return;
        detectSlowCadenceIfPaused(nowMs);
        userSpokeAnything = true;
        heardSpeechAudio = true;
        lastActivityMs = Math.max(lastActivityMs, nowMs);
    }

    synchronized void markVoiceEnergy(float rmsdB, long nowMs) {
        if (!active) return;
        float threshold = Math.max(MIN_ACTIVE_VOICE_RMS_DB, ambientRmsDb + 2.8f);
        if (rmsdB >= threshold) {
            heardSpeechAudio = true;
            lastActivityMs = Math.max(lastActivityMs, nowMs);
        } else if (rmsdB >= 0f && rmsdB < MIN_ACTIVE_VOICE_RMS_DB) {
            ambientRmsDb = ambientRmsDb * 0.9f + rmsdB * 0.1f;
        }
    }

    synchronized String updatePartial(String partialText, long nowMs) {
        if (!active) return currentText();
        String cleaned = partialText == null ? "" : partialText.trim();
        if (!cleaned.isEmpty()) {
            detectSlowCadenceIfPaused(nowMs);
            livePartial = cleaned;
            userSpokeAnything = true;
            lastActivityMs = Math.max(lastActivityMs, nowMs);
        }
        return currentText();
    }

    synchronized String commitSegment(String segmentText, long nowMs) {
        if (!active) return currentText();
        String cleaned = segmentText == null ? "" : segmentText.trim();
        if (!cleaned.isEmpty()) {
            detectSlowCadenceIfPaused(nowMs);
            if (committedSegments.length() > 0) {
                committedSegments.append(' ');
            }
            committedSegments.append(cleaned);
            userSpokeAnything = true;
            lastActivityMs = Math.max(lastActivityMs, nowMs);
            completedSegmentsCount++;
            lastSegmentEndMs = nowMs;
        }
        livePartial = "";
        return currentText();
    }

    private void detectSlowCadenceIfPaused(long nowMs) {
        if (completedSegmentsCount > 0 && lastSegmentEndMs > 0L) {
            if ((nowMs - lastSegmentEndMs) >= SLOW_CADENCE_GAP_MS) {
                slowCadenceDetected = true;
            }
            lastSegmentEndMs = 0L;
        }
    }

    synchronized String currentText() {
        StringBuilder out = new StringBuilder();
        appendChunk(out, baseText);
        appendChunk(out, committedSegments.toString());
        appendChunk(out, livePartial);
        return out.toString().trim();
    }

    private String newlySpokenText() {
        StringBuilder out = new StringBuilder();
        appendChunk(out, committedSegments.toString());
        appendChunk(out, livePartial);
        return out.toString().trim();
    }

    synchronized boolean hasSpokenNewContent() {
        return userSpokeAnything || committedSegments.length() > 0 || !livePartial.isEmpty();
    }

    static boolean endsWithContinuationCue(String text) {
        String normalized = normalizeTrailingSpeech(text);
        if (normalized.isEmpty()) {
            return false;
        }
        for (String phrase : CONTINUATION_PHRASES) {
            if (normalized.equals(phrase) || normalized.endsWith(" " + phrase)) {
                return true;
            }
        }
        String[] words = normalized.split("\\s+");
        String lastWord = words[words.length - 1];
        return CONTINUATION_WORDS.contains(lastWord);
    }

    static boolean isStandaloneShortReply(String text) {
        String normalized = normalizeTrailingSpeech(text);
        if (normalized.isEmpty()) {
            return false;
        }
        return STANDALONE_SHORT_REPLIES.contains(normalized);
    }

    static boolean isUnintelligibleNoiseText(String text) {
        if (text == null) return true;
        String cleaned = text.trim()
            .toLowerCase(new Locale("pt", "BR"))
            .replaceAll("[.,!?;:…\"'()\\-]+", " ")
            .replaceAll("\\s+", " ")
            .trim();
        if (cleaned.isEmpty() || !cleaned.matches(".*[\\p{L}\\p{N}].*")) {
            return true;
        }
        if (cleaned.matches("^([\\p{L}])\\1{2,}$")) {
            return true;
        }
        String[] words = cleaned.split("\\s+");
        for (String word : words) {
            if (!NOISE_ONLY_WORDS.contains(word)) {
                return false;
            }
        }
        return true;
    }

    static boolean isAffirmativeConfirmation(String text) {
        String normalized = normalizeTrailingSpeech(text);
        return !normalized.isEmpty() && AFFIRMATIVE_CONFIRMATIONS.contains(normalized);
    }

    static UtteranceClarity classifyUtterance(String text, float lowestConfidence, boolean manualFinish) {
        if (isUnintelligibleNoiseText(text)) {
            return UtteranceClarity.UNINTELLIGIBLE_SOUND;
        }
        if (!manualFinish && lowestConfidence >= 0f && lowestConfidence < LOW_CONFIDENCE_THRESHOLD
                && countWords(text) <= 4 && !isStandaloneShortReply(text)) {
            return UtteranceClarity.LOW_CONFIDENCE;
        }
        String trimmedRaw = text == null ? "" : text.trim();
        if (!manualFinish && !trimmedRaw.endsWith("?") && !trimmedRaw.endsWith("!")
                && endsWithContinuationCue(text)) {
            return UtteranceClarity.HALF_SPOKEN;
        }
        return UtteranceClarity.CLEAR;
    }

    static String buildClarificationQuestion(UtteranceClarity clarity, String capturedText) {
        String clean = capturedText == null ? "" : capturedText
            .replaceAll("[*_#`~|^\\\\<>\\[\\]{}$\"]+", "")
            .replaceAll("\\s+", " ")
            .trim();
        switch (clarity) {
            case UNINTELLIGIBLE_SOUND:
                return "Desculpe, ouvi um som, mas não consegui entender direito. Pode repetir com calma o que você queria dizer?";
            case LOW_CONFIDENCE:
                return clean.isEmpty()
                    ? "Não tenho certeza se entendi direito o que você falou. Pode repetir com calma?"
                    : "Não tenho certeza se entendi direito o que você falou. Eu escutei " + clean
                        + ". Era isso mesmo ou você quer repetir com calma?";
            case HALF_SPOKEN:
                return clean.isEmpty()
                    ? "Parece que a sua frase ficou pela metade. Pode continuar de onde parou, estou te ouvindo com calma."
                    : "Parece que a sua frase ficou pela metade em " + clean
                        + ". Pode continuar de onde parou, estou te ouvindo com calma.";
            default:
                return "";
        }
    }

    synchronized long effectivePatienceMs() {
        long effective = patienceMs;
        if (!hasSpokenNewContent()) {
            return effective;
        }
        String spokenOnly = newlySpokenText();
        if (spokenOnly.isEmpty()) {
            spokenOnly = currentText();
        }
        if (endsWithContinuationCue(spokenOnly)) {
            effective += CONTINUATION_CUE_BONUS_MS;
        }
        int words = countWords(spokenOnly);
        if (words > 0 && words <= 2 && !isStandaloneShortReply(spokenOnly)) {
            effective += MICRO_START_BONUS_MS;
        }
        if (slowCadenceDetected) {
            effective += SLOW_CADENCE_BONUS_MS;
        }
        return Math.min(effective, Math.max(patienceMs, MAX_EFFECTIVE_PATIENCE_MS));
    }

    synchronized long remainingSilenceMs(long nowMs) {
        if (!active) return 0L;
        long reference = hasSpokenNewContent() ? lastActivityMs : sessionStartedMs;
        long limit = hasSpokenNewContent() ? effectivePatienceMs() : initialIdleMs;
        long elapsed = Math.max(0L, nowMs - reference);
        return Math.max(0L, limit - elapsed);
    }

    synchronized boolean shouldAutoSubmitOnSilence(long nowMs) {
        if (!active || !hasSpokenNewContent()) return false;
        return remainingSilenceMs(nowMs) == 0L;
    }

    synchronized boolean isReadyToFinishBySilence(long nowMs) {
        if (!active) return false;
        if (liveMode && !hasSpokenNewContent()) {
            return false;
        }
        return remainingSilenceMs(nowMs) == 0L;
    }

    synchronized boolean shouldRestartSegmentOnEnd(long nowMs) {
        if (!active) return false;
        if (liveMode && !hasSpokenNewContent()) {
            return true;
        }
        return !isReadyToFinishBySilence(nowMs);
    }

    synchronized String finishNow() {
        if (!livePartial.isEmpty()) {
            if (committedSegments.length() > 0) {
                committedSegments.append(' ');
            }
            committedSegments.append(livePartial);
            livePartial = "";
        }
        String result = currentText();
        active = false;
        return result;
    }

    synchronized void cancel() {
        active = false;
        liveMode = false;
        lastSegmentEndMs = 0L;
        slowCadenceDetected = false;
        completedSegmentsCount = 0;
        committedSegments.setLength(0);
        livePartial = "";
        baseText = "";
        userSpokeAnything = false;
        heardSpeechAudio = false;
        lowestConfidence = -1f;
        ambientRmsDb = 3.5f;
    }

    private static String normalizeTrailingSpeech(String text) {
        if (text == null) return "";
        String cleaned = text.trim().toLowerCase(new Locale("pt", "BR"));
        cleaned = cleaned.replaceAll("[.,!?;:…\"'()]+$", "").trim();
        return cleaned.replaceAll("\\s+", " ");
    }

    private static int countWords(String text) {
        if (text == null) return 0;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return 0;
        return trimmed.split("\\s+").length;
    }

    private static void appendChunk(StringBuilder out, String chunk) {
        if (chunk == null) return;
        String trimmed = chunk.trim();
        if (trimmed.isEmpty()) return;
        if (out.length() > 0) {
            out.append(' ');
        }
        out.append(trimmed);
    }
}
