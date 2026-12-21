package br.com.professorai;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.VideoView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int DICTATION = 1;
    private static final int MIC_PERMISSION_REQUEST = 2;
    private static final int DICTATION_SEARCH = 3;
    private static final int DICTATION_FREE_DOUBT = 4;
    private static final int PICK_APOSTILA_FILE = 5;
    private static final int CAPTURE_APOSTILA_PHOTO = 6;
    private static final int VOICE_TARGET_NONE = 0;
    private static final int VOICE_TARGET_CLASSROOM = 1;
    private static final int VOICE_TARGET_SEARCH = 2;
    private static final int VOICE_TARGET_FREE_DOUBT = 3;
    private static final int MAX_HISTORY_TURNS = 40;
    private static final int MAX_TURNS_SENT_TO_TEACHER = 6;
    private static final Locale PORTUGUESE = Locale.forLanguageTag("pt-BR");
    private static final String APP_GUIDE_SPEECH =
        "O Professor AI tem quatro abas de navegação: Aula, Trilha, Matérias e Ajustes. "
        + "Na aba Aula, você conversa por voz ao vivo ou por texto com o professor de cada matéria, com voz própria, exercícios e vídeos educativos, além do botão Pesquisar para rever aulas ou tirar dúvidas fora da trilha. "
        + "Na aba Trilha, fica sua sequência de estudos por matéria, concluindo uma matéria inteira antes de liberar a próxima. "
        + "Na aba Matérias, você escolhe sua série e disciplina. "
        + "E na aba Ajustes, você personaliza estilo de explicação, tamanho das respostas, "
        + "vozes dos professores, paciência na escuta de voz, tamanho do texto, velocidade e tom da voz, alto contraste, conta Google e servidor.";

    private enum Screen {
        WELCOME,
        GOOGLE_LOGIN,
        SERVER_SETTINGS,
        SEARCH,
        VIDEO_PLAYER,
        APOSTILAS,
        CONVERSATIONS,
        TAB_CLASSROOM,
        TAB_TRAIL,
        TAB_SUBJECTS,
        TAB_SETTINGS
    }

    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService mediaExecutor = Executors.newSingleThreadExecutor();
    // Sintetiza as frases da resposta em paralelo (a voz comeca pela 1a enquanto as outras ficam prontas).
    private final ExecutorService ttsPrefetchExecutor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final GenerousVoiceSession voiceSession = new GenerousVoiceSession();
    private final List<TutorClient.Turn> history = new ArrayList<>();
    private final List<Integer> draftTrailSubjects = new ArrayList<>();
    private final List<Voice> availablePtBrVoices = new ArrayList<>();
    private List<LessonHistoryStore.LessonRecord> lessonHistory = new ArrayList<>();
    private List<ConversationStore.Conversation> conversations = new ArrayList<>();
    private String activeConversationId = "";
    private String pendingDeleteConversationId = "";
    private boolean confirmDeleteAllConversations;
    private boolean suppressConversationSave;
    private boolean livePaused;
    private int liveSilentHolds;
    private String heldLiveText = "";
    private int heldLiveCount;
    private Button stopLiveButton;
    private Button clearAllConversationsButton;

    private int grade = -1;
    private int subject = -1;
    private int speechRateIndex = 1;
    private int voicePitchIndex = 1;
    private int voicePatienceIndex = 2;
    private int textScaleIndex = 0;
    private int explanationStyleIndex = 0;
    private int responseLengthIndex = 1;
    private int draftTrailMinutes = 30;
    private int draftTrailGoalIndex = 0;
    private int searchFreeSubjectIndex = 0;
    private int visionModeIndex = UiAccessibilityHelper.VISION_MODE_BLIND;
    private int activeVoiceTarget = VOICE_TARGET_NONE;
    private Screen screen = Screen.WELCOME;
    private Screen returnScreen = Screen.GOOGLE_LOGIN;
    private boolean autoRead = true;
    private boolean useHumanServerVoice = true;
    private boolean distinctTeacherVoices = true;
    private boolean visionModeChosen;
    private boolean highContrastDark;
    private boolean hapticEnabled = true;
    private boolean keepScreenOn = true;
    private boolean choosingGrade;
    private boolean editingTrail;
    private boolean voiceReady;
    private boolean loading;
    private boolean destroyed;
    private boolean focusHeadingOnRender;
    private boolean teacherSuggestsAdvance;
    private boolean videoPrepared;
    private boolean videoPausedByUser;
    private boolean liveVoiceMode;
    private boolean exerciseHintVisible;
    private boolean autoVideoReady;
    private boolean autoVideoSpeechFinished;
    private boolean videoAutoOpened;
    private boolean resumeLiveAfterVideo;
    private boolean boardDrawerExpanded;
    private boolean actionsDrawerExpanded;
    private boolean micPermissionDeniedOnce;
    private long liveUtteranceSeq;
    private int activeRequestId;
    private int activeImageRequestId;
    private int activeAutoVideoRequestId;
    private int activeSpeechRequestId;
    private int activeApostilaRequestId;
    private boolean apostilasBusy;
    private String studentId = "";
    private String pendingApostilaTitle = "";
    private String pendingApostilaPages = "";
    private String pendingCameraCaptureFileName = "";
    private TutorClient.KnowledgeStateResult currentKnowledgeState;
    private MediaPlayer neuralVoicePlayer;
    private File currentNeuralAudioFile;
    private AudioFocusRequest neuralAudioFocusRequest;
    private String activeLiveUtteranceId = "";
    private String activeAutoVideoUtteranceId = "";
    private String activeGuestUtteranceId = "";
    private String pendingHostReturnSpeech = "";
    private String pendingHostReturnSubject = "";
    private boolean pendingHostReturnWaitForVideo;

    private StudyTrailEngine.TrailState trailState;
    private LessonSessionEngine.LessonSession activeLessonSession;
    private LearnerProfileEngine.LearnerProfile learnerProfile = new LearnerProfileEngine.LearnerProfile();
    private final List<String> boardPoints = new ArrayList<>();
    private final List<String> exerciseOptions = new ArrayList<>();
    private String activeTrailStepId = "";
    private String serverUrl = TutorClient.DEFAULT_SERVER_URL;
    private String serverDraft = TutorClient.DEFAULT_SERVER_URL;
    private String lessonTopic = "";
    private String draft = "";
    private String lastHalfSpokenPromptedText = "";
    private String pendingLowConfidenceText = "";
    private String answer = "";
    private String lastQuestion = "";
    private String searchQuery = "";
    private String freeDoubtDraft = "";
    private String activeClassroomPhaseLabel = "";
    private String activeNextActionLabel = "";
    private String boardTitle = "";
    private String boardHighlight = "";
    private String exerciseTitle = "";
    private String exercisePrompt = "";
    private String exerciseHint = "";
    private String suggestedVideoTitle = "";
    private String suggestedVideoScenesJson = "";
    private String suggestedImageJson = "";
    private String suggestedImageDescription = "";
    private String currentImageUrl = "";
    private String currentImageTitle = "";
    private String currentImageDescription = "";
    private Bitmap currentImageBitmap;
    private String currentVideoUrl = "";
    private String currentVideoTitle = "";
    private String currentVideoTeacher = "";
    private String currentVideoTranscript = "";
    private double currentVideoDurationSeconds = 0.0;
    private String pendingAutoVideoUrl = "";
    private String pendingAutoVideoTitle = "";
    private String pendingAutoVideoTeacher = "";
    private String pendingAutoVideoTranscript = "";
    private double pendingAutoVideoDurationSeconds = 0.0;
    private String pendingStatus = "";
    private String pendingSpeech = "";
    private String loginGuidance = "Para usar sua assinatura do Gemini nas aulas, entre na sua conta Google.";

    private TextToSpeech voice;
    private SpeechRecognizer speechRecognizer;
    private final BargeInAudioMonitor bargeInMonitor = new BargeInAudioMonitor();
    private final LiveVoiceTurnRecorder liveTurnRecorder = new LiveVoiceTurnRecorder();
    private final Runnable voiceSilenceCheckRunnable = this::checkVoiceSilenceTimeout;
    private final Runnable silentHoldTimeoutRunnable = this::sendHeldLiveTextNow;
    private boolean teacherSpeakingNow;
    private boolean transcribingLiveTurn;
    private boolean serverLiveSttAvailable = true;
    private int sttConsecutiveFailures;
    private int activeSttRequestId;
    private UiAccessibilityHelper.Palette palette = UiAccessibilityHelper.palette(false);
    private LinearLayout page;
    private ScrollView classroomScrollView;
    private LinearLayout fixedTopHeader;
    private LinearLayout fixedBottomFooter;
    private TextView mainHeading;
    private TextView classroomTopContextView;
    private TextView classroomTopicSummaryView;
    private TextView classroomStatePillView;
    private EditText question;
    private EditText serverInput;
    private EditText searchInput;
    private EditText freeDoubtInput;
    private EditText apostilaTitleInput;
    private EditText apostilaPagesInput;
    private TextView liveTranscriptView;
    private TextView conversationHeadingView;
    private LinearLayout conversationContainer;
    private LinearLayout boardDrawerContent;
    private LinearLayout actionsCard;
    private Button toggleBoardDrawerButton;
    private Button toggleActionsDrawerButton;
    private Button quickResumeTrailButton;
    private Button quickOpenTrailButton;
    private TextView status;
    private TextView classroomPhaseBadge;
    private TextView classroomGuidanceView;
    private LinearLayout lessonStepperCard;
    private TextView lessonStepHeadingView;
    private TextView lessonStepPillsView;
    private View lessonProgressFillView;
    private View lessonProgressRestView;
    private TextView lessonRequirementView;
    private LinearLayout lessonNavigationCard;
    private TextView lessonNavStatusView;
    private LinearLayout boardCard;
    private TextView boardLabelView;
    private TextView boardTitleView;
    private LinearLayout boardPointsContainer;
    private TextView boardHighlightView;
    private Button speakBoardButton;
    private Button copyBoardButton;
    private LinearLayout exerciseCardLayout;
    private TextView exerciseTitleView;
    private TextView exercisePromptView;
    private TextView exerciseHintView;
    private LinearLayout exerciseOptionsContainer;
    private Button exerciseHintButton;
    private LinearLayout illustrationCard;
    private ImageView illustrationImageView;
    private TextView illustrationCaptionView;
    private VideoView videoView;

    private Button startGoogleLoginButton;
    private Button checkGoogleLoginButton;
    private Button speakLoginButton;
    private Button loginServerSettingsButton;

    private Button dictateButton;
    private Button interruptTeacherButton;
    private Button finishVoiceButton;
    private Button searchVoiceButton;
    private Button searchFinishVoiceButton;
    private Button freeDoubtVoiceButton;
    private Button freeDoubtFinishVoiceButton;
    private Button sendButton;
    private Button read;
    private Button stop;
    private Button generateImageButton;
    private Button previousLessonStageButton;
    private Button advanceLessonStageButton;
    private Button difficultyTrailStepButton;
    private Button videoLessonButton;
    private Button videoPlayPauseButton;
    private Button continueLessonButton;
    private Button askExerciseButton;
    private Button anotherExampleButton;
    private Button resetChat;
    private Button testServerButton;
    private Button backFromServerButton;
    private Button explanationStyleButton;
    private Button responseLengthButton;
    private Button speechRateButton;
    private Button voicePitchButton;
    private Button voicePatienceButton;
    private Button textScaleButton;
    private Button accountButton;
    private Button clearHistoryButton;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        SharedPreferences prefs = preferences();
        studentId = prefs.getString("studentId", "").trim();
        if (studentId.isEmpty()) {
            studentId = "aluno-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            prefs.edit().putString("studentId", studentId).apply();
        }
        grade = prefs.getInt("grade", -1);
        int gradeSchemaVersion = prefs.getInt("gradeSchemaVersion", 1);
        if (gradeSchemaVersion < 2) {
            SharedPreferences.Editor schemaEdit = prefs.edit().putInt("gradeSchemaVersion", 2);
            if (grade >= 0 && grade <= 4) {
                grade += 3;
                schemaEdit.putInt("grade", grade);
            }
            schemaEdit.apply();
        }
        subject = prefs.getInt("subject", -1);
        lessonTopic = prefs.getString("lessonTopic", "");
        autoRead = prefs.getBoolean("autoRead", true);
        useHumanServerVoice = prefs.getBoolean("useHumanServerVoice", true);
        distinctTeacherVoices = prefs.getBoolean("distinctTeacherVoices", true);
        visionModeChosen = prefs.getBoolean("visionModeChosen", false);
        int defaultVision = UiAccessibilityHelper.VISION_MODE_BLIND;
        visionModeIndex = UiAccessibilityHelper.clampVisionModeIndex(
            prefs.getInt("visionModeIndex", defaultVision));
        highContrastDark = prefs.getBoolean("highContrastDark", false);
        hapticEnabled = prefs.getBoolean("hapticEnabled", true);
        keepScreenOn = prefs.getBoolean("keepScreenOn", true);
        speechRateIndex = UiAccessibilityHelper.clampSpeechRateIndex(prefs.getInt("speechRateIndex", 1));
        voicePitchIndex = UiAccessibilityHelper.clampIndex(
            prefs.getInt("voicePitchIndex", 1), UiAccessibilityHelper.VOICE_PITCHES.length, 1);
        voicePatienceIndex = UiAccessibilityHelper.clampVoicePatienceIndex(
            prefs.getInt("voicePatienceIndex", 2));
        textScaleIndex = UiAccessibilityHelper.clampIndex(
            prefs.getInt("textScaleIndex", 0), UiAccessibilityHelper.TEXT_SCALES.length, 0);
        explanationStyleIndex = UiAccessibilityHelper.clampIndex(
            prefs.getInt("explanationStyleIndex", 0), UiAccessibilityHelper.EXPLANATION_STYLE_KEYS.length, 0);
        responseLengthIndex = UiAccessibilityHelper.clampIndex(
            prefs.getInt("responseLengthIndex", 1), UiAccessibilityHelper.RESPONSE_LENGTH_KEYS.length, 1);
        serverUrl = prefs.getString("serverUrl", TutorClient.DEFAULT_SERVER_URL);
        serverDraft = serverUrl;
        palette = UiAccessibilityHelper.palette(highContrastDark);
        applyKeepScreenOn();

        validateCurriculumIndices();
        trailState = StudyTrailEngine.fromJson(prefs.getString("trailJson", ""));
        if (trailState != null && trailState.gradeIndex != grade) {
            trailState = null;
        }
        activeTrailStepId = prefs.getString("activeTrailStepId", "");
        if (trailState == null || trailState.findStep(activeTrailStepId) == null) {
            activeTrailStepId = "";
        }
        lessonHistory = LessonHistoryStore.fromJson(prefs.getString("lessonHistoryJson", ""));
        conversations = ConversationStore.fromJson(prefs.getString("conversationsJson", ""));
        activeConversationId = prefs.getString("activeConversationId", "");
        learnerProfile = LearnerProfileEngine.fromJson(prefs.getString("learnerProfileJson", ""));
        activeLessonSession = LessonSessionEngine.fromJson(prefs.getString("lessonSessionJson", ""));
        if (activeLessonSession != null && (activeLessonSession.gradeIndex != grade || activeLessonSession.subjectIndex != subject)) {
            activeLessonSession = null;
        }
        if (subject >= 0) {
            searchFreeSubjectIndex = subject;
        }
        syncTrailDraftFromState();

        boolean welcomeSeen = prefs.getBoolean("welcomeSeen", false);
        boolean startWithAuthCheck = false;

        if (state == null) {
            if (!welcomeSeen || !hasMicPermission()) {
                screen = Screen.WELCOME;
                returnScreen = Screen.WELCOME;
                if (autoRead && !isTouchExplorationEnabled()) {
                    speakText(UiAccessibilityHelper.WELCOME_SPEECH);
                }
            } else {
                screen = Screen.GOOGLE_LOGIN;
                returnScreen = Screen.GOOGLE_LOGIN;
                startWithAuthCheck = true;
                if (autoRead && !isTouchExplorationEnabled()) {
                    speakText("Olá! Bem-vindo de volta ao Professor AI. Conferindo sua conta Google.");
                }
            }
        } else {
            grade = state.getInt("grade", grade);
            subject = state.getInt("subject", subject);
            validateCurriculumIndices();
            choosingGrade = state.getBoolean("choosingGrade", false);
            editingTrail = state.getBoolean("editingTrail", false);
            StudyTrailEngine.TrailState restoredTrail = StudyTrailEngine.fromJson(state.getString("trailJson", ""));
            if (restoredTrail != null && restoredTrail.gradeIndex == grade) {
                trailState = restoredTrail;
            }
            activeTrailStepId = state.getString("activeTrailStepId", activeTrailStepId);
            draftTrailMinutes = state.getInt("draftTrailMinutes", draftTrailMinutes);
            draftTrailGoalIndex = state.getInt("draftTrailGoalIndex", draftTrailGoalIndex);
            try {
                screen = Screen.valueOf(state.getString("screen", defaultMainTab().name()));
            } catch (IllegalArgumentException ignored) {
                screen = defaultMainTab();
            }
            try {
                returnScreen = Screen.valueOf(state.getString("returnScreen", Screen.GOOGLE_LOGIN.name()));
            } catch (IllegalArgumentException ignored) {
                returnScreen = Screen.GOOGLE_LOGIN;
            }
            lessonTopic = state.getString("lessonTopic", lessonTopic);
            draft = state.getString("draft", "");
            answer = state.getString("answer", "");
            lastQuestion = state.getString("lastQuestion", "");
            searchQuery = state.getString("searchQuery", "");
            freeDoubtDraft = state.getString("freeDoubtDraft", "");
            searchFreeSubjectIndex = state.getInt("searchFreeSubjectIndex", Math.max(0, subject));
            activeClassroomPhaseLabel = state.getString("activeClassroomPhaseLabel", "");
            activeNextActionLabel = state.getString("activeNextActionLabel", "");
            boardTitle = state.getString("boardTitle", "");
            boardHighlight = state.getString("boardHighlight", "");
            restoreBoardPoints(state.getString("boardPointsJson", ""));
            exerciseTitle = state.getString("exerciseTitle", "");
            exercisePrompt = state.getString("exercisePrompt", "");
            exerciseHint = state.getString("exerciseHint", "");
            exerciseHintVisible = state.getBoolean("exerciseHintVisible", false);
            boardDrawerExpanded = state.getBoolean("boardDrawerExpanded", false);
            actionsDrawerExpanded = state.getBoolean("actionsDrawerExpanded", false);
            restoreExerciseOptions(state.getString("exerciseOptionsJson", ""));
            LessonSessionEngine.LessonSession restoredSession = LessonSessionEngine.fromJson(state.getString("lessonSessionJson", ""));
            if (restoredSession != null && restoredSession.gradeIndex == grade && restoredSession.subjectIndex == subject) {
                activeLessonSession = restoredSession;
            }
            String profileJson = state.getString("learnerProfileJson", "");
            if (!profileJson.isEmpty()) {
                learnerProfile = LearnerProfileEngine.fromJson(profileJson);
            }
            teacherSuggestsAdvance = state.getBoolean("teacherSuggestsAdvance", false);
            suggestedVideoTitle = state.getString("suggestedVideoTitle", "");
            suggestedVideoScenesJson = state.getString("suggestedVideoScenesJson", "");
            suggestedImageJson = state.getString("suggestedImageJson", "");
            suggestedImageDescription = state.getString("suggestedImageDescription", "");
            currentImageUrl = state.getString("currentImageUrl", "");
            currentImageTitle = state.getString("currentImageTitle", "");
            currentImageDescription = state.getString("currentImageDescription", "");
            visionModeIndex = UiAccessibilityHelper.clampVisionModeIndex(
                state.getInt("visionModeIndex", visionModeIndex));
            visionModeChosen = state.getBoolean("visionModeChosen", visionModeChosen);
            voicePatienceIndex = UiAccessibilityHelper.clampVoicePatienceIndex(
                state.getInt("voicePatienceIndex", voicePatienceIndex));
            currentVideoUrl = state.getString("currentVideoUrl", "");
            currentVideoTitle = state.getString("currentVideoTitle", "");
            currentVideoTeacher = state.getString("currentVideoTeacher", "");
            currentVideoTranscript = state.getString("currentVideoTranscript", "");
            currentVideoDurationSeconds = state.getDouble("currentVideoDurationSeconds", 0.0);
            serverDraft = state.getString("serverDraft", serverUrl);
            pendingApostilaTitle = state.getString("pendingApostilaTitle", "");
            pendingApostilaPages = state.getString("pendingApostilaPages", "");
            pendingCameraCaptureFileName = state.getString("pendingCameraCaptureFileName", "");
            pendingStatus = state.getString("pendingStatus", "");
            loginGuidance = state.getString("loginGuidance", loginGuidance);
            restoreHistory(state.getString("historyJson", ""));
        }

        ensureValidScreen();

        voice = new TextToSpeech(this, result -> runOnUiThread(() -> {
            if (voice != null && result == TextToSpeech.SUCCESS) {
                voiceReady = voice.setLanguage(PORTUGUESE) >= TextToSpeech.LANG_AVAILABLE;
                if (voiceReady) {
                    voice.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String utteranceId) {}

                        @Override public void onDone(String utteranceId) {
                            handleTtsUtteranceFinished(utteranceId, 450L);
                        }

                        @SuppressWarnings("deprecation")
                        @Override public void onError(String utteranceId) {
                            handleTtsUtteranceFinished(utteranceId, 450L);
                        }

                        @Override public void onError(String utteranceId, int errorCode) {
                            handleTtsUtteranceFinished(utteranceId, 450L);
                        }
                    });
                    loadPtBrVoices();
                    applyVoiceSettings();
                    if (autoRead && !pendingSpeech.isEmpty()) {
                        String queued = pendingSpeech;
                        pendingSpeech = "";
                        speakText(queued);
                    }
                }
            }
        }));
        render();
        if (startWithAuthCheck) {
            checkAuthAndProceed();
        }
    }

    private void loadPtBrVoices() {
        availablePtBrVoices.clear();
        if (voice == null || Build.VERSION.SDK_INT < 21) return;
        try {
            Set<Voice> allVoices = voice.getVoices();
            if (allVoices == null) return;
            for (Voice candidate : allVoices) {
                if (candidate == null || candidate.getLocale() == null) continue;
                Locale loc = candidate.getLocale();
                if ("pt".equalsIgnoreCase(loc.getLanguage())
                    && "BR".equalsIgnoreCase(loc.getCountry())) {
                    availablePtBrVoices.add(candidate);
                }
            }
            Collections.sort(availablePtBrVoices, (a, b) -> {
                String na = a.getName() == null ? "" : a.getName();
                String nb = b.getName() == null ? "" : b.getName();
                boolean netA = TeacherFaculty.isHighQualityNetworkVoice(na) || a.isNetworkConnectionRequired();
                boolean netB = TeacherFaculty.isHighQualityNetworkVoice(nb) || b.isNetworkConnectionRequired();
                if (netA != netB) {
                    return netA ? -1 : 1;
                }
                int qualCmp = Integer.compare(b.getQuality(), a.getQuality());
                if (qualCmp != 0) {
                    return qualCmp;
                }
                return na.compareToIgnoreCase(nb);
            });
        } catch (RuntimeException ignored) {
            availablePtBrVoices.clear();
        }
    }

    private void applyKeepScreenOn() {
        if (keepScreenOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void applyVoiceSettings() {
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        applyVoiceSettingsForSubject(currentSubject != null ? currentSubject.name : "");
    }

    private void applyVoiceSettingsForSubject(String targetSubjectName) {
        if (voice != null && voiceReady) {
            String cleanTarget = targetSubjectName == null ? "" : targetSubjectName.trim();
            TeacherFaculty.TeacherProfile teacher = !cleanTarget.isEmpty()
                ? TeacherFaculty.forSubject(cleanTarget)
                : TeacherFaculty.FALLBACK;
            float baseRate = UiAccessibilityHelper.speechRateAt(speechRateIndex);
            float basePitch = UiAccessibilityHelper.voicePitchAt(voicePitchIndex);
            voice.setSpeechRate(TeacherFaculty.effectiveRate(baseRate, teacher, distinctTeacherVoices));
            voice.setPitch(TeacherFaculty.effectivePitch(basePitch, teacher, distinctTeacherVoices));
            if (Build.VERSION.SDK_INT >= 21 && !availablePtBrVoices.isEmpty()) {
                try {
                    if (distinctTeacherVoices && availablePtBrVoices.size() > 1 && !cleanTarget.isEmpty()) {
                        List<String> names = new ArrayList<>();
                        for (Voice item : availablePtBrVoices) {
                            names.add(item.getName());
                        }
                        int chosen = TeacherFaculty.selectVoiceIndex(names, teacher);
                        if (chosen >= 0 && chosen < availablePtBrVoices.size()) {
                            voice.setVoice(availablePtBrVoices.get(chosen));
                        }
                    } else {
                        voice.setVoice(availablePtBrVoices.get(0));
                    }
                } catch (RuntimeException ignored) {
                    // Fallback silently to default TTS voice if engine rejects voice switch.
                }
            }
        }
    }

    private boolean hasMicPermission() {
        return Build.VERSION.SDK_INT < 23
            || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isTouchExplorationEnabled() {
        AccessibilityManager am = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
        return am != null && am.isEnabled() && am.isTouchExplorationEnabled();
    }

    private void validateCurriculumIndices() {
        if (grade < 0 || grade >= SchoolCurriculum.GRADES.length) {
            grade = -1;
            subject = -1;
            lessonTopic = "";
            searchFreeSubjectIndex = 0;
            return;
        }
        if (subject < 0 || SchoolCurriculum.subjectAt(grade, subject) == null) {
            subject = -1;
            lessonTopic = "";
        }
        if (SchoolCurriculum.subjectAt(grade, searchFreeSubjectIndex) == null) {
            searchFreeSubjectIndex = 0;
        }
    }

    private Screen defaultMainTab() {
        if (grade < 0) return Screen.TAB_SUBJECTS;
        return Screen.TAB_CLASSROOM;
    }

    private void ensureValidScreen() {
        if (screen == Screen.WELCOME
            || screen == Screen.GOOGLE_LOGIN
            || screen == Screen.SERVER_SETTINGS
            || screen == Screen.TAB_SETTINGS
            || screen == Screen.TAB_SUBJECTS) {
            return;
        }
        if (screen == Screen.SEARCH || screen == Screen.APOSTILAS || screen == Screen.CONVERSATIONS) {
            if (grade < 0) screen = Screen.TAB_SUBJECTS;
            return;
        }
        if (screen == Screen.VIDEO_PLAYER) {
            if (currentVideoUrl.isEmpty()) screen = Screen.TAB_CLASSROOM;
            return;
        }
        if (grade < 0 || subject < 0) {
            screen = Screen.TAB_CLASSROOM;
        }
    }

    private SharedPreferences preferences() {
        return getSharedPreferences("study", MODE_PRIVATE);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        saveDrafts();
        out.putInt("grade", grade);
        out.putInt("subject", subject);
        out.putBoolean("choosingGrade", choosingGrade);
        out.putBoolean("editingTrail", editingTrail);
        out.putString("trailJson", trailState != null ? trailState.toJson() : "");
        out.putString("activeTrailStepId", activeTrailStepId);
        out.putInt("draftTrailMinutes", draftTrailMinutes);
        out.putInt("draftTrailGoalIndex", draftTrailGoalIndex);
        out.putString("screen", screen.name());
        out.putString("returnScreen", returnScreen.name());
        out.putString("lessonTopic", lessonTopic);
        out.putString("draft", draft);
        out.putString("answer", answer);
        out.putString("lastQuestion", lastQuestion);
        out.putString("searchQuery", searchQuery);
        out.putString("freeDoubtDraft", freeDoubtDraft);
        out.putInt("searchFreeSubjectIndex", searchFreeSubjectIndex);
        out.putString("activeClassroomPhaseLabel", activeClassroomPhaseLabel);
        out.putString("activeNextActionLabel", activeNextActionLabel);
        out.putString("boardTitle", boardTitle);
        out.putString("boardHighlight", boardHighlight);
        out.putString("boardPointsJson", serializeBoardPoints());
        out.putString("exerciseTitle", exerciseTitle);
        out.putString("exercisePrompt", exercisePrompt);
        out.putString("exerciseHint", exerciseHint);
        out.putBoolean("exerciseHintVisible", exerciseHintVisible);
        out.putBoolean("boardDrawerExpanded", boardDrawerExpanded);
        out.putBoolean("actionsDrawerExpanded", actionsDrawerExpanded);
        out.putString("exerciseOptionsJson", serializeExerciseOptions());
        out.putString("lessonSessionJson", activeLessonSession != null ? activeLessonSession.toJson() : "");
        out.putString("learnerProfileJson", learnerProfile != null ? learnerProfile.toJson() : "");
        out.putBoolean("teacherSuggestsAdvance", teacherSuggestsAdvance);
        out.putString("suggestedVideoTitle", suggestedVideoTitle);
        out.putString("suggestedVideoScenesJson", suggestedVideoScenesJson);
        out.putString("suggestedImageJson", suggestedImageJson);
        out.putString("suggestedImageDescription", suggestedImageDescription);
        out.putString("currentImageUrl", currentImageUrl);
        out.putString("currentImageTitle", currentImageTitle);
        out.putString("currentImageDescription", currentImageDescription);
        out.putInt("visionModeIndex", visionModeIndex);
        out.putBoolean("visionModeChosen", visionModeChosen);
        out.putInt("voicePatienceIndex", voicePatienceIndex);
        out.putString("currentVideoUrl", currentVideoUrl);
        out.putString("currentVideoTitle", currentVideoTitle);
        out.putString("currentVideoTeacher", currentVideoTeacher);
        out.putString("currentVideoTranscript", currentVideoTranscript);
        out.putDouble("currentVideoDurationSeconds", currentVideoDurationSeconds);
        out.putString("serverDraft", serverDraft);
        out.putString("pendingApostilaTitle", pendingApostilaTitle);
        out.putString("pendingApostilaPages", pendingApostilaPages);
        out.putString("pendingCameraCaptureFileName", pendingCameraCaptureFileName);
        out.putString("pendingStatus", status != null ? status.getText().toString() : pendingStatus);
        out.putString("loginGuidance", loginGuidance);
        out.putString("historyJson", serializeHistory());
    }

    @Override protected void onResume() {
        super.onResume();
        if (screen == Screen.WELCOME && micPermissionDeniedOnce && hasMicPermission()) {
            micPermissionDeniedOnce = false;
            preferences().edit()
                .putBoolean("welcomeSeen", true)
                .putBoolean("visionModeChosen", true)
                .apply();
            pendingStatus = "Microfone liberado. Verificando sua conta Google...";
            screen = Screen.GOOGLE_LOGIN;
            render();
            checkAuthAndProceed();
        }
    }

    @Override protected void onPause() {
        saveDrafts();
        boolean wasLive = liveVoiceMode || livePaused;
        liveVoiceMode = false;
        stopBargeInMonitor();
        stopLiveVoiceMode("");
        livePaused = wasLive;
        stopAndReleaseVideo();
        super.onPause();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        liveVoiceMode = false;
        stopAllVoicePlayback();
        activeRequestId++;
        activeImageRequestId++;
        destroySpeechRecognizer();
        networkExecutor.shutdownNow();
        mediaExecutor.shutdownNow();
        stopAndReleaseVideo();
        if (voice != null) voice.shutdown();
        ttsPrefetchExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (loading) return;
        if (screen == Screen.VIDEO_PLAYER) {
            returnFromVideoPlayerToClassroom();
            return;
        }
        if (screen == Screen.SERVER_SETTINGS) {
            saveDrafts();
            pendingStatus = "";
            screen = returnScreen == Screen.SERVER_SETTINGS ? Screen.GOOGLE_LOGIN : returnScreen;
            ensureValidScreen();
            render();
            return;
        }
        if (screen == Screen.SEARCH || screen == Screen.APOSTILAS || screen == Screen.CONVERSATIONS) {
            saveDrafts();
            pendingStatus = "";
            screen = (returnScreen == Screen.TAB_CLASSROOM
                || returnScreen == Screen.TAB_TRAIL
                || returnScreen == Screen.TAB_SUBJECTS
                || returnScreen == Screen.TAB_SETTINGS)
                ? returnScreen
                : Screen.TAB_CLASSROOM;
            focusHeadingOnRender = true;
            render();
            return;
        }
        if (screen == Screen.GOOGLE_LOGIN && !hasMicPermission()) {
            pendingStatus = "";
            screen = Screen.WELCOME;
            render();
            return;
        }
        if (screen == Screen.TAB_SUBJECTS && choosingGrade && grade >= 0) {
            choosingGrade = false;
            render();
            return;
        }
        if (screen == Screen.TAB_TRAIL
            || screen == Screen.TAB_SUBJECTS
            || screen == Screen.TAB_SETTINGS) {
            saveDrafts();
            pendingStatus = "";
            switchToTab(Screen.TAB_CLASSROOM);
            return;
        }
        super.onBackPressed();
    }

    private void switchToTab(Screen targetTab) {
        if (loading) return;
        boolean wasLive = liveVoiceMode || livePaused;
        stopLiveVoiceMode("");
        livePaused = wasLive;
        saveDrafts();
        pendingStatus = "";
        screen = targetTab;
        focusHeadingOnRender = true;
        render();
    }

    private void resetViewRefs() {
        stopAndReleaseVideo();
        page = null;
        classroomScrollView = null;
        fixedTopHeader = null;
        fixedBottomFooter = null;
        mainHeading = null;
        classroomTopContextView = null;
        classroomTopicSummaryView = null;
        classroomStatePillView = null;
        question = null;
        serverInput = null;
        searchInput = null;
        freeDoubtInput = null;
        apostilaTitleInput = null;
        apostilaPagesInput = null;
        liveTranscriptView = null;
        conversationContainer = null;
        boardDrawerContent = null;
        actionsCard = null;
        toggleBoardDrawerButton = null;
        toggleActionsDrawerButton = null;
        quickResumeTrailButton = null;
        quickOpenTrailButton = null;
        status = null;
        classroomPhaseBadge = null;
        classroomGuidanceView = null;
        lessonStepperCard = null;
        lessonStepHeadingView = null;
        lessonStepPillsView = null;
        lessonProgressFillView = null;
        lessonProgressRestView = null;
        lessonRequirementView = null;
        boardCard = null;
        boardLabelView = null;
        boardTitleView = null;
        boardPointsContainer = null;
        boardHighlightView = null;
        speakBoardButton = null;
        copyBoardButton = null;
        exerciseCardLayout = null;
        exerciseTitleView = null;
        exercisePromptView = null;
        exerciseHintView = null;
        exerciseOptionsContainer = null;
        exerciseHintButton = null;
        illustrationCard = null;
        illustrationImageView = null;
        illustrationCaptionView = null;
        videoView = null;
        startGoogleLoginButton = null;
        checkGoogleLoginButton = null;
        speakLoginButton = null;
        loginServerSettingsButton = null;
        dictateButton = null;
        stopLiveButton = null;
        clearAllConversationsButton = null;
        confirmDeleteAllConversations = false;
        interruptTeacherButton = null;
        finishVoiceButton = null;
        searchVoiceButton = null;
        searchFinishVoiceButton = null;
        freeDoubtVoiceButton = null;
        freeDoubtFinishVoiceButton = null;
        sendButton = null;
        read = null;
        stop = null;
        generateImageButton = null;
        previousLessonStageButton = null;
        advanceLessonStageButton = null;
        lessonNavigationCard = null;
        lessonNavStatusView = null;
        difficultyTrailStepButton = null;
        videoLessonButton = null;
        videoPlayPauseButton = null;
        continueLessonButton = null;
        askExerciseButton = null;
        anotherExampleButton = null;
        resetChat = null;
        testServerButton = null;
        backFromServerButton = null;
        explanationStyleButton = null;
        responseLengthButton = null;
        speechRateButton = null;
        voicePitchButton = null;
        voicePatienceButton = null;
        textScaleButton = null;
        accountButton = null;
        clearHistoryButton = null;
    }

    private void stopAndReleaseVideo() {
        videoPrepared = false;
        videoPausedByUser = false;
        if (videoView != null) {
            try {
                videoView.stopPlayback();
            } catch (RuntimeException ignored) {
                // Ignore stop errors if MediaPlayer was never initialized.
            }
        }
    }

    private void applyRootInsets(View root) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int left = insets.getSystemWindowInsetLeft();
            int top = insets.getSystemWindowInsetTop();
            int right = insets.getSystemWindowInsetRight();
            int bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.ime());
                left = safe.left;
                top = safe.top;
                right = safe.right;
                bottom = safe.bottom;
            }
            root.setPadding(left, top, right, bottom);
            return insets;
        });
    }

    private void render() {
        palette = UiAccessibilityHelper.palette(highContrastDark);
        resetViewRefs();

        switch (screen) {
            case WELCOME:
                renderSingleScreen("Boas-vindas", this::renderWelcome);
                break;
            case GOOGLE_LOGIN:
                renderSingleScreen("Conta Google e Gemini", this::renderGoogleLogin);
                break;
            case SERVER_SETTINGS:
                renderSingleScreen("Configurar servidor", this::renderServerSettings);
                break;
            case SEARCH:
                renderSingleScreen("Pesquisar aulas e dúvidas", this::renderSearchScreen);
                break;
            case VIDEO_PLAYER:
                renderSingleScreen("Vídeo educativo da aula", this::renderVideoPlayerScreen);
                break;
            case APOSTILAS:
                renderSingleScreen("Minha apostila da escola", this::renderApostilasScreen);
                break;
            case CONVERSATIONS:
                renderSingleScreen("Minhas conversas", this::renderConversationsScreen);
                break;
            case TAB_TRAIL:
                renderTabbedShell(1, "Trilha de estudos", this::renderTrailTab);
                break;
            case TAB_SUBJECTS:
                renderTabbedShell(2, "Período e matérias", this::renderSubjectsTab);
                break;
            case TAB_SETTINGS:
                renderTabbedShell(3, "Ajustes e configurações", this::renderSettingsTab);
                break;
            case TAB_CLASSROOM:
            default:
                renderTabbedShell(0, "Sala de aula", this::renderClassroomTab);
                break;
        }
    }

    private void renderSingleScreen(String paneTitle, Runnable contentBuilder) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(palette.background);
        if (Build.VERSION.SDK_INT >= 28) {
            scroll.setAccessibilityPaneTitle(paneTitle);
        }

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(palette.background);
        page.setPadding(dp(18), dp(16), dp(18), dp(20));
        scroll.addView(page);
        applyRootInsets(scroll);
        setContentView(scroll);
        scroll.requestApplyInsets();

        contentBuilder.run();
        focusAfterRender();
    }

    private void renderTabbedShell(int activeTabIndex, String paneTitle, Runnable contentBuilder) {
        boolean useSideRail = getResources().getConfiguration().screenWidthDp >= 600;
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(useSideRail ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        shell.setBackgroundColor(palette.background);
        if (Build.VERSION.SDK_INT >= 28) {
            shell.setAccessibilityPaneTitle(paneTitle);
        }
        applyRootInsets(shell);

        if (activeTabIndex == 0 && grade >= 0) {
            LinearLayout mainColumn = new LinearLayout(this);
            mainColumn.setOrientation(LinearLayout.VERTICAL);
            mainColumn.setBackgroundColor(palette.background);

            fixedTopHeader = new LinearLayout(this);
            fixedTopHeader.setOrientation(LinearLayout.VERTICAL);
            fixedTopHeader.setBackgroundColor(palette.cardBackground);
            fixedTopHeader.setPadding(dp(12), dp(6), dp(12), dp(6));
            mainColumn.addView(fixedTopHeader, new LinearLayout.LayoutParams(-1, -2));

            View headerDivider = new View(this);
            headerDivider.setBackgroundColor(palette.divider);
            headerDivider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            mainColumn.addView(headerDivider, new LinearLayout.LayoutParams(-1, dp(1)));

            classroomScrollView = new ScrollView(this);
            classroomScrollView.setFillViewport(true);
            classroomScrollView.setBackgroundColor(palette.background);
            page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setBackgroundColor(palette.background);
            page.setPadding(dp(14), dp(10), dp(12), dp(14));
            classroomScrollView.addView(page);
            mainColumn.addView(classroomScrollView, new LinearLayout.LayoutParams(-1, 0, 1f));

            View footerDivider = new View(this);
            footerDivider.setBackgroundColor(palette.divider);
            footerDivider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            mainColumn.addView(footerDivider, new LinearLayout.LayoutParams(-1, dp(1)));

            fixedBottomFooter = new LinearLayout(this);
            fixedBottomFooter.setOrientation(LinearLayout.VERTICAL);
            fixedBottomFooter.setBackgroundColor(palette.cardBackground);
            fixedBottomFooter.setPadding(dp(14), dp(8), dp(12), dp(8));
            mainColumn.addView(fixedBottomFooter, new LinearLayout.LayoutParams(-1, -2));

            shell.addView(mainColumn, useSideRail
                ? new LinearLayout.LayoutParams(0, -1, 1f)
                : new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            ScrollView contentScroll = new ScrollView(this);
            contentScroll.setFillViewport(true);
            contentScroll.setBackgroundColor(palette.background);
            page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setBackgroundColor(palette.background);
            page.setPadding(dp(14), dp(14), dp(12), dp(20));
            contentScroll.addView(page);
            shell.addView(contentScroll, useSideRail
                ? new LinearLayout.LayoutParams(0, -1, 1f)
                : new LinearLayout.LayoutParams(-1, 0, 1f));
        }

        View divider = new View(this);
        divider.setBackgroundColor(palette.divider);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        shell.addView(divider, useSideRail
            ? new LinearLayout.LayoutParams(dp(2), -1)
            : new LinearLayout.LayoutParams(-1, dp(1)));

        LinearLayout navContainer = new LinearLayout(this);
        navContainer.setOrientation(useSideRail ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        navContainer.setBackgroundColor(palette.railBackground);
        navContainer.setPadding(
            dp(useSideRail ? 6 : 6),
            dp(useSideRail ? 12 : 6),
            dp(useSideRail ? 6 : 6),
            dp(useSideRail ? 12 : 8)
        );
        final int totalTabs = UiAccessibilityHelper.TAB_TITLES.length;
        navContainer.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(
                    useSideRail ? totalTabs : 1,
                    useSideRail ? 1 : totalTabs,
                    false
                ));
            }
        });

        final Screen[] tabScreens = {
            Screen.TAB_CLASSROOM,
            Screen.TAB_TRAIL,
            Screen.TAB_SUBJECTS,
            Screen.TAB_SETTINGS
        };

        float tabTextSp = Math.min(scaledSp(13), 15f);
        for (int i = 0; i < totalTabs; i++) {
            final int tabIdx = i;
            final boolean isSelected = (i == activeTabIndex);
            final String title = UiAccessibilityHelper.TAB_TITLES[i];

            Button tab = new Button(this);
            tab.setText(title);
            tab.setAllCaps(false);
            tab.setSingleLine(true);
            tab.setEllipsize(TextUtils.TruncateAt.END);
            tab.setTextSize(tabTextSp);
            tab.setMinHeight(dp(useSideRail ? 64 : 52));
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(4), dp(6), dp(4), dp(6));
            tab.setTypeface(null, isSelected
                ? android.graphics.Typeface.BOLD
                : android.graphics.Typeface.NORMAL);
            tab.setBackground(roundedBox(
                isSelected ? palette.activeTabBg : palette.inactiveTabBg,
                isSelected ? palette.activeTabBg : palette.controlBorder,
                12,
                isSelected ? 2 : 1
            ));
            tab.setTextColor(isSelected ? palette.activeTabText : palette.inactiveTabText);
            tab.setSelected(isSelected);
            tab.setContentDescription(UiAccessibilityHelper.tabContentDescription(i, title, totalTabs));

            tab.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClickable(true);
                    info.setCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo.obtain(
                        useSideRail ? tabIdx : 0,
                        1,
                        useSideRail ? 0 : tabIdx,
                        1,
                        false,
                        Build.VERSION.SDK_INT < 30 && isSelected
                    ));
                    if (Build.VERSION.SDK_INT >= 30) {
                        info.setSelected(false);
                        info.setStateDescription(UiAccessibilityHelper.tabStateDescription(isSelected));
                    } else {
                        info.setSelected(isSelected);
                    }
                }
            });

            LinearLayout.LayoutParams tabParams = useSideRail
                ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (useSideRail) {
                tabParams.setMargins(0, dp(4), 0, dp(8));
            } else {
                tabParams.setMargins(dp(3), 0, dp(3), 0);
            }
            navContainer.addView(tab, tabParams);
            tab.setOnClickListener(view -> {
                performTapHaptic(view);
                if (!loading && screen != tabScreens[tabIdx]) {
                    switchToTab(tabScreens[tabIdx]);
                }
            });
        }

        if (useSideRail) {
            ScrollView railScroll = new ScrollView(this);
            railScroll.setFillViewport(true);
            railScroll.setBackgroundColor(palette.railBackground);
            railScroll.addView(navContainer);
            shell.addView(railScroll, new LinearLayout.LayoutParams(dp(96), -1));
        } else {
            shell.addView(navContainer, new LinearLayout.LayoutParams(-1, -2));
        }

        setContentView(shell);
        shell.requestApplyInsets();

        contentBuilder.run();
        focusAfterRender();
    }

    private void focusAfterRender() {
        if (focusHeadingOnRender && mainHeading != null) {
            focusHeadingOnRender = false;
            mainHeading.setFocusable(true);
            mainHeading.setFocusableInTouchMode(true);
            mainHeading.postDelayed(() -> {
                if (mainHeading != null) {
                    mainHeading.requestFocus();
                    mainHeading.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
                    if (isTouchExplorationEnabled()) {
                        mainHeading.performAccessibilityAction(
                            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                    }
                }
            }, 150L);
        }
    }

    private void renderWelcome() {
        LinearLayout hero = card(page);
        hero.setPadding(dp(12), dp(8), dp(12), dp(8));
        ((LinearLayout.LayoutParams) hero.getLayoutParams()).setMargins(0, 0, 0, dp(8));
        badge(hero, "Reforço escolar");
        mainHeading = headingIn(hero, "Bem-vindo ao Professor AI");
        textIn(hero, "Aulas passo a passo e dúvidas por voz ou texto nas matérias da sua série.", 15);
        TextView disclaimer = textIn(hero, UiAccessibilityHelper.WELCOME_DISCLAIMER, 14);
        disclaimer.setTypeface(null, android.graphics.Typeface.BOLD);

        LinearLayout visionCard = card(page);
        visionCard.setPadding(dp(12), dp(8), dp(12), dp(8));
        ((LinearLayout.LayoutParams) visionCard.getLayoutParams()).setMargins(0, 0, 0, dp(8));
        badge(visionCard, "Perfil ativo: " + UiAccessibilityHelper.visionModeShortLabelAt(visionModeIndex));
        headingIn(visionCard, "Como você prefere estudar?");
        textIn(visionCard,
            "Escolha seu perfil visual para adaptar aulas, descrições, imagens e vídeos:",
            14);
        for (int i = 0; i < UiAccessibilityHelper.VISION_MODE_LABELS.length; i++) {
            final int modeIdx = i;
            String label = UiAccessibilityHelper.visionModeLabelAt(i);
            Button presetBtn = buttonIn(visionCard,
                label,
                i == visionModeIndex,
                () -> applyVisionModePreset(modeIdx, true));
            applySelectableButton(presetBtn, label, i == visionModeIndex);
        }
        status = textIn(visionCard, pendingStatus, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        updateWelcomeStatusLayout();

        LinearLayout actions = card(page);
        actions.setPadding(dp(12), dp(8), dp(12), dp(8));
        ((LinearLayout.LayoutParams) actions.getLayoutParams()).setMargins(0, 0, 0, dp(8));
        secondaryTextIn(actions,
            "Obrigatório para começar: liberar o microfone para conversar por voz e entrar com sua conta Google.",
            14);
        buttonIn(actions, "Permitir microfone e continuar", true, () -> {
            preferences().edit()
                .putBoolean("visionModeChosen", true)
                .apply();
            if (voice != null) voice.stop();
            if (hasMicPermission()) {
                micPermissionDeniedOnce = false;
                preferences().edit()
                    .putBoolean("welcomeSeen", true)
                    .apply();
                pendingStatus = "Microfone já liberado. Verificando sua conta Google...";
                screen = Screen.GOOGLE_LOGIN;
                render();
                checkAuthAndProceed();
            } else if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MIC_PERMISSION_REQUEST);
            }
        });
        if (micPermissionDeniedOnce && !hasMicPermission()) {
            buttonIn(actions, "Abrir permissões do aplicativo", false, () -> {
                Intent settingsIntent = new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)
                );
                try {
                    startActivity(settingsIntent);
                } catch (ActivityNotFoundException ignored) {
                }
            });
        }
        buttonIn(actions, "Ouvir boas-vindas novamente", false, () -> speakText(UiAccessibilityHelper.WELCOME_SPEECH));
    }

    private void applyVisionModePreset(int modeIndex, boolean announce) {
        visionModeIndex = UiAccessibilityHelper.clampVisionModeIndex(modeIndex);
        visionModeChosen = true;
        UiAccessibilityHelper.VisionPreset preset = UiAccessibilityHelper.presetForVisionMode(visionModeIndex);
        autoRead = preset.autoRead;
        highContrastDark = preset.highContrastDark;
        textScaleIndex = preset.textScaleIndex;
        hapticEnabled = preset.hapticEnabled;
        distinctTeacherVoices = preset.distinctTeacherVoices;
        preferences().edit()
            .putInt("visionModeIndex", visionModeIndex)
            .putBoolean("visionModeChosen", true)
            .putBoolean("autoRead", autoRead)
            .putBoolean("highContrastDark", highContrastDark)
            .putInt("textScaleIndex", textScaleIndex)
            .putBoolean("hapticEnabled", hapticEnabled)
            .putBoolean("distinctTeacherVoices", distinctTeacherVoices)
            .apply();
        pendingStatus = preset.confirmationMessage;
        render();
        if (announce && !isTouchExplorationEnabled()) {
            speakText(preset.confirmationMessage);
        } else if (announce && status != null) {
            status.announceForAccessibility(preset.confirmationMessage);
        }
    }

    private void renderGoogleLogin() {
        LinearLayout infoCard = card(page);
        badge(infoCard, "Assinatura Gemini");
        mainHeading = headingIn(infoCard, "Conta Google e Gemini");
        textIn(infoCard, "O login com sua conta Google é obrigatório para usar a assinatura do Gemini no Professor AI. Se ela já estiver conectada no computador, o aplicativo entra direto.", 16);
        status = textIn(infoCard, pendingStatus, 15);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        LinearLayout actions = card(page);
        startGoogleLoginButton = buttonIn(actions, "Entrar com conta Google", true, this::startGoogleLoginFlow);
        checkGoogleLoginButton = buttonIn(actions, "Já fiz login, entrar", false, this::checkAuthAndProceed);
        speakLoginButton = buttonIn(actions, "Ouvir instruções", false, () -> speakText(loginGuidance));
        loginServerSettingsButton = buttonIn(actions, "Configurar servidor", false, () -> openServerSettings(Screen.GOOGLE_LOGIN));

        updateGoogleLoginUi();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != MIC_PERMISSION_REQUEST) return;
        boolean granted = grantResults != null && grantResults.length > 0
            && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            micPermissionDeniedOnce = false;
            if (screen == Screen.WELCOME) {
                preferences().edit()
                    .putBoolean("welcomeSeen", true)
                    .putBoolean("visionModeChosen", true)
                    .apply();
                pendingStatus = "Microfone liberado. Verificando sua conta Google...";
                screen = Screen.GOOGLE_LOGIN;
                render();
                checkAuthAndProceed();
            } else {
                setStatus("Microfone liberado. Você já pode falar com o Professor AI.");
            }
            return;
        }
        micPermissionDeniedOnce = true;
        screen = Screen.WELCOME;
        boolean blockedPermanently = Build.VERSION.SDK_INT >= 23
            && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
        pendingStatus = blockedPermanently
            ? "A permissão de microfone é obrigatória. Como ela foi bloqueada no aparelho, toque em Abrir permissões do aplicativo e libere o microfone."
            : "A permissão de microfone é obrigatória para usar o Professor AI. Toque em Permitir microfone e continuar para liberar o microfone.";
        render();
        if (autoRead && !isTouchExplorationEnabled()) {
            speakText(pendingStatus);
        }
    }

    private void checkAuthAndProceed() {
        if (loading) return;
        loading = true;
        final int requestId = ++activeRequestId;
        final String targetServer = serverUrl;
        setStatus("Verificando sua conta Google e o servidor...");
        updateGoogleLoginUi();

        networkExecutor.execute(() -> {
            TutorClient.AuthStatus auth = TutorClient.checkAuthStatus(targetServer);
            runOnUiThread(() -> {
                if (destroyed || requestId != activeRequestId) return;
                loading = false;
                if (auth.authenticated) {
                    pendingStatus = "";
                    focusHeadingOnRender = true;
                    screen = defaultMainTab();
                    render();
                    if (autoRead && !isTouchExplorationEnabled()) {
                        speakText("Tudo pronto! Vamos estudar.");
                    }
                    return;
                }
                if (!auth.reachable) {
                    loginGuidance = auth.message;
                    setStatus(auth.message);
                    updateGoogleLoginUi();
                    if (autoRead && !isTouchExplorationEnabled()) {
                        speakText("Não encontrei o servidor no computador. Confira o endereço em Configurar servidor.");
                    }
                    return;
                }
                loginGuidance = "Para usar sua assinatura do Gemini nas aulas, toque em Entrar com conta Google.";
                setStatus(auth.message);
                updateGoogleLoginUi();
                if (autoRead && !isTouchExplorationEnabled()) {
                    speakText(loginGuidance);
                }
            });
        });
    }

    private void startGoogleLoginFlow() {
        if (loading) return;
        loading = true;
        final int requestId = ++activeRequestId;
        final String targetServer = serverUrl;
        setStatus("Abrindo o login com sua conta Google...");
        updateGoogleLoginUi();

        networkExecutor.execute(() -> {
            TutorClient.Result result = TutorClient.startGoogleLogin(targetServer);
            runOnUiThread(() -> {
                if (destroyed || requestId != activeRequestId) return;
                loading = false;
                if (result.ok && result.text.startsWith("ALREADY:")) {
                    pendingStatus = "";
                    focusHeadingOnRender = true;
                    screen = defaultMainTab();
                    render();
                    if (autoRead && !isTouchExplorationEnabled()) {
                        speakText("Sua conta Google já está conectada. Vamos estudar!");
                    }
                    return;
                }
                String msg = result.ok ? result.text : result.error;
                loginGuidance = msg;
                setStatus(msg);
                updateGoogleLoginUi();
                if (autoRead) {
                    speakText(msg);
                }
            });
        });
    }

    private void updateGoogleLoginUi() {
        if (screen != Screen.GOOGLE_LOGIN) return;
        if (startGoogleLoginButton != null) startGoogleLoginButton.setEnabled(!loading);
        if (checkGoogleLoginButton != null) {
            checkGoogleLoginButton.setEnabled(!loading);
            checkGoogleLoginButton.setText(loading ? "Verificando conta Google..." : "Já fiz login, entrar");
        }
        if (speakLoginButton != null) speakLoginButton.setEnabled(!loading);
        if (loginServerSettingsButton != null) loginServerSettingsButton.setEnabled(!loading);
    }

    private void renderClassroomTab() {
        if (grade < 0) {
            LinearLayout emptyCard = card(page);
            badge(emptyCard, "Primeiro passo");
            mainHeading = headingIn(emptyCard, "Sala de aula");
            textIn(emptyCard, "Abra a aba Matérias e escolha seu período escolar para entrar na sala de aula da sua série.", 16);
            buttonIn(emptyCard, "Ir para Matérias", true, () -> {
                choosingGrade = true;
                switchToTab(Screen.TAB_SUBJECTS);
            });
            return;
        }

        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        LinearLayout headerTarget = fixedTopHeader != null ? fixedTopHeader : card(page);
        TeacherFaculty.TeacherProfile teacher = currentSubject != null
            ? TeacherFaculty.forSubject(currentSubject.name)
            : TeacherFaculty.FALLBACK;

        classroomTopContextView = new TextView(this);
        classroomTopContextView.setTextSize(scaledSp(12));
        classroomTopContextView.setTypeface(null, android.graphics.Typeface.BOLD);
        classroomTopContextView.setTextColor(palette.primaryButtonBg);
        headerTarget.addView(classroomTopContextView, new LinearLayout.LayoutParams(-1, -2));

        mainHeading = headingIn(headerTarget, currentSubject != null
            ? currentSubject.name
            : "O que você está aprendendo hoje?");
        mainHeading.setTextSize(scaledSp(18));
        mainHeading.setPadding(0, dp(1), 0, dp(1));
        classroomTopicSummaryView = secondaryTextIn(headerTarget, "", 13);
        classroomTopicSummaryView.setPadding(0, dp(1), 0, dp(2));
        classroomTopicSummaryView.setMaxLines(2);
        classroomTopicSummaryView.setEllipsize(TextUtils.TruncateAt.END);

        LinearLayout pillsRow = new LinearLayout(this);
        pillsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pillsParams = new LinearLayout.LayoutParams(-1, -2);
        pillsParams.setMargins(0, dp(2), 0, dp(2));
        headerTarget.addView(pillsRow, pillsParams);

        classroomPhaseBadge = badge(pillsRow, "Sala de aula");
        LinearLayout.LayoutParams phaseBadgeParams = new LinearLayout.LayoutParams(-2, -2);
        phaseBadgeParams.setMargins(0, 0, dp(8), 0);
        classroomPhaseBadge.setLayoutParams(phaseBadgeParams);

        classroomStatePillView = badge(pillsRow,
            UiAccessibilityHelper.classroomStateLabel(loading, liveVoiceMode, voiceSession.isActive(),
                !exercisePrompt.isEmpty()));
        classroomStatePillView.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));

        classroomGuidanceView = secondaryTextIn(headerTarget, activeNextActionLabel, 12);

        lessonStepperCard = card(page);
        badge(lessonStepperCard, "Etapa da trilha");
        lessonStepHeadingView = headingIn(lessonStepperCard, "Explicação");
        lessonStepPillsView = secondaryTextIn(lessonStepperCard, "", 13);
        LinearLayout progressTrack = new LinearLayout(this);
        progressTrack.setOrientation(LinearLayout.HORIZONTAL);
        progressTrack.setWeightSum(100f);
        progressTrack.setBackground(roundedBox(palette.progressTrack, palette.cardBorder, 8, 1));
        progressTrack.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams trackParams = new LinearLayout.LayoutParams(-1, dp(10));
        trackParams.setMargins(0, dp(4), 0, dp(6));
        lessonStepperCard.addView(progressTrack, trackParams);
        lessonProgressFillView = new View(this);
        lessonProgressFillView.setBackgroundColor(palette.progressFill);
        progressTrack.addView(lessonProgressFillView, new LinearLayout.LayoutParams(0, -1, 25f));
        lessonProgressRestView = new View(this);
        progressTrack.addView(lessonProgressRestView, new LinearLayout.LayoutParams(0, -1, 75f));
        lessonRequirementView = secondaryTextIn(lessonStepperCard, "", 13);

        LinearLayout conversationCard = card(page);
        conversationHeadingView = headingIn(conversationCard, "Conversa da aula");
        conversationContainer = new LinearLayout(this);
        conversationContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams convParams = new LinearLayout.LayoutParams(-1, -2);
        convParams.setMargins(0, dp(4), 0, dp(8));
        conversationCard.addView(conversationContainer, convParams);

        LinearLayout audioRow = new LinearLayout(this);
        audioRow.setOrientation(LinearLayout.HORIZONTAL);
        audioRow.setBaselineAligned(false);
        conversationCard.addView(audioRow, new LinearLayout.LayoutParams(-1, -2));
        read = buttonIn(audioRow, "Ouvir resposta", false, this::speak);
        read.setContentDescription("Ouvir última resposta do professor");
        LinearLayout.LayoutParams readParams = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        readParams.setMargins(0, dp(4), dp(6), dp(6));
        read.setLayoutParams(readParams);
        stop = buttonIn(audioRow, "Parar leitura", false, this::stopAllVoicePlayback);
        LinearLayout.LayoutParams stopParams = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        stopParams.setMargins(0, dp(4), 0, dp(6));
        stop.setLayoutParams(stopParams);

        lessonNavigationCard = card(page);
        lessonNavStatusView = secondaryTextIn(lessonNavigationCard, "", 14);
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setBaselineAligned(false);
        lessonNavigationCard.addView(navRow, new LinearLayout.LayoutParams(-1, -2));
        previousLessonStageButton = buttonIn(navRow, "Voltar", false, this::goBackInLessonOrTrail);
        LinearLayout.LayoutParams prevParams = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        prevParams.setMargins(0, dp(4), dp(6), dp(6));
        previousLessonStageButton.setLayoutParams(prevParams);
        advanceLessonStageButton = buttonIn(navRow, "Próximo", true, this::goNextInLessonOrTrail);
        LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        nextParams.setMargins(0, dp(4), 0, dp(6));
        advanceLessonStageButton.setLayoutParams(nextParams);
        difficultyTrailStepButton = buttonIn(lessonNavigationCard, "Tive dificuldade (agendar revisão)", false,
            this::markActiveTrailDifficulty);

        exerciseCardLayout = card(page);
        badge(exerciseCardLayout, "Exercício proposto pelo professor");
        exerciseTitleView = headingIn(exerciseCardLayout, "Desafio da aula");
        exercisePromptView = textIn(exerciseCardLayout, "", 16);
        exerciseOptionsContainer = new LinearLayout(this);
        exerciseOptionsContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams optContainerParams = new LinearLayout.LayoutParams(-1, -2);
        optContainerParams.setMargins(0, dp(6), 0, dp(6));
        exerciseCardLayout.addView(exerciseOptionsContainer, optContainerParams);
        exerciseHintButton = buttonIn(exerciseCardLayout, "Ver dica do exercício", false, () -> {
            exerciseHintVisible = !exerciseHintVisible;
            updateClassroomUi();
            if (exerciseHintVisible && !exerciseHint.isEmpty() && autoRead) {
                speakText("Dica: " + exerciseHint);
            }
        });
        exerciseHintView = secondaryTextIn(exerciseCardLayout, "", 14);
        secondaryTextIn(exerciseCardLayout,
            "Responda falando na conversa ao vivo, escolhendo uma das alternativas ou digitando no campo de resposta.",
            13);

        toggleBoardDrawerButton = buttonIn(page, "Ver lousa e esquema da aula", false, () -> {
            boardDrawerExpanded = !boardDrawerExpanded;
            updateClassroomUi();
            if (boardDrawerExpanded) {
                View focusTarget = (boardCard != null && boardCard.getVisibility() == View.VISIBLE
                    && boardTitleView != null)
                    ? boardTitleView
                    : illustrationCaptionView;
                if (boardDrawerContent != null) {
                    scrollClassroomToView(boardDrawerContent);
                }
                if (focusTarget != null && focusTarget.getVisibility() == View.VISIBLE) {
                    focusTarget.postDelayed(() -> {
                        if (destroyed) return;
                        focusTarget.requestFocus();
                        focusTarget.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED);
                        if (isTouchExplorationEnabled()) {
                            focusTarget.performAccessibilityAction(
                                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                        }
                    }, 120L);
                }
                boolean hasIllus = currentImageBitmap != null
                    || !currentImageDescription.isEmpty()
                    || !suggestedImageDescription.isEmpty();
                if (!liveVoiceMode && !teacherSpeakingNow && !voiceSession.isActive()
                        && boardDrawerContent != null) {
                    boardDrawerContent.announceForAccessibility(
                        UiAccessibilityHelper.boardOpenedAnnouncement(
                            boardTitle, boardPoints.size(), hasIllus));
                }
            } else if (toggleBoardDrawerButton != null
                    && !liveVoiceMode && !teacherSpeakingNow && !voiceSession.isActive()) {
                toggleBoardDrawerButton.announceForAccessibility("Resumo da lousa recolhido.");
            }
        });
        boardDrawerContent = new LinearLayout(this);
        boardDrawerContent.setOrientation(LinearLayout.VERTICAL);
        page.addView(boardDrawerContent, new LinearLayout.LayoutParams(-1, -2));

        boardCard = new LinearLayout(this);
        boardCard.setOrientation(LinearLayout.VERTICAL);
        boardCard.setBackground(roundedBox(palette.boardBg, palette.boardBorder, 14, 2));
        boardCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams boardParams = new LinearLayout.LayoutParams(-1, -2);
        boardParams.setMargins(0, 0, 0, dp(12));
        boardDrawerContent.addView(boardCard, boardParams);
        boardLabelView = new TextView(this);
        boardLabelView.setText(UiAccessibilityHelper.boardHeaderLabel(visionModeIndex));
        boardLabelView.setTextSize(scaledSp(12));
        boardLabelView.setTypeface(null, android.graphics.Typeface.BOLD);
        boardLabelView.setTextColor(palette.boardAccent);
        boardCard.addView(boardLabelView);
        boardTitleView = textIn(boardCard, "", 18);
        boardTitleView.setTypeface(null, android.graphics.Typeface.BOLD);
        boardTitleView.setTextColor(palette.boardText);
        boardTitleView.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 28) boardTitleView.setAccessibilityHeading(true);

        boardPointsContainer = new LinearLayout(this);
        boardPointsContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pointsContainerParams = new LinearLayout.LayoutParams(-1, -2);
        pointsContainerParams.setMargins(0, dp(6), 0, dp(6));
        boardCard.addView(boardPointsContainer, pointsContainerParams);

        boardHighlightView = textIn(boardCard, "", 14);
        boardHighlightView.setTypeface(null, android.graphics.Typeface.BOLD);
        boardHighlightView.setTextColor(palette.boardAccent);

        speakBoardButton = buttonIn(boardCard, "Ouvir resumo da lousa", false, this::speakBoardSummary);
        copyBoardButton = buttonIn(boardCard, "Copiar resumo da lousa", false, this::copyBoardSummary);

        illustrationCard = card(boardDrawerContent);
        badge(illustrationCard, "Esquema visual e audiodescrição");
        illustrationImageView = new ImageView(this);
        illustrationImageView.setAdjustViewBounds(true);
        illustrationImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        illustrationImageView.setBackgroundColor(palette.boardBg);
        LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(-1, -2);
        imgParams.setMargins(0, dp(4), 0, dp(8));
        illustrationCard.addView(illustrationImageView, imgParams);
        illustrationCaptionView = textIn(illustrationCard, "", 14);
        illustrationCaptionView.setFocusable(true);
        buttonIn(illustrationCard, "Ouvir audiodescrição do esquema", false, () -> {
            String desc = !currentImageDescription.isEmpty()
                ? currentImageDescription
                : suggestedImageDescription;
            speakTextWithTeacherVoice(desc);
        });

        toggleActionsDrawerButton = buttonIn(page, "Mais ações da aula", false, () -> {
            actionsDrawerExpanded = !actionsDrawerExpanded;
            updateClassroomUi();
            if (actionsDrawerExpanded) {
                scrollClassroomToView(toggleActionsDrawerButton);
            }
        });
        actionsCard = card(page);
        headingIn(actionsCard, "Ações e navegação da aula");
        secondaryTextIn(actionsCard,
            "Estilo: " + UiAccessibilityHelper.explanationStyleLabelAt(explanationStyleIndex)
                + " | Resposta: " + UiAccessibilityHelper.responseLengthLabelAt(responseLengthIndex),
            13);
        buttonIn(actionsCard, "Pesquisar aula ou dúvida livre", false,
            () -> openSearchScreen(Screen.TAB_CLASSROOM));
        quickResumeTrailButton = buttonIn(actionsCard, "Retomar trilha", true, () -> {
            StudyTrailEngine.TrailStep nextStep = trailState != null ? trailState.nextStep() : null;
            if (nextStep != null) launchTrailStep(nextStep);
        });
        quickOpenTrailButton = buttonIn(actionsCard, "Abrir Trilha de estudos", false,
            () -> switchToTab(Screen.TAB_TRAIL));
        buttonIn(actionsCard, "Escolher matéria manualmente", false, () -> {
            choosingGrade = false;
            switchToTab(Screen.TAB_SUBJECTS);
        });
        generateImageButton = buttonIn(actionsCard, "Gerar imagem e esquema da aula", false,
            () -> requestLessonImage(false));
        videoLessonButton = buttonIn(actionsCard, "Gerar e assistir vídeo da aula", false,
            this::requestLessonVideo);
        continueLessonButton = buttonIn(actionsCard, "Continuar aula", false, () -> {
            StudyTrailEngine.TrailStep currentStep = activeTrailStep();
            String stage = currentStep != null ? currentStep.stage : "";
            sendRequest("Continue a aula para o próximo passo.", currentMode(), stage, "", false);
        });
        askExerciseButton = buttonIn(actionsCard, "Exercício", false, () -> {
            StudyTrailEngine.TrailStep currentStep = activeTrailStep();
            String stage = currentStep != null ? currentStep.stage : StudyTrailEngine.STAGE_EXERCICIO;
            sendRequest("Proponha um exercício prático deste conteúdo para eu resolver.", currentMode(), stage, "", false);
        });
        anotherExampleButton = buttonIn(actionsCard, "Outro exemplo", false, () -> {
            StudyTrailEngine.TrailStep currentStep = activeTrailStep();
            String stage = currentStep != null ? currentStep.stage : "";
            sendRequest("Explique novamente com outro exemplo simples do meu ano escolar.",
                currentMode(), stage, "analogias", false);
        });
        buttonIn(actionsCard, "Minha apostila da escola", false,
            () -> openApostilasScreen(Screen.TAB_CLASSROOM));
        resetChat = buttonIn(actionsCard, "Nova aula", false, this::startNewConversation);
        buttonIn(actionsCard, "Minhas conversas", false,
            () -> openConversationsScreen(Screen.TAB_CLASSROOM));

        LinearLayout footerTarget = fixedBottomFooter != null ? fixedBottomFooter : card(page);
        status = textIn(footerTarget, pendingStatus, 13);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        liveTranscriptView = textIn(footerTarget, "", 14);
        liveTranscriptView.setLineSpacing(0f, 1.35f);
        liveTranscriptView.setVisibility(View.GONE);
        interruptTeacherButton = buttonIn(footerTarget, "Falar agora (interromper professor)", true,
            () -> interruptTeacherAndListen(false));
        interruptTeacherButton.setVisibility(View.GONE);
        interruptTeacherButton.setContentDescription("Falar agora e interromper a fala do professor");
        LinearLayout liveRow = new LinearLayout(this);
        liveRow.setOrientation(LinearLayout.HORIZONTAL);
        liveRow.setGravity(Gravity.CENTER_VERTICAL);
        footerTarget.addView(liveRow, new LinearLayout.LayoutParams(-1, -2));
        dictateButton = buttonIn(liveRow, "Iniciar conversa ao vivo", true, this::toggleLiveClassroomVoice);
        LinearLayout.LayoutParams dictateParams = new LinearLayout.LayoutParams(0, -2, 1f);
        dictateParams.setMargins(0, dp(4), dp(8), dp(6));
        dictateButton.setLayoutParams(dictateParams);
        stopLiveButton = buttonIn(liveRow, "Parar", false, () -> stopLiveVoiceMode("Conversa ao vivo encerrada."));
        stopLiveButton.setContentDescription("Parar e encerrar a conversa ao vivo");
        stopLiveButton.setMinWidth(dp(96));
        LinearLayout.LayoutParams liveStopParams = new LinearLayout.LayoutParams(-2, -2);
        liveStopParams.setMargins(0, dp(4), 0, dp(6));
        stopLiveButton.setLayoutParams(liveStopParams);
        stopLiveButton.setVisibility(View.GONE);
        finishVoiceButton = buttonIn(footerTarget, "Terminei de falar (enviar agora)", true,
            this::finalizeVoiceSessionNow);
        finishVoiceButton.setVisibility(View.GONE);

        LinearLayout composerRow = new LinearLayout(this);
        composerRow.setOrientation(LinearLayout.HORIZONTAL);
        composerRow.setGravity(Gravity.CENTER_VERTICAL);
        footerTarget.addView(composerRow, new LinearLayout.LayoutParams(-1, -2));

        String fieldHint = currentSubject == null
            ? "Conte o assunto de hoje"
            : "Escreva sua dúvida";
        question = inputFieldIn(composerRow, fieldHint, draft, true);
        question.setMinLines(1);
        question.setMaxLines(3);
        question.setImeOptions(EditorInfo.IME_ACTION_SEND);
        question.setOnEditorActionListener((v, actionId, event) -> {
            boolean isSendAction = actionId == EditorInfo.IME_ACTION_SEND
                || actionId == EditorInfo.IME_ACTION_DONE;
            boolean isEnter = event != null
                && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                && event.getAction() == KeyEvent.ACTION_DOWN
                && !event.isShiftPressed();
            if (isSendAction || isEnter) {
                if (!loading) submit(false);
                return true;
            }
            return false;
        });
        question.setContentDescription(currentSubject == null
            ? "Campo para escrever o que está aprendendo na escola"
            : "Campo para escrever sua dúvida ou resposta");
        LinearLayout.LayoutParams qParams = new LinearLayout.LayoutParams(0, -2, 1f);
        qParams.setMargins(0, 0, dp(8), 0);
        question.setLayoutParams(qParams);

        sendButton = buttonIn(composerRow, "Enviar", false, () -> submit(false));
        sendButton.setMinWidth(dp(84));
        sendButton.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));

        updateClassroomUi();
    }

    private void renderTrailTab() {
        if (grade < 0) {
            LinearLayout emptyCard = card(page);
            badge(emptyCard, "Primeiro passo");
            mainHeading = headingIn(emptyCard, "Trilha de estudos");
            textIn(emptyCard, "Abra a aba Matérias e escolha seu período escolar para montar uma trilha real.", 16);
            buttonIn(emptyCard, "Ir para Matérias", true, () -> {
                choosingGrade = true;
                switchToTab(Screen.TAB_SUBJECTS);
            });
            return;
        }

        LinearLayout trailCard = card(page);
        badge(trailCard, SchoolCurriculum.GRADES[grade]);
        mainHeading = headingIn(trailCard, "Trilha de estudos");

        if (trailState != null) {
            int done = trailState.completedCount();
            int total = trailState.totalCount();
            int pct = trailState.progressPercent();
            int perDay = StudyTrailEngine.stepsPerDay(trailState.dailyMinutes);
            String progText = "Progresso: " + done + " de " + total + " etapas (" + pct + "%) • Meta: "
                + trailState.dailyMinutes + " min/dia (" + perDay + " por dia)";
            TextView progView = textIn(trailCard, progText, 15);
            progView.setContentDescription(progText.replace(" • ", ", "));

            StudyTrailEngine.TrailStep next = trailState.nextStep();
            if (next != null) {
                badge(trailCard, next.isReview ? "Revisão prioritária" : "Próximo passo");
                textIn(trailCard,
                    "Matéria atual da trilha: " + next.subjectName + " ("
                        + TeacherFaculty.forSubject(next.subjectName).name
                        + ") — conclua todas as etapas desta matéria para liberar a próxima",
                    14);
                textIn(trailCard,
                    next.subjectName + " — " + next.lessonTopic + " (" + StudyTrailEngine.stageLabel(next.stage) + ")",
                    16);
                buttonIn(trailCard, "Estudar agora", true, () -> launchTrailStep(next));
            } else {
                badge(trailCard, "Concluída");
                textIn(trailCard, "Parabéns! Você concluiu todas as etapas desta trilha.", 16);
            }

            List<StudyTrailEngine.TrailStep> today = trailState.todayPlan();
            if (!today.isEmpty()) {
                headingIn(trailCard, "Hoje na sua trilha");
                for (int i = 0; i < today.size(); i++) {
                    StudyTrailEngine.TrailStep step = today.get(i);
                    String prefix = step.isReview ? "Revisão: " : "";
                    textIn(trailCard,
                        (i + 1) + ". " + prefix + step.subjectName + " — "
                            + step.lessonTopic + " (" + StudyTrailEngine.stageLabel(step.stage) + ")",
                        14);
                }
            }

            List<StudyTrailEngine.SubjectProgress> perSubject = trailState.subjectProgress();
            if (!perSubject.isEmpty()) {
                String activeSubjName = trailState.activeSubjectName();
                StringBuilder summary = new StringBuilder("Ordem por matéria: ");
                for (int i = 0; i < perSubject.size(); i++) {
                    if (i > 0) summary.append(" | ");
                    StudyTrailEngine.SubjectProgress sp = perSubject.get(i);
                    int sIdx = -1;
                    SchoolCurriculum.Subject[] gradeSubjects = SchoolCurriculum.subjectsForGrade(grade);
                    for (int g = 0; g < gradeSubjects.length; g++) {
                        if (gradeSubjects[g].name.equals(sp.subjectName)) {
                            sIdx = g;
                            break;
                        }
                    }
                    String stateLabel;
                    if (sIdx >= 0 && trailState.isSubjectCompleted(sIdx)) {
                        stateLabel = "Concluída";
                    } else if (sIdx >= 0 && sIdx == trailState.activeSubjectIndex()) {
                        stateLabel = "Em andamento";
                    } else {
                        stateLabel = activeSubjName.isEmpty()
                            ? "Bloqueada"
                            : "Bloqueada até concluir " + activeSubjName;
                    }
                    summary.append(sp.subjectName).append(": ")
                        .append(sp.completed).append("/").append(sp.total)
                        .append(" (").append(stateLabel).append(")");
                }
                secondaryTextIn(trailCard, summary.toString(), 13);
            }

            buttonIn(trailCard, "Pesquisar aula ou dúvida fora da trilha", false,
                () -> openSearchScreen(Screen.TAB_TRAIL));
            buttonIn(trailCard, editingTrail ? "Fechar ajustes da trilha" : "Ajustar trilha", false, () -> {
                editingTrail = !editingTrail;
                if (editingTrail) syncTrailDraftFromState();
                focusHeadingOnRender = true;
                render();
            });
        } else {
            textIn(trailCard,
                "Monte uma trilha escolhendo as matérias do seu ano e o seu tempo diário. Você conclui uma matéria por vez em sequência, com revisões automáticas.",
                15);
            if (!editingTrail) {
                editingTrail = true;
                syncTrailDraftFromState();
            }
        }

        status = textIn(trailCard, pendingStatus, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        if (trailState == null || editingTrail) {
            LinearLayout builderCard = card(page);
            headingIn(builderCard, "Montar trilha do período");
            secondaryTextIn(builderCard, "Escolha uma ou mais matérias de " + SchoolCurriculum.GRADES[grade] + ":", 14);

            SchoolCurriculum.Subject[] allSubjects = SchoolCurriculum.subjectsForGrade(grade);
            for (int i = 0; i < allSubjects.length; i++) {
                final int subjIdx = i;
                boolean checked = draftTrailSubjects.contains(subjIdx);
                switchIn(builderCard, allSubjects[i].name, checked, isChecked -> {
                    if (isChecked) {
                        if (!draftTrailSubjects.contains(subjIdx)) {
                            draftTrailSubjects.add(subjIdx);
                        }
                    } else {
                        draftTrailSubjects.remove(Integer.valueOf(subjIdx));
                    }
                });
            }

            Button timeBtn = buttonIn(builderCard,
                "Tempo por dia: " + draftTrailMinutes + " minutos ("
                    + StudyTrailEngine.stepsPerDay(draftTrailMinutes) + " etapas)",
                false,
                null);
            timeBtn.setOnClickListener(view -> {
                performTapHaptic(view);
                int curIdx = 1;
                for (int i = 0; i < StudyTrailEngine.DAILY_MINUTES_OPTIONS.length; i++) {
                    if (StudyTrailEngine.DAILY_MINUTES_OPTIONS[i] == draftTrailMinutes) {
                        curIdx = i;
                        break;
                    }
                }
                int nextIdx = (curIdx + 1) % StudyTrailEngine.DAILY_MINUTES_OPTIONS.length;
                draftTrailMinutes = StudyTrailEngine.DAILY_MINUTES_OPTIONS[nextIdx];
                timeBtn.setText("Tempo por dia: " + draftTrailMinutes + " minutos ("
                    + StudyTrailEngine.stepsPerDay(draftTrailMinutes) + " etapas)");
            });

            Button goalBtn = buttonIn(builderCard,
                "Objetivo: " + StudyTrailEngine.goalLabelAt(draftTrailGoalIndex),
                false,
                null);
            goalBtn.setOnClickListener(view -> {
                performTapHaptic(view);
                draftTrailGoalIndex = (draftTrailGoalIndex + 1) % StudyTrailEngine.GOAL_KEYS.length;
                goalBtn.setText("Objetivo: " + StudyTrailEngine.goalLabelAt(draftTrailGoalIndex));
            });

            Button generateBtn = buttonIn(
                builderCard,
                loading ? "Montando trilha com a IA..." : "Montar trilha com o Professor AI",
                true,
                this::requestAiTrail
            );
            generateBtn.setEnabled(!loading);
        }
    }

    private void renderSubjectsTab() {
        LinearLayout periodCard = card(page);
        mainHeading = headingIn(periodCard, "Período e matérias");

        if (grade < 0 || choosingGrade) {
            secondaryTextIn(periodCard, "Escolha seu período escolar (BNCC):", 15);
            for (int index = 0; index < SchoolCurriculum.GRADES.length; index++) {
                final int selected = index;
                String gradeTitle = SchoolCurriculum.GRADES[index] + (index == grade ? " (atual)" : "");
                Button gBtn = buttonIn(periodCard, gradeTitle,
                    index == grade, () -> {
                        if (grade != selected) {
                            grade = selected;
                            subject = -1;
                            lessonTopic = "";
                            trailState = null;
                            activeTrailStepId = "";
                            editingTrail = true;
                            clearConversationState();
                            searchFreeSubjectIndex = 0;
                            searchQuery = "";
                            freeDoubtDraft = "";
                            preferences().edit()
                                .putInt("grade", grade)
                                .putInt("subject", -1)
                                .putString("lessonTopic", "")
                                .putString("trailJson", "")
                                .putString("activeTrailStepId", "")
                                .apply();
                            syncTrailDraftFromState();
                        }
                        choosingGrade = false;
                        focusHeadingOnRender = true;
                        render();
                    });
                applySelectableButton(gBtn, gradeTitle, index == grade);
            }
            if (grade >= 0) {
                buttonIn(periodCard, "Cancelar troca de período", false, () -> {
                    choosingGrade = false;
                    focusHeadingOnRender = true;
                    render();
                });
            }
            return;
        }

        badge(periodCard, SchoolCurriculum.GRADES[grade]);
        secondaryTextIn(periodCard, "Matérias exclusivas deste ano escolar.", 14);
        buttonIn(periodCard, "Trocar período", false, () -> {
            choosingGrade = true;
            focusHeadingOnRender = true;
            render();
        });

        LinearLayout subjectsCard = card(page);
        headingIn(subjectsCard, "Disciplinas deste período");
        SchoolCurriculum.Subject[] subjects = SchoolCurriculum.subjectsForGrade(grade);
        for (int index = 0; index < subjects.length; index++) {
            final int selected = index;
            SchoolCurriculum.Subject item = subjects[index];
            String teacherLabel = TeacherFaculty.forSubject(item.name).name;
            boolean isCurrent = (index == subject);
            addSchoolSubjectRow(subjectsCard, item, teacherLabel, isCurrent, () -> {
                if (subject != selected) {
                    subject = selected;
                    lessonTopic = "";
                    activeTrailStepId = "";
                    clearConversationState();
                    preferences().edit()
                        .putInt("subject", subject)
                        .putString("lessonTopic", "")
                        .putString("activeTrailStepId", "")
                        .apply();
                }
                pendingStatus = trailState != null
                    ? "Conversa livre em " + item.name + " (sua trilha continua salva)."
                    : "";
                switchToTab(Screen.TAB_CLASSROOM);
            });
        }
    }

    private void openSearchScreen(Screen fromScreen) {
        if (loading || grade < 0) return;
        stopLiveVoiceMode("");
        saveDrafts();
        returnScreen = fromScreen;
        if (SchoolCurriculum.subjectAt(grade, searchFreeSubjectIndex) == null) {
            searchFreeSubjectIndex = subject >= 0 ? subject : 0;
        }
        pendingStatus = "";
        screen = Screen.SEARCH;
        focusHeadingOnRender = true;
        render();
    }

    private void renderSearchScreen() {
        SchoolCurriculum.Subject[] allSubjects = SchoolCurriculum.subjectsForGrade(grade);
        if (allSubjects.length == 0) {
            switchToTab(Screen.TAB_SUBJECTS);
            return;
        }
        if (searchFreeSubjectIndex < 0 || searchFreeSubjectIndex >= allSubjects.length) {
            searchFreeSubjectIndex = 0;
        }

        LinearLayout searchCard = card(page);
        badge(searchCard, SchoolCurriculum.GRADES[grade]);
        mainHeading = headingIn(searchCard, "Pesquisar aulas e dúvidas");
        secondaryTextIn(searchCard,
            "Encontre uma aula em que você já passou ou tire qualquer dúvida com o professor respeitando o seu ano escolar.",
            14);

        TextView searchLabel = textIn(searchCard, "Buscar aula atual, passada ou assunto", 15);
        searchInput = inputFieldIn(searchCard, "Digite parte do tema, matéria ou dúvida", searchQuery, false);
        searchLabel.setLabelFor(searchInput.getId());

        searchVoiceButton = buttonIn(searchCard, "Pesquisar por voz", true,
            () -> startVoiceForTarget(VOICE_TARGET_SEARCH,
                "Diga o tema ou a matéria que deseja pesquisar",
                "Ditado indisponível neste aparelho. Digite no campo de busca."));
        searchFinishVoiceButton = buttonIn(searchCard, "Terminei de falar (pesquisar agora)", true,
            this::finalizeVoiceSessionNow);
        searchFinishVoiceButton.setVisibility(View.GONE);
        buttonIn(searchCard, "Buscar", false, () -> {
            saveDrafts();
            String summaryMsg = searchResultSummaryMessage();
            pendingStatus = summaryMsg;
            focusHeadingOnRender = false;
            render();
            if (autoRead) speakText(summaryMsg);
        });
        status = textIn(searchCard, pendingStatus, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        LinearLayout freeDoubtCard = card(page);
        headingIn(freeDoubtCard, "Conversar com o professor fora da trilha");
        secondaryTextIn(freeDoubtCard,
            "Tire dúvidas livres de qualquer matéria do " + SchoolCurriculum.GRADES[grade]
                + ". Isso não pula nem altera a ordem da sua trilha.",
            14);

        Button freeSubjectBtn = buttonIn(freeDoubtCard,
            "Matéria da dúvida: " + allSubjects[searchFreeSubjectIndex].name,
            false,
            null);
        freeSubjectBtn.setOnClickListener(view -> {
            performTapHaptic(view);
            searchFreeSubjectIndex = (searchFreeSubjectIndex + 1) % allSubjects.length;
            freeSubjectBtn.setText("Matéria da dúvida: " + allSubjects[searchFreeSubjectIndex].name);
        });

        TextView doubtLabel = textIn(freeDoubtCard, "Pergunta livre para o professor", 15);
        freeDoubtInput = inputFieldIn(freeDoubtCard, "Ex.: Não entendi esse ponto de frações, pode explicar?", freeDoubtDraft, true);
        doubtLabel.setLabelFor(freeDoubtInput.getId());

        freeDoubtVoiceButton = buttonIn(freeDoubtCard, "Perguntar por voz fora da trilha", false,
            () -> startVoiceForTarget(VOICE_TARGET_FREE_DOUBT,
                "Fale sua dúvida livre em " + allSubjects[searchFreeSubjectIndex].name,
                "Ditado indisponível neste aparelho. Escreva sua pergunta no campo de texto."));
        freeDoubtFinishVoiceButton = buttonIn(freeDoubtCard, "Terminei de falar (enviar dúvida)", true,
            this::finalizeVoiceSessionNow);
        freeDoubtFinishVoiceButton.setVisibility(View.GONE);
        buttonIn(freeDoubtCard, "Conversar com o professor", true, () -> {
            saveDrafts();
            String questionText = freeDoubtDraft.trim();
            if (questionText.isEmpty() && freeDoubtInput != null) {
                freeDoubtInput.setError("Escreva ou dite sua dúvida antes de conversar.");
                freeDoubtInput.requestFocus();
                return;
            }
            startFreeDoubtConversation(questionText, false);
        });

        LinearLayout visitedCard = card(page);
        headingIn(visitedCard, "Aulas em que você esteve ou já passou");
        List<StudyTrailEngine.TrailStep> visitedTrail = trailState != null
            ? trailState.searchVisitedSteps(searchQuery)
            : new ArrayList<StudyTrailEngine.TrailStep>();
        List<LessonHistoryStore.LessonRecord> historyMatches =
            LessonHistoryStore.search(lessonHistory, grade, searchQuery);

        if (visitedTrail.isEmpty() && historyMatches.isEmpty()) {
            secondaryTextIn(visitedCard,
                searchQuery.trim().isEmpty()
                    ? "Você ainda não concluiu ou iniciou aulas registradas aqui. As etapas atuais e concluídas aparecem nesta lista."
                    : "Nenhuma aula anterior encontrada para essa pesquisa.",
                14);
        } else {
            for (StudyTrailEngine.TrailStep step : visitedTrail) {
                StudyTrailEngine.TrailStep currentNext = trailState.nextStep();
                boolean isCurrentStep = currentNext != null && currentNext.id.equals(step.id);
                String tag = isCurrentStep ? "Atual na trilha" : "Já estudada";
                buttonIn(visitedCard,
                    tag + ": " + step.subjectName + " — " + step.lessonTopic
                        + " (" + StudyTrailEngine.stageLabel(step.stage) + ")",
                    isCurrentStep,
                    () -> openVisitedTrailStep(step, isCurrentStep));
            }
            for (LessonHistoryStore.LessonRecord rec : historyMatches) {
                String originTag = rec.fromTrail ? "Trilha" : "Dúvida livre";
                String topicTitle = rec.lessonTopic.isEmpty() ? rec.lastQuestion : rec.lessonTopic;
                if (topicTitle.length() > 64) {
                    topicTitle = topicTitle.substring(0, 61) + "...";
                }
                buttonIn(visitedCard,
                    originTag + ": " + rec.subjectName + " — " + topicTitle,
                    false,
                    () -> openSavedHistoryRecord(rec));
            }
        }

        if (!searchQuery.trim().isEmpty()) {
            List<LessonHistoryStore.CurriculumMatch> curriculumMatches =
                LessonHistoryStore.searchCurriculum(grade, searchQuery);
            LinearLayout curriculumCard = card(page);
            headingIn(curriculumCard, "Outros conteúdos de " + SchoolCurriculum.GRADES[grade] + " (fora da trilha)");
            if (curriculumMatches.isEmpty()) {
                secondaryTextIn(curriculumCard,
                    "Nenhum conteúdo deste ano encontrado para \"" + searchQuery.trim() + "\".",
                    14);
            } else {
                int cap = Math.min(curriculumMatches.size(), 8);
                for (int i = 0; i < cap; i++) {
                    LessonHistoryStore.CurriculumMatch match = curriculumMatches.get(i);
                    buttonIn(curriculumCard,
                        match.subjectName + " — " + match.lessonTopic,
                        false,
                        () -> openCurriculumTopicOutOfTrail(match));
                }
            }
        }

        LinearLayout navCard = card(page);
        buttonIn(navCard, "Voltar", false, () -> {
            cancelVoiceListening("");
            saveDrafts();
            pendingStatus = "";
            screen = (returnScreen == Screen.TAB_CLASSROOM
                || returnScreen == Screen.TAB_TRAIL
                || returnScreen == Screen.TAB_SUBJECTS)
                ? returnScreen
                : Screen.TAB_CLASSROOM;
            focusHeadingOnRender = true;
            render();
        });
        updateVoiceListeningUi();
    }

    private String searchResultSummaryMessage() {
        int visitedCount = trailState != null ? trailState.searchVisitedSteps(searchQuery).size() : 0;
        int historyCount = LessonHistoryStore.search(lessonHistory, grade, searchQuery).size();
        int curriculumCount = searchQuery.trim().isEmpty()
            ? 0
            : LessonHistoryStore.searchCurriculum(grade, searchQuery).size();
        int total = visitedCount + historyCount + curriculumCount;
        if (total == 0) {
            return "Nenhum resultado encontrado nesta série.";
        }
        return total == 1
            ? "1 resultado encontrado dentro do seu ano escolar."
            : total + " resultados encontrados dentro do seu ano escolar.";
    }

    private void startFreeDoubtConversation(String questionText, boolean dictated) {
        if (loading || questionText == null || questionText.trim().isEmpty()) return;
        if (SchoolCurriculum.subjectAt(grade, searchFreeSubjectIndex) == null) {
            searchFreeSubjectIndex = 0;
        }
        if (voice != null) voice.stop();
        clearConversationState();
        subject = searchFreeSubjectIndex;
        lessonTopic = "";
        activeTrailStepId = "";
        freeDoubtDraft = "";
        preferences().edit()
            .putInt("subject", subject)
            .putString("lessonTopic", "")
            .putString("activeTrailStepId", "")
            .apply();
        pendingStatus = "";
        focusHeadingOnRender = true;
        screen = Screen.TAB_CLASSROOM;
        render();
        sendRequest(questionText.trim(), "duvida", "", "", dictated);
    }

    private void openVisitedTrailStep(StudyTrailEngine.TrailStep step, boolean isCurrentStep) {
        if (step == null) return;
        if (isCurrentStep && trailState != null && trailState.isStepUnlocked(step.id)) {
            launchTrailStep(step);
            return;
        }
        if (loading) return;
        if (voice != null) voice.stop();
        clearConversationState();
        subject = step.subjectIndex;
        lessonTopic = step.lessonTopic;
        activeTrailStepId = "";
        preferences().edit()
            .putInt("subject", subject)
            .putString("lessonTopic", lessonTopic)
            .putString("activeTrailStepId", "")
            .apply();

        LessonHistoryStore.LessonRecord matched = findSavedRecordFor(grade, step.subjectIndex, step.lessonTopic);
        if (matched != null && !matched.lastAnswer.isEmpty()) {
            lastQuestion = matched.lastQuestion;
            answer = matched.lastAnswer;
            appendHistory("user", lastQuestion);
            appendHistory("assistant", answer);
            pendingStatus = "Aula passada reaberta para conversar com o professor (sua trilha continua salva).";
            focusHeadingOnRender = true;
            screen = Screen.TAB_CLASSROOM;
            render();
            if (autoRead) speak();
            return;
        }

        pendingStatus = "";
        focusHeadingOnRender = true;
        screen = Screen.TAB_CLASSROOM;
        render();
        sendRequest("Quero conversar e tirar dúvidas sobre a aula anterior: " + step.lessonTopic,
            "duvida", "", "", false);
    }

    private void openSavedHistoryRecord(LessonHistoryStore.LessonRecord rec) {
        if (loading || rec == null) return;
        if (voice != null) voice.stop();
        clearConversationState();
        subject = rec.subjectIndex;
        lessonTopic = rec.lessonTopic;
        activeTrailStepId = "";
        lastQuestion = rec.lastQuestion;
        answer = rec.lastAnswer;
        if (!lastQuestion.isEmpty()) appendHistory("user", lastQuestion);
        if (!answer.isEmpty()) appendHistory("assistant", answer);
        preferences().edit()
            .putInt("subject", subject)
            .putString("lessonTopic", lessonTopic)
            .putString("activeTrailStepId", "")
            .apply();
        pendingStatus = "Conversa anterior reaberta para continuar tirando dúvidas.";
        focusHeadingOnRender = true;
        screen = Screen.TAB_CLASSROOM;
        render();
        if (autoRead && !answer.isEmpty()) speak();
    }

    private void openCurriculumTopicOutOfTrail(LessonHistoryStore.CurriculumMatch match) {
        if (loading || match == null) return;
        if (voice != null) voice.stop();
        clearConversationState();
        subject = match.subjectIndex;
        lessonTopic = match.lessonTopic;
        activeTrailStepId = "";
        preferences().edit()
            .putInt("subject", subject)
            .putString("lessonTopic", lessonTopic)
            .putString("activeTrailStepId", "")
            .apply();
        pendingStatus = "";
        focusHeadingOnRender = true;
        screen = Screen.TAB_CLASSROOM;
        render();
        sendRequest("Explique e tire minhas dúvidas fora da trilha sobre: " + match.lessonTopic,
            "duvida", "", "", false);
    }

    private LessonHistoryStore.LessonRecord findSavedRecordFor(int gradeIdx, int subjIdx, String topic) {
        String normTopic = LessonHistoryStore.normalizeSearch(topic);
        for (LessonHistoryStore.LessonRecord rec : lessonHistory) {
            if (rec.gradeIndex == gradeIdx
                && rec.subjectIndex == subjIdx
                && LessonHistoryStore.normalizeSearch(rec.lessonTopic).equals(normTopic)) {
                return rec;
            }
        }
        return null;
    }

    private void saveLessonHistory() {
        preferences().edit()
            .putString("lessonHistoryJson", LessonHistoryStore.toJson(lessonHistory))
            .apply();
    }

    private void renderSettingsTab() {
        LinearLayout headerCard = card(page);
        badge(headerCard, "Preferências");
        mainHeading = headingIn(headerCard, "Ajustes");
        secondaryTextIn(headerCard, "Personalize como o professor ensina, fala e exibe os textos.", 14);

        // 0. Perfil de acessibilidade no topo (visível de imediato)
        LinearLayout profileQuickCard = card(page);
        badge(profileQuickCard, "Perfil ativo: " + UiAccessibilityHelper.visionModeShortLabelAt(visionModeIndex));
        headingIn(profileQuickCard, "Perfil de acessibilidade");
        secondaryTextIn(profileQuickCard,
            "Escolha seu perfil para adaptar voz, contraste, tamanho do texto, lousa e vídeos:",
            14);
        for (int i = 0; i < UiAccessibilityHelper.VISION_MODE_LABELS.length; i++) {
            final int modeIdx = i;
            String modeLabel = UiAccessibilityHelper.visionModeLabelAt(i);
            Button profileBtn = buttonIn(profileQuickCard,
                modeLabel,
                i == visionModeIndex,
                () -> applyVisionModePreset(modeIdx, true));
            applySelectableButton(profileBtn, modeLabel, i == visionModeIndex);
        }

        // 1. Estilo de ensino
        LinearLayout teachCard = card(page);
        headingIn(teachCard, "Estilo de ensino");
        explanationStyleButton = buttonIn(teachCard,
            "Explicação: " + UiAccessibilityHelper.explanationStyleLabelAt(explanationStyleIndex),
            false,
            this::cycleExplanationStyle);
        responseLengthButton = buttonIn(teachCard,
            "Tamanho da resposta: " + UiAccessibilityHelper.responseLengthLabelAt(responseLengthIndex),
            false,
            this::cycleResponseLength);

        // 2. Voz e leitura
        LinearLayout voiceCard = card(page);
        headingIn(voiceCard, "Voz e leitura");
        switchIn(voiceCard, "Ler resposta em voz alta", autoRead, checked -> {
            autoRead = checked;
            preferences().edit().putBoolean("autoRead", checked).apply();
            if (!checked) stopAllVoicePlayback();
        });
        switchIn(voiceCard, "Voz humana natural", useHumanServerVoice, checked -> {
            useHumanServerVoice = checked;
            preferences().edit().putBoolean("useHumanServerVoice", checked).apply();
            if (!checked) releaseNeuralPlayerOnly();
        });
        switchIn(voiceCard, "Voz própria de cada professor", distinctTeacherVoices, checked -> {
            distinctTeacherVoices = checked;
            preferences().edit().putBoolean("distinctTeacherVoices", checked).apply();
            applyVoiceSettings();
        });
        speechRateButton = buttonIn(voiceCard,
            "Velocidade da voz: " + UiAccessibilityHelper.speechRateLabelAt(speechRateIndex),
            false,
            this::cycleSpeechRate);
        voicePitchButton = buttonIn(voiceCard,
            "Tom da voz: " + UiAccessibilityHelper.voicePitchLabelAt(voicePitchIndex),
            false,
            this::cycleVoicePitch);
        voicePatienceButton = buttonIn(voiceCard,
            "Paciência na escuta de voz: " + UiAccessibilityHelper.voicePatienceLabelAt(voicePatienceIndex),
            false,
            this::cycleVoicePatience);

        // 3. Visual e conforto
        LinearLayout visualCard = card(page);
        headingIn(visualCard, "Visual e conforto");
        textScaleButton = buttonIn(visualCard,
            "Tamanho do texto: " + UiAccessibilityHelper.textScaleLabelAt(textScaleIndex),
            false,
            this::cycleTextScale);
        secondaryTextIn(visualCard, "Prévia: assim fica o texto das aulas.", 15);
        switchIn(visualCard, "Alto contraste escuro", highContrastDark, checked -> {
            highContrastDark = checked;
            preferences().edit().putBoolean("highContrastDark", checked).apply();
            render();
            if (isTouchExplorationEnabled() && page != null) {
                page.announceForAccessibility(checked
                    ? "Alto contraste escuro ativado."
                    : "Alto contraste escuro desativado.");
            }
        });
        switchIn(visualCard, "Vibração ao tocar", hapticEnabled, checked -> {
            hapticEnabled = checked;
            preferences().edit().putBoolean("hapticEnabled", checked).apply();
        });
        switchIn(visualCard, "Manter tela acesa na aula", keepScreenOn, checked -> {
            keepScreenOn = checked;
            preferences().edit().putBoolean("keepScreenOn", checked).apply();
            applyKeepScreenOn();
        });

        // 4. Adaptação ao estudante
        LinearLayout profileCard = card(page);
        headingIn(profileCard, "Adaptação ao seu jeito de aprender");
        secondaryTextIn(profileCard, "Estilo de fala detectado: " + learnerProfile.speechStyleDescription(), 14);
        secondaryTextIn(profileCard, "Ritmo atual: " + learnerProfile.learningPaceDescription(), 14);
        secondaryTextIn(profileCard, "Aulas concluídas: " + learnerProfile.completedLessonsCount, 14);
        buttonIn(profileCard, "Reiniciar perfil de aprendizado", false, () -> {
            if (loading) return;
            learnerProfile = new LearnerProfileEngine.LearnerProfile();
            saveLearnerProfile();
            pendingStatus = "Perfil de aprendizado reiniciado.";
            render();
            if (isTouchExplorationEnabled() && page != null) {
                page.announceForAccessibility("Perfil de aprendizado reiniciado.");
            }
        });

        // 4.5 Apostila da minha escola
        LinearLayout apostilaSettingsCard = card(page);
        headingIn(apostilaSettingsCard, "Apostila da minha escola");
        secondaryTextIn(apostilaSettingsCard,
            "Envie PDFs ou fotos da apostila ou caderno da sua escola para estudar exatamente com o seu material.",
            14);
        buttonIn(apostilaSettingsCard, "Enviar ou gerenciar apostila", false,
            () -> openApostilasScreen(Screen.TAB_SETTINGS));

        // 5. Conta, servidor e dados
        LinearLayout accountCard = card(page);
        headingIn(accountCard, "Conta, servidor e dados");
        accountButton = buttonIn(accountCard, "Conta Google e Gemini", false, () -> {
            if (loading) return;
            saveDrafts();
            if (voice != null) voice.stop();
            pendingStatus = "";
            focusHeadingOnRender = true;
            screen = Screen.GOOGLE_LOGIN;
            render();
            checkAuthAndProceed();
        });
        secondaryTextIn(accountCard, "USB (adb reverse): 127.0.0.1:8787\nWi-Fi: IP do PC:8787 | Emulador: 10.0.2.2:8787", 13);
        TextView serverLabel = textIn(accountCard, "Endereço do servidor", 15);
        serverInput = inputFieldIn(accountCard, TutorClient.DEFAULT_SERVER_URL, serverDraft, false);
        serverInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        serverLabel.setLabelFor(serverInput.getId());
        testServerButton = buttonIn(accountCard, "Salvar e testar conexão", true, this::saveAndTestServer);
        status = textIn(accountCard, pendingStatus, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        buttonIn(accountCard, "Ouvir guia das abas", false, () -> speakText(APP_GUIDE_SPEECH));
        buttonIn(accountCard, "Rever boas-vindas", false, () -> {
            if (loading) return;
            saveDrafts();
            if (voice != null) voice.stop();
            pendingStatus = "";
            focusHeadingOnRender = true;
            screen = Screen.WELCOME;
            render();
            if (autoRead && !isTouchExplorationEnabled()) {
                speakText(UiAccessibilityHelper.WELCOME_SPEECH);
            }
        });
        clearHistoryButton = buttonIn(accountCard, "Limpar histórico da conversa", false, () -> {
            if (loading) return;
            if (voice != null) voice.stop();
            lessonTopic = "";
            preferences().edit().putString("lessonTopic", "").apply();
            clearConversationState();
            setStatus("Histórico da conversa limpo.");
        });

        buttonIn(accountCard, "Minhas conversas", false,
            () -> openConversationsScreen(Screen.TAB_SETTINGS));
        clearAllConversationsButton = buttonIn(accountCard,
            confirmDeleteAllConversations ? "Confirmar: apagar todas as conversas" : "Apagar todas as conversas",
            false, () -> {
                if (loading) return;
                if (!confirmDeleteAllConversations) {
                    confirmDeleteAllConversations = true;
                    clearAllConversationsButton.setText("Confirmar: apagar todas as conversas");
                    setStatus("Toque de novo em Confirmar para apagar todas as conversas salvas. Isso não pode ser desfeito.");
                    return;
                }
                confirmDeleteAllConversations = false;
                if (voice != null) voice.stop();
                stopLiveVoiceMode("");
                conversations = new ArrayList<>();
                clearConversationState();
                persistConversations();
                clearAllConversationsButton.setText("Apagar todas as conversas");
                setStatus("Todas as conversas foram apagadas.");
            });

        updateServerSettingsUi();
    }

    private void renderServerSettings() {
        LinearLayout serverCard = card(page);
        badge(serverCard, "Conexão local");
        mainHeading = headingIn(serverCard, "Configurar servidor");
        textIn(serverCard, "Informe o endereço do servidor local conectado ao Gemini CLI.", 16);
        secondaryTextIn(serverCard,
            "USB (adb reverse tcp:8787 tcp:8787): http://127.0.0.1:8787\n"
                + "Wi-Fi: http://IP-DO-COMPUTADOR:8787\n"
                + "Emulador: http://10.0.2.2:8787",
            14);

        TextView label = textIn(serverCard, "Endereço do servidor", 16);
        serverInput = inputFieldIn(serverCard, TutorClient.DEFAULT_SERVER_URL, serverDraft, false);
        serverInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        label.setLabelFor(serverInput.getId());

        testServerButton = buttonIn(serverCard, "Salvar e testar conexão", true, this::saveAndTestServer);
        status = textIn(serverCard, pendingStatus, 15);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        backFromServerButton = buttonIn(serverCard, "Voltar", false, () -> {
            if (loading) return;
            saveDrafts();
            pendingStatus = "";
            screen = returnScreen == Screen.SERVER_SETTINGS ? Screen.GOOGLE_LOGIN : returnScreen;
            ensureValidScreen();
            render();
        });
        updateServerSettingsUi();
    }

    private void cycleExplanationStyle() {
        explanationStyleIndex = (explanationStyleIndex + 1) % UiAccessibilityHelper.EXPLANATION_STYLE_KEYS.length;
        preferences().edit().putInt("explanationStyleIndex", explanationStyleIndex).apply();
        String label = UiAccessibilityHelper.explanationStyleLabelAt(explanationStyleIndex);
        if (explanationStyleButton != null) {
            explanationStyleButton.setText("Explicação: " + label);
            if (isTouchExplorationEnabled()) {
                explanationStyleButton.announceForAccessibility("Estilo de explicação: " + label);
            }
        }
        if (autoRead && !isTouchExplorationEnabled()) speakText("Estilo de explicação: " + label);
    }

    private void cycleResponseLength() {
        responseLengthIndex = (responseLengthIndex + 1) % UiAccessibilityHelper.RESPONSE_LENGTH_KEYS.length;
        preferences().edit().putInt("responseLengthIndex", responseLengthIndex).apply();
        String label = UiAccessibilityHelper.responseLengthLabelAt(responseLengthIndex);
        if (responseLengthButton != null) {
            responseLengthButton.setText("Tamanho da resposta: " + label);
            if (isTouchExplorationEnabled()) {
                responseLengthButton.announceForAccessibility("Tamanho da resposta: " + label);
            }
        }
        if (autoRead && !isTouchExplorationEnabled()) speakText("Tamanho da resposta: " + label);
    }

    private void cycleSpeechRate() {
        speechRateIndex = (speechRateIndex + 1) % UiAccessibilityHelper.SPEECH_RATES.length;
        preferences().edit().putInt("speechRateIndex", speechRateIndex).apply();
        applyVoiceSettings();
        String label = UiAccessibilityHelper.speechRateLabelAt(speechRateIndex);
        if (speechRateButton != null) {
            speechRateButton.setText("Velocidade da voz: " + label);
            if (isTouchExplorationEnabled()) {
                speechRateButton.announceForAccessibility("Velocidade da voz: " + label);
            }
        }
        if (!isTouchExplorationEnabled()) speakText("Velocidade " + label);
    }

    private void cycleVoicePitch() {
        voicePitchIndex = (voicePitchIndex + 1) % UiAccessibilityHelper.VOICE_PITCHES.length;
        preferences().edit().putInt("voicePitchIndex", voicePitchIndex).apply();
        applyVoiceSettings();
        String label = UiAccessibilityHelper.voicePitchLabelAt(voicePitchIndex);
        if (voicePitchButton != null) {
            voicePitchButton.setText("Tom da voz: " + label);
            if (isTouchExplorationEnabled()) {
                voicePitchButton.announceForAccessibility("Tom da voz: " + label);
            }
        }
        if (!isTouchExplorationEnabled()) speakText("Tom " + label);
    }

    private void cycleVoicePatience() {
        voicePatienceIndex = (voicePatienceIndex + 1) % UiAccessibilityHelper.VOICE_PATIENCE_MS.length;
        preferences().edit().putInt("voicePatienceIndex", voicePatienceIndex).apply();
        String label = UiAccessibilityHelper.voicePatienceLabelAt(voicePatienceIndex);
        if (voicePatienceButton != null) {
            voicePatienceButton.setText("Paciência na escuta de voz: " + label);
            if (isTouchExplorationEnabled()) {
                voicePatienceButton.announceForAccessibility("Paciência na escuta de voz: " + label);
            }
        }
        if (!isTouchExplorationEnabled()) speakText("Paciência na escuta de voz: " + label);
    }

    private void cycleTextScale() {
        textScaleIndex = (textScaleIndex + 1) % UiAccessibilityHelper.TEXT_SCALES.length;
        preferences().edit().putInt("textScaleIndex", textScaleIndex).apply();
        String label = UiAccessibilityHelper.textScaleLabelAt(textScaleIndex);
        saveDrafts();
        render();
        if (isTouchExplorationEnabled() && textScaleButton != null) {
            textScaleButton.announceForAccessibility("Tamanho do texto: " + label);
        } else if (autoRead && !isTouchExplorationEnabled()) {
            speakText("Tamanho do texto: " + label);
        }
    }

    private void cycleVisionMode() {
        if (loading) return;
        saveDrafts();
        int nextMode = (visionModeIndex + 1) % UiAccessibilityHelper.VISION_MODE_KEYS.length;
        applyVisionModePreset(nextMode, true);
    }

    private void openServerSettings(Screen fromScreen) {
        stopLiveVoiceMode("");
        saveDrafts();
        returnScreen = fromScreen;
        serverDraft = serverUrl;
        pendingStatus = "";
        focusHeadingOnRender = true;
        screen = Screen.SERVER_SETTINGS;
        render();
    }

    private String currentMode() {
        return lessonTopic.isEmpty() ? "duvida" : "aula";
    }

    private void saveAndTestServer() {
        if (loading || serverInput == null) return;
        saveDrafts();
        String normalized = TutorClient.normalizeUrl(serverDraft);
        if (normalized == null) {
            serverInput.setError("Informe um endereço válido, como http://192.168.0.10:8787");
            serverInput.requestFocus();
            return;
        }
        serverInput.setError(null);
        serverUrl = normalized;
        serverDraft = normalized;
        serverInput.setText(normalized);
        preferences().edit().putString("serverUrl", serverUrl).apply();

        loading = true;
        final int requestId = ++activeRequestId;
        setStatus("Testando conexão com " + serverUrl + "...");
        updateServerSettingsUi();

        networkExecutor.execute(() -> {
            TutorClient.Result result = TutorClient.checkHealth(serverUrl);
            runOnUiThread(() -> {
                if (destroyed || requestId != activeRequestId) return;
                loading = false;
                setStatus(result.ok ? result.text : result.error);
                updateServerSettingsUi();
            });
        });
    }

    private boolean isStudentListeningNow() {
        return voiceSession.isActive() || liveTurnRecorder.isRunning() || transcribingLiveTurn;
    }

    private void toggleLiveClassroomVoice() {
        if (liveVoiceMode) {
            pauseLiveVoiceMode("Conversa ao vivo pausada. Toque em Retomar para continuar ou em Parar para encerrar.");
            return;
        }
        if (loading) return;
        stopAllVoicePlayback();
        if (!hasMicPermission()) {
            if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MIC_PERMISSION_REQUEST);
            }
            setStatus("Permita o uso do microfone para iniciar a conversa ao vivo.");
            return;
        }
        saveDrafts();
        liveVoiceMode = true;
        livePaused = false;
        activeLiveUtteranceId = "";
        serverLiveSttAvailable = true;
        sttConsecutiveFailures = 0;
        resumeLiveClassroomListening();
    }

    private void resumeLiveClassroomListening() {
        if (destroyed || !liveVoiceMode || loading || screen != Screen.TAB_CLASSROOM || isStudentListeningNow()) {
            return;
        }
        stopAllVoicePlayback();
        long patienceMs = UiAccessibilityHelper.voicePatienceMsAt(voicePatienceIndex);
        if (!heldLiveText.isEmpty()) {
            mainHandler.removeCallbacks(silentHoldTimeoutRunnable);
            mainHandler.postDelayed(silentHoldTimeoutRunnable, 2500L);
        }
        if (serverLiveSttAvailable && hasMicPermission()) {
            activeVoiceTarget = VOICE_TARGET_CLASSROOM;
            long endpointMs = UiAccessibilityHelper.voiceEndpointMsAt(voicePatienceIndex);
            boolean started = liveTurnRecorder.start(endpointMs, new LiveVoiceTurnRecorder.Listener() {
                @Override public void onSpeechStarted() {
                    if (destroyed || !liveVoiceMode) return;
                    mainHandler.removeCallbacks(silentHoldTimeoutRunnable);
                    updateVoiceListeningUi();
                    refreshLiveTranscriptView(heldLiveText);
                    setVisualStatus("Ouvindo você falar... pode continuar no seu ritmo.");
                }

                @Override public void onTurnCaptured(byte[] wavBytes, long speechDurationMs, boolean manualFinish) {
                    handleCapturedLiveAudioTurn(wavBytes, speechDurationMs, manualFinish);
                }

                @Override public void onRecorderUnavailable() {
                    if (destroyed) return;
                    serverLiveSttAvailable = false;
                    updateVoiceListeningUi();
                    if (liveVoiceMode && screen == Screen.TAB_CLASSROOM && !loading) {
                        startLegacySpeechRecognizerLiveTurn();
                    }
                }
            });
            if (started) {
                String patienceSeconds = String.format(Locale.getDefault(), "%.1f", patienceMs / 1000.0);
                setVisualStatus("Conversa ao vivo ativa (silenciosa, sem bipes; pausa de até "
                    + patienceSeconds + " s). Pode falar no seu ritmo — só respondo quando você terminar.");
                updateVoiceListeningUi();
                return;
            }
            serverLiveSttAvailable = false;
        }
        startLegacySpeechRecognizerLiveTurn();
    }

    private void startLegacySpeechRecognizerLiveTurn() {
        if (destroyed || !liveVoiceMode || loading || screen != Screen.TAB_CLASSROOM || voiceSession.isActive()) {
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            liveVoiceMode = false;
            updateVoiceListeningUi();
            dictateFor(DICTATION,
                "Fale com calma sua dúvida ou o assunto da escola",
                "Ditado indisponível neste aparelho. Escreva no campo de texto.");
            return;
        }
        activeVoiceTarget = VOICE_TARGET_CLASSROOM;
        long patienceMs = UiAccessibilityHelper.voicePatienceMsAt(voicePatienceIndex);
        voiceSession.start(draft, patienceMs, System.currentTimeMillis(), true);
        String patienceSeconds = String.format(Locale.getDefault(), "%.1f", patienceMs / 1000.0);
        setVisualStatus("Conversa ao vivo ativa (pausa de até " + patienceSeconds
            + " s). Pode falar no seu ritmo — só respondo quando você terminar.");
        updateVoiceListeningUi();
        startRecognizerSegment();
        mainHandler.removeCallbacks(voiceSilenceCheckRunnable);
        mainHandler.postDelayed(voiceSilenceCheckRunnable, 250L);
    }

    private void handleCapturedLiveAudioTurn(byte[] wavBytes, long speechDurationMs, boolean manualFinish) {
        if (destroyed || !liveVoiceMode || screen != Screen.TAB_CLASSROOM) {
            transcribingLiveTurn = false;
            updateVoiceListeningUi();
            return;
        }
        if (wavBytes == null || wavBytes.length <= 44) {
            updateVoiceListeningUi();
            if (speechDurationMs >= LiveVoiceVad.MIN_VALID_SPEECH_MS) {
                askStudentToClarify(GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND, "", true);
            } else {
                mainHandler.postDelayed(this::resumeLiveClassroomListening, 200L);
            }
            return;
        }

        final int sttReqId = ++activeSttRequestId;
        final String targetServer = serverUrl;
        transcribingLiveTurn = true;
        updateVoiceListeningUi();
        setVisualStatus("Entendendo o que você falou...");

        networkExecutor.execute(() -> {
            TutorClient.SttResult stt = TutorClient.transcribeAudio(targetServer, wavBytes);
            runOnUiThread(() -> {
                if (destroyed || sttReqId != activeSttRequestId) {
                    return;
                }
                transcribingLiveTurn = false;
                updateVoiceListeningUi();
                if (!liveVoiceMode || screen != Screen.TAB_CLASSROOM || loading) {
                    return;
                }
                if (stt.serviceUnavailable) {
                    sttConsecutiveFailures++;
                    if (sttConsecutiveFailures >= 2) {
                        serverLiveSttAvailable = false;
                        setVisualStatus("Usando reconhecimento de voz do aparelho...");
                        startLegacySpeechRecognizerLiveTurn();
                    } else {
                        setVisualStatus("Preparando o reconhecimento de voz no computador... pode repetir.");
                        mainHandler.postDelayed(this::resumeLiveClassroomListening, 1500L);
                    }
                    return;
                }
                sttConsecutiveFailures = 0;
                if (!stt.ok) {
                    setVisualStatus(stt.error.isEmpty()
                        ? "Não consegui entender o áudio agora. Pode falar novamente."
                        : stt.error);
                    mainHandler.postDelayed(this::resumeLiveClassroomListening, 600L);
                    return;
                }
                String transcript = stt.text == null ? "" : stt.text.trim();
                if (!stt.speechDetected || transcript.isEmpty()) {
                    if (manualFinish || speechDurationMs >= 400L) {
                        askStudentToClarify(
                            GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND,
                            "",
                            true
                        );
                    } else {
                        resumeLiveClassroomListening();
                    }
                    return;
                }
                String combined = !lastHalfSpokenPromptedText.isEmpty()
                    ? (lastHalfSpokenPromptedText + " " + transcript)
                    : transcript;
                if (!heldLiveText.isEmpty()) {
                    combined = heldLiveText + " " + combined;
                    heldLiveText = "";
                    mainHandler.removeCallbacks(silentHoldTimeoutRunnable);
                }
                if (!manualFinish && heldLiveCount < 3
                        && GenerousVoiceSession.shouldHoldTranscript(combined, voicePatienceIndex)) {
                    heldLiveCount++;
                    heldLiveText = combined;
                    refreshLiveTranscriptView(combined);
                    setVisualStatus("Estou esperando você terminar de falar...");
                    resumeLiveClassroomListening();
                    mainHandler.removeCallbacks(silentHoldTimeoutRunnable);
                    // Frase que parece completa (so falta pontuacao): espera pouco; fragmento solto: espera o tempo todo.
                    boolean looksComplete = combined.trim().split("\\s+").length >= 4
                        && !GenerousVoiceSession.endsUnfinished(combined);
                    long holdMs = looksComplete
                        ? Math.min(2500L, UiAccessibilityHelper.voiceHoldMsAt(voicePatienceIndex))
                        : UiAccessibilityHelper.voiceHoldMsAt(voicePatienceIndex);
                    mainHandler.postDelayed(silentHoldTimeoutRunnable, holdMs);
                    return;
                }
                heldLiveCount = 0;
                float sttConfidence = (stt.avgLogprob <= -1.05 || stt.noSpeechProb >= 0.62) ? 0.30f : 0.92f;
                handleClassroomVoiceTranscript(combined, sttConfidence, manualFinish, true);
            });
        });
    }

    /** Sends text held back during a long pause, once the silence timeout expires. */
    private void sendHeldLiveTextNow() {
        mainHandler.removeCallbacks(silentHoldTimeoutRunnable);
        String held = heldLiveText == null ? "" : heldLiveText.trim();
        heldLiveText = "";
        heldLiveCount = 0;
        if (held.isEmpty() || destroyed || !liveVoiceMode || screen != Screen.TAB_CLASSROOM || loading) {
            return;
        }
        handleClassroomVoiceTranscript(held, 0.92f, true, true);
    }

    /** Tells the model the student cut the teacher off, so it does not assume everything was heard. */
    private void markLastTeacherTurnInterrupted() {
        final String mark = " (você interrompeu o professor aqui)";
        for (int i = history.size() - 1; i >= 0; i--) {
            TutorClient.Turn turn = history.get(i);
            if ("user".equals(turn.role)) return;
            if (turn.text.endsWith(mark)) return;
            history.set(i, new TutorClient.Turn(turn.role, turn.text + mark, turn.speaker));
            saveActiveConversation();
            return;
        }
    }

    private void stopBargeInMonitor() {
        bargeInMonitor.stop();
    }

    private void startBargeInMonitorIfEligible() {
        if (destroyed || !teacherSpeakingNow || !liveVoiceMode || screen != Screen.TAB_CLASSROOM
                || loading || isStudentListeningNow() || !hasMicPermission()) {
            return;
        }
        bargeInMonitor.start(() -> interruptTeacherAndListen(true));
    }

    private void interruptTeacherAndListen(boolean fromVoiceBargeIn) {
        if (destroyed || loading || screen != Screen.TAB_CLASSROOM) {
            return;
        }
        boolean teacherWasSpeaking = teacherSpeakingNow;
        stopBargeInMonitor();
        stopAllVoicePlayback();
        if (teacherWasSpeaking) {
            markLastTeacherTurnInterrupted();
        }
        if (page != null) {
            performTapHaptic(page);
        }
        if (!hasMicPermission()) {
            if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MIC_PERMISSION_REQUEST);
            }
            setStatus("Permita o uso do microfone para interromper e falar com o Professor AI.");
            return;
        }
        liveVoiceMode = true;
        activeLiveUtteranceId = "";
        resumeLiveClassroomListening();
        if (isStudentListeningNow()) {
            setVisualStatus(fromVoiceBargeIn
                ? "Você assumiu a fala. Pode falar bem devagar — só respondo quando você terminar."
                : "Professor interrompido. Pode falar bem devagar — só respondo quando você terminar.");
        }
    }

    private void pauseLiveVoiceMode(String statusMessage) {
        boolean wasLive = liveVoiceMode;
        stopLiveVoiceMode("");
        livePaused = wasLive;
        updateVoiceListeningUi();
        if (statusMessage != null && !statusMessage.isEmpty()) {
            setStatus(statusMessage);
        }
    }

    private void stopLiveVoiceMode(String statusMessage) {
        liveVoiceMode = false;
        livePaused = false;
        resumeLiveAfterVideo = false;
        lastHalfSpokenPromptedText = "";
        pendingLowConfidenceText = "";
        heldLiveText = "";
        heldLiveCount = 0;
        liveSilentHolds = 0;
        mainHandler.removeCallbacks(silentHoldTimeoutRunnable);
        activeSttRequestId++;
        transcribingLiveTurn = false;
        liveTurnRecorder.cancel();
        stopAllVoicePlayback();
        cancelVoiceListening("");
        updateVoiceListeningUi();
        if (statusMessage != null && !statusMessage.isEmpty()) {
            setStatus(statusMessage);
        }
    }

    private void stopListeningTurnOnly() {
        activeSttRequestId++;
        transcribingLiveTurn = false;
        liveTurnRecorder.cancel();
        String preserved = voiceSession.currentText();
        int target = activeVoiceTarget;
        voiceSession.cancel();
        stopRecognizerInternal();
        if (!preserved.isEmpty()) {
            if (target == VOICE_TARGET_CLASSROOM) draft = preserved;
            else if (target == VOICE_TARGET_SEARCH) searchQuery = preserved;
            else if (target == VOICE_TARGET_FREE_DOUBT) freeDoubtDraft = preserved;
        }
    }

    private void handleTtsUtteranceFinished(final String utteranceId, long delayMs) {
        mainHandler.postDelayed(() -> {
            if (destroyed || utteranceId == null) return;
            if (utteranceId.equals(activeGuestUtteranceId)
                    || utteranceId.equals(activeAutoVideoUtteranceId)
                    || utteranceId.equals(activeLiveUtteranceId)
                    || "tutor-speech".equals(utteranceId)
                    || utteranceId.startsWith("host-return-")) {
                teacherSpeakingNow = false;
                stopBargeInMonitor();
                updateVoiceListeningUi();
            }
            if (isStudentListeningNow()) {
                return;
            }
            if (utteranceId.equals(activeGuestUtteranceId)) {
                activeGuestUtteranceId = "";
                String returnText = pendingHostReturnSpeech;
                String returnSubj = pendingHostReturnSubject;
                boolean waitVideo = pendingHostReturnWaitForVideo;
                pendingHostReturnSpeech = "";
                pendingHostReturnSubject = "";
                pendingHostReturnWaitForVideo = false;
                applyVoiceSettingsForSubject(returnSubj);
                if (screen == Screen.TAB_CLASSROOM && !loading && !returnText.isEmpty()) {
                    if (liveVoiceMode) {
                        speakLiveAnswer(returnText, waitVideo);
                    } else if (waitVideo) {
                        speakAutoVideoIntro(returnText);
                    } else if (autoRead && voiceReady && voice != null) {
                        voice.speak(returnText, TextToSpeech.QUEUE_FLUSH, null,
                            "host-return-" + (++liveUtteranceSeq));
                    }
                } else if (liveVoiceMode && screen == Screen.TAB_CLASSROOM && !loading && !isStudentListeningNow()) {
                    resumeLiveClassroomListening();
                }
                return;
            }
            if (utteranceId.equals(activeAutoVideoUtteranceId)) {
                activeAutoVideoUtteranceId = "";
                autoVideoSpeechFinished = true;
                if (!maybeOpenPreloadedVideo()) {
                    if (liveVoiceMode && activeAutoVideoRequestId > 0 && screen == Screen.TAB_CLASSROOM) {
                        setVisualStatus("Preparando vídeo educativo da aula na sua tela...");
                    }
                }
                return;
            }
            if (!liveVoiceMode || screen != Screen.TAB_CLASSROOM || loading || isStudentListeningNow()) {
                return;
            }
            if (utteranceId.equals(activeLiveUtteranceId)) {
                activeLiveUtteranceId = "";
                resumeLiveClassroomListening();
            }
        }, delayMs);
    }

    private void requestNeuralAudioFocus() {
        AudioManager audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            if (neuralAudioFocusRequest == null) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
                neuralAudioFocusRequest = new AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChange -> {})
                    .build();
            }
            audioManager.requestAudioFocus(neuralAudioFocusRequest);
        } else {
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
        }
    }

    private void abandonNeuralAudioFocus() {
        AudioManager audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager == null) return;
        if (Build.VERSION.SDK_INT >= 26 && neuralAudioFocusRequest != null) {
            audioManager.abandonAudioFocusRequest(neuralAudioFocusRequest);
        } else {
            audioManager.abandonAudioFocus(null);
        }
    }

    private void releaseNeuralPlayerOnly() {
        activeSpeechRequestId++;
        teacherSpeakingNow = false;
        stopBargeInMonitor();
        abandonNeuralAudioFocus();
        if (neuralVoicePlayer != null) {
            try {
                if (neuralVoicePlayer.isPlaying()) {
                    neuralVoicePlayer.stop();
                }
            } catch (RuntimeException ignored) {}
            try {
                neuralVoicePlayer.release();
            } catch (RuntimeException ignored) {}
            neuralVoicePlayer = null;
        }
        if (currentNeuralAudioFile != null && currentNeuralAudioFile.exists()) {
            currentNeuralAudioFile.delete();
            currentNeuralAudioFile = null;
        }
    }

    private void stopAllVoicePlayback() {
        teacherSpeakingNow = false;
        stopBargeInMonitor();
        activeLiveUtteranceId = "";
        activeAutoVideoUtteranceId = "";
        activeGuestUtteranceId = "";
        pendingHostReturnSpeech = "";
        pendingHostReturnSubject = "";
        pendingHostReturnWaitForVideo = false;
        releaseNeuralPlayerOnly();
        if (voice != null) {
            voice.stop();
        }
        updateVoiceListeningUi();
    }

    private void playTeacherSpeech(String textToSpeak, String subjectName,
            Runnable onComplete, Runnable onFallbackToLocalTts) {
        playTeacherSpeech(textToSpeak, subjectName, onComplete, onFallbackToLocalTts, null, 280L);
    }

    /** Fala a resposta frase a frase: a primeira toca assim que fica pronta, as demais ja vem sendo geradas. */
    private void playTeacherSpeechChunked(String fullText, String subjectName,
            Runnable onComplete, Runnable onFallbackToLocalTts) {
        final List<String> chunks = SpeechChunker.split(fullText);
        if (!useHumanServerVoice || chunks.size() <= 1) {
            playTeacherSpeech(fullText, subjectName, onComplete, onFallbackToLocalTts);
            return;
        }
        final String targetServer = serverUrl;
        final String cleanSubject = subjectName == null ? "" : subjectName.trim();
        final TeacherFaculty.TeacherProfile teacher = !cleanSubject.isEmpty()
            ? TeacherFaculty.forSubject(cleanSubject)
            : TeacherFaculty.FALLBACK;
        final float rate = TeacherFaculty.effectiveRate(
            UiAccessibilityHelper.speechRateAt(speechRateIndex), teacher, distinctTeacherVoices);
        final List<Future<byte[]>> futures = new ArrayList<>();
        for (final String chunk : chunks) {
            futures.add(ttsPrefetchExecutor.submit((Callable<byte[]>) () ->
                TutorClient.synthesizeSpeech(targetServer, chunk, cleanSubject, rate)));
        }
        playTeacherChunk(chunks, futures, 0, cleanSubject, onComplete, onFallbackToLocalTts);
    }

    private void playTeacherChunk(final List<String> chunks, final List<Future<byte[]>> futures,
            final int index, final String subjectName, final Runnable onComplete,
            final Runnable onFallbackToLocalTts) {
        final boolean last = index >= chunks.size() - 1;
        Runnable next = last
            ? onComplete
            : () -> playTeacherChunk(chunks, futures, index + 1, subjectName, onComplete, onFallbackToLocalTts);
        Runnable fallback = () -> {
            // Falhou no meio: o restante da resposta sai pela voz local do aparelho.
            if (onFallbackToLocalTts == null) return;
            if (index == 0) {
                onFallbackToLocalTts.run();
            } else {
                StringBuilder rest = new StringBuilder();
                for (int i = index; i < chunks.size(); i++) rest.append(chunks.get(i)).append(' ');
                speakLiveAnswerLocalTts(rest.toString().trim(), false);
            }
        };
        playTeacherSpeech(chunks.get(index), subjectName, next, fallback, futures.get(index), last ? 280L : 40L);
    }

    private void playTeacherSpeech(String textToSpeak, String subjectName,
            Runnable onComplete, Runnable onFallbackToLocalTts,
            final Future<byte[]> prefetchedAudio, final long gapAfterMs) {
        if (destroyed || isStudentListeningNow()) {
            return;
        }
        if (textToSpeak == null || textToSpeak.trim().isEmpty()) {
            if (onComplete != null) onComplete.run();
            return;
        }
        if (!useHumanServerVoice) {
            if (onFallbackToLocalTts != null) onFallbackToLocalTts.run();
            return;
        }
        stopAllVoicePlayback();
        final int speechReqId = ++activeSpeechRequestId;
        final String targetServer = serverUrl;
        final String cleanSubject = subjectName == null ? "" : subjectName.trim();
        final TeacherFaculty.TeacherProfile teacher = !cleanSubject.isEmpty()
            ? TeacherFaculty.forSubject(cleanSubject)
            : TeacherFaculty.FALLBACK;
        float baseRate = UiAccessibilityHelper.speechRateAt(speechRateIndex);
        final float effectiveRate = TeacherFaculty.effectiveRate(baseRate, teacher, distinctTeacherVoices);

        mediaExecutor.execute(() -> {
            byte[] audioBytes = null;
            if (prefetchedAudio != null) {
                try {
                    audioBytes = prefetchedAudio.get();
                } catch (Exception ignored) {
                    audioBytes = null;
                }
            } else {
                audioBytes = TutorClient.synthesizeSpeech(targetServer, textToSpeak, cleanSubject, effectiveRate);
            }
            File tempFile = null;
            if (audioBytes != null && audioBytes.length > 256) {
                boolean isWav = audioBytes.length >= 4
                    && audioBytes[0] == 'R' && audioBytes[1] == 'I'
                    && audioBytes[2] == 'F' && audioBytes[3] == 'F';
                String ext = isWav ? ".wav" : ".mp3";
                try {
                    File candidate = new File(getCacheDir(), "teacher_voice_" + speechReqId + ext);
                    try (FileOutputStream fos = new FileOutputStream(candidate)) {
                        fos.write(audioBytes);
                    }
                    tempFile = candidate;
                } catch (IOException ignored) {
                    tempFile = null;
                }
            }
            final File readyFile = tempFile;
            runOnUiThread(() -> {
                if (destroyed || speechReqId != activeSpeechRequestId || isStudentListeningNow()) {
                    if (readyFile != null && readyFile.exists()) readyFile.delete();
                    return;
                }
                if (readyFile == null || !readyFile.exists()) {
                    if (onFallbackToLocalTts != null) onFallbackToLocalTts.run();
                    return;
                }
                try {
                    currentNeuralAudioFile = readyFile;
                    MediaPlayer player = new MediaPlayer();
                    neuralVoicePlayer = player;
                    if (Build.VERSION.SDK_INT >= 21) {
                        player.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build());
                    }
                    player.setDataSource(readyFile.getAbsolutePath());
                    player.setOnPreparedListener(mp -> {
                        if (destroyed || speechReqId != activeSpeechRequestId || isStudentListeningNow()) {
                            releaseNeuralPlayerOnly();
                            updateVoiceListeningUi();
                            return;
                        }
                        requestNeuralAudioFocus();
                        mp.start();
                        teacherSpeakingNow = true;
                        updateVoiceListeningUi();
                        startBargeInMonitorIfEligible();
                    });
                    player.setOnCompletionListener(mp -> {
                        if (speechReqId != activeSpeechRequestId) return;
                        releaseNeuralPlayerOnly();
                        updateVoiceListeningUi();
                        if (destroyed || isStudentListeningNow()) return;
                        mainHandler.postDelayed(() -> {
                            if (!destroyed && !isStudentListeningNow() && onComplete != null) {
                                onComplete.run();
                            }
                        }, gapAfterMs);
                    });
                    player.setOnErrorListener((mp, what, extra) -> {
                        if (speechReqId != activeSpeechRequestId) return true;
                        releaseNeuralPlayerOnly();
                        updateVoiceListeningUi();
                        if (!destroyed && !isStudentListeningNow() && onFallbackToLocalTts != null) {
                            onFallbackToLocalTts.run();
                        }
                        return true;
                    });
                    player.prepareAsync();
                } catch (IOException | RuntimeException err) {
                    releaseNeuralPlayerOnly();
                    updateVoiceListeningUi();
                    if (!isStudentListeningNow() && onFallbackToLocalTts != null) {
                        onFallbackToLocalTts.run();
                    }
                }
            });
        });
    }

    private void speakLiveAnswer(String textToSpeak, boolean waitForAutoVideo) {
        if (destroyed || isStudentListeningNow()) return;
        stopListeningTurnOnly();
        if (textToSpeak == null || textToSpeak.trim().isEmpty()) {
            if (waitForAutoVideo) {
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            } else {
                resumeLiveClassroomListening();
            }
            return;
        }
        SchoolCurriculum.Subject curSubj = SchoolCurriculum.subjectAt(grade, subject);
        String subjName = curSubj != null ? curSubj.name : "";
        setVisualStatus(waitForAutoVideo
            ? "Professor apresentando vídeo da aula..."
            : "Professor falando ao vivo... Pode falar a qualquer momento para interromper.");
        updateVoiceListeningUi();

        playTeacherSpeechChunked(
            textToSpeak,
            subjName,
            () -> {
                if (destroyed || isStudentListeningNow()) return;
                if (waitForAutoVideo) {
                    autoVideoSpeechFinished = true;
                    if (!maybeOpenPreloadedVideo()) {
                        if (liveVoiceMode && activeAutoVideoRequestId > 0 && screen == Screen.TAB_CLASSROOM) {
                            setVisualStatus("Preparando vídeo educativo da aula na sua tela...");
                        }
                    }
                } else if (liveVoiceMode && screen == Screen.TAB_CLASSROOM && !loading && !isStudentListeningNow()) {
                    resumeLiveClassroomListening();
                }
            },
            () -> speakLiveAnswerLocalTts(textToSpeak, waitForAutoVideo)
        );
    }

    private void speakLiveAnswerLocalTts(String textToSpeak, boolean waitForAutoVideo) {
        if (destroyed || isStudentListeningNow()) return;
        if (!voiceReady || voice == null) {
            if (waitForAutoVideo) {
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            } else {
                setStatus("Resposta do professor exibida na conversa. Retomando escuta ao vivo...");
                mainHandler.postDelayed(() -> resumeLiveClassroomListening(), 1500L);
            }
            return;
        }
        String utteranceId = waitForAutoVideo
            ? ("auto-video-intro-" + (++liveUtteranceSeq))
            : ("live-tutor-" + (++liveUtteranceSeq));
        if (waitForAutoVideo) {
            activeAutoVideoUtteranceId = utteranceId;
            activeLiveUtteranceId = "";
        } else {
            activeLiveUtteranceId = utteranceId;
            activeAutoVideoUtteranceId = "";
        }
        pendingSpeech = "";
        applyVoiceSettings();
        if (voice.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId) == TextToSpeech.ERROR) {
            activeLiveUtteranceId = "";
            activeAutoVideoUtteranceId = "";
            teacherSpeakingNow = false;
            stopBargeInMonitor();
            updateVoiceListeningUi();
            if (waitForAutoVideo) {
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            } else {
                setStatus("Não foi possível ler em voz alta. Retomando escuta ao vivo...");
                mainHandler.postDelayed(() -> resumeLiveClassroomListening(), 1500L);
            }
        } else {
            teacherSpeakingNow = true;
            updateVoiceListeningUi();
            startBargeInMonitorIfEligible();
        }
    }

    private void speakGuestThenHostReturn(String guestText, String guestSubjectName,
            String hostReturnText, String hostSubjectName, boolean waitForAutoVideo) {
        if (destroyed || isStudentListeningNow()) return;
        stopListeningTurnOnly();
        if (guestText == null || guestText.trim().isEmpty()) {
            if (liveVoiceMode) {
                speakLiveAnswer(hostReturnText, waitForAutoVideo);
            } else if (waitForAutoVideo) {
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            }
            return;
        }
        if (guestSubjectName != null && !guestSubjectName.isEmpty()) {
            setVisualStatus("Participação especial de " + guestSubjectName + " falando...");
        }
        updateVoiceListeningUi();

        playTeacherSpeech(
            guestText,
            guestSubjectName,
            () -> {
                if (destroyed || screen != Screen.TAB_CLASSROOM || loading || isStudentListeningNow()) return;
                if (hostReturnText != null && !hostReturnText.isEmpty()) {
                    if (liveVoiceMode) {
                        speakLiveAnswer(hostReturnText, waitForAutoVideo);
                    } else if (waitForAutoVideo) {
                        speakAutoVideoIntro(hostReturnText);
                    } else if (autoRead) {
                        playTeacherSpeech(hostReturnText, hostSubjectName, null, () -> {
                            if (isStudentListeningNow()) return;
                            applyVoiceSettingsForSubject(hostSubjectName);
                            if (voiceReady && voice != null) {
                                if (voice.speak(hostReturnText, TextToSpeech.QUEUE_FLUSH, null,
                                        "host-return-" + (++liveUtteranceSeq)) != TextToSpeech.ERROR) {
                                    teacherSpeakingNow = true;
                                    updateVoiceListeningUi();
                                }
                            }
                        });
                    }
                } else if (liveVoiceMode && !isStudentListeningNow()) {
                    resumeLiveClassroomListening();
                }
            },
            () -> speakGuestThenHostReturnLocalTts(guestText, guestSubjectName,
                hostReturnText, hostSubjectName, waitForAutoVideo)
        );
    }

    private void speakGuestThenHostReturnLocalTts(String guestText, String guestSubjectName,
            String hostReturnText, String hostSubjectName, boolean waitForAutoVideo) {
        if (destroyed || isStudentListeningNow()) return;
        if (!voiceReady || voice == null) {
            if (liveVoiceMode) {
                speakLiveAnswer(hostReturnText, waitForAutoVideo);
            } else if (waitForAutoVideo) {
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            }
            return;
        }
        String utteranceId = "guest-specialist-" + (++liveUtteranceSeq);
        activeGuestUtteranceId = utteranceId;
        activeLiveUtteranceId = "";
        activeAutoVideoUtteranceId = "";
        pendingHostReturnSpeech = hostReturnText == null ? "" : hostReturnText;
        pendingHostReturnSubject = hostSubjectName == null ? "" : hostSubjectName;
        pendingHostReturnWaitForVideo = waitForAutoVideo;
        pendingSpeech = "";
        applyVoiceSettingsForSubject(guestSubjectName);
        if (voice.speak(guestText, TextToSpeech.QUEUE_FLUSH, null, utteranceId) == TextToSpeech.ERROR) {
            activeGuestUtteranceId = "";
            pendingHostReturnSpeech = "";
            pendingHostReturnSubject = "";
            pendingHostReturnWaitForVideo = false;
            teacherSpeakingNow = false;
            stopBargeInMonitor();
            updateVoiceListeningUi();
            applyVoiceSettingsForSubject(hostSubjectName);
            if (liveVoiceMode) {
                speakLiveAnswer(hostReturnText, waitForAutoVideo);
            } else if (waitForAutoVideo) {
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            }
        } else {
            teacherSpeakingNow = true;
            updateVoiceListeningUi();
            startBargeInMonitorIfEligible();
        }
    }

    private void speakAutoVideoIntro(String textToSpeak) {
        if (destroyed || isStudentListeningNow()) {
            return;
        }
        if (textToSpeak == null || textToSpeak.trim().isEmpty()) {
            autoVideoSpeechFinished = true;
            maybeOpenPreloadedVideo();
            return;
        }
        SchoolCurriculum.Subject curSubj = SchoolCurriculum.subjectAt(grade, subject);
        String subjName = curSubj != null ? curSubj.name : "";
        playTeacherSpeech(
            textToSpeak,
            subjName,
            () -> {
                if (isStudentListeningNow()) return;
                autoVideoSpeechFinished = true;
                maybeOpenPreloadedVideo();
            },
            () -> {
                if (destroyed || isStudentListeningNow() || !voiceReady || voice == null) {
                    if (!isStudentListeningNow()) {
                        autoVideoSpeechFinished = true;
                        maybeOpenPreloadedVideo();
                    }
                    return;
                }
                activeAutoVideoUtteranceId = "auto-video-intro-" + (++liveUtteranceSeq);
                pendingSpeech = "";
                applyVoiceSettings();
                if (voice.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, activeAutoVideoUtteranceId) == TextToSpeech.ERROR) {
                    activeAutoVideoUtteranceId = "";
                    autoVideoSpeechFinished = true;
                    maybeOpenPreloadedVideo();
                } else {
                    teacherSpeakingNow = true;
                    updateVoiceListeningUi();
                    startBargeInMonitorIfEligible();
                }
            }
        );
    }

    private void startVoiceForTarget(int target, String prompt, String unavailableMessage) {
        if (loading) return;
        if (liveVoiceMode) {
            stopLiveVoiceMode("");
        }
        if (voiceSession.isActive()) {
            cancelVoiceListening("Escuta de voz cancelada. O que você já falou continua no campo de texto.");
            return;
        }
        stopAllVoicePlayback();
        if (!hasMicPermission()) {
            if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MIC_PERMISSION_REQUEST);
            }
            setStatus("Permita o uso do microfone para falar com calma com o Professor AI.");
            return;
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            int legacyCode = target == VOICE_TARGET_SEARCH
                ? DICTATION_SEARCH
                : (target == VOICE_TARGET_FREE_DOUBT ? DICTATION_FREE_DOUBT : DICTATION);
            dictateFor(legacyCode, prompt, unavailableMessage);
            return;
        }

        saveDrafts();
        String existingText = "";
        if (target == VOICE_TARGET_CLASSROOM) existingText = draft;
        else if (target == VOICE_TARGET_SEARCH) existingText = searchQuery;
        else if (target == VOICE_TARGET_FREE_DOUBT) existingText = freeDoubtDraft;

        activeVoiceTarget = target;
        long patienceMs = UiAccessibilityHelper.voicePatienceMsAt(voicePatienceIndex);
        voiceSession.start(existingText, patienceMs, System.currentTimeMillis(), false);

        String patienceSeconds = String.format(Locale.getDefault(), "%.1f", patienceMs / 1000.0);
        setStatus("Ouvindo você com calma (pausa de até " + patienceSeconds
            + " s). Fale no seu tempo ou toque em Terminei de falar.");
        updateVoiceListeningUi();
        startRecognizerSegment();
        mainHandler.removeCallbacks(voiceSilenceCheckRunnable);
        mainHandler.postDelayed(voiceSilenceCheckRunnable, 250L);
    }

    private Intent buildRecognitionIntent(String prompt, boolean partialResults) {
        long patienceMs = UiAccessibilityHelper.voicePatienceMsAt(voicePatienceIndex);
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, partialResults);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, patienceMs);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
            Math.max(2200L, patienceMs - 700L));
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, Math.max(4000L, patienceMs));
        if (prompt != null && !prompt.isEmpty()) {
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, prompt);
        }
        return intent;
    }

    private void ensureSpeechRecognizer() {
        if (speechRecognizer != null) return;
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {}

            @Override public void onBeginningOfSpeech() {
                if (destroyed || !voiceSession.isActive()) return;
                voiceSession.markSpeechStarted(System.currentTimeMillis());
            }

            @Override public void onRmsChanged(float rmsdB) {
                if (destroyed || !voiceSession.isActive()) return;
                voiceSession.markVoiceEnergy(rmsdB, System.currentTimeMillis());
            }
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}

            @Override public void onError(int error) {
                if (destroyed || !voiceSession.isActive()) return;
                long now = System.currentTimeMillis();
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopLiveVoiceMode("Permissão de microfone necessária para escutar sua fala.");
                    return;
                }
                boolean transientSilenceOrBusy = error == SpeechRecognizer.ERROR_NO_MATCH
                    || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    || error == SpeechRecognizer.ERROR_CLIENT;
                if (transientSilenceOrBusy) {
                    if (voiceSession.isLiveMode()) {
                        if (voiceSession.shouldAutoSubmitOnSilence(now)) {
                            finalizeVoiceSessionNow(false);
                        } else {
                            scheduleRecognizerRestart(220L);
                        }
                        return;
                    }
                    if (voiceSession.shouldRestartSegmentOnEnd(now)) {
                        scheduleRecognizerRestart(180L);
                    } else {
                        finalizeVoiceSessionNow(false);
                    }
                    return;
                }
                if (voiceSession.hasSpokenNewContent()) {
                    voiceSession.finishNow();
                    stopRecognizerInternal();
                    setStatus("Escuta encerrada por falha no reconhecimento. Revise o texto capturado e toque em Enviar.");
                } else if (liveVoiceMode) {
                    stopListeningTurnOnly();
                    setVisualStatus("Ajustando microfone na conversa ao vivo...");
                    mainHandler.postDelayed(() -> resumeLiveClassroomListening(), 1200L);
                } else {
                    cancelVoiceListening("Não foi possível captar áudio agora. Tente novamente ou escreva no campo de texto.");
                }
            }

            @Override public void onResults(Bundle results) {
                if (destroyed || !voiceSession.isActive()) return;
                if (results != null) {
                    float[] scores = results.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
                    if (scores != null && scores.length > 0) {
                        voiceSession.recordConfidence(scores[0]);
                    }
                }
                String spoken = extractFirstSpeechText(results);
                long now = System.currentTimeMillis();
                String combined = voiceSession.commitSegment(spoken, now);
                applyVoiceTextToActiveTarget(combined);
                if (voiceSession.isLiveMode()) {
                    if (voiceSession.shouldAutoSubmitOnSilence(now)) {
                        finalizeVoiceSessionNow(false);
                    } else {
                        scheduleRecognizerRestart(120L);
                    }
                    return;
                }
                if (voiceSession.shouldRestartSegmentOnEnd(now)) {
                    scheduleRecognizerRestart(120L);
                } else {
                    finalizeVoiceSessionNow(false);
                }
            }

            @Override public void onPartialResults(Bundle partialResults) {
                if (destroyed || !voiceSession.isActive()) return;
                String partial = extractFirstSpeechText(partialResults);
                if (!partial.isEmpty()) {
                    String live = voiceSession.updatePartial(partial, System.currentTimeMillis());
                    applyVoiceTextToActiveTarget(live);
                }
            }

            @Override public void onEvent(int eventType, Bundle params) {}
        });
    }

    private String extractFirstSpeechText(Bundle bundle) {
        if (bundle == null) return "";
        ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) return "";
        String first = matches.get(0);
        return first == null ? "" : first.trim();
    }

    private void applyVoiceTextToActiveTarget(String combinedText) {
        String safe = combinedText == null ? "" : combinedText;
        if (activeVoiceTarget == VOICE_TARGET_CLASSROOM) {
            draft = safe;
            if (question != null && !voiceSession.isLiveMode()) {
                question.setText(safe);
                question.setSelection(safe.length());
            }
            refreshLiveTranscriptView(safe);
        } else if (activeVoiceTarget == VOICE_TARGET_SEARCH) {
            searchQuery = safe;
            if (searchInput != null) {
                searchInput.setText(safe);
                searchInput.setSelection(safe.length());
            }
        } else if (activeVoiceTarget == VOICE_TARGET_FREE_DOUBT) {
            freeDoubtDraft = safe;
            if (freeDoubtInput != null) {
                freeDoubtInput.setText(safe);
                freeDoubtInput.setSelection(safe.length());
            }
        }
    }

    private void refreshLiveTranscriptView(String spokenText) {
        if (liveTranscriptView == null) return;
        boolean listeningInClassroom = (voiceSession.isActive() && activeVoiceTarget == VOICE_TARGET_CLASSROOM)
            || (liveVoiceMode && screen == Screen.TAB_CLASSROOM && (liveTurnRecorder.isRunning() || transcribingLiveTurn));
        String clean = spokenText == null ? "" : spokenText.trim();
        if (!listeningInClassroom && clean.isEmpty()) {
            liveTranscriptView.setVisibility(View.GONE);
            return;
        }
        if (transcribingLiveTurn) {
            liveTranscriptView.setText("Entendendo o que você falou...");
            liveTranscriptView.setVisibility(View.VISIBLE);
        } else if (!clean.isEmpty()) {
            liveTranscriptView.setText("Você está falando: " + clean);
            liveTranscriptView.setVisibility(View.VISIBLE);
        } else if (liveTurnRecorder.isRunning() && liveTurnRecorder.hasCapturedSpeech()) {
            liveTranscriptView.setText("Ouvindo você falar... faça uma pausa ou toque em Terminei de falar.");
            liveTranscriptView.setVisibility(View.VISIBLE);
        } else if (liveTurnRecorder.isRunning()) {
            liveTranscriptView.setText("Escutando ao vivo em silêncio: pode falar com calma...");
            liveTranscriptView.setVisibility(View.VISIBLE);
        } else if (listeningInClassroom) {
            liveTranscriptView.setText("Escutando ao vivo: pode falar com calma...");
            liveTranscriptView.setVisibility(View.VISIBLE);
        } else {
            liveTranscriptView.setVisibility(View.GONE);
        }
    }

    private void startRecognizerSegment() {
        if (destroyed || !voiceSession.isActive()) return;
        try {
            ensureSpeechRecognizer();
            speechRecognizer.startListening(buildRecognitionIntent("", true));
        } catch (RuntimeException err) {
            if (voiceSession.hasSpokenNewContent()) {
                finalizeVoiceSessionNow(false);
            } else {
                cancelVoiceListening("Escuta contínua indisponível no momento. Tente escrever no campo de texto.");
            }
        }
    }

    private void scheduleRecognizerRestart(long delayMs) {
        mainHandler.postDelayed(() -> {
            if (!destroyed && voiceSession.isActive()) {
                startRecognizerSegment();
            }
        }, delayMs);
    }

    private void checkVoiceSilenceTimeout() {
        if (destroyed || !voiceSession.isActive()) return;
        long now = System.currentTimeMillis();
        if (voiceSession.isReadyToFinishBySilence(now)) {
            finalizeVoiceSessionNow(false);
            return;
        }
        if (voiceSession.hasSpokenNewContent()
                && voiceSession.effectivePatienceMs() > voiceSession.getPatienceMs()
                && activeVoiceTarget == VOICE_TARGET_CLASSROOM) {
            String hint = "Ouvindo com calma... pode continuar falando devagar ou tocar em Terminei de falar.";
            if (!hint.equals(pendingStatus)) {
                setVisualStatus(hint);
            }
        }
        mainHandler.postDelayed(voiceSilenceCheckRunnable, 250L);
    }

    private void stopRecognizerInternal() {
        mainHandler.removeCallbacks(voiceSilenceCheckRunnable);
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
            } catch (RuntimeException ignored) {}
        }
        activeVoiceTarget = VOICE_TARGET_NONE;
        updateVoiceListeningUi();
    }

    private void cancelVoiceListening(String statusMessage) {
        if (!voiceSession.isActive() && activeVoiceTarget == VOICE_TARGET_NONE) return;
        String preserved = voiceSession.currentText();
        int target = activeVoiceTarget;
        voiceSession.cancel();
        stopRecognizerInternal();
        if (!preserved.isEmpty()) {
            if (target == VOICE_TARGET_CLASSROOM) draft = preserved;
            else if (target == VOICE_TARGET_SEARCH) searchQuery = preserved;
            else if (target == VOICE_TARGET_FREE_DOUBT) freeDoubtDraft = preserved;
        }
        if (statusMessage != null && !statusMessage.isEmpty()) {
            setStatus(statusMessage);
        }
    }

    private void finalizeVoiceSessionNow() {
        if (liveTurnRecorder.isRunning()) {
            if (!liveTurnRecorder.hasCapturedSpeech() && !heldLiveText.isEmpty()) {
                liveTurnRecorder.cancel();
                sendHeldLiveTextNow();
                return;
            }
            setVisualStatus("Processando sua fala...");
            liveTurnRecorder.finishNow();
            return;
        }
        if (!heldLiveText.isEmpty()) {
            sendHeldLiveTextNow();
            return;
        }
        finalizeVoiceSessionNow(true);
    }

    private void finalizeVoiceSessionNow(boolean manualFinish) {
        if (!voiceSession.isActive()) return;
        int target = activeVoiceTarget;
        boolean unintelligibleOnly = voiceSession.hadUnintelligibleAudioOnly();
        float lowestConf = voiceSession.getLowestConfidence();
        boolean wasLive = voiceSession.isLiveMode();
        String finalText = voiceSession.finishNow().trim();
        stopRecognizerInternal();

        if (target == VOICE_TARGET_CLASSROOM) {
            if (finalText.isEmpty()) {
                if (unintelligibleOnly) {
                    askStudentToClarify(
                        GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND,
                        "",
                        wasLive
                    );
                } else if (wasLive && liveVoiceMode) {
                    setStatus("Não ouvi nenhuma frase ainda. Pode falar com calma quando quiser.");
                    resumeLiveClassroomListening();
                } else {
                    setStatus("Não ouvi nenhuma frase ainda. Toque para falar novamente quando quiser.");
                }
                return;
            }
            handleClassroomVoiceTranscript(finalText, lowestConf, manualFinish, wasLive);
            return;
        }

        if (finalText.isEmpty()) {
            setStatus("Não ouvi nenhuma frase ainda. Toque para falar novamente quando quiser.");
            return;
        }
        if (target == VOICE_TARGET_SEARCH) {
            searchQuery = finalText;
            String summary = searchResultSummaryMessage();
            pendingStatus = summary;
            if (screen == Screen.SEARCH) {
                render();
                if (autoRead) speakText(summary);
            }
            return;
        }
        if (target == VOICE_TARGET_FREE_DOUBT) {
            freeDoubtDraft = finalText;
            startFreeDoubtConversation(finalText, true);
        }
    }

    private void handleClassroomVoiceTranscript(String spokenText, float lowestConf,
            boolean manualFinish, boolean wasLive) {
        String finalText = spokenText == null ? "" : spokenText.trim();
        if (!pendingLowConfidenceText.isEmpty()
                && GenerousVoiceSession.isAffirmativeConfirmation(finalText)) {
            finalText = pendingLowConfidenceText;
            pendingLowConfidenceText = "";
            lastHalfSpokenPromptedText = "";
        } else if (!finalText.isEmpty()) {
            pendingLowConfidenceText = "";
        }

        if (finalText.isEmpty()) {
            askStudentToClarify(GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND, "", wasLive);
            return;
        }

        GenerousVoiceSession.UtteranceClarity clarity = GenerousVoiceSession.classifyUtterance(
            finalText, lowestConf, manualFinish);
        if (clarity == GenerousVoiceSession.UtteranceClarity.UNINTELLIGIBLE_SOUND) {
            if (!wasLive) {
                draft = "";
                if (question != null) question.setText("");
            }
            askStudentToClarify(clarity, finalText, wasLive);
            return;
        }
        if (clarity == GenerousVoiceSession.UtteranceClarity.LOW_CONFIDENCE) {
            pendingLowConfidenceText = finalText;
            if (!wasLive) {
                draft = "";
                if (question != null) question.setText("");
            }
            askStudentToClarify(clarity, finalText, wasLive);
            return;
        }
        if (clarity == GenerousVoiceSession.UtteranceClarity.HALF_SPOKEN
                && !finalText.equalsIgnoreCase(lastHalfSpokenPromptedText)) {
            lastHalfSpokenPromptedText = finalText;
            if (!wasLive) {
                draft = finalText;
                if (question != null) {
                    question.setText(finalText);
                    question.setSelection(finalText.length());
                }
            }
            askStudentToClarify(clarity, finalText, wasLive);
            return;
        }

        lastHalfSpokenPromptedText = "";
        pendingLowConfidenceText = "";
        if (wasLive) {
            submitSpokenLiveQuestion(finalText);
            return;
        }
        draft = finalText;
        if (question != null) {
            question.setText(finalText);
            question.setSelection(finalText.length());
        }
        submit(true);
    }

    private void askStudentToClarify(GenerousVoiceSession.UtteranceClarity clarity,
            String capturedText, boolean resumeLive) {
        if (destroyed || screen != Screen.TAB_CLASSROOM) return;
        String prompt = GenerousVoiceSession.buildClarificationQuestion(clarity, capturedText);
        if (prompt.isEmpty()) return;

        SchoolCurriculum.Subject curSubj = SchoolCurriculum.subjectAt(grade, subject);
        String subjName = curSubj != null ? curSubj.name : "";
        String teacherName = !subjName.isEmpty()
            ? TeacherFaculty.forSubject(subjName).name
            : TeacherFaculty.FALLBACK.name;

        answer = prompt;
        appendHistory("assistant", prompt, teacherName);
        updateClassroomUi();
        if (classroomScrollView != null && conversationContainer != null && conversationContainer.getChildCount() > 0) {
            int targetIdx = conversationContainer.getChildCount() - 1;
            scrollClassroomToView(conversationContainer.getChildAt(targetIdx));
        }

        if (resumeLive && liveVoiceMode) {
            setVisualStatus(prompt);
            speakLiveAnswer(prompt, false);
        } else if (autoRead) {
            setVisualStatus(prompt);
            playTeacherSpeech(prompt, subjName, null, () -> speakText(prompt));
        } else {
            setStatus(prompt);
        }
    }

    private void destroySpeechRecognizer() {
        mainHandler.removeCallbacks(voiceSilenceCheckRunnable);
        activeSttRequestId++;
        transcribingLiveTurn = false;
        liveTurnRecorder.cancel();
        voiceSession.cancel();
        activeVoiceTarget = VOICE_TARGET_NONE;
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (RuntimeException ignored) {}
            speechRecognizer = null;
        }
    }

    private void updateVoiceListeningUi() {
        boolean legacyListening = voiceSession.isActive();
        boolean continuousListening = liveTurnRecorder.isRunning();
        boolean listening = legacyListening || continuousListening;
        if (interruptTeacherButton != null) {
            interruptTeacherButton.setVisibility(teacherSpeakingNow && !listening && !transcribingLiveTurn
                && !loading && screen == Screen.TAB_CLASSROOM
                ? View.VISIBLE : View.GONE);
        }
        if (dictateButton != null) {
            dictateButton.setEnabled(liveVoiceMode || !loading);
            dictateButton.setText(liveVoiceMode
                ? "Pausar conversa ao vivo"
                : (livePaused ? "Retomar conversa ao vivo" : "Iniciar conversa ao vivo"));
        }
        if (stopLiveButton != null) {
            stopLiveButton.setVisibility(liveVoiceMode || livePaused ? View.VISIBLE : View.GONE);
        }
        if (finishVoiceButton != null) {
            boolean showFinish = (legacyListening && activeVoiceTarget == VOICE_TARGET_CLASSROOM)
                || (continuousListening && (liveTurnRecorder.hasCapturedSpeech() || !heldLiveText.isEmpty()));
            finishVoiceButton.setVisibility(showFinish ? View.VISIBLE : View.GONE);
        }
        refreshLiveTranscriptView(legacyListening && activeVoiceTarget == VOICE_TARGET_CLASSROOM
            ? voiceSession.currentText()
            : heldLiveText);
        if (classroomStatePillView != null) {
            classroomStatePillView.setText(UiAccessibilityHelper.classroomStateLabel(
                loading || transcribingLiveTurn, liveVoiceMode, listening, !exercisePrompt.isEmpty()));
        }
        if (searchVoiceButton != null) {
            searchVoiceButton.setEnabled(!loading);
            searchVoiceButton.setText(listening && activeVoiceTarget == VOICE_TARGET_SEARCH
                ? "Cancelar voz"
                : "Pesquisar por voz");
        }
        if (searchFinishVoiceButton != null) {
            searchFinishVoiceButton.setVisibility(listening && activeVoiceTarget == VOICE_TARGET_SEARCH
                ? View.VISIBLE : View.GONE);
        }
        if (freeDoubtVoiceButton != null) {
            freeDoubtVoiceButton.setEnabled(!loading);
            freeDoubtVoiceButton.setText(listening && activeVoiceTarget == VOICE_TARGET_FREE_DOUBT
                ? "Cancelar voz"
                : "Perguntar por voz fora da trilha");
        }
        if (freeDoubtFinishVoiceButton != null) {
            freeDoubtFinishVoiceButton.setVisibility(listening && activeVoiceTarget == VOICE_TARGET_FREE_DOUBT
                ? View.VISIBLE : View.GONE);
        }
    }

    private void dictateFor(int requestCode, String prompt, String unavailableMessage) {
        if (loading) return;
        if (voice != null) voice.stop();
        Intent intent = buildRecognitionIntent(prompt, false);
        try {
            startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException | SecurityException error) {
            setStatus(unavailableMessage);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK) return;
        if (request == PICK_APOSTILA_FILE) {
            if (data != null && data.getData() != null) {
                handlePickedApostilaUri(data.getData());
            } else {
                setStatus("Nenhum arquivo de apostila selecionado.");
            }
            return;
        }
        if (request == CAPTURE_APOSTILA_PHOTO) {
            handleCapturedApostilaPhoto(data);
            return;
        }
        if (data == null) return;
        ArrayList<String> phrases = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (phrases == null || phrases.isEmpty() || phrases.get(0).trim().isEmpty()) {
            setStatus("Não consegui entender. Tente falar novamente ou escreva no campo de texto.");
            return;
        }
        String spoken = phrases.get(0).trim();
        if (request == DICTATION) {
            if (question == null) return;
            question.setText(spoken);
            submit(true);
            return;
        }
        if (request == DICTATION_SEARCH) {
            searchQuery = spoken;
            String summary = searchResultSummaryMessage();
            pendingStatus = summary;
            if (screen == Screen.SEARCH) {
                render();
                if (autoRead) speakText(summary);
            }
            return;
        }
        if (request == DICTATION_FREE_DOUBT) {
            freeDoubtDraft = spoken;
            startFreeDoubtConversation(spoken, true);
        }
    }

    private void submit(boolean dictated) {
        if (loading || question == null) return;
        saveDrafts();
        String currentQuestion = draft.trim();
        if (currentQuestion.isEmpty()) {
            question.setError("Escreva ou dite uma pergunta ou resposta.");
            question.requestFocus();
            return;
        }
        question.setError(null);
        lastHalfSpokenPromptedText = "";
        pendingLowConfidenceText = "";
        learnerProfile.recordStudentTurn(currentQuestion, dictated, lessonTopic);
        saveLearnerProfile();
        if (activeLessonSession != null) {
            activeLessonSession.recordStudentInteraction();
            saveLessonSession();
        }
        StudyTrailEngine.TrailStep step = activeTrailStep();
        String stage = step != null ? step.stage : "";
        sendRequest(currentQuestion, currentMode(), stage, "", dictated);
    }

    private void submitSpokenLiveQuestion(String spokenQuestion) {
        if (loading) return;
        String currentQuestion = spokenQuestion == null ? "" : spokenQuestion.trim();
        if (currentQuestion.isEmpty()) return;
        lastHalfSpokenPromptedText = "";
        pendingLowConfidenceText = "";
        learnerProfile.recordStudentTurn(currentQuestion, true, lessonTopic);
        saveLearnerProfile();
        if (activeLessonSession != null) {
            activeLessonSession.recordStudentInteraction();
            saveLessonSession();
        }
        StudyTrailEngine.TrailStep step = activeTrailStep();
        String stage = step != null ? step.stage : "";
        sendRequest(currentQuestion, currentMode(), stage, "", true);
    }

    private void saveLessonSession() {
        preferences().edit()
            .putString("lessonSessionJson", activeLessonSession != null ? activeLessonSession.toJson() : "")
            .apply();
    }

    private void saveLearnerProfile() {
        preferences().edit()
            .putString("learnerProfileJson", learnerProfile != null ? learnerProfile.toJson() : "")
            .apply();
    }

    private String serializeBoardPoints() {
        return serializeStringList(boardPoints);
    }

    private void restoreBoardPoints(String rawJson) {
        restoreStringList(rawJson, boardPoints);
    }

    private String serializeExerciseOptions() {
        return serializeStringList(exerciseOptions);
    }

    private void restoreExerciseOptions(String rawJson) {
        restoreStringList(rawJson, exerciseOptions);
    }

    private static String serializeStringList(List<String> items) {
        JSONArray arr = new JSONArray();
        for (String item : items) {
            arr.put(item);
        }
        return arr.toString();
    }

    private static void restoreStringList(String rawJson, List<String> dest) {
        dest.clear();
        if (rawJson == null || rawJson.trim().isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(rawJson);
            for (int i = 0; i < arr.length(); i++) {
                String item = arr.optString(i, "").trim();
                if (!item.isEmpty()) dest.add(item);
            }
        } catch (JSONException ignored) {}
    }

    private StudyTrailEngine.TrailStep activeTrailStep() {
        if (trailState == null || activeTrailStepId == null || activeTrailStepId.isEmpty()) {
            return null;
        }
        return trailState.findStep(activeTrailStepId);
    }

    private void saveTrail() {
        preferences().edit()
            .putString("trailJson", trailState != null ? trailState.toJson() : "")
            .putString("activeTrailStepId", activeTrailStepId == null ? "" : activeTrailStepId)
            .apply();
    }

    private void syncTrailDraftFromState() {
        draftTrailSubjects.clear();
        if (trailState != null && trailState.gradeIndex == grade) {
            draftTrailSubjects.addAll(trailState.selectedSubjectIndices);
            draftTrailMinutes = trailState.dailyMinutes;
            draftTrailGoalIndex = trailState.goalIndex;
            return;
        }
        SchoolCurriculum.Subject[] available = SchoolCurriculum.subjectsForGrade(grade);
        if (available.length > 0) {
            if (subject >= 0 && subject < available.length) {
                draftTrailSubjects.add(subject);
            } else {
                draftTrailSubjects.add(0);
                if (available.length > 1) draftTrailSubjects.add(1);
            }
        }
        draftTrailMinutes = 30;
        draftTrailGoalIndex = 0;
    }

    private void launchTrailStep(StudyTrailEngine.TrailStep step) {
        if (loading || step == null || trailState == null) return;
        stopLiveVoiceMode("");
        if (!trailState.isStepUnlocked(step.id)) {
            String activeName = trailState.activeSubjectName();
            String lockedMsg = "Conclua primeiro todas as etapas de "
                + (activeName.isEmpty() ? "sua matéria atual" : activeName)
                + " antes de avançar na trilha.";
            setStatus(lockedMsg);
            if (autoRead && !isTouchExplorationEnabled()) speakText(lockedMsg);
            return;
        }
        stopAllVoicePlayback();
        clearConversationState();
        subject = step.subjectIndex;
        lessonTopic = step.lessonTopic;
        activeTrailStepId = step.id;
        activeLessonSession = LessonSessionEngine.LessonSession.start(
            grade, step.subjectIndex, step.subjectName, step.lessonTopic, step.id);
        preferences().edit()
            .putInt("subject", subject)
            .putString("lessonTopic", lessonTopic)
            .apply();
        saveTrail();
        saveLessonSession();
        pendingStatus = "";
        focusHeadingOnRender = true;
        screen = Screen.TAB_CLASSROOM;
        render();
        String overrideStyle = StudyTrailEngine.STAGE_REVISAO.equals(step.stage) ? "analogias" : "";
        String firstPrompt = StudyTrailEngine.STAGE_REVISAO.equals(step.stage)
            ? StudyTrailEngine.promptForStep(step)
            : activeLessonSession.promptForCurrentStage();
        sendRequest(firstPrompt, "aula", step.stage, overrideStyle, false);
    }

    private void goBackInLessonOrTrail() {
        if (loading) return;
        if (activeLessonSession != null && activeLessonSession.canGoBackStage()) {
            stopAllVoicePlayback();
            activeLessonSession.previousStage();
            saveLessonSession();
            String prompt = activeLessonSession.previousStagePrompt();
            String stageKey = activeLessonSession.currentStageKey();
            pendingStatus = "Voltando para " + activeLessonSession.currentStageTitle() + ".";
            focusHeadingOnRender = true;
            render();
            sendRequest(prompt, "aula", stageKey, "", false);
            return;
        }
        if (trailState != null && !activeTrailStepId.isEmpty()) {
            StudyTrailEngine.TrailStep prevStep = trailState.previousStep(activeTrailStepId);
            if (prevStep != null) {
                launchTrailStep(prevStep);
                return;
            }
        }
        stopAllVoicePlayback();
        switchToTab(Screen.TAB_TRAIL);
    }

    private void goNextInLessonOrTrail() {
        if (loading) return;
        if (activeLessonSession != null && activeLessonSession.currentStage < LessonSessionEngine.STAGE_FECHAMENTO) {
            advanceActiveLessonStage();
            return;
        }
        completeActiveTrailStep();
    }

    private void advanceActiveLessonStage() {
        if (loading || activeLessonSession == null) return;
        if (!activeLessonSession.canAdvanceToNextStage()) {
            String msg = activeLessonSession.remainingRequirementMessage();
            setStatus(msg);
            if (autoRead && !isTouchExplorationEnabled()) {
                speakText(msg);
            } else if (isTouchExplorationEnabled() && lessonNavStatusView != null) {
                lessonNavStatusView.announceForAccessibility(msg);
            }
            return;
        }
        stopAllVoicePlayback();
        activeLessonSession.advanceStage();
        saveLessonSession();
        String prompt = activeLessonSession.promptForCurrentStage();
        String stageKey = activeLessonSession.currentStageKey();
        pendingStatus = activeLessonSession.currentStageTitle();
        focusHeadingOnRender = true;
        render();
        sendRequest(prompt, "aula", stageKey, "", false);
    }

    private void completeActiveTrailStep() {
        if (loading || trailState == null || activeTrailStepId.isEmpty()) return;
        if (activeLessonSession != null && !activeLessonSession.canCompleteLesson()) {
            String msg = activeLessonSession.remainingRequirementMessage();
            setStatus(msg);
            if (autoRead && !isTouchExplorationEnabled()) {
                speakText(msg);
            } else if (isTouchExplorationEnabled() && lessonNavStatusView != null) {
                lessonNavStatusView.announceForAccessibility(msg);
            }
            return;
        }
        stopAllVoicePlayback();
        StudyTrailEngine.TrailStep finishedStep = activeTrailStep();
        trailState.completeStep(activeTrailStepId);
        if (finishedStep != null) {
            learnerProfile.recordLessonCompleted(finishedStep.subjectName + ": " + finishedStep.lessonTopic);
            saveLearnerProfile();
        }
        activeTrailStepId = "";
        activeLessonSession = null;
        saveLessonSession();
        saveTrail();
        StudyTrailEngine.TrailStep next = trailState.nextStep();
        if (next != null) {
            launchTrailStep(next);
            return;
        }
        clearConversationState();
        lessonTopic = "";
        preferences().edit().putString("lessonTopic", "").apply();
        pendingStatus = "Parabéns! Você concluiu todas as etapas da sua trilha!";
        focusHeadingOnRender = true;
        screen = Screen.TAB_TRAIL;
        render();
        if (autoRead && !isTouchExplorationEnabled()) speakText(pendingStatus);
    }

    private void markActiveTrailDifficulty() {
        if (loading || trailState == null || activeTrailStepId.isEmpty()) return;
        StudyTrailEngine.TrailStep currentStep = activeTrailStep();
        if (currentStep != null) {
            learnerProfile.recordDifficulty(currentStep.subjectName + ": " + currentStep.lessonTopic);
            saveLearnerProfile();
        }
        StudyTrailEngine.TrailStep reviewStep = trailState.markDifficultyAndAdapt(activeTrailStepId);
        if (reviewStep == null) return;
        activeLessonSession = null;
        saveLessonSession();
        saveTrail();
        launchTrailStep(reviewStep);
    }

    private void sendRequest(String messageText, String mode, String trailStage,
            String overrideStyleKey, boolean dictated) {
        if (loading || grade < 0 || grade >= SchoolCurriculum.GRADES.length) return;
        stopListeningTurnOnly();
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        int localMatchedSubjectIndex = currentSubject == null
            ? SchoolCurriculum.detectSubjectIndex(grade, messageText)
            : subject;
        SchoolCurriculum.Subject initialSubject = SchoolCurriculum.subjectAt(grade, localMatchedSubjectIndex);

        stopAllVoicePlayback();
        final String currentGrade = SchoolCurriculum.GRADES[grade];
        final int requestGradeIndex = grade;
        final int requestSubjectIndex = initialSubject != null ? localMatchedSubjectIndex : -1;
        final String requestTrailStepId = activeTrailStepId;
        final String subjectName = initialSubject != null ? initialSubject.name : "auto";
        final String currentLessonTopic = lessonTopic;
        final String styleKey = overrideStyleKey != null && !overrideStyleKey.isEmpty()
            ? overrideStyleKey
            : UiAccessibilityHelper.explanationStyleKeyAt(explanationStyleIndex);
        final String lengthKey = liveVoiceMode
            ? "ao-vivo"
            : UiAccessibilityHelper.responseLengthKeyAt(responseLengthIndex);
        final String targetServer = serverUrl;
        final List<TutorClient.Turn> historySnapshot = new ArrayList<>(history.subList(
            Math.max(0, history.size() - MAX_TURNS_SENT_TO_TEACHER), history.size()));
        final String currentLessonStageKey = activeLessonSession != null ? activeLessonSession.currentStageKey() : "";
        final String currentLessonStageTitle = activeLessonSession != null ? activeLessonSession.currentStageTitle() : "";
        final JSONObject profileSnapshot = learnerProfile != null ? learnerProfile.toServerJson() : null;
        final String visionModeKey = UiAccessibilityHelper.visionModeKeyAt(visionModeIndex);
        final LessonSessionEngine.LessonSession requestSession = activeLessonSession;
        final boolean allowSubjectSwitch = activeTrailStepId.isEmpty();
        final int requestId = ++activeRequestId;

        final String targetStudentId = studentId;
        loading = true;
        setVisualStatus("");
        updateClassroomUi();

        networkExecutor.execute(() -> {
            TutorClient.Result result = TutorClient.ask(
                targetServer,
                targetStudentId,
                currentGrade,
                subjectName,
                mode,
                currentLessonTopic,
                trailStage,
                currentLessonStageKey,
                currentLessonStageTitle,
                profileSnapshot,
                visionModeKey,
                styleKey,
                lengthKey,
                allowSubjectSwitch,
                messageText,
                historySnapshot
            );
            runOnUiThread(() -> {
                if (destroyed || requestId != activeRequestId) return;
                loading = false;
                if (!result.ok) {
                    if (liveVoiceMode && screen == Screen.TAB_CLASSROOM) {
                        setStatus(result.error + " Retomando escuta ao vivo...");
                        updateClassroomUi();
                        mainHandler.postDelayed(() -> resumeLiveClassroomListening(), 1800L);
                    } else {
                        setStatus(result.error);
                        updateClassroomUi();
                    }
                    return;
                }
                boolean isGuestTurn = result.guestSpecialist;
                int resolvedSubjectIndex = requestSubjectIndex;
                String resolvedSubjectName = initialSubject != null ? initialSubject.name : "";
                if (!isGuestTurn && !result.detectedSubject.isEmpty()) {
                    SchoolCurriculum.Subject[] gradeSubjects = SchoolCurriculum.subjectsForGrade(requestGradeIndex);
                    for (int i = 0; i < gradeSubjects.length; i++) {
                        if (gradeSubjects[i].name.equalsIgnoreCase(result.detectedSubject)) {
                            resolvedSubjectIndex = i;
                            resolvedSubjectName = gradeSubjects[i].name;
                            break;
                        }
                    }
                }
                boolean subjectSwitched = false;
                if (!isGuestTurn && resolvedSubjectIndex >= 0 && grade == requestGradeIndex && subject != resolvedSubjectIndex) {
                    subject = resolvedSubjectIndex;
                    searchFreeSubjectIndex = resolvedSubjectIndex;
                    subjectSwitched = true;
                }
                if (!isGuestTurn) {
                    if (subjectSwitched) {
                        lessonTopic = result.detectedLessonTopic;
                        if (activeLessonSession != null && activeLessonSession.subjectIndex != resolvedSubjectIndex) {
                            activeLessonSession = null;
                            saveLessonSession();
                        }
                    } else if (lessonTopic.isEmpty() && !result.detectedLessonTopic.isEmpty()) {
                        lessonTopic = result.detectedLessonTopic;
                    }
                    if (subjectSwitched || !result.detectedLessonTopic.isEmpty()) {
                        preferences().edit()
                            .putInt("subject", subject)
                            .putString("lessonTopic", lessonTopic)
                            .apply();
                        applyVoiceSettings();
                    }
                }

                lastQuestion = messageText;
                answer = result.text;
                suggestedVideoTitle = result.suggestedVideoTitle;
                suggestedVideoScenesJson = result.suggestedVideoScenesJson;
                activeAutoVideoRequestId++;
                autoVideoReady = false;
                autoVideoSpeechFinished = false;
                videoAutoOpened = false;
                pendingAutoVideoUrl = "";
                pendingAutoVideoTitle = "";
                pendingAutoVideoTeacher = "";
                pendingAutoVideoTranscript = "";
                pendingAutoVideoDurationSeconds = 0.0;
                activeAutoVideoUtteranceId = "";

                if (!isGuestTurn) {
                    activeClassroomPhaseLabel = result.classroomPhaseLabel;
                    activeNextActionLabel = result.nextActionLabel;
                    teacherSuggestsAdvance = result.shouldAdvanceTrail;
                    suggestedImageJson = result.imageSuggestionJson;
                    suggestedImageDescription = result.imageAudioDescription;
                    currentImageUrl = "";
                    currentImageTitle = "";
                    currentImageDescription = "";
                    currentImageBitmap = null;
                    activeImageRequestId++;
                    boardTitle = result.boardTitle;
                    boardPoints.clear();
                    boardPoints.addAll(result.boardPoints);
                    boardHighlight = result.boardHighlight;
                    exerciseTitle = result.exerciseTitle;
                    exercisePrompt = result.exercisePrompt;
                    exerciseHint = result.exerciseHint;
                    exerciseOptions.clear();
                    exerciseOptions.addAll(result.exerciseOptions);
                    exerciseHintVisible = false;
                    if (activeLessonSession != null && activeLessonSession == requestSession) {
                        activeLessonSession.recordTeacherReply();
                        saveLessonSession();
                    }
                }
                if (!result.learnerInsight.isEmpty()) {
                    learnerProfile.recordTeacherInsight(result.learnerInsight);
                    saveLearnerProfile();
                }
                draft = "";
                if (question != null) question.setText("");
                String guestSubjectName = isGuestTurn && !result.guestSubject.isEmpty()
                    ? result.guestSubject
                    : resolvedSubjectName;
                String assistantSpeaker = !result.teacherName.isEmpty()
                    ? result.teacherName
                    : (!guestSubjectName.isEmpty()
                        ? TeacherFaculty.forSubject(guestSubjectName).name
                        : "Professor AI");
                String hostSubjectName = isGuestTurn
                    ? (!result.hostSubject.isEmpty() ? result.hostSubject : resolvedSubjectName)
                    : resolvedSubjectName;
                String hostSpeakerName = !result.hostTeacherName.isEmpty()
                    ? result.hostTeacherName
                    : (!hostSubjectName.isEmpty() ? TeacherFaculty.forSubject(hostSubjectName).name : "Professor AI");

                appendHistory("user", messageText, dictated ? "Você (por voz)" : "Você");
                if (isGuestTurn) {
                    String guestLabel = guestSubjectName.isEmpty()
                        ? (assistantSpeaker + " (especialista)")
                        : (assistantSpeaker + " (" + guestSubjectName + " — especialista)");
                    appendHistory("assistant", answer, guestLabel);
                    if (!result.hostReturnMessage.isEmpty()) {
                        appendHistory("assistant", result.hostReturnMessage, hostSpeakerName);
                    }
                } else {
                    appendHistory("assistant", answer, assistantSpeaker);
                }
                int historySubjectIndex = resolvedSubjectIndex;
                if (isGuestTurn && !guestSubjectName.isEmpty()) {
                    SchoolCurriculum.Subject[] gradeSubjects = SchoolCurriculum.subjectsForGrade(requestGradeIndex);
                    for (int i = 0; i < gradeSubjects.length; i++) {
                        if (gradeSubjects[i].name.equalsIgnoreCase(guestSubjectName)) {
                            historySubjectIndex = i;
                            break;
                        }
                    }
                }
                if (historySubjectIndex >= 0 && !resolvedSubjectName.isEmpty()) {
                    lessonHistory = LessonHistoryStore.record(
                        lessonHistory,
                        new LessonHistoryStore.LessonRecord(
                            requestGradeIndex,
                            historySubjectIndex,
                            isGuestTurn ? guestSubjectName : resolvedSubjectName,
                            lessonTopic,
                            mode,
                            messageText,
                            answer,
                            !isGuestTurn && !requestTrailStepId.isEmpty(),
                            System.currentTimeMillis()
                        )
                    );
                    saveLessonHistory();
                }
                if (isGuestTurn) {
                    String guestNotice = "Participação especial: " + assistantSpeaker
                        + (guestSubjectName.isEmpty() ? "" : " (" + guestSubjectName + ")")
                        + " respondeu e devolveu para " + hostSpeakerName + ".";
                    if (liveVoiceMode || autoRead) {
                        setVisualStatus(guestNotice);
                    } else {
                        setStatus(guestNotice);
                    }
                } else if (subjectSwitched) {
                    String switchMsg = !result.switchedFromSubject.isEmpty()
                        ? ("Troca de professor: " + assistantSpeaker + " (" + resolvedSubjectName + ").")
                        : ("Matéria identificada: " + assistantSpeaker + " (" + resolvedSubjectName + ").");
                    if (liveVoiceMode || autoRead) {
                        setVisualStatus(switchMsg);
                    } else {
                        setStatus(switchMsg);
                    }
                }
                if (!isGuestTurn && (!boardTitle.isEmpty() || !boardPoints.isEmpty())) {
                    boardDrawerExpanded = UiAccessibilityHelper
                        .presetForVisionMode(visionModeIndex).autoGenerateVisuals;
                }
                updateClassroomUi();
                if (classroomScrollView != null && conversationContainer != null) {
                    int addedAssistantCount = (isGuestTurn && !result.hostReturnMessage.isEmpty()) ? 2 : 1;
                    int targetIdx = Math.max(0, history.size() - addedAssistantCount);
                    if (targetIdx < conversationContainer.getChildCount()) {
                        scrollClassroomToView(conversationContainer.getChildAt(targetIdx));
                    }
                }
                UiAccessibilityHelper.VisionPreset preset = UiAccessibilityHelper.presetForVisionMode(visionModeIndex);
                if (!isGuestTurn && preset.autoGenerateVisuals && resolvedSubjectIndex >= 0
                    && ("aula".equals(mode) || !suggestedImageJson.isEmpty())) {
                    requestLessonImage(true);
                }
                String videoSubjectName = isGuestTurn ? guestSubjectName : resolvedSubjectName;
                boolean shouldAutoOpenVideo = result.autoShowVideo
                    && !result.suggestedVideoTitle.isEmpty()
                    && !videoSubjectName.isEmpty()
                    && screen == Screen.TAB_CLASSROOM;
                if (shouldAutoOpenVideo) {
                    preloadAutoLessonVideo(videoSubjectName);
                }
                if (isGuestTurn && !result.hostReturnMessage.isEmpty()
                    && (liveVoiceMode || autoRead) && screen == Screen.TAB_CLASSROOM) {
                    speakGuestThenHostReturn(answer, guestSubjectName,
                        result.hostReturnMessage, hostSubjectName, shouldAutoOpenVideo);
                } else if (liveVoiceMode && screen == Screen.TAB_CLASSROOM) {
                    speakLiveAnswer(answer, shouldAutoOpenVideo);
                } else if (shouldAutoOpenVideo && autoRead) {
                    speakAutoVideoIntro(answer);
                } else {
                    if (shouldAutoOpenVideo) {
                        autoVideoSpeechFinished = true;
                    }
                    if (autoRead) {
                        speak();
                    } else {
                        setStatus(dictated ? "Fala enviada. Resposta do professor exibida na conversa."
                            : "Resposta do professor exibida na conversa.");
                    }
                }
            });
        });
    }

    private void requestLessonImage(boolean automatic) {
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        if (currentSubject == null) return;
        if (!automatic && loading) return;

        final String currentGrade = SchoolCurriculum.GRADES[grade];
        final String subjectName = currentSubject.name;
        final String topic = !lessonTopic.isEmpty() ? lessonTopic : lastQuestion;
        final String title = !boardTitle.isEmpty() ? boardTitle
            : (topic.isEmpty() ? "Esquema de " + subjectName : topic);
        final String contextText = answer;
        final String suggestionJson = suggestedImageJson;
        final String targetServer = serverUrl;
        final String visionModeKey = UiAccessibilityHelper.visionModeKeyAt(visionModeIndex);
        final int imgReqId = ++activeImageRequestId;

        if (!automatic) {
            setStatus("Gerando esquema visual da aula...");
        }

        mediaExecutor.execute(() -> {
            TutorClient.ImageResult imgResult = TutorClient.generateImage(
                targetServer,
                currentGrade,
                subjectName,
                topic,
                title,
                visionModeKey,
                contextText,
                suggestionJson
            );
            byte[] pngBytes = (imgResult.ok && !imgResult.imageUrl.isEmpty())
                ? TutorClient.downloadBytes(imgResult.imageUrl)
                : null;
            Bitmap decoded = (pngBytes != null && pngBytes.length > 0)
                ? BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.length)
                : null;

            runOnUiThread(() -> {
                if (destroyed || imgReqId != activeImageRequestId) return;
                if (imgResult.ok && decoded != null) {
                    currentImageUrl = imgResult.imageUrl;
                    currentImageTitle = imgResult.title;
                    currentImageDescription = imgResult.audioDescription;
                    currentImageBitmap = decoded;
                    if (!automatic) {
                        boardDrawerExpanded = true;
                    }
                    updateClassroomUi();
                    if (!automatic) {
                        String msg = "Imagem educativa pronta com audiodescrição.";
                        setStatus(msg);
                        if (autoRead) speakText(msg);
                    }
                } else if (!automatic) {
                    String err = imgResult.error != null && !imgResult.error.isEmpty()
                        ? imgResult.error
                        : "Não foi possível gerar o esquema visual agora.";
                    setStatus(err);
                    if (autoRead) speakText(err);
                }
            });
        });
    }

    private void requestLessonVideo() {
        if (loading) return;
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        if (currentSubject == null) return;
        if (voice != null) voice.stop();

        TeacherFaculty.TeacherProfile teacher = TeacherFaculty.forSubject(currentSubject.name);
        final String currentGrade = SchoolCurriculum.GRADES[grade];
        final String subjectName = currentSubject.name;
        final String topic = !lessonTopic.isEmpty() ? lessonTopic : lastQuestion;
        final String title = !suggestedVideoTitle.isEmpty()
            ? suggestedVideoTitle
            : (topic.isEmpty() ? "Vídeo de " + subjectName : topic);
        final String contextText = answer;
        final String scenesJson = suggestedVideoScenesJson;
        final String visionModeKey = UiAccessibilityHelper.visionModeKeyAt(visionModeIndex);
        final String targetServer = serverUrl;
        final int requestId = ++activeRequestId;

        loading = true;
        setStatus("Gerando vídeo educativo com " + teacher.name + "...");
        updateClassroomUi();

        networkExecutor.execute(() -> {
            TutorClient.VideoResult result = TutorClient.generateVideo(
                targetServer,
                currentGrade,
                subjectName,
                topic,
                title,
                visionModeKey,
                contextText,
                scenesJson
            );
            runOnUiThread(() -> {
                if (destroyed || requestId != activeRequestId) return;
                loading = false;
                if (!result.ok || result.videoUrl.isEmpty()) {
                    String err = result.error != null && !result.error.isEmpty()
                        ? result.error
                        : "Não foi possível gerar o vídeo da aula.";
                    setStatus(err);
                    updateClassroomUi();
                    if (autoRead) speakText(err);
                    return;
                }
                currentVideoUrl = result.videoUrl;
                currentVideoTitle = result.title.isEmpty() ? title : result.title;
                currentVideoTeacher = result.teacherName.isEmpty() ? teacher.name : result.teacherName;
                currentVideoTranscript = result.transcript;
                currentVideoDurationSeconds = result.durationSeconds;
                pendingStatus = "Vídeo pronto com " + currentVideoTeacher + ".";
                returnScreen = Screen.TAB_CLASSROOM;
                screen = Screen.VIDEO_PLAYER;
                focusHeadingOnRender = true;
                render();
            });
        });
    }

    private void renderVideoPlayerScreen() {
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        String subjectLabel = currentSubject != null ? currentSubject.name : "Aula";
        String gradeLabel = (grade >= 0 && grade < SchoolCurriculum.GRADES.length)
            ? SchoolCurriculum.GRADES[grade]
            : "";

        LinearLayout headerCard = card(page);
        badge(headerCard, gradeLabel.isEmpty() ? subjectLabel : (gradeLabel + " • " + subjectLabel));
        mainHeading = headingIn(headerCard, currentVideoTitle.isEmpty() ? "Vídeo educativo" : currentVideoTitle);
        String durationText = currentVideoDurationSeconds > 0
            ? String.format(Locale.getDefault(), " • %.0f segundos", currentVideoDurationSeconds)
            : "";
        secondaryTextIn(headerCard,
            (currentVideoTeacher.isEmpty() ? "Professor AI" : currentVideoTeacher) + durationText,
            14);

        LinearLayout playerCard = card(page);
        headingIn(playerCard, "Reprodutor da aula");
        videoView = new VideoView(this);
        videoView.setContentDescription("Vídeo educativo: " + currentVideoTitle);
        int videoHeight = Math.round(getResources().getDisplayMetrics().widthPixels * 9.0f / 16.0f);
        videoHeight = Math.max(dp(180), Math.min(dp(260), videoHeight));
        LinearLayout.LayoutParams videoParams = new LinearLayout.LayoutParams(-1, videoHeight);
        videoParams.setMargins(0, dp(4), 0, dp(10));
        playerCard.addView(videoView, videoParams);

        status = textIn(playerCard, pendingStatus.isEmpty() ? "Carregando vídeo..." : pendingStatus, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        videoPrepared = false;
        videoPausedByUser = false;
        videoView.setOnPreparedListener(mp -> {
            videoPrepared = true;
            setStatus("Reproduzindo vídeo com " + currentVideoTeacher + ".");
            if (videoPlayPauseButton != null) {
                videoPlayPauseButton.setText("Pausar vídeo");
            }
            if (!videoPausedByUser) {
                videoView.start();
            }
        });
        videoView.setOnCompletionListener(mp -> {
            setStatus("Vídeo concluído. Use os botões Reiniciar vídeo, Ouvir roteiro e audiodescrição ou Voltar para a aula.");
            if (videoPlayPauseButton != null) {
                videoPlayPauseButton.setText("Reproduzir novamente");
            }
            if (videoAutoOpened) {
                setStatus("Vídeo concluído! Voltando para a sala de aula.");
                mainHandler.postDelayed(() -> {
                    if (!destroyed && screen == Screen.VIDEO_PLAYER && videoAutoOpened) {
                        returnFromVideoPlayerToClassroom();
                    }
                }, 1500L);
            }
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            setStatus("Não foi possível reproduzir o vídeo no aparelho. Use o botão Ouvir roteiro e audiodescrição.");
            return true;
        });
        if (!currentVideoUrl.isEmpty()) {
            videoView.setVideoURI(Uri.parse(currentVideoUrl));
        }

        videoPlayPauseButton = buttonIn(playerCard, "Pausar vídeo", true, () -> {
            if (videoView == null) return;
            if (videoView.isPlaying()) {
                videoPausedByUser = true;
                videoView.pause();
                videoPlayPauseButton.setText("Reproduzir vídeo");
                setStatus("Vídeo pausado.");
            } else {
                videoPausedByUser = false;
                videoView.start();
                videoPlayPauseButton.setText("Pausar vídeo");
                setStatus("Reproduzindo vídeo.");
            }
        });
        buttonIn(playerCard, "Reiniciar vídeo", false, () -> {
            if (videoView == null) return;
            videoPausedByUser = false;
            videoView.seekTo(0);
            videoView.start();
            if (videoPlayPauseButton != null) {
                videoPlayPauseButton.setText("Pausar vídeo");
            }
            setStatus("Vídeo reiniciado.");
        });
        buttonIn(playerCard, "Ouvir roteiro e audiodescrição", false, () -> {
            if (videoView != null && videoView.isPlaying()) {
                videoPausedByUser = true;
                videoView.pause();
                if (videoPlayPauseButton != null) {
                    videoPlayPauseButton.setText("Reproduzir vídeo");
                }
            }
            speakText(currentVideoTranscript);
        });
        buttonIn(playerCard, "Parar leitura", false, this::stopAllVoicePlayback);

        LinearLayout transcriptCard = card(page);
        headingIn(transcriptCard, "Roteiro e audiodescrição");
        TextView transcriptView = textIn(transcriptCard,
            currentVideoTranscript.isEmpty() ? "Sem roteiro adicional." : currentVideoTranscript,
            16);
        transcriptView.setLineSpacing(0f, 1.42f);
        transcriptView.setTextIsSelectable(true);

        LinearLayout backCard = card(page);
        buttonIn(backCard, "Voltar para a aula", true, this::returnFromVideoPlayerToClassroom);
    }

    private void preloadAutoLessonVideo(String subjectName) {
        if (grade < 0 || grade >= SchoolCurriculum.GRADES.length || subjectName == null || subjectName.isEmpty()) {
            return;
        }
        TeacherFaculty.TeacherProfile teacher = TeacherFaculty.forSubject(subjectName);
        final String currentGrade = SchoolCurriculum.GRADES[grade];
        final String topic = !lessonTopic.isEmpty() ? lessonTopic : lastQuestion;
        final String title = !suggestedVideoTitle.isEmpty()
            ? suggestedVideoTitle
            : (topic.isEmpty() ? "Vídeo de " + subjectName : topic);
        final String contextText = answer;
        final String scenesJson = suggestedVideoScenesJson;
        final String visionModeKey = UiAccessibilityHelper.visionModeKeyAt(visionModeIndex);
        final String targetServer = serverUrl;
        final int autoVidReqId = ++activeAutoVideoRequestId;

        mediaExecutor.execute(() -> {
            TutorClient.VideoResult result = TutorClient.generateVideo(
                targetServer,
                currentGrade,
                subjectName,
                topic,
                title,
                visionModeKey,
                contextText,
                scenesJson
            );
            runOnUiThread(() -> {
                if (destroyed || autoVidReqId != activeAutoVideoRequestId) return;
                if (!result.ok || result.videoUrl.isEmpty()) {
                    activeAutoVideoRequestId++;
                    if (liveVoiceMode && screen == Screen.TAB_CLASSROOM && !loading
                        && !voiceSession.isActive() && activeAutoVideoUtteranceId.isEmpty()) {
                        resumeLiveClassroomListening();
                    }
                    return;
                }
                pendingAutoVideoUrl = result.videoUrl;
                pendingAutoVideoTitle = result.title.isEmpty() ? title : result.title;
                pendingAutoVideoTeacher = result.teacherName.isEmpty() ? teacher.name : result.teacherName;
                pendingAutoVideoTranscript = result.transcript;
                pendingAutoVideoDurationSeconds = result.durationSeconds;
                autoVideoReady = true;
                maybeOpenPreloadedVideo();
            });
        });
    }

    private boolean maybeOpenPreloadedVideo() {
        if (destroyed || screen != Screen.TAB_CLASSROOM || loading
            || !autoVideoReady || !autoVideoSpeechFinished || pendingAutoVideoUrl.isEmpty()) {
            return false;
        }
        resumeLiveAfterVideo = liveVoiceMode;
        stopListeningTurnOnly();
        currentVideoUrl = pendingAutoVideoUrl;
        currentVideoTitle = pendingAutoVideoTitle;
        currentVideoTeacher = pendingAutoVideoTeacher;
        currentVideoTranscript = pendingAutoVideoTranscript;
        currentVideoDurationSeconds = pendingAutoVideoDurationSeconds;
        pendingAutoVideoUrl = "";
        autoVideoReady = false;
        videoAutoOpened = true;
        pendingStatus = "Exibindo vídeo da aula com " + currentVideoTeacher + ".";
        returnScreen = Screen.TAB_CLASSROOM;
        screen = Screen.VIDEO_PLAYER;
        focusHeadingOnRender = true;
        render();
        return true;
    }

    private void returnFromVideoPlayerToClassroom() {
        stopAndReleaseVideo();
        if (voice != null) voice.stop();
        boolean shouldResumeLive = resumeLiveAfterVideo;
        resumeLiveAfterVideo = false;
        videoAutoOpened = false;
        screen = Screen.TAB_CLASSROOM;
        if (shouldResumeLive) {
            liveVoiceMode = true;
            pendingStatus = "De volta à sala! Pode comentar o vídeo ou tirar dúvidas ao vivo.";
            focusHeadingOnRender = false;
        } else {
            pendingStatus = "";
            focusHeadingOnRender = true;
        }
        render();
        if (shouldResumeLive) {
            mainHandler.postDelayed(() -> resumeLiveClassroomListening(), 350L);
        }
    }

    private void openApostilasScreen(Screen fromScreen) {
        if (loading) return;
        saveDrafts();
        stopLiveVoiceMode("");
        returnScreen = fromScreen;
        pendingStatus = "";
        if (grade < 0) {
            choosingGrade = true;
            switchToTab(Screen.TAB_SUBJECTS);
            setStatus("Escolha primeiro seu período escolar e sua matéria para enviar apostilas.");
            return;
        }
        if (subject < 0) {
            choosingGrade = false;
            switchToTab(Screen.TAB_SUBJECTS);
            setStatus("Escolha primeiro a matéria para enviar a apostila correspondente.");
            return;
        }
        currentKnowledgeState = null;
        focusHeadingOnRender = true;
        screen = Screen.APOSTILAS;
        render();
        loadApostilasAndKnowledgeState();
    }

    private void returnFromApostilasScreen() {
        if (apostilasBusy) return;
        saveDrafts();
        pendingStatus = "";
        screen = (returnScreen == Screen.TAB_SETTINGS || returnScreen == Screen.TAB_SUBJECTS
            || returnScreen == Screen.TAB_TRAIL || returnScreen == Screen.TAB_CLASSROOM)
            ? returnScreen
            : Screen.TAB_CLASSROOM;
        focusHeadingOnRender = true;
        render();
    }

    private void openConversationsScreen(Screen fromScreen) {
        if (loading) return;
        saveDrafts();
        boolean wasLive = liveVoiceMode || livePaused;
        stopLiveVoiceMode("");
        livePaused = wasLive;
        returnScreen = fromScreen;
        pendingStatus = "";
        pendingDeleteConversationId = "";
        focusHeadingOnRender = true;
        screen = Screen.CONVERSATIONS;
        render();
    }

    private void returnFromConversationsScreen() {
        saveDrafts();
        pendingStatus = "";
        pendingDeleteConversationId = "";
        screen = (returnScreen == Screen.TAB_SETTINGS || returnScreen == Screen.TAB_SUBJECTS
            || returnScreen == Screen.TAB_TRAIL || returnScreen == Screen.TAB_CLASSROOM)
            ? returnScreen
            : Screen.TAB_CLASSROOM;
        focusHeadingOnRender = true;
        render();
    }

    private void renderConversationsScreen() {
        Button backBtn = buttonIn(page, "Voltar", false, this::returnFromConversationsScreen);
        backBtn.setContentDescription("Voltar para a tela anterior");

        LinearLayout headerCard = card(page);
        badge(headerCard, "Histórico");
        mainHeading = headingIn(headerCard, "Minhas conversas");
        if (grade < 0) {
            textIn(headerCard, "Escolha primeiro seu período escolar para ver suas conversas.", 16);
            buttonIn(headerCard, "Escolher período e matéria", true, () -> switchToTab(Screen.TAB_SUBJECTS));
            return;
        }
        secondaryTextIn(headerCard,
            "Cada conversa com um professor fica salva aqui. Toque em Continuar para voltar de onde parou, "
                + "inclusive para falar ao vivo de novo.", 14);

        List<ConversationStore.Conversation> mine = ConversationStore.forGrade(conversations, grade);
        LinearLayout listCard = card(page);
        headingIn(listCard, mine.isEmpty() ? "Nenhuma conversa ainda" : "Conversas deste período");
        if (mine.isEmpty()) {
            secondaryTextIn(listCard, "Quando você conversar com um professor, a conversa aparece aqui.", 14);
            return;
        }
        for (final ConversationStore.Conversation conv : mine) {
            LinearLayout itemBox = new LinearLayout(this);
            itemBox.setOrientation(LinearLayout.VERTICAL);
            itemBox.setBackground(roundedBox(palette.secondaryButtonBg, palette.controlBorder, 12, 1));
            itemBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(-1, -2);
            itemParams.setMargins(0, dp(6), 0, dp(6));
            listCard.addView(itemBox, itemParams);

            textIn(itemBox, conv.title.isEmpty() ? "Conversa" : conv.title, 16);
            secondaryTextIn(itemBox, ConversationStore.describe(conv) + ", "
                + android.text.format.DateUtils.getRelativeTimeSpanString(conv.updatedAtMs,
                    System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS), 13);

            Button openBtn = buttonIn(itemBox, "Continuar", true, () -> openSavedConversation(conv));
            openBtn.setContentDescription("Continuar conversa: " + conv.title);

            boolean confirming = conv.id.equals(pendingDeleteConversationId);
            if (confirming) {
                secondaryTextIn(itemBox, "Apagar esta conversa para sempre?", 14);
                Button yes = buttonIn(itemBox, "Sim, apagar", false, () -> deleteConversation(conv.id));
                yes.setContentDescription("Confirmar: apagar conversa " + conv.title);
                buttonIn(itemBox, "Cancelar", false, () -> {
                    pendingDeleteConversationId = "";
                    render();
                });
            } else {
                Button del = buttonIn(itemBox, "Apagar", false, () -> {
                    pendingDeleteConversationId = conv.id;
                    render();
                });
                del.setContentDescription("Apagar conversa: " + conv.title);
            }
        }
    }

    private void openSavedConversation(ConversationStore.Conversation conv) {
        if (loading || conv == null) return;
        if (voice != null) voice.stop();
        stopLiveVoiceMode("");
        clearConversationState();
        grade = conv.gradeIndex >= 0 ? conv.gradeIndex : grade;
        subject = conv.subjectIndex;
        lessonTopic = conv.lessonTopic;
        activeTrailStepId = "";
        activeConversationId = conv.id;
        restoreHistory(serializeTurns(conv.turns));
        answer = "";
        lastQuestion = "";
        for (int i = history.size() - 1; i >= 0; i--) {
            TutorClient.Turn t = history.get(i);
            if (answer.isEmpty() && !"user".equals(t.role)) answer = t.text;
            if (lastQuestion.isEmpty() && "user".equals(t.role)) lastQuestion = t.text;
        }
        preferences().edit()
            .putInt("grade", grade)
            .putInt("subject", subject)
            .putString("lessonTopic", lessonTopic)
            .putString("activeTrailStepId", "")
            .putString("activeConversationId", activeConversationId)
            .apply();
        pendingStatus = "Conversa reaberta. Continue de onde parou.";
        focusHeadingOnRender = true;
        screen = Screen.TAB_CLASSROOM;
        render();
    }

    private static String serializeTurns(List<TutorClient.Turn> turns) {
        JSONArray array = new JSONArray();
        for (TutorClient.Turn turn : turns) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("role", turn.role);
                obj.put("text", turn.text);
                if (!turn.speaker.isEmpty()) obj.put("speaker", turn.speaker);
                array.put(obj);
            } catch (JSONException ignored) {}
        }
        return array.toString();
    }

    private void deleteConversation(String id) {
        pendingDeleteConversationId = "";
        conversations = ConversationStore.remove(conversations, id);
        if (id.equals(activeConversationId)) {
            clearConversationState();
        }
        persistConversations();
        pendingStatus = "Conversa apagada.";
        render();
    }

    private void renderApostilasScreen() {
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        String gradeName = (grade >= 0 && grade < SchoolCurriculum.GRADES.length)
            ? SchoolCurriculum.GRADES[grade]
            : "";
        String subjectName = currentSubject != null ? currentSubject.name : "";

        Button backBtn = buttonIn(page, "Voltar", false, this::returnFromApostilasScreen);
        backBtn.setContentDescription("Voltar para a tela anterior");

        LinearLayout headerCard = card(page);
        badge(headerCard, "Material da escola");
        mainHeading = headingIn(headerCard, "Minha apostila da escola");
        if (currentSubject == null || gradeName.isEmpty()) {
            textIn(headerCard,
                "Selecione sua série e sua matéria antes de enviar a apostila ou foto do caderno da sua escola.",
                16);
            buttonIn(headerCard, "Escolher série e matéria", true, () -> switchToTab(Screen.TAB_SUBJECTS));
            return;
        }
        textIn(headerCard, "Série: " + gradeName + "\nMatéria: " + subjectName, 15);
        secondaryTextIn(headerCard,
            "As apostilas enviadas aqui ficam separadas exclusivamente para você nesta matéria e série, sem misturar com outros alunos ou outros anos escolares.",
            13);

        // Card 1: Enviar apostila ou foto
        LinearLayout uploadCard = card(page);
        headingIn(uploadCard, "Enviar apostila ou foto");
        secondaryTextIn(uploadCard,
            "Envie um PDF, DOCX, TXT, imagem da galeria ou tire uma foto da página do caderno ou apostila impresso.",
            14);

        TextView titleLabel = textIn(uploadCard, "Nome da apostila ou capítulo (opcional)", 15);
        apostilaTitleInput = inputFieldIn(uploadCard, "Ex.: Caderno do Aluno - Capítulo 3", pendingApostilaTitle, false);
        titleLabel.setLabelFor(apostilaTitleInput.getId());

        TextView pagesLabel = textIn(uploadCard, "Páginas do PDF (opcional)", 15);
        apostilaPagesInput = inputFieldIn(uploadCard, "Ex.: 1-15", pendingApostilaPages, false);
        pagesLabel.setLabelFor(apostilaPagesInput.getId());

        Button pickBtn = buttonIn(uploadCard, "Anexar PDF, arquivo ou foto", true, this::launchApostilaFilePicker);
        pickBtn.setEnabled(!apostilasBusy);
        Button cameraBtn = buttonIn(uploadCard, "Tirar foto da página da apostila", false, this::launchApostilaCamera);
        cameraBtn.setEnabled(!apostilasBusy);

        status = textIn(uploadCard, pendingStatus, 14);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        // Card 2: Apostilas ativas nesta matéria
        LinearLayout listCard = card(page);
        headingIn(listCard, "Apostilas ativas nesta matéria");
        if (currentKnowledgeState == null) {
            secondaryTextIn(listCard, "Consultando apostilas salvas no servidor...", 14);
        } else if (!currentKnowledgeState.ok) {
            secondaryTextIn(listCard, currentKnowledgeState.error, 14);
            buttonIn(listCard, "Tentar carregar novamente", false, this::loadApostilasAndKnowledgeState);
        } else {
            List<TutorClient.ApostilaEntry> studentList = currentKnowledgeState.studentApostilas;
            if (studentList.isEmpty()) {
                secondaryTextIn(listCard,
                    "Você ainda não enviou nenhuma apostila da sua escola para " + subjectName + ".",
                    14);
            } else {
                for (final TutorClient.ApostilaEntry entry : studentList) {
                    LinearLayout itemBox = new LinearLayout(this);
                    itemBox.setOrientation(LinearLayout.VERTICAL);
                    itemBox.setBackground(roundedBox(palette.secondaryButtonBg, palette.controlBorder, 12, 1));
                    itemBox.setPadding(dp(12), dp(10), dp(12), dp(10));
                    LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(-1, -2);
                    itemParams.setMargins(0, dp(4), 0, dp(8));
                    listCard.addView(itemBox, itemParams);

                    StringBuilder detail = new StringBuilder();
                    detail.append(entry.title.isEmpty() ? entry.fileName : entry.title);
                    if (entry.academicYear > 0) {
                        detail.append("\nAno letivo ").append(entry.academicYear);
                    }
                    if (entry.pagesExtracted > 0) {
                        detail.append(" — ").append(entry.pagesExtracted).append(" página(s)");
                    }
                    if (entry.ocrUsed) {
                        detail.append("\nLeitura por foto em português (OCR)");
                    }
                    String formattedDate = formatIsoDateBr(entry.updatedAt);
                    if (!formattedDate.isEmpty()) {
                        detail.append("\nEnviada em ").append(formattedDate);
                    }
                    textIn(itemBox, detail.toString(), 14);
                    Button removeBtn = buttonIn(itemBox, "Remover apostila", false,
                        () -> deleteStudentApostila(entry));
                    removeBtn.setEnabled(!apostilasBusy);
                    removeBtn.setContentDescription("Remover apostila "
                        + (entry.title.isEmpty() ? entry.fileName : entry.title));
                }
            }

            List<TutorClient.ApostilaEntry> officialList = currentKnowledgeState.officialApostilas;
            if (!officialList.isEmpty()) {
                secondaryTextIn(listCard,
                    "Materiais oficiais da rede disponíveis no servidor (" + officialList.size() + "):",
                    13);
                for (TutorClient.ApostilaEntry off : officialList) {
                    String offLabel = (off.title.isEmpty() ? off.fileName : off.title)
                        + (off.source.isEmpty() ? "" : " — " + off.source);
                    secondaryTextIn(listCard, offLabel, 13);
                }
            }
        }
    }

    private String formatIsoDateBr(String iso) {
        if (iso == null || iso.trim().length() < 10) return "";
        String datePart = iso.trim().substring(0, 10);
        String[] parts = datePart.split("-");
        if (parts.length != 3) return "";
        return parts[2] + "/" + parts[1] + "/" + parts[0];
    }

    private void loadApostilasAndKnowledgeState() {
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        if (grade < 0 || grade >= SchoolCurriculum.GRADES.length || currentSubject == null) return;
        final String targetServer = serverUrl;
        final String targetStudent = studentId;
        final String gradeName = SchoolCurriculum.GRADES[grade];
        final String subjectName = currentSubject.name;
        final int reqId = ++activeApostilaRequestId;

        networkExecutor.execute(() -> {
            TutorClient.KnowledgeStateResult stateResult = TutorClient.fetchApostilasAndKnowledge(
                targetServer, targetStudent, gradeName, subjectName);
            runOnUiThread(() -> {
                if (destroyed || reqId != activeApostilaRequestId) return;
                currentKnowledgeState = stateResult;
                if (screen == Screen.APOSTILAS) {
                    render();
                }
            });
        });
    }

    private void launchApostilaFilePicker() {
        if (apostilasBusy || loading) return;
        saveDrafts();
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain",
            "text/markdown",
            "image/jpeg",
            "image/png",
            "image/webp",
            "image/bmp"
        });
        try {
            startActivityForResult(intent, PICK_APOSTILA_FILE);
        } catch (ActivityNotFoundException | SecurityException err) {
            setStatus("Não foi possível abrir o seletor de arquivos neste aparelho.");
        }
    }

    private void launchApostilaCamera() {
        if (apostilasBusy || loading) return;
        saveDrafts();
        File captureDir = new File(getCacheDir(), ApostilaPhotoProvider.DIR_NAME);
        if (!captureDir.exists() && !captureDir.mkdirs()) {
            setStatus("Não foi possível preparar pasta temporária para a foto.");
            return;
        }
        File[] existing = captureDir.listFiles();
        if (existing != null) {
            for (File oldFile : existing) {
                // Best-effort cleanup of stale camera captures.
                oldFile.delete();
            }
        }
        String fileName = "apostila-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) + ".jpg";
        pendingCameraCaptureFileName = fileName;
        Uri photoUri = ApostilaPhotoProvider.contentUriForFileName(fileName);

        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        intent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(intent, CAPTURE_APOSTILA_PHOTO);
        } catch (ActivityNotFoundException | SecurityException err) {
            pendingCameraCaptureFileName = "";
            setStatus("Nenhum aplicativo de câmera disponível neste aparelho. Use Anexar PDF, arquivo ou foto.");
        }
    }

    private void handlePickedApostilaUri(final Uri uri) {
        if (uri == null || apostilasBusy) return;
        final String displayName = resolveDisplayName(uri);
        final String mimeType = getContentResolver().getType(uri);
        apostilasBusy = true;
        pendingStatus = "Lendo e enviando " + displayName + "...";
        if (screen == Screen.APOSTILAS) render();

        mediaExecutor.execute(() -> {
            byte[] rawBytes = readUriBytesLimited(uri, 9_800_000);
            if (rawBytes == null || rawBytes.length == 0) {
                runOnUiThread(() -> {
                    apostilasBusy = false;
                    setStatus("Não foi possível ler o arquivo selecionado (ou ele ultrapassa 9,5 MB).");
                    if (screen == Screen.APOSTILAS) render();
                });
                return;
            }
            String finalName = displayName;
            String finalMime = mimeType != null ? mimeType : "";
            byte[] finalBytes = rawBytes;
            if (finalMime.startsWith("image/") || isImageFileName(finalName)) {
                byte[] scaled = scaleImageBytesIfNeeded(rawBytes);
                if (scaled != null && scaled.length > 0) {
                    finalBytes = scaled;
                    if (!finalName.toLowerCase(Locale.ROOT).endsWith(".jpg")
                        && !finalName.toLowerCase(Locale.ROOT).endsWith(".jpeg")) {
                        finalName = finalName + ".jpg";
                    }
                    finalMime = "image/jpeg";
                }
            }
            uploadApostilaBytes(finalName, finalMime, finalBytes);
        });
    }

    private void handleCapturedApostilaPhoto(final Intent data) {
        if (apostilasBusy) return;
        final String capturedName = pendingCameraCaptureFileName;
        pendingCameraCaptureFileName = "";
        apostilasBusy = true;
        pendingStatus = "Preparando foto da apostila para leitura OCR...";
        if (screen == Screen.APOSTILAS) render();

        mediaExecutor.execute(() -> {
            byte[] jpegBytes = null;
            File file = (!capturedName.isEmpty())
                ? new File(new File(getCacheDir(), ApostilaPhotoProvider.DIR_NAME), capturedName)
                : null;
            try {
                if (file != null && file.exists() && file.length() > 0) {
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
                    int sample = 1;
                    while ((bounds.outWidth / sample) > 2200 || (bounds.outHeight / sample) > 2200) {
                        sample *= 2;
                    }
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
                    if (bmp != null) {
                        jpegBytes = compressBitmapMaxDim(bmp, 2048);
                        bmp.recycle();
                    }
                } else if (data != null && data.getExtras() != null) {
                    Object extra = data.getExtras().get("data");
                    if (extra instanceof Bitmap) {
                        jpegBytes = compressBitmapMaxDim((Bitmap) extra, 2048);
                    }
                }
            } finally {
                if (file != null && file.exists()) {
                    file.delete();
                }
            }

            if (jpegBytes == null || jpegBytes.length == 0) {
                runOnUiThread(() -> {
                    apostilasBusy = false;
                    setStatus("Não foi possível ler a foto capturada. Tente novamente com boa iluminação.");
                    if (screen == Screen.APOSTILAS) render();
                });
                return;
            }
            String fileName = "foto-apostila.jpg";
            uploadApostilaBytes(fileName, "image/jpeg", jpegBytes);
        });
    }

    private void uploadApostilaBytes(final String fileName, final String mimeType, final byte[] bytes) {
        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        if (grade < 0 || grade >= SchoolCurriculum.GRADES.length || currentSubject == null) {
            runOnUiThread(() -> {
                apostilasBusy = false;
                setStatus("Selecione série e matéria antes de enviar a apostila.");
                if (screen == Screen.APOSTILAS) render();
            });
            return;
        }
        final String targetServer = serverUrl;
        final String targetStudent = studentId;
        final String gradeName = SchoolCurriculum.GRADES[grade];
        final String subjectName = currentSubject.name;
        final String title = pendingApostilaTitle.trim();
        final String pages = pendingApostilaPages.trim();

        TutorClient.UploadApostilaResult upRes = TutorClient.uploadApostila(
            targetServer,
            targetStudent,
            gradeName,
            subjectName,
            title,
            "Apostila da escola do estudante",
            pages,
            fileName,
            mimeType,
            bytes
        );

        runOnUiThread(() -> {
            if (destroyed) return;
            apostilasBusy = false;
            if (!upRes.ok) {
                pendingStatus = upRes.error;
                if (screen == Screen.APOSTILAS) render();
                if (autoRead) speakText(upRes.error);
                return;
            }
            pendingApostilaTitle = "";
            pendingApostilaPages = "";
            String okMsg = !upRes.message.isEmpty()
                ? upRes.message
                : "Apostila salva exclusivamente para suas aulas de " + subjectName + ".";
            pendingStatus = okMsg;
            if (screen == Screen.APOSTILAS) render();
            if (autoRead) speakText(okMsg);
            loadApostilasAndKnowledgeState();
        });
    }

    private void deleteStudentApostila(final TutorClient.ApostilaEntry entry) {
        if (entry == null || apostilasBusy) return;
        apostilasBusy = true;
        pendingStatus = "Removendo apostila...";
        if (screen == Screen.APOSTILAS) render();

        final String targetServer = serverUrl;
        final String targetStudent = studentId;
        networkExecutor.execute(() -> {
            TutorClient.Result delRes = TutorClient.deleteApostila(targetServer, targetStudent, entry.id);
            runOnUiThread(() -> {
                if (destroyed) return;
                apostilasBusy = false;
                String msg = delRes.ok ? delRes.text : delRes.error;
                pendingStatus = msg;
                if (screen == Screen.APOSTILAS) render();
                if (autoRead && !msg.isEmpty()) speakText(msg);
                loadApostilasAndKnowledgeState();
            });
        });
    }

    private static boolean isImageFileName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg")
            || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".bmp");
    }

    private byte[] scaleImageBytesIfNeeded(byte[] rawBytes) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length, bounds);
            int sample = 1;
            while ((bounds.outWidth / sample) > 2200 || (bounds.outHeight / sample) > 2200) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length, opts);
            if (bmp == null) return rawBytes;
            byte[] compressed = compressBitmapMaxDim(bmp, 2048);
            bmp.recycle();
            return compressed != null ? compressed : rawBytes;
        } catch (RuntimeException ignored) {
            return rawBytes;
        }
    }

    private static byte[] compressBitmapMaxDim(Bitmap src, int maxDim) {
        if (src == null) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        Bitmap working = src;
        boolean createdScaled = false;
        if (w > maxDim || h > maxDim) {
            float ratio = Math.min((float) maxDim / (float) w, (float) maxDim / (float) h);
            int nw = Math.max(1, Math.round(w * ratio));
            int nh = Math.max(1, Math.round(h * ratio));
            working = Bitmap.createScaledBitmap(src, nw, nh, true);
            createdScaled = (working != src);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        working.compress(Bitmap.CompressFormat.JPEG, 88, out);
        if (createdScaled) {
            working.recycle();
        }
        return out.toByteArray();
    }

    private byte[] readUriBytesLimited(Uri uri, int maxBytes) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    return null;
                }
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        } catch (IOException | SecurityException ignored) {
            return null;
        }
    }

    private String resolveDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
            new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Fall through to path segment fallback.
        }
        String last = uri.getLastPathSegment();
        return (last == null || last.trim().isEmpty()) ? "apostila.pdf" : last.trim();
    }

    private void requestAiTrail() {
        if (loading) return;
        if (draftTrailSubjects.isEmpty()) {
            setStatus("Selecione pelo menos uma matéria para montar a trilha.");
            return;
        }
        if (voice != null) voice.stop();

        final int targetGrade = grade;
        final List<Integer> subjectsCopy = new ArrayList<>(draftTrailSubjects);
        final int targetMinutes = draftTrailMinutes;
        final int targetGoal = draftTrailGoalIndex;
        final String targetServer = serverUrl;
        final List<String> completedTopics = (trailState != null && trailState.gradeIndex == targetGrade)
            ? trailState.completedTopics()
            : new ArrayList<String>();
        final List<String> difficultyTopics = (trailState != null && trailState.gradeIndex == targetGrade)
            ? trailState.difficultyTopics()
            : new ArrayList<String>();
        final JSONObject profileSnapshot = learnerProfile != null ? learnerProfile.toServerJson() : null;
        final int trailRequestId = ++activeRequestId;

        loading = true;
        String waitingMsg = "Pedindo para a IA montar sua trilha de estudos...";
        pendingStatus = waitingMsg;
        render();
        if (autoRead) speakText(waitingMsg);

        networkExecutor.execute(() -> {
            TutorClient.TrailResult result = TutorClient.generateTrail(
                targetServer,
                studentId,
                targetGrade,
                subjectsCopy,
                targetMinutes,
                targetGoal,
                completedTopics,
                difficultyTopics,
                profileSnapshot
            );
            runOnUiThread(() -> {
                if (destroyed || trailRequestId != activeRequestId) return;
                loading = false;
                if (!result.ok || result.trail == null) {
                    String err = result.error != null && !result.error.isEmpty()
                        ? result.error
                        : "Não foi possível montar a trilha com a IA.";
                    pendingStatus = err;
                    render();
                    if (autoRead) speakText(err);
                    return;
                }
                trailState = result.trail;
                activeTrailStepId = "";
                editingTrail = false;
                saveTrail();
                StudyTrailEngine.TrailStep first = trailState.nextStep();
                String msg = first != null
                    ? "Trilha montada pela IA! Próximo passo: " + first.subjectName + " — " + first.lessonTopic + "."
                    : "Trilha montada pela IA!";
                pendingStatus = msg;
                focusHeadingOnRender = true;
                render();
                if (autoRead) speakText(msg);
            });
        });
    }

    private void startNewConversation() {
        if (loading) return;
        stopLiveVoiceMode("");
        lastHalfSpokenPromptedText = "";
        pendingLowConfidenceText = "";
        lessonTopic = "";
        activeTrailStepId = "";
        preferences().edit()
            .putString("lessonTopic", "")
            .putString("activeTrailStepId", "")
            .apply();
        clearConversationState();
        saveLessonSession();
        pendingStatus = "Nova aula iniciada.";
        render();
    }

    private void clearConversationState() {
        activeConversationId = "";
        preferences().edit().putString("activeConversationId", "").apply();
        activeRequestId++;
        activeImageRequestId++;
        activeAutoVideoRequestId++;
        loading = false;
        boardDrawerExpanded = false;
        actionsDrawerExpanded = false;
        autoVideoReady = false;
        autoVideoSpeechFinished = false;
        videoAutoOpened = false;
        pendingAutoVideoUrl = "";
        pendingAutoVideoTitle = "";
        pendingAutoVideoTeacher = "";
        pendingAutoVideoTranscript = "";
        pendingAutoVideoDurationSeconds = 0.0;
        activeAutoVideoUtteranceId = "";
        history.clear();
        answer = "";
        lastQuestion = "";
        activeClassroomPhaseLabel = "";
        activeNextActionLabel = "";
        boardTitle = "";
        boardPoints.clear();
        boardHighlight = "";
        exerciseTitle = "";
        exercisePrompt = "";
        exerciseHint = "";
        exerciseOptions.clear();
        exerciseHintVisible = false;
        suggestedImageJson = "";
        suggestedImageDescription = "";
        currentImageUrl = "";
        currentImageTitle = "";
        currentImageDescription = "";
        currentImageBitmap = null;
        activeLessonSession = null;
        teacherSuggestsAdvance = false;
        suggestedVideoTitle = "";
        suggestedVideoScenesJson = "";
    }

    private void appendHistory(String role, String text) {
        appendHistory(role, text, "");
    }

    private void appendHistory(String role, String text, String speaker) {
        history.add(new TutorClient.Turn(role, text, speaker));
        while (history.size() > MAX_HISTORY_TURNS) {
            history.remove(0);
        }
        saveActiveConversation();
    }

    private void saveActiveConversation() {
        if (suppressConversationSave || history.isEmpty() || grade < 0) return;
        SchoolCurriculum.Subject subj = SchoolCurriculum.subjectAt(grade, subject);
        String subjName = subj != null ? subj.name : "";
        String teacher = !subjName.isEmpty() ? TeacherFaculty.forSubject(subjName).name : "";
        if (activeConversationId.isEmpty()) {
            activeConversationId = ConversationStore.newId(System.currentTimeMillis());
        }
        List<TutorClient.Turn> copy = new ArrayList<>(history);
        ConversationStore.Conversation conv = new ConversationStore.Conversation(
            activeConversationId, grade, subject, subjName, teacher,
            ConversationStore.titleFrom(copy, lessonTopic, subjName), lessonTopic,
            System.currentTimeMillis(), copy);
        conversations = ConversationStore.upsert(conversations, conv);
        persistConversations();
    }

    private void persistConversations() {
        preferences().edit()
            .putString("conversationsJson", ConversationStore.toJson(conversations))
            .putString("activeConversationId", activeConversationId)
            .apply();
    }

    private String serializeHistory() {
        JSONArray array = new JSONArray();
        for (TutorClient.Turn turn : history) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("role", turn.role);
                obj.put("text", turn.text);
                if (!turn.speaker.isEmpty()) {
                    obj.put("speaker", turn.speaker);
                }
                array.put(obj);
            } catch (JSONException ignored) {}
        }
        return array.toString();
    }

    private void restoreHistory(String rawJson) {
        history.clear();
        if (rawJson == null || rawJson.trim().isEmpty()) return;
        suppressConversationSave = true;
        try {
            JSONArray array = new JSONArray(rawJson);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                String role = obj.optString("role", "user");
                String text = obj.optString("text", "");
                String speaker = obj.optString("speaker", "");
                if (!text.trim().isEmpty()) {
                    appendHistory(role, text, speaker);
                }
            }
        } catch (JSONException ignored) {
        } finally {
            suppressConversationSave = false;
        }
    }

    private void speak() {
        if (answer.isEmpty() || isStudentListeningNow()) return;
        setStatus("");
        SchoolCurriculum.Subject curSubj = SchoolCurriculum.subjectAt(grade, subject);
        String subjName = curSubj != null ? curSubj.name : "";
        playTeacherSpeech(answer, subjName, null, () -> {
            if (isStudentListeningNow()) return;
            if (!voiceReady) {
                setStatus("Leitura em voz alta indisponível. A resposta do professor está exibida na conversa.");
                return;
            }
            speakText(answer);
        });
    }

    private void speakText(String textToSpeak) {
        if (isStudentListeningNow()) return;
        if (textToSpeak == null || textToSpeak.trim().isEmpty()) return;
        if (!voiceReady || voice == null) {
            pendingSpeech = textToSpeak;
            return;
        }
        pendingSpeech = "";
        applyVoiceSettings();
        if (voice.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, "tutor-speech") == TextToSpeech.ERROR) {
            setStatus("Não foi possível ler em voz alta.");
        } else if (screen == Screen.TAB_CLASSROOM) {
            teacherSpeakingNow = true;
            updateVoiceListeningUi();
        }
    }

    private void speakTextWithTeacherVoice(String textToSpeak) {
        if (isStudentListeningNow() || textToSpeak == null || textToSpeak.trim().isEmpty()) return;
        SchoolCurriculum.Subject curSubj = SchoolCurriculum.subjectAt(grade, subject);
        String subjName = curSubj != null ? curSubj.name : "";
        playTeacherSpeech(textToSpeak, subjName, null, () -> {
            if (!isStudentListeningNow()) {
                speakText(textToSpeak);
            }
        });
    }

    private void speakBoardSummary() {
        if (boardTitle.isEmpty() && boardPoints.isEmpty()) return;
        String summary = UiAccessibilityHelper.formatBoardForSpeechAndCopy(
            boardTitle, boardPoints, boardHighlight);
        speakTextWithTeacherVoice(summary);
    }

    private void copyBoardSummary() {
        if (boardTitle.isEmpty() && boardPoints.isEmpty()) return;
        String summary = UiAccessibilityHelper.formatBoardForSpeechAndCopy(
            boardTitle, boardPoints, boardHighlight);
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Resumo da lousa", summary));
            setStatus("Resumo da lousa copiado para a área de transferência.");
        } else {
            setStatus("Não foi possível copiar o resumo da lousa neste aparelho.");
        }
    }

    private void updateWelcomeStatusLayout() {
        if (status == null || screen != Screen.WELCOME) return;
        status.setVisibility(View.VISIBLE);
        boolean empty = pendingStatus == null || pendingStatus.trim().isEmpty();
        status.setImportantForAccessibility(empty
            ? View.IMPORTANT_FOR_ACCESSIBILITY_NO
            : View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        status.setPadding(0, empty ? 0 : dp(4), 0, empty ? 0 : dp(4));
        ViewGroup.LayoutParams lp = status.getLayoutParams();
        if (lp != null) {
            int desiredHeight = empty ? 1 : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (lp.height != desiredHeight) {
                lp.height = desiredHeight;
                status.setLayoutParams(lp);
            }
        }
    }

    private void setStatus(String message) {
        pendingStatus = message == null ? "" : message;
        if (status != null) {
            status.setText(pendingStatus);
            if (screen == Screen.WELCOME) {
                updateWelcomeStatusLayout();
            }
            if (!pendingStatus.isEmpty()
                && !loading
                && !voiceSession.isActive()
                && !(liveVoiceMode && !activeLiveUtteranceId.isEmpty())
                && status.getAccessibilityLiveRegion() == View.ACCESSIBILITY_LIVE_REGION_NONE) {
                status.announceForAccessibility(pendingStatus);
            }
        }
    }

    private void setVisualStatus(String message) {
        pendingStatus = message == null ? "" : message;
        if (status != null) {
            status.setText(pendingStatus);
            if (screen == Screen.WELCOME) {
                updateWelcomeStatusLayout();
            }
        }
    }

    private void scrollClassroomToView(final View target) {
        if (classroomScrollView == null || target == null) return;
        classroomScrollView.post(() -> {
            if (classroomScrollView == null || target.getVisibility() != View.VISIBLE) return;
            int top = 0;
            View current = target;
            while (current != null && current != classroomScrollView) {
                top += current.getTop();
                android.view.ViewParent parent = current.getParent();
                if (!(parent instanceof View)) break;
                current = (View) parent;
            }
            classroomScrollView.smoothScrollTo(0, Math.max(0, top - dp(8)));
        });
    }

    private void saveDrafts() {
        if (question != null) draft = question.getText().toString();
        if (serverInput != null) serverDraft = serverInput.getText().toString();
        if (searchInput != null) searchQuery = searchInput.getText().toString();
        if (freeDoubtInput != null) freeDoubtDraft = freeDoubtInput.getText().toString();
        if (apostilaTitleInput != null) pendingApostilaTitle = apostilaTitleInput.getText().toString();
        if (apostilaPagesInput != null) pendingApostilaPages = apostilaPagesInput.getText().toString();
    }

    private void renderConversationTurns() {
        if (conversationContainer == null) return;
        conversationContainer.removeAllViews();

        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        TeacherFaculty.TeacherProfile activeTeacher = currentSubject != null
            ? TeacherFaculty.forSubject(currentSubject.name)
            : TeacherFaculty.FALLBACK;

        if (history.isEmpty()) {
            String guideText = loading
                ? ""
                : (subject < 0
                    ? "Toque em Iniciar conversa ao vivo ou escreva o assunto de hoje na escola. Você também pode abrir as abas Matérias ou Trilha."
                    : "Toque em Iniciar conversa ao vivo, escreva no campo de texto ou abra a aba Trilha para iniciar uma aula.");
            if (!guideText.isEmpty()) {
                TextView placeholder = textIn(conversationContainer, guideText, 16);
                placeholder.setLineSpacing(0f, 1.42f);
            }
            return;
        }

        for (TutorClient.Turn turn : history) {
            boolean isTeacher = "assistant".equals(turn.role);
            String speakerLabel = !turn.speaker.isEmpty()
                ? turn.speaker
                : (isTeacher ? activeTeacher.name : "Você");

            LinearLayout turnBox = new LinearLayout(this);
            turnBox.setOrientation(LinearLayout.VERTICAL);
            turnBox.setBackground(roundedBox(
                isTeacher ? palette.teacherBubbleBg : palette.studentBubbleBg,
                isTeacher ? palette.primaryButtonBg : palette.controlBorder,
                12,
                (isTeacher && highContrastDark) ? 2 : 1
            ));
            turnBox.setPadding(dp(12), dp(10), dp(12), dp(8));
            LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(-1, -2);
            boxParams.setMargins(isTeacher ? 0 : dp(16), 0, isTeacher ? dp(8) : 0, dp(10));
            conversationContainer.addView(turnBox, boxParams);

            TextView speakerView = new TextView(this);
            speakerView.setText(speakerLabel);
            speakerView.setTextSize(scaledSp(14));
            speakerView.setTypeface(null, android.graphics.Typeface.BOLD);
            speakerView.setTextColor(isTeacher ? palette.primaryButtonBg : palette.textPrimary);
            if (Build.VERSION.SDK_INT >= 28) {
                speakerView.setAccessibilityHeading(true);
            }
            LinearLayout.LayoutParams spkParams = new LinearLayout.LayoutParams(-1, -2);
            spkParams.setMargins(0, 0, 0, dp(6));
            turnBox.addView(speakerView, spkParams);

            List<String> paragraphs = UiAccessibilityHelper.splitReadableParagraphs(turn.text);
            if (paragraphs.isEmpty()) {
                paragraphs.add(turn.text.trim());
            }
            for (int p = 0; p < paragraphs.size(); p++) {
                TextView pView = new TextView(this);
                pView.setText(paragraphs.get(p));
                pView.setTextSize(scaledSp(16));
                pView.setTextColor(palette.textPrimary);
                pView.setLineSpacing(0f, 1.45f);
                pView.setTextIsSelectable(true);
                LinearLayout.LayoutParams pParams = new LinearLayout.LayoutParams(-1, -2);
                pParams.setMargins(0, 0, 0, p < paragraphs.size() - 1 ? dp(8) : dp(2));
                turnBox.addView(pView, pParams);
            }
        }
    }

    private void updateClassroomUi() {
        if (screen != Screen.TAB_CLASSROOM) return;
        updateVoiceListeningUi();
        if (sendButton != null) {
            sendButton.setEnabled(!loading);
            sendButton.setText(loading ? "Consultando..." : "Enviar");
        }

        SchoolCurriculum.Subject currentSubject = SchoolCurriculum.subjectAt(grade, subject);
        TeacherFaculty.TeacherProfile activeTeacher = currentSubject != null
            ? TeacherFaculty.forSubject(currentSubject.name)
            : TeacherFaculty.FALLBACK;
        StudyTrailEngine.TrailStep activeStep = activeTrailStep();

        if (classroomTopContextView != null && grade >= 0 && grade < SchoolCurriculum.GRADES.length) {
            String topText = currentSubject != null
                ? (SchoolCurriculum.GRADES[grade] + " • " + activeTeacher.name)
                : (SchoolCurriculum.GRADES[grade] + " • Recepção da escola");
            classroomTopContextView.setText(topText);
            classroomTopContextView.setContentDescription(topText.replace(" • ", ", "));
        }
        if (mainHeading != null) {
            mainHeading.setText(currentSubject != null
                ? currentSubject.name
                : "O que você está aprendendo hoje?");
        }
        if (classroomTopicSummaryView != null) {
            if (currentSubject == null) {
                classroomTopicSummaryView.setText("Fale ou escreva o assunto de hoje para chamar o professor certo.");
            } else if (activeStep != null && trailState != null) {
                classroomTopicSummaryView.setText("Trilha (" + trailState.progressPercent() + "%): "
                    + StudyTrailEngine.stageLabel(activeStep.stage) + " — " + activeStep.lessonTopic);
            } else if (!lessonTopic.isEmpty()) {
                classroomTopicSummaryView.setText("Aula atual: " + lessonTopic);
            } else {
                classroomTopicSummaryView.setText("Dúvida livre com " + activeTeacher.name);
            }
        }
        if (classroomStatePillView != null) {
            classroomStatePillView.setText(UiAccessibilityHelper.classroomStateLabel(
                loading, liveVoiceMode, voiceSession.isActive(), !exercisePrompt.isEmpty()));
        }
        if (question != null) {
            question.setHint(currentSubject == null
                ? "Conte o assunto de hoje"
                : "Escreva sua dúvida");
        }
        if (conversationHeadingView != null) {
            conversationHeadingView.setVisibility(history.isEmpty() ? View.VISIBLE : View.GONE);
        }

        renderConversationTurns();

        int answerButtonsVisibility = (!loading && !answer.isEmpty()) ? View.VISIBLE : View.GONE;
        int trailButtonsVisibility = (answerButtonsVisibility == View.VISIBLE && activeStep != null)
            ? View.VISIBLE : View.GONE;
        if (quickResumeTrailButton != null) {
            StudyTrailEngine.TrailStep nextStep = trailState != null ? trailState.nextStep() : null;
            boolean showResume = activeStep == null && nextStep != null;
            quickResumeTrailButton.setVisibility(showResume ? View.VISIBLE : View.GONE);
            if (showResume) {
                quickResumeTrailButton.setText("Retomar trilha (" + nextStep.subjectName + ")");
            }
        }
        if (quickOpenTrailButton != null) {
            boolean showOpenTrail = activeStep == null && (trailState == null || trailState.nextStep() == null);
            quickOpenTrailButton.setVisibility(showOpenTrail ? View.VISIBLE : View.GONE);
        }
        if (lessonStepperCard != null) {
            if (activeLessonSession != null) {
                lessonStepperCard.setVisibility(View.VISIBLE);
                if (lessonStepHeadingView != null) {
                    lessonStepHeadingView.setText(activeLessonSession.currentStageTitle());
                }
                if (lessonStepPillsView != null) {
                    StringBuilder pills = new StringBuilder();
                    for (int i = 0; i < LessonSessionEngine.STAGE_SHORT_LABELS.length; i++) {
                        if (i > 0) pills.append("  •  ");
                        pills.append(LessonSessionEngine.STAGE_SHORT_LABELS[i]);
                    }
                    lessonStepPillsView.setText(pills.toString());
                    int pctSpeak = activeLessonSession.progressPercent();
                    lessonStepPillsView.setContentDescription(
                        "Momento atual: " + activeLessonSession.currentStageTitle()
                            + ". Progresso da aula: " + pctSpeak + " por cento.");
                }
                int pct = activeLessonSession.progressPercent();
                if (lessonProgressFillView != null && lessonProgressRestView != null) {
                    lessonProgressFillView.setLayoutParams(new LinearLayout.LayoutParams(0, -1, pct));
                    lessonProgressRestView.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 100 - pct));
                }
                if (lessonRequirementView != null) {
                    String reqMsg = activeLessonSession.stageGuidanceMessage();
                    lessonRequirementView.setText(reqMsg);
                    lessonRequirementView.setVisibility(reqMsg.isEmpty() ? View.GONE : View.VISIBLE);
                }
            } else {
                lessonStepperCard.setVisibility(View.GONE);
            }
        }

        if (boardCard != null) {
            boolean showBoard = !loading && (!boardTitle.isEmpty() || !boardPoints.isEmpty());
            boardCard.setVisibility(showBoard ? View.VISIBLE : View.GONE);
            if (showBoard) {
                if (boardLabelView != null) {
                    boardLabelView.setText(UiAccessibilityHelper.boardHeaderLabel(visionModeIndex));
                }
                if (boardTitleView != null) {
                    boardTitleView.setText(boardTitle.isEmpty() ? "Resumo na lousa" : boardTitle);
                }
                if (boardPointsContainer != null) {
                    boardPointsContainer.removeAllViews();
                    final int totalPoints = boardPoints.size();
                    boardPointsContainer.setVisibility(totalPoints > 0 ? View.VISIBLE : View.GONE);
                    boardPointsContainer.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                        @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                            super.onInitializeAccessibilityNodeInfo(host, info);
                            info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(
                                Math.max(1, totalPoints), 1, false));
                        }
                    });
                    for (int i = 0; i < totalPoints; i++) {
                        final int itemIndex = i;
                        String rawPoint = boardPoints.get(i) == null ? "" : boardPoints.get(i).trim();
                        String cleanPoint = rawPoint.replaceFirst("^[•\\-*]+\\s*", "");
                        TextView pointView = new TextView(this);
                        pointView.setText((i + 1) + ". " + cleanPoint);
                        pointView.setContentDescription(UiAccessibilityHelper.boardPointContentDescription(
                            i, totalPoints, cleanPoint));
                        pointView.setTextSize(scaledSp(15));
                        pointView.setTextColor(palette.boardText);
                        pointView.setLineSpacing(0f, 1.38f);
                        pointView.setPadding(0, dp(5), 0, dp(5));
                        pointView.setFocusable(true);
                        pointView.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                                super.onInitializeAccessibilityNodeInfo(host, info);
                                info.setCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo.obtain(
                                    itemIndex, 1, 0, 1, false));
                            }
                        });
                        boardPointsContainer.addView(pointView, new LinearLayout.LayoutParams(-1, -2));
                    }
                }
                if (boardHighlightView != null) {
                    if (boardHighlight.isEmpty()) {
                        boardHighlightView.setText("");
                        boardHighlightView.setContentDescription("");
                        boardHighlightView.setVisibility(View.GONE);
                    } else {
                        boardHighlightView.setText("Destaque: " + boardHighlight);
                        boardHighlightView.setContentDescription("Destaque principal: " + boardHighlight);
                        boardHighlightView.setVisibility(View.VISIBLE);
                    }
                }
            }
        }

        boolean hasBoardContent = !loading && (!boardTitle.isEmpty() || !boardPoints.isEmpty());
        boolean hasImgContent = !loading && (currentImageBitmap != null
            || !currentImageDescription.isEmpty()
            || !suggestedImageDescription.isEmpty());
        boolean hasBoardOrSchema = hasBoardContent || hasImgContent;
        if (toggleBoardDrawerButton != null) {
            toggleBoardDrawerButton.setVisibility(hasBoardOrSchema ? View.VISIBLE : View.GONE);
            toggleBoardDrawerButton.setText(UiAccessibilityHelper.boardDrawerButtonLabel(
                visionModeIndex, boardDrawerExpanded, boardPoints.size(), hasImgContent));
            applyExpandableAccessibility(toggleBoardDrawerButton, boardDrawerExpanded);
        }
        if (boardDrawerContent != null) {
            boardDrawerContent.setVisibility(hasBoardOrSchema && boardDrawerExpanded
                ? View.VISIBLE : View.GONE);
        }
        if (toggleActionsDrawerButton != null) {
            toggleActionsDrawerButton.setText(actionsDrawerExpanded
                ? "Ocultar ações da aula"
                : "Mais ações da aula");
            applyExpandableAccessibility(toggleActionsDrawerButton, actionsDrawerExpanded);
        }
        if (actionsCard != null) {
            actionsCard.setVisibility(actionsDrawerExpanded ? View.VISIBLE : View.GONE);
        }

        if (exerciseCardLayout != null) {
            boolean showExercise = !loading && !exercisePrompt.isEmpty();
            exerciseCardLayout.setVisibility(showExercise ? View.VISIBLE : View.GONE);
            if (showExercise) {
                if (exerciseTitleView != null) {
                    exerciseTitleView.setText(exerciseTitle.isEmpty() ? "Desafio da aula" : exerciseTitle);
                }
                if (exercisePromptView != null) {
                    exercisePromptView.setText(exercisePrompt);
                }
                if (exerciseOptionsContainer != null) {
                    exerciseOptionsContainer.removeAllViews();
                    if (!exerciseOptions.isEmpty()) {
                        exerciseOptionsContainer.setVisibility(View.VISIBLE);
                        for (final String opt : exerciseOptions) {
                            buttonIn(exerciseOptionsContainer, opt, false, () -> {
                                if (loading) return;
                                StudyTrailEngine.TrailStep currentStep = activeTrailStep();
                                String stage = currentStep != null
                                    ? currentStep.stage
                                    : StudyTrailEngine.STAGE_EXERCICIO;
                                if (activeLessonSession != null) {
                                    activeLessonSession.recordStudentInteraction();
                                    saveLessonSession();
                                }
                                learnerProfile.recordStudentTurn(opt, false, lessonTopic);
                                saveLearnerProfile();
                                sendRequest("Minha resposta para o exercício é: " + opt,
                                    currentMode(), stage, "", false);
                            });
                        }
                    } else {
                        exerciseOptionsContainer.setVisibility(View.GONE);
                    }
                }
                boolean hasHint = !exerciseHint.isEmpty();
                if (exerciseHintButton != null) {
                    exerciseHintButton.setVisibility(hasHint ? View.VISIBLE : View.GONE);
                    exerciseHintButton.setText(exerciseHintVisible
                        ? "Ocultar dica do exercício"
                        : "Ver dica do exercício");
                    applyExpandableAccessibility(exerciseHintButton, exerciseHintVisible);
                }
                if (exerciseHintView != null) {
                    exerciseHintView.setVisibility(hasHint && exerciseHintVisible ? View.VISIBLE : View.GONE);
                    if (hasHint && exerciseHintVisible) {
                        exerciseHintView.setText("Dica: " + exerciseHint);
                    }
                }
            }
        }

        if (classroomPhaseBadge != null) {
            classroomPhaseBadge.setText(activeClassroomPhaseLabel.isEmpty()
                ? "Sala de aula"
                : activeClassroomPhaseLabel);
        }
        if (classroomGuidanceView != null) {
            boolean showGuidance = !activeNextActionLabel.isEmpty() && history.isEmpty();
            classroomGuidanceView.setText(activeNextActionLabel);
            classroomGuidanceView.setVisibility(showGuidance ? View.VISIBLE : View.GONE);
        }
        if (read != null) read.setVisibility(answerButtonsVisibility);
        if (stop != null) stop.setVisibility(answerButtonsVisibility);
        if (illustrationCard != null) {
            boolean hasImg = !loading && currentImageBitmap != null;
            String caption = !currentImageDescription.isEmpty()
                ? currentImageDescription
                : suggestedImageDescription;
            boolean showIllus = !loading && (hasImg || !caption.isEmpty());
            illustrationCard.setVisibility(showIllus ? View.VISIBLE : View.GONE);
            if (showIllus) {
                if (illustrationImageView != null) {
                    illustrationImageView.setVisibility(hasImg ? View.VISIBLE : View.GONE);
                    if (hasImg) {
                        illustrationImageView.setImageBitmap(currentImageBitmap);
                        if (!caption.isEmpty()) {
                            illustrationImageView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                            illustrationImageView.setContentDescription(null);
                        } else {
                            illustrationImageView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                            illustrationImageView.setContentDescription(currentImageTitle.isEmpty()
                                ? "Esquema visual da aula" : currentImageTitle);
                        }
                    } else {
                        illustrationImageView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        illustrationImageView.setContentDescription(null);
                    }
                }
                if (illustrationCaptionView != null) {
                    String captionText = (!currentImageTitle.isEmpty() ? currentImageTitle + "\n" : "") + caption;
                    String cleanCaption = captionText.trim();
                    illustrationCaptionView.setText(cleanCaption);
                    illustrationCaptionView.setVisibility(cleanCaption.isEmpty() ? View.GONE : View.VISIBLE);
                }
            }
        }
        if (generateImageButton != null) generateImageButton.setVisibility(answerButtonsVisibility);
        if (videoLessonButton != null) {
            videoLessonButton.setVisibility(answerButtonsVisibility);
            videoLessonButton.setText(!suggestedVideoTitle.isEmpty()
                ? "Assistir vídeo sugerido: " + suggestedVideoTitle
                : "Gerar e assistir vídeo da aula");
        }
        boolean showTrailNavCard = !loading
            && (activeLessonSession != null || (activeStep != null && !answer.isEmpty()));
        if (lessonNavigationCard != null) {
            lessonNavigationCard.setVisibility(showTrailNavCard ? View.VISIBLE : View.GONE);
        }
        if (lessonNavStatusView != null) {
            String navMsg = activeLessonSession != null
                ? activeLessonSession.stageGuidanceMessage()
                : "";
            lessonNavStatusView.setText(navMsg);
            lessonNavStatusView.setVisibility(navMsg.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (previousLessonStageButton != null) {
            previousLessonStageButton.setVisibility(showTrailNavCard ? View.VISIBLE : View.GONE);
            if (showTrailNavCard) {
                previousLessonStageButton.setEnabled(!loading);
                String prevDesc;
                if (activeLessonSession != null && activeLessonSession.canGoBackStage()) {
                    prevDesc = "Voltar para " + activeLessonSession.previousStageTitle();
                } else if (trailState != null && !activeTrailStepId.isEmpty()
                        && trailState.previousStep(activeTrailStepId) != null) {
                    prevDesc = "Voltar para a aula anterior: "
                        + trailState.previousStep(activeTrailStepId).lessonTopic;
                } else {
                    prevDesc = "Voltar para a Trilha de estudos";
                }
                previousLessonStageButton.setContentDescription(prevDesc);
            }
        }
        if (advanceLessonStageButton != null) {
            boolean showNext = answerButtonsVisibility == View.VISIBLE
                && (activeLessonSession != null || activeStep != null);
            advanceLessonStageButton.setVisibility(showNext ? View.VISIBLE : View.GONE);
            if (showNext) {
                boolean canGoNext = activeLessonSession == null
                    || (activeLessonSession.currentStage < LessonSessionEngine.STAGE_FECHAMENTO
                        ? activeLessonSession.canAdvanceToNextStage()
                        : activeLessonSession.canCompleteLesson());
                advanceLessonStageButton.setText("Próximo");
                advanceLessonStageButton.setEnabled(!loading);
                styleButtonTone(advanceLessonStageButton, canGoNext);
                if (activeLessonSession != null) {
                    String nextDesc = activeLessonSession.nextStageContentDescription();
                    advanceLessonStageButton.setContentDescription(canGoNext
                        ? nextDesc
                        : (nextDesc + ". " + activeLessonSession.remainingRequirementMessage()));
                } else {
                    advanceLessonStageButton.setContentDescription(
                        "Próximo: concluir aula e ir para a próxima");
                }
            }
        }
        if (difficultyTrailStepButton != null) difficultyTrailStepButton.setVisibility(trailButtonsVisibility);
        if (continueLessonButton != null) continueLessonButton.setVisibility(answerButtonsVisibility);
        if (askExerciseButton != null) askExerciseButton.setVisibility(answerButtonsVisibility);
        if (anotherExampleButton != null) anotherExampleButton.setVisibility(answerButtonsVisibility);
        if (resetChat != null) {
            resetChat.setVisibility(!loading && (!history.isEmpty() || !answer.isEmpty() || !lessonTopic.isEmpty())
                ? View.VISIBLE : View.GONE);
        }
    }

    private void updateServerSettingsUi() {
        if (screen != Screen.SERVER_SETTINGS && screen != Screen.TAB_SETTINGS) return;
        if (testServerButton != null) {
            testServerButton.setEnabled(!loading);
            testServerButton.setText(loading ? "Testando..." : "Salvar e testar conexão");
        }
        if (backFromServerButton != null) backFromServerButton.setEnabled(!loading);
        if (serverInput != null) serverInput.setEnabled(!loading);
        if (explanationStyleButton != null) explanationStyleButton.setEnabled(!loading);
        if (responseLengthButton != null) responseLengthButton.setEnabled(!loading);
        if (speechRateButton != null) speechRateButton.setEnabled(!loading);
        if (voicePitchButton != null) voicePitchButton.setEnabled(!loading);
        if (textScaleButton != null) textScaleButton.setEnabled(!loading);
        if (accountButton != null) accountButton.setEnabled(!loading);
        if (clearHistoryButton != null) clearHistoryButton.setEnabled(!loading);
    }

    private void performTapHaptic(View view) {
        if (hapticEnabled && view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    private float scaledSp(float baseSp) {
        return baseSp * UiAccessibilityHelper.textScaleAt(textScaleIndex);
    }

    private GradientDrawable roundedBox(int fillColor, int borderColor, int radiusDp, int strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(strokeDp), borderColor);
        return drawable;
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackground(roundedBox(
            palette.cardBackground,
            palette.cardBorder,
            14,
            highContrastDark ? 2 : 1
        ));
        container.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (!highContrastDark) {
            container.setElevation(dp(2));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dp(12));
        parent.addView(container, params);
        return container;
    }

    private TextView badge(LinearLayout container, String label) {
        TextView pill = new TextView(this);
        pill.setText(label);
        pill.setTextSize(scaledSp(12));
        pill.setTypeface(null, android.graphics.Typeface.BOLD);
        pill.setTextColor(palette.badgeText);
        pill.setBackground(roundedBox(palette.badgeBg, palette.badgeBg, 20, 0));
        pill.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.setMargins(0, 0, 0, dp(6));
        container.addView(pill, params);
        return pill;
    }

    private EditText inputFieldIn(LinearLayout container, String hint, String value, boolean multiLine) {
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        field.setTextSize(scaledSp(16));
        field.setTextColor(palette.textPrimary);
        field.setHintTextColor(palette.textSecondary);
        field.setBackground(roundedBox(palette.inputBg, palette.inputBorder, 12, 1));
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (multiLine) {
            field.setMinLines(2);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        } else {
            field.setSingleLine(true);
        }
        field.setHint(hint);
        field.setText(value);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(4), 0, dp(8));
        container.addView(field, params);
        return field;
    }

    private TextView headingIn(LinearLayout container, String value) {
        TextView heading = textIn(container, value, 20);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        return heading;
    }

    private TextView textIn(LinearLayout container, String value, int size) {
        TextView element = new TextView(this);
        element.setText(value);
        element.setTextSize(scaledSp(size));
        element.setTextColor(palette.textPrimary);
        element.setLineSpacing(0f, 1.38f);
        element.setPadding(0, dp(4), 0, dp(4));
        container.addView(element, new LinearLayout.LayoutParams(-1, -2));
        return element;
    }

    private TextView secondaryTextIn(LinearLayout container, String value, int size) {
        TextView element = textIn(container, value, size);
        element.setTextColor(palette.textSecondary);
        return element;
    }

    private Switch switchIn(LinearLayout container, String title, boolean checked,
            java.util.function.Consumer<Boolean> onChanged) {
        Switch sw = new Switch(this);
        sw.setText(title);
        sw.setTextSize(scaledSp(16));
        sw.setTextColor(palette.textPrimary);
        sw.setMinHeight(dp(52));
        sw.setChecked(checked);
        int[][] states = new int[][] {
            new int[] { android.R.attr.state_checked },
            new int[] {}
        };
        sw.setThumbTintList(new ColorStateList(
            states,
            new int[] { palette.switchThumbOn, palette.switchThumbOff }
        ));
        sw.setTrackTintList(new ColorStateList(
            states,
            new int[] { palette.switchTrackOn, palette.switchTrackOff }
        ));
        container.addView(sw, new LinearLayout.LayoutParams(-1, -2));
        sw.setOnCheckedChangeListener((view, isChecked) -> {
            performTapHaptic(view);
            onChanged.accept(isChecked);
        });
        return sw;
    }

    private void applyExpandableAccessibility(Button button, boolean expanded) {
        if (button == null) return;
        final boolean isExpanded = expanded;
        button.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (Build.VERSION.SDK_INT >= 30) {
                    info.setStateDescription(UiAccessibilityHelper.expandableStateDescription(isExpanded));
                }
            }
        });
    }

    private void applySelectableButton(Button button, String baseLabel, boolean selected) {
        if (button == null) return;
        String cleanLabel = baseLabel == null ? "" : baseLabel.trim();
        if (cleanLabel.startsWith("✓ ")) {
            cleanLabel = cleanLabel.substring(2).trim();
        }
        button.setText(UiAccessibilityHelper.selectableOptionLabel(cleanLabel, selected));
        button.setContentDescription(cleanLabel);
        button.setSelected(selected);
        final boolean isSelected = selected;
        button.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (Build.VERSION.SDK_INT >= 30) {
                    info.setSelected(false);
                    info.setStateDescription(UiAccessibilityHelper.selectionStateDescription(isSelected));
                } else {
                    info.setSelected(isSelected);
                }
            }
        });
    }

    private void addSchoolSubjectRow(LinearLayout container, SchoolCurriculum.Subject item,
            String teacherLabel, boolean isCurrent, Runnable onClick) {
        String areaLabel = UiAccessibilityHelper.subjectAreaBadge(item.name);
        int accentColor = UiAccessibilityHelper.subjectAccentColor(item.name, highContrastDark);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(10), dp(10), dp(12), dp(10));
        row.setBackground(roundedBox(
            isCurrent ? palette.activeTabBg : palette.secondaryButtonBg,
            isCurrent ? palette.activeTabBg : palette.controlBorder,
            12,
            isCurrent ? 2 : 1
        ));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.setMargins(0, dp(4), 0, dp(8));
        container.addView(row, rowParams);

        View accentStrip = new View(this);
        accentStrip.setBackgroundColor(isCurrent ? palette.activeTabText : accentColor);
        accentStrip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(dp(5), -1);
        stripParams.setMargins(0, dp(2), dp(10), dp(2));
        row.addView(accentStrip, stripParams);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView areaView = new TextView(this);
        areaView.setText(UiAccessibilityHelper.subjectAreaShortLabel(item.name)
            + (isCurrent ? " • Em aula agora" : ""));
        areaView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        areaView.setTextSize(scaledSp(12));
        areaView.setTypeface(null, android.graphics.Typeface.BOLD);
        areaView.setTextColor(isCurrent ? palette.activeTabText : accentColor);
        textCol.addView(areaView, new LinearLayout.LayoutParams(-1, -2));

        TextView titleView = new TextView(this);
        titleView.setText(UiAccessibilityHelper.selectableOptionLabel(
            item.name + " — " + teacherLabel, isCurrent));
        titleView.setTextSize(scaledSp(16));
        titleView.setTypeface(null, isCurrent ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        titleView.setTextColor(isCurrent ? palette.activeTabText : palette.secondaryButtonText);
        titleView.setLineSpacing(0f, 1.25f);
        textCol.addView(titleView, new LinearLayout.LayoutParams(-1, -2));

        row.setSelected(isCurrent);
        row.setContentDescription(item.name + ", com " + teacherLabel
            + (isCurrent ? ", matéria atual" : ""));
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                info.setClickable(true);
                if (Build.VERSION.SDK_INT >= 30) {
                    info.setSelected(false);
                    info.setStateDescription(UiAccessibilityHelper.selectionStateDescription(isCurrent));
                } else {
                    info.setSelected(isCurrent);
                }
            }
        });
        row.setOnClickListener(view -> {
            performTapHaptic(view);
            onClick.run();
        });
    }

    private void styleButtonTone(Button button, boolean primary) {
        if (button == null) return;
        button.setBackground(roundedBox(
            primary ? palette.primaryButtonBg : palette.secondaryButtonBg,
            primary ? palette.primaryButtonBg : palette.controlBorder,
            12,
            1
        ));
        button.setTextColor(primary ? palette.primaryButtonText : palette.secondaryButtonText);
    }

    private Button buttonIn(LinearLayout container, String title, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(scaledSp(16));
        button.setMinHeight(dp(52));
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
        button.setBackground(roundedBox(
            primary ? palette.primaryButtonBg : palette.secondaryButtonBg,
            primary ? palette.primaryButtonBg : palette.controlBorder,
            12,
            1
        ));
        button.setTextColor(primary ? palette.primaryButtonText : palette.secondaryButtonText);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(4), 0, dp(6));
        container.addView(button, params);
        button.setOnClickListener(view -> {
            performTapHaptic(view);
            action.run();
        });
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
