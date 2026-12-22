'use strict';

const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');
const { spawn, execFileSync } = require('child_process');
const curriculum = require('./curriculum');
const skillLoader = require('./skill-loader');
const teachers = require('./teachers');
const ingestApostila = require('./ingest-apostila');
const knowledgeUpdater = require('./knowledge-updater');
const trailMemory = require('./trail-memory');

const PORT = Number(process.env.PORT) || 8787;
const HOST = process.env.HOST || '0.0.0.0';
const GEMINI_MODEL = (process.env.GEMINI_MODEL || '').trim();
const GEMINI_TIMEOUT_MS = Number(process.env.GEMINI_TIMEOUT_MS) || 90000;
const MAX_BODY_BYTES = 64 * 1024;
const MAX_UPLOAD_BODY_BYTES = 16 * 1024 * 1024;
const MAX_UPLOAD_DECODED_BYTES = 10 * 1024 * 1024;
const MAX_RAW_BODY_BYTES = 12 * 1024 * 1024;
const ALLOWED_APOSTILA_EXTENSIONS = new Set([
    '.pdf', '.docx', '.txt', '.md', '.jpg', '.jpeg', '.png', '.webp', '.bmp'
]);
const MAX_QUESTION_CHARS = 4000;
const MAX_HISTORY_TURNS = 6;

const RUNTIME_DIR = path.join(__dirname, 'runtime');
const VIDEOS_DIR = path.join(RUNTIME_DIR, 'videos');
const IMAGES_DIR = path.join(RUNTIME_DIR, 'images');
const TTS_DIR = path.join(RUNTIME_DIR, 'tts');
const UPLOADS_DIR = path.join(RUNTIME_DIR, 'uploads');
const VIDEO_SCRIPT_PATH = path.join(__dirname, 'generate_lesson_video.py');
const IMAGE_SCRIPT_PATH = path.join(__dirname, 'generate_lesson_image.py');
const agenteVoz = require('./agente-voz');
agenteVoz.obterChave().then(k => { if (k && !process.env.ELEVENLABS_API_KEY) process.env.ELEVENLABS_API_KEY = k; }).catch(() => {});
const SPEECH_SCRIPT_PATH = path.join(__dirname, 'synthesize_speech.py');
const YOUTUBE_CLIPPER_PATH = path.join(__dirname, 'youtube_clipper.py');
const POLICY_PATH = path.join(__dirname, 'tutor-policy.toml');
const FIXED_CLI_PROMPT = 'Atue exclusivamente como professor escolar em português do Brasil estritamente dentro da série e da matéria informadas na entrada padrão. Não dê informações erradas nem misture conteúdos de outro ano escolar. Pesquise na web quando necessário e responda somente em texto puro, sem asteriscos, Markdown ou LaTeX.';

const EXPLANATION_STYLES = {
    'passo-a-passo': 'Explicação passo a passo estruturada, conferindo cada etapa.',
    analogias: 'Explicação bem simples com analogias e exemplos do dia a dia (técnica Feynman).',
    direto: 'Explicação direta e objetiva para revisão rápida.',
    socratico: 'Método socrático: dê pistas e faça perguntas guiadas para o estudante pensar antes de revelar a resposta final.'
};

const RESPONSE_LENGTHS = {
    'ao-vivo': 'CONVERSA AO VIVO POR VOZ: responda como numa conversa falada. No máximo 3 frases curtas (cerca de 300 caracteres), sem listas numeradas, sem títulos e sem repetir a pergunta. Explique só o próximo passo e termine com uma pergunta curta para o estudante continuar. Se o estudante pedir mais detalhes, aí sim aprofunde.',
    curta: 'Curta e objetiva (1 a 2 parágrafos completos, sem cortar o raciocínio nem deixar a explicação pela metade).',
    media: 'Média e equilibrada (explicação completa e clara do conceito, exemplo e confirmação, sem cortar conteúdo).',
    detalhada: 'Detalhada e completa, com passos detalhados, exemplos resolvidos e verificação minuciosa sem cortes.'
};

const TRAIL_STAGES = {
    explicacao: 'Etapa 1 da trilha (Explicação): apresente o objetivo da aula, explique o conceito passo a passo com um exemplo concreto e verifique se o estudante entendeu.',
    pratica: 'Etapa 2 da trilha (Prática guiada): conduza um exercício guiado passo a passo com o estudante, oferecendo pistas sem entregar tudo pronto de imediato.',
    exercicio: 'Etapa 3 da trilha (Exercício independente): proponha uma questão prática compatível com a série para avaliar o domínio e aguarde a resposta do estudante para corrigir.',
    revisao: 'Etapa de Revisão adaptativa da trilha: o estudante teve dificuldade neste tema; retome o conceito de forma ainda mais simples, com outro exemplo do cotidiano e uma pergunta curta de confirmação.'
};

const TRAIL_GOALS = {
    escola: 'Acompanhar a escola (seguir o ritmo do ano letivo)',
    base: 'Reforçar base (consolidar pré-requisitos e pontos com dificuldade neste ano)',
    prova: 'Preparar para prova (revisar pontos-chave e treinar questões do mesmo ano)'
};

const CLASSROOM_PHASE_LABELS = {
    acolhimento: 'Acolhimento e objetivo',
    retomada: 'Retomada do conteúdo',
    explicacao: 'Explicação da aula',
    pratica: 'Prática mediada',
    exercicio: 'Exercício de fixação',
    revisao: 'Revisão guiada',
    fechamento: 'Fechamento da aula'
};

const NEXT_ACTION_LABELS = {
    continuar_explicacao: 'O professor está conduzindo a explicação; peça outro exemplo ou diga se ficou claro.',
    fazer_pergunta: 'O professor fez uma pergunta; responda por voz ao vivo ou no campo de texto.',
    propor_exercicio: 'O professor propôs um exercício de acordo com seu avanço; envie sua resposta para corrigir.',
    corrigir_resposta: 'O professor corrigiu sua resposta de forma formativa e indicou o próximo passo.',
    revisar_dificuldade: 'O professor simplificou a explicação para fortalecer sua base antes de avançar.',
    concluir_etapa: 'O professor avaliou que você já dominou este passo e pode concluir a etapa.',
    exibir_video: 'O professor preparou um vídeo curto e acessível para você visualizar esta aula.'
};

const VALID_TRAIL_STAGES = new Set(['explicacao', 'pratica', 'exercicio', 'revisao']);

const VISION_MODES = {
    cego: 'Estudante cego (leitor de tela TalkBack e voz): descreva verbalmente qualquer esquema, gráfico, figura ou movimento em linguagem linear clara e gere audioDescription rica; nunca suponha que o aluno está vendo uma imagem.',
    baixa_visao: 'Estudante com baixa visão: combine explicações curtas e claras com notas visuais objetivas de alto contraste e descrições de imagens e esquemas BEM CONCISAS (uma ou duas frases, só o essencial).',
    cego_curta: 'Estudante cego (leitor de tela TalkBack e voz) que pediu audiodescrição CURTA: descreva esquemas e figuras em uma ou duas frases, só o essencial; nunca suponha que o aluno está vendo uma imagem.',
    vidente: 'Estudante vidente: combine explicação clara com lousa visual organizada, sugestões de esquemas visuais (imageSuggestion) e vídeos educativos. Ele enxerga: NÃO descreva verbalmente imagens, figuras nem cores, e deixe audioDescription vazio.'
};

/** Descrição de imagem conforme o perfil: cego recebe completa, baixa visão só o essencial, quem enxerga não recebe. */
function descricaoPorModo(texto, modo) {
    const limpo = String(texto || '').replace(/\s+/g, ' ').trim();
    if (modo === 'vidente') return '';
    if ((modo !== 'baixa_visao' && modo !== 'cego_curta') || limpo.length <= 220) return limpo;
    const frases = limpo.match(/[^.!?]+(?:[.!?](?!\s|$)[^.!?]*)*[.!?]*/g) || [limpo];
    let curto = '';
    for (const f of frases.slice(0, 2)) {
        if (curto && (curto + f).length > 220) break;
        curto += f;
    }
    curto = curto.trim();
    return curto.length <= 220 ? curto : curto.slice(0, 217).replace(/\s+\S*$/, '') + '...';
}

const VALID_DIAGRAM_TYPES = new Set(['fluxo', 'comparacao', 'mapa_conceitual', 'esquema']);

const LESSON_STAGE_GUIDES = {
    explicacao: {
        title: 'Tela 1 de 4: Explicação',
        instruction: 'Você está na Tela 1 de 4 (Explicação). Cumprimente como professor da matéria, apresente o objetivo, conecte ao cotidiano e explique com clareza para cegos (descrição verbal) e videntes (notas de lousa).'
    },
    pratica: {
        title: 'Tela 2 de 4: Prática guiada',
        instruction: 'Você está na Tela 2 de 4 (Prática guiada). Conduza um passo prático curto com o estudante e faça uma pergunta simples para ele responder por voz ou texto antes de liberar o exercício.'
    },
    exercicio: {
        title: 'Tela 3 de 4: Exercício',
        instruction: 'Você está na Tela 3 de 4 (Exercício). Se o estudante ainda não respondeu nesta tela, proponha 1 exercício adequado à série e ao ritmo dele; se ele já respondeu, faça avaliação formativa passo a passo.'
    },
    fechamento: {
        title: 'Tela 4 de 4: Fechamento',
        instruction: 'Você está na Tela 4 de 4 (Fechamento). Faça a síntese final da aula, reforce os pontos principais na lousa e celebre o progresso concluído para fechar a lição.'
    }
};

const FIXED_TRAIL_PROMPT = 'Monte uma trilha de estudos personalizada para este estudante estritamente dentro da série informada na entrada padrão. Responda SOMENTE com um único objeto JSON válido no formato solicitado, em texto puro, sem Markdown e sem crases.';

const FIXED_VIDEO_PROMPT = 'Crie o roteiro de um vídeo escolar curto (3 ou 4 cenas), estritamente dentro da série informada na entrada padrão, com descrições visuais acessíveis para estudantes cegos. Responda APENAS com um único objeto JSON válido sem Markdown.';

const FUNDAMENTAL_GRADES = new Set([
    '5º ano do Ensino Fundamental',
    '6º ano do Ensino Fundamental',
    '7º ano do Ensino Fundamental',
    '8º ano do Ensino Fundamental',
    '9º ano do Ensino Fundamental'
]);

const PRE_GRADE_9_GRADES = new Set([
    '5º ano do Ensino Fundamental',
    '6º ano do Ensino Fundamental',
    '7º ano do Ensino Fundamental',
    '8º ano do Ensino Fundamental'
]);

const HIGH_SCHOOL_BLOCKED_PATTERNS = [
    /\bfisica\b/,
    /\bquimica\b/,
    /\bbiologia\b/,
    /\bfilosofia\b/,
    /\bsociologia\b/,
    /\bredacao\s+enem\b/,
    /\benem\b/,
    /\bvestibular(?:es)?\b/,
    /\bensino\s+medio\b/,
    /\b(?:1a|2a|3a)\s+serie\b/,
    /\bestequiometria\b/,
    /\btermodinamica\b/,
    /\beletromagnetismo\b/,
    /\blogaritmo(?:s)?\b/,
    /\bmatriz(?:es)?\b/,
    /\bdeterminante(?:s)?\b/,
    /\btrigonometria\b/,
    /\bciclo\s+trigonometrico\b/,
    /\bgeometria\s+analitica\b/,
    /\bcinematica\b/,
    /\bmru\b/,
    /\bmruv\b/,
    /\bleis\s+de\s+newton\b/,
    /\bfunc(?:ao|oes)\s+organicas?\b/,
    /\bhidrocarbonetos?\b/,
    /\beletroquimica\b/,
    /\bcitologia\b/,
    /\bmitose\b/,
    /\bmeiose\b/
];

const GRADE_9_ONLY_PATTERNS = [
    /\b9o?\s+ano\b/,
    /\bbhaskara\b/,
    /\bformula\s+de\s+bhaskara\b/,
    /\bequacao\s+do\s+2o?\s+grau\b/,
    /\bteorema\s+de\s+pitagoras\b/,
    /\bpitagoras\b/,
    /\bteorema\s+de\s+tales\b/,
    /\bmendel\b/,
    /\bhereditariedade\b/,
    /\blamarck\b/,
    /\bdarwin\b/,
    /\bevolucionism[oa]\b/
];

function ensureRuntimeDir() {
    fs.mkdirSync(RUNTIME_DIR, { recursive: true });
    fs.mkdirSync(VIDEOS_DIR, { recursive: true });
    fs.mkdirSync(IMAGES_DIR, { recursive: true });
    fs.mkdirSync(TTS_DIR, { recursive: true });
    fs.mkdirSync(UPLOADS_DIR, { recursive: true });
}

function resolveAgyEntry() {
    if (process.env.PROFESSOR_AI_CLI === 'gemini') {
        return null;
    }
    const candidates = [];
    if (process.platform === 'win32' && process.env.LOCALAPPDATA) {
        candidates.push(path.join(process.env.LOCALAPPDATA, 'agy', 'bin', 'agy.exe'));
    }
    for (const candidate of candidates) {
        if (candidate && fs.existsSync(candidate)) {
            return { engine: 'agy', command: candidate, baseArgs: [], displayPath: candidate };
        }
    }
    try {
        const locator = process.platform === 'win32' ? 'where.exe' : 'which';
        const located = execFileSync(locator, ['agy'], {
            encoding: 'utf8',
            timeout: 5000,
            windowsHide: true
        }).split(/\r?\n/).map(line => line.trim()).find(Boolean);
        if (located && fs.existsSync(located)) {
            return { engine: 'agy', command: located, baseArgs: [], displayPath: located };
        }
    } catch (_) {
        // Not found on PATH.
    }
    return null;
}

function resolveCodexEntry() {
    if (process.env.PROFESSOR_AI_CODEX === 'off') return null;
    const pkgDirs = [];
    if (process.env.APPDATA) {
        pkgDirs.push(path.join(process.env.APPDATA, 'npm', 'node_modules', '@openai', 'codex'));
    }
    try {
        const npmCmd = process.platform === 'win32' ? 'npm.cmd' : 'npm';
        const globalRoot = execFileSync(npmCmd, ['root', '-g'], {
            encoding: 'utf8', timeout: 5000, windowsHide: true
        }).trim();
        if (globalRoot) pkgDirs.push(path.join(globalRoot, '@openai', 'codex'));
    } catch (_) {
        // npm unavailable; try PATH below.
    }
    for (const pkgDir of pkgDirs) {
        const entryPath = path.join(pkgDir, 'bin', 'codex.js');
        if (fs.existsSync(entryPath)) {
            return { engine: 'codex', command: process.execPath, baseArgs: [entryPath], displayPath: entryPath };
        }
    }
    try {
        const locator = process.platform === 'win32' ? 'where.exe' : 'which';
        const located = execFileSync(locator, ['codex'], {
            encoding: 'utf8', timeout: 5000, windowsHide: true
        }).split(/\r?\n/).map(line => line.trim()).find(Boolean);
        if (located) return { engine: 'codex', command: located, baseArgs: [], displayPath: located };
    } catch (_) {
        // Not found on PATH.
    }
    return null;
}

function resolveGeminiEntry() {
    if (process.env.PROFESSOR_AI_CLI === 'codex') {
        const codexEntry = resolveCodexEntry();
        if (codexEntry) return codexEntry;
    }
    const agyEntry = resolveAgyEntry();
    if (agyEntry) {
        return agyEntry;
    }

    const candidates = [];
    if (process.env.APPDATA) {
        candidates.push(path.join(process.env.APPDATA, 'npm', 'node_modules', '@google', 'gemini-cli'));
    }
    try {
        const npmCmd = process.platform === 'win32' ? 'npm.cmd' : 'npm';
        const globalRoot = execFileSync(npmCmd, ['root', '-g'], {
            encoding: 'utf8',
            timeout: 5000,
            windowsHide: true
        }).trim();
        if (globalRoot) {
            candidates.push(path.join(globalRoot, '@google', 'gemini-cli'));
        }
    } catch (_) {
        // Ignore if npm is unavailable on PATH; fallback checks below still run.
    }

    for (const pkgDir of candidates) {
        const pkgJsonPath = path.join(pkgDir, 'package.json');
        if (!fs.existsSync(pkgJsonPath)) continue;
        try {
            const pkg = JSON.parse(fs.readFileSync(pkgJsonPath, 'utf8'));
            const binField = typeof pkg.bin === 'string'
                ? pkg.bin
                : (pkg.bin && pkg.bin.gemini ? pkg.bin.gemini : null);
            if (binField) {
                const entryPath = path.resolve(pkgDir, binField);
                if (fs.existsSync(entryPath)) {
                    return { engine: 'gemini', command: process.execPath, baseArgs: [entryPath], displayPath: entryPath };
                }
            }
        } catch (_) {
            // Try next candidate.
        }
    }

    try {
        const locator = process.platform === 'win32' ? 'where.exe' : 'which';
        const located = execFileSync(locator, ['gemini'], {
            encoding: 'utf8',
            timeout: 5000,
            windowsHide: true
        }).split(/\r?\n/).map(line => line.trim()).find(Boolean);
        if (located) {
            return { engine: 'gemini', command: located, baseArgs: [], displayPath: located };
        }
    } catch (_) {
        // Not found on PATH.
    }

    return null;
}

function getGeminiConfigDir() {
    const baseHome = process.env.GEMINI_CLI_HOME || os.homedir();
    return path.join(baseHome, '.gemini');
}

function readJsonSafe(filePath) {
    if (!fs.existsSync(filePath)) return null;
    try {
        return JSON.parse(fs.readFileSync(filePath, 'utf8'));
    } catch (_) {
        return null;
    }
}

function getGeminiAuthStatus() {
    if (process.env.PROFESSOR_AI_CLI === 'codex' && fs.existsSync(path.join(os.homedir(), '.codex', 'auth.json'))) {
        return { authenticated: true, authType: 'codex', accountEmail: null };
    }
    const geminiDir = getGeminiConfigDir();
    const settings = readJsonSafe(path.join(geminiDir, 'settings.json'));
    const accounts = readJsonSafe(path.join(geminiDir, 'google_accounts.json'));

    const selectedType = settings
        && settings.security
        && settings.security.auth
        && typeof settings.security.auth.selectedType === 'string'
        ? settings.security.auth.selectedType.trim()
        : '';

    const accountEmail = accounts && typeof accounts.active === 'string' && accounts.active.trim()
        ? accounts.active.trim()
        : null;

    const hasOAuthFile = fs.existsSync(path.join(geminiDir, 'oauth_creds.json'));
    const hasEnvAuth = Boolean(
        (process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim())
        || (process.env.GOOGLE_GENAI_USE_VERTEXAI && process.env.GOOGLE_GENAI_USE_VERTEXAI.trim())
        || (process.env.GOOGLE_GENAI_USE_GCA && process.env.GOOGLE_GENAI_USE_GCA.trim())
    );
    const cliEntry = resolveGeminiEntry();
    const hasAntigravityConfig = Boolean(
        cliEntry
        && cliEntry.engine === 'agy'
        && (
            fs.existsSync(path.join(geminiDir, 'antigravity'))
            || fs.existsSync(path.join(geminiDir, 'antigravity-cli'))
        )
    );

    const authenticated = Boolean(hasAntigravityConfig || accountEmail || selectedType || hasOAuthFile || hasEnvAuth);
    let authType = null;
    if (hasAntigravityConfig) {
        authType = 'antigravity';
    } else if (selectedType) {
        authType = selectedType;
    } else if (accountEmail || hasOAuthFile) {
        authType = 'oauth-personal';
    } else if (hasEnvAuth) {
        authType = 'env';
    }

    return {
        authenticated,
        authType,
        accountEmail
    };
}

function stripAnsi(text) {
    return text.replace(/\u001b\[[0-9;?]*[A-Za-z]/g, '');
}

function extractJsonObject(raw) {
    const cleaned = stripAnsi(raw || '').trim();
    if (!cleaned) return null;

    try {
        return JSON.parse(cleaned);
    } catch (_) {
        const firstBrace = cleaned.indexOf('{');
        const lastBrace = cleaned.lastIndexOf('}');
        if (firstBrace !== -1 && lastBrace > firstBrace) {
            try {
                return JSON.parse(cleaned.slice(firstBrace, lastBrace + 1));
            } catch (_) {
                return null;
            }
        }
        return null;
    }
}

function sanitizePlainText(text) {
    if (typeof text !== 'string') return '';
    let result = text.replace(/\r\n/g, '\n');

    // Remove any trailing or inline machine metadata block before prose cleanup.
    result = result.replace(/\[\[PROFESSOR_META:[\s\S]*?\]\]/gi, '');
    result = result.replace(/\[\[PROFESSOR_META[\s\S]*$/gi, '');

    // Convert Markdown images and links to readable text without URLs or brackets.
    result = result.replace(/!\[([^\]]*)\]\([^)]*\)/g, '$1');
    result = result.replace(/\[([^\]]+)\]\([^)]*\)/g, '$1');

    // Remove fenced code block markers.
    result = result.replace(/```[a-zA-Z0-9_-]*\n?/g, '');
    result = result.replace(/```/g, '');

    // Remove inline reference citations like [1], [1, 2], [fonte].
    result = result.replace(/\[[0-9,\s]+\]/g, '');

    // Convert common LaTeX expressions into natural spoken Portuguese.
    result = result.replace(/\\frac\{([^{}]+)\}\{([^{}]+)\}/g, '$1 sobre $2');
    result = result.replace(/\\sqrt\{([^{}]+)\}/g, 'raiz quadrada de $1');
    result = result.replace(/\\(?:times|cdot)\b/g, ' vezes ');
    result = result.replace(/\\div\b/g, ' dividido por ');
    result = result.replace(/\\pm\b/g, ' mais ou menos ');
    result = result.replace(/\\leq?\b/g, ' menor ou igual a ');
    result = result.replace(/\\geq?\b/g, ' maior ou igual a ');
    result = result.replace(/\\neq\b/g, ' diferente de ');
    result = result.replace(/\\pi\b/g, 'pi');
    result = result.replace(/\^2\b/g, ' ao quadrado');
    result = result.replace(/\^3\b/g, ' ao cubo');
    result = result.replace(/\^\{?(\d+)\}?/g, ' elevado a $1');

    // Strip Markdown table separator rows and horizontal rules.
    result = result.replace(/^\s*\|?[\s:-]+\|[\s|:-]*$/gm, '');
    result = result.replace(/^\s*([-*_])\s*\1\s*\1[\s\-*_]*$/gm, '');
    result = result.replace(/\|/g, ', ');

    // Strip leading headings, blockquotes, and bullet markers.
    result = result.replace(/^\s*#{1,6}\s+/gm, '');
    result = result.replace(/^\s*>\s?/gm, '');
    result = result.replace(/^\s*[*+\-•]\s+/gm, '');

    // Unwrap paired emphasis, strikethrough, and inline code.
    result = result.replace(/\*\*([\s\S]*?)\*\*/g, '$1');
    result = result.replace(/__([\s\S]*?)__/g, '$1');
    result = result.replace(/~~([\s\S]*?)~~/g, '$1');
    result = result.replace(/\*([^*\n]+)\*/g, '$1');
    result = result.replace(/(^|[^\wÀ-ÿ])_([^_\n]+)_(?=[^\wÀ-ÿ]|$)/g, '$1$2');
    result = result.replace(/`([^`]+)`/g, '$1');

    // Hard-strip any surviving Markdown/LaTeX special characters.
    result = result.replace(/[*_#`~|^\\<>\[\]{}$]/g, '');

    // Clean up whitespace while keeping clean paragraphs.
    result = result
        .split('\n')
        .map(line => line.replace(/[ \t]{2,}/g, ' ').trim())
        .join('\n')
        .replace(/\n{3,}/g, '\n\n')
        .trim();

    return result;
}

function isAuthError(text, parsed) {
    const code = parsed && parsed.error && parsed.error.code;
    const msg = parsed && parsed.error && parsed.error.message ? String(parsed.error.message) : '';
    const combined = `${text || ''}\n${msg}`.toLowerCase();
    return code === 41
        || combined.includes('please set an auth method')
        || combined.includes('gemini_api_key')
        || combined.includes('google_genai_use_gca')
        || combined.includes('unauthenticated')
        || combined.includes('not authenticated')
        || combined.includes('login required')
        || combined.includes('oauth');
}

function normalizeForMatch(text) {
    return String(text || '')
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .toLowerCase();
}

const UNCLEAR_NOISE_WORDS = new Set([
    'ah', 'ãh', 'ahn', 'eh', 'éh', 'ih', 'oh', 'uh',
    'hum', 'humm', 'hummm', 'hmm', 'hm', 'hã', 'ham',
    'é', 'éé', 'ééé', 'sss', 'shh', 'shhh', 'psiu',
    'tsk', 'cof', 'uff', 'pff', 'zzz', 'bla', 'blá'
]);

const UNCLEAR_DANGLING_WORDS = new Set([
    'e', 'ou', 'mas', 'porque', 'porquê', 'que', 'então', 'entao',
    'para', 'pra', 'com', 'sobre', 'de', 'do', 'da', 'dos', 'das',
    'no', 'na', 'nos', 'nas', 'em', 'se', 'espera', 'calma'
]);

const UNCLEAR_DANGLING_PHRASES = [
    'deixa eu pensar',
    'deixa pensar',
    'como que',
    'eu acho que',
    'eu queria',
    'eu quero',
    'só um segundo',
    'so um segundo',
    'um momento',
    'pera aí',
    'peraí'
];

function checkUnclearOrIncompleteInput(question) {
    const raw = typeof question === 'string' ? question.trim() : '';
    if (!raw) {
        return {
            unclear: true,
            kind: 'noise',
            answer: 'Desculpe, não consegui ouvir ou ler sua mensagem. Pode repetir ou escrever com calma?'
        };
    }

    const punctuationStripped = raw
        .toLowerCase()
        .replace(/[.,!?;:…"'()\-]+/g, ' ')
        .replace(/\s+/g, ' ')
        .trim();

    if (!punctuationStripped || !/[\p{L}\p{N}]/u.test(punctuationStripped)) {
        return {
            unclear: true,
            kind: 'noise',
            answer: 'Desculpe, chegou apenas um som ou sinal que não deu para entender. Pode repetir ou escrever com calma a sua dúvida?'
        };
    }

    if (/^([\p{L}])\1{2,}$/u.test(punctuationStripped)) {
        return {
            unclear: true,
            kind: 'noise',
            answer: 'Desculpe, não consegui entender o que chegou para mim. Pode repetir com calma o que você queria dizer?'
        };
    }

    const tokens = punctuationStripped.split(/\s+/).filter(Boolean);
    if (tokens.length > 0 && tokens.every(token => UNCLEAR_NOISE_WORDS.has(token))) {
        return {
            unclear: true,
            kind: 'noise',
            answer: 'Desculpe, ouvi um som, mas não consegui entender direito o que você queria perguntar. Pode repetir com calma?'
        };
    }

    if (tokens.length === 1) {
        const single = tokens[0];
        if (single.length >= 4 && !/[aeiouáéíóúâêîôûãõüy0-9]/i.test(single) && !/^[ivxlcdm]+$/i.test(single)) {
            return {
                unclear: true,
                kind: 'noise',
                answer: 'Desculpe, não consegui entender essa mensagem. Pode escrever ou falar novamente com calma?'
            };
        }
    }

    if (/[?!]\s*$/.test(raw)) {
        return { unclear: false, kind: '', answer: '' };
    }

    const cleanForQuote = sanitizePlainText(raw).replace(/["]/g, '').replace(/\s+/g, ' ').trim();
    const trailingNormalized = raw
        .toLowerCase()
        .replace(/[.,!;…"'()]+$/g, '')
        .replace(/\s+/g, ' ')
        .trim();

    for (const phrase of UNCLEAR_DANGLING_PHRASES) {
        if (trailingNormalized === phrase || trailingNormalized.endsWith(` ${phrase}`)) {
            return {
                unclear: true,
                kind: 'half_spoken',
                answer: `Parece que a sua mensagem ficou pela metade em ${cleanForQuote}. Pode completar o que você queria perguntar? Estou te ouvindo com calma.`
            };
        }
    }

    const trailingWords = trailingNormalized.split(/\s+/).filter(Boolean);
    const lastWord = trailingWords.length > 0 ? trailingWords[trailingWords.length - 1] : '';
    if (lastWord && UNCLEAR_DANGLING_WORDS.has(lastWord)) {
        return {
            unclear: true,
            kind: 'half_spoken',
            answer: `Parece que a sua frase ficou pela metade em ${cleanForQuote}. Pode continuar de onde parou, estou te ouvindo com calma.`
        };
    }

    return { unclear: false, kind: '', answer: '' };
}

function checkOutOfGradeRequest(grade, question, lessonTopic) {
    if (!FUNDAMENTAL_GRADES.has(grade)) {
        return { blocked: false, reason: '' };
    }
    const rawCombined = `${lessonTopic || ''} ${question || ''}`;
    const cleaned = normalizeForMatch(rawCombined)
        .replace(/\beducacao\s+fisica\b/g, ' ')
        .replace(/\batividade\s+fisica\b/g, ' ')
        .replace(/\bexercicio(?:s)?\s+fisico(?:s)?\b/g, ' ');

    for (const pattern of HIGH_SCHOOL_BLOCKED_PATTERNS) {
        if (pattern.test(cleaned)) {
            return {
                blocked: true,
                reason: `Física, Química, Biologia, Filosofia, Sociologia, Redação ENEM e conteúdos do Ensino Médio não são liberados no ${grade}, mesmo quando solicitados. Isso respeita o seu ano escolar e o seu progresso atual. Vamos continuar com uma aula própria do ${grade} dentro das matérias deste ano.`
            };
        }
    }

    if (PRE_GRADE_9_GRADES.has(grade)) {
        for (const pattern of GRADE_9_ONLY_PATTERNS) {
            if (pattern.test(cleaned)) {
                return {
                    blocked: true,
                    reason: `Esse tema pertence ao 9º ano do Ensino Fundamental e não é antecipado no ${grade}, mesmo quando solicitado. Respeitando o seu ano escolar e o seu progresso atual, vamos estudar um conteúdo próprio do ${grade}.`
                };
            }
        }
    }

    return { blocked: false, reason: '' };
}

function validateAndFilterTrailSteps(grade, allowedSubjectNames, rawSteps) {
    if (!Array.isArray(rawSteps) || !Array.isArray(allowedSubjectNames) || allowedSubjectNames.length === 0) {
        return [];
    }

    const subjectLookup = new Map();
    for (const name of allowedSubjectNames) {
        if (typeof name === 'string' && name.trim()) {
            subjectLookup.set(normalizeForMatch(name.trim()), name.trim());
        }
    }

    const validated = [];
    const seenKeys = new Set();

    for (const item of rawSteps) {
        if (!item || typeof item !== 'object') continue;
        const rawSubject = typeof item.subjectName === 'string'
            ? item.subjectName
            : (typeof item.subject === 'string' ? item.subject : '');
        const canonicalSubject = subjectLookup.get(normalizeForMatch(rawSubject.trim()));
        if (!canonicalSubject) continue;

        const lessonTopic = sanitizePlainText(
            typeof item.lessonTopic === 'string'
                ? item.lessonTopic
                : (typeof item.topic === 'string' ? item.topic : '')
        ).replace(/\s+/g, ' ').trim();
        if (!lessonTopic || lessonTopic.length > 140) continue;

        const lock = checkOutOfGradeRequest(grade, lessonTopic, lessonTopic);
        if (lock.blocked) continue;

        const rawStage = typeof item.stage === 'string' ? normalizeForMatch(item.stage.trim()) : '';
        const stage = VALID_TRAIL_STAGES.has(rawStage) ? rawStage : 'explicacao';

        const minsNum = Number(item.estimatedMinutes);
        const estimatedMinutes = Number.isFinite(minsNum)
            ? Math.max(5, Math.min(45, Math.round(minsNum)))
            : 15;

        const reason = sanitizePlainText(typeof item.reason === 'string' ? item.reason : '')
            .replace(/\s+/g, ' ')
            .trim()
            .slice(0, 180);

        const dedupeKey = `${canonicalSubject}::${normalizeForMatch(lessonTopic)}::${stage}`;
        if (seenKeys.has(dedupeKey)) continue;
        seenKeys.add(dedupeKey);

        validated.push({
            subjectName: canonicalSubject,
            lessonTopic,
            stage,
            estimatedMinutes,
            reason
        });

        if (validated.length >= 24) break;
    }

    const bySubject = new Map();
    for (const name of allowedSubjectNames) {
        if (typeof name === 'string' && name.trim()) {
            const canonical = subjectLookup.get(normalizeForMatch(name.trim()));
            if (canonical && !bySubject.has(canonical)) {
                bySubject.set(canonical, []);
            }
        }
    }
    for (const step of validated) {
        const bucket = bySubject.get(step.subjectName);
        if (bucket) {
            bucket.push(step);
        }
    }

    const ordered = [];
    for (const bucket of bySubject.values()) {
        for (const step of bucket) {
            ordered.push(step);
        }
    }
    return ordered;
}

function buildTrailStdin({ grade, gradeData, selectedSubjectObjects, dailyMinutes, goal, completedTopics, difficultyTopics, learnerProfile }) {
    const goalDesc = TRAIL_GOALS[goal] || TRAIL_GOALS.escola;
    const stepsPerDay = dailyMinutes <= 15 ? 1 : (dailyMinutes >= 60 ? 4 : (dailyMinutes >= 45 ? 3 : 2));
    const lines = [
        `Série/Período do estudante: ${grade}`,
        `Etapa escolar: ${gradeData ? gradeData.level : 'Não informada'}`,
        `Tempo disponível por dia: ${dailyMinutes} minutos (${stepsPerDay} etapas por dia)`,
        `Objetivo principal da trilha: ${goalDesc}`,
        ''
    ];

    if (learnerProfile && typeof learnerProfile === 'object') {
        const paceDesc = typeof learnerProfile.learningPaceDescription === 'string'
            ? learnerProfile.learningPaceDescription.trim() : '';
        const speechDesc = typeof learnerProfile.speechStyleDescription === 'string'
            ? learnerProfile.speechStyleDescription.trim() : '';
        if (paceDesc || speechDesc) {
            lines.push('Perfil de aprendizado atual do estudante:');
            if (paceDesc) lines.push(`- Ritmo: ${paceDesc}`);
            if (speechDesc) lines.push(`- Estilo de comunicação: ${speechDesc}`);
            lines.push('');
        }
    }

    if (gradeData && gradeData.outOfScopeNote) {
        lines.push(`Regra absoluta de série: ${gradeData.outOfScopeNote}`);
        lines.push('');
    }

    lines.push('Matérias selecionadas e conteúdos BNCC permitidos neste ano:');
    for (const subj of selectedSubjectObjects) {
        lines.push(`- ${subj.name}: ${subj.lessons.join('; ')}`);
        if (subj.boundaryNote) {
            lines.push(`  Limite da matéria: ${subj.boundaryNote}`);
        }
    }
    lines.push('');

    const completed = Array.isArray(completedTopics) ? completedTopics.filter(Boolean) : [];
    const difficulties = Array.isArray(difficultyTopics) ? difficultyTopics.filter(Boolean) : [];
    lines.push(`Tópicos já concluídos pelo estudante: ${completed.length > 0 ? completed.join('; ') : 'Nenhum até o momento'}`);
    lines.push(`Tópicos em que o estudante marcou dificuldade: ${difficulties.length > 0 ? difficulties.join('; ') : 'Nenhuma dificuldade registrada'}`);
    lines.push('');
    lines.push('Instruções obrigatórias para montar a trilha:');
    lines.push('1. Crie entre 6 e 12 etapas progressivas cobrindo apenas as matérias selecionadas acima, rigorosamente dentro da série atual.');
    lines.push('2. Se houver tópicos com dificuldade, coloque etapas com stage="revisao" ou "pratica" logo no início para consolidar esses temas antes de avançar.');
    lines.push('3. Respeite os tópicos já concluídos para não repetir do zero o que o aluno já dominou; avance para o próximo passo natural.');
    lines.push('4. Se o estudante estiver no 8º ou 9º ano do Ensino Fundamental, É PROIBIDO incluir Física, Química, Biologia, Filosofia, Sociologia, Redação ENEM ou temas do Ensino Médio.');
    lines.push('5. Use exclusivamente nomes exatos das matérias selecionadas e stage entre "explicacao", "pratica", "exercicio" ou "revisao".');
    lines.push('6. Ordene as etapas de forma estritamente sequencial, matéria por matéria em blocos contíguos na ordem selecionada (todas as etapas da primeira matéria antes de iniciar a segunda, e assim por diante), pois o estudante só libera a próxima matéria após concluir todas as etapas da matéria atual.');
    lines.push('7. Responda APENAS com um JSON válido exatamente neste formato:');
    lines.push('{"steps":[{"subjectName":"Nome exato da matéria","lessonTopic":"Tema da aula deste ano","stage":"explicacao","estimatedMinutes":15,"reason":"Explicação curta em texto puro"}]}');
    return lines.join('\n');
}

function buildFallbackBoardNotes(cleanText, subject, lessonTopic, grade) {
    const fallbackTitle = sanitizePlainText(lessonTopic || (subject ? `Lousa de ${subject}` : 'Lousa da aula'))
        .replace(/\s+/g, ' ').trim();
    const safeTitle = (grade && checkOutOfGradeRequest(grade, fallbackTitle, fallbackTitle).blocked)
        ? 'Lousa da aula'
        : fallbackTitle;

    const sentences = String(cleanText || '')
        .split(/(?<=[.!?])\s+|\n+/)
        .map(s => s.trim())
        .filter(s => s.length >= 12);

    const points = [];
    for (const s of sentences) {
        if (grade && checkOutOfGradeRequest(grade, s, safeTitle).blocked) continue;
        points.push(s.length > 110 ? `${s.slice(0, 107)}...` : s);
        if (points.length >= 3) break;
    }
    if (points.length === 0) {
        points.push(safeTitle);
    }
    return {
        title: safeTitle,
        points,
        highlight: points[0]
    };
}

function resolveGradeSubjectByName(grade, rawSubjectName) {
    const gradeData = curriculum.getGradeData(grade);
    if (!gradeData || typeof rawSubjectName !== 'string' || !rawSubjectName.trim()) {
        return null;
    }
    const exact = curriculum.getSubjectData(grade, rawSubjectName.trim());
    if (exact) return exact;
    const normalize = value => String(value || '')
        .toLowerCase()
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .replace(/[^a-z0-9]+/g, ' ')
        .trim();
    const targetNorm = normalize(rawSubjectName);
    if (!targetNorm) return null;
    return gradeData.subjects.find(item => normalize(item.name) === targetNorm) || null;
}

function buildHostReturnMessage(hostTeacher, hostSubject, hostLessonTopic, guestTeacher, guestSubject) {
    const safeHost = hostTeacher && hostTeacher.name ? hostTeacher : teachers.FALLBACK;
    const safeGuest = guestTeacher && guestTeacher.name ? guestTeacher : teachers.FALLBACK;
    const thanks = safeHost.gender === 'female' ? 'Obrigada' : 'Obrigado';
    const pronoun = safeGuest.gender === 'female' ? 'ela' : 'ele';
    const cleanHostSubject = sanitizePlainText(hostSubject || '').trim() || 'nossa aula';
    const cleanGuestSubject = sanitizePlainText(guestSubject || '').trim() || 'essa matéria';
    const cleanTopic = sanitizePlainText(hostLessonTopic || '').trim();
    const topicPart = cleanTopic ? ` sobre ${cleanTopic}` : '';
    return `Voltei! ${thanks}, ${safeGuest.name}. Se ainda quiser perguntar mais alguma coisa de ${cleanGuestSubject} é só falar que ${pronoun} entra de novo, senão podemos continuar nossa aula de ${cleanHostSubject}${topicPart} de onde paramos!`;
}

function parseProfessorMeta(rawText, fallbackPhase, grade, contextInfo = {}) {
    const source = typeof rawText === 'string' ? rawText : '';
    let metaObj = null;

    const fullBlockMatch = source.match(/\[\[PROFESSOR_META:([\s\S]*?)\]\]/i);
    if (fullBlockMatch && fullBlockMatch[1]) {
        metaObj = extractJsonObject(fullBlockMatch[1]);
    } else {
        const trailingIdx = source.search(/\[\[PROFESSOR_META/i);
        if (trailingIdx !== -1) {
            metaObj = extractJsonObject(source.slice(trailingIdx));
        }
    }

    const withoutMeta = source
        .replace(/\[\[PROFESSOR_META:[\s\S]*?\]\]/gi, '')
        .replace(/\[\[PROFESSOR_META[\s\S]*$/gi, '');
    const cleanText = sanitizePlainText(withoutMeta);

    const safeFallbackPhase = CLASSROOM_PHASE_LABELS[fallbackPhase] ? fallbackPhase : 'explicacao';
    const rawPhase = metaObj && typeof metaObj.phase === 'string' ? metaObj.phase.trim().toLowerCase() : '';
    const phase = CLASSROOM_PHASE_LABELS[rawPhase] ? rawPhase : safeFallbackPhase;

    const rawNextAction = metaObj && typeof metaObj.nextAction === 'string' ? metaObj.nextAction.trim().toLowerCase() : '';
    const nextAction = NEXT_ACTION_LABELS[rawNextAction] ? rawNextAction : 'continuar_explicacao';
    const shouldAdvanceTrail = Boolean(metaObj && metaObj.shouldAdvanceTrail === true);

    let boardNotes = null;
    if (metaObj && metaObj.boardNotes && typeof metaObj.boardNotes === 'object') {
        const bTitle = sanitizePlainText(String(metaObj.boardNotes.title || '')).replace(/\s+/g, ' ').trim();
        const bHighlight = sanitizePlainText(String(metaObj.boardNotes.highlight || '')).replace(/\s+/g, ' ').trim();
        const rawPoints = Array.isArray(metaObj.boardNotes.points) ? metaObj.boardNotes.points : [];
        const safePoints = [];
        for (const pt of rawPoints) {
            const cleanPt = sanitizePlainText(String(pt || '')).replace(/\s+/g, ' ').trim();
            if (!cleanPt) continue;
            if (grade && checkOutOfGradeRequest(grade, cleanPt, bTitle).blocked) continue;
            safePoints.push(cleanPt.slice(0, 120));
            if (safePoints.length >= 4) break;
        }
        const lockBoard = grade ? checkOutOfGradeRequest(grade, `${bTitle} ${bHighlight}`, bTitle) : { blocked: false };
        if (!lockBoard.blocked && (bTitle || safePoints.length > 0)) {
            boardNotes = {
                title: bTitle || sanitizePlainText(contextInfo.lessonTopic || contextInfo.subject || 'Lousa da aula'),
                points: safePoints.length > 0 ? safePoints : [bHighlight || bTitle],
                highlight: bHighlight || (safePoints[0] || bTitle)
            };
        }
    }
    if (!boardNotes) {
        boardNotes = buildFallbackBoardNotes(cleanText, contextInfo.subject, contextInfo.lessonTopic, grade);
    }

    const rawInsight = metaObj && typeof metaObj.learnerInsight === 'string'
        ? sanitizePlainText(metaObj.learnerInsight).replace(/\s+/g, ' ').trim().slice(0, 140)
        : '';
    const learnerInsight = (rawInsight && !(grade && checkOutOfGradeRequest(grade, rawInsight, rawInsight).blocked))
        ? rawInsight
        : '';

    let videoSuggestion = null;
    if (metaObj && metaObj.videoSuggestion && typeof metaObj.videoSuggestion === 'object') {
        const rawTitle = sanitizePlainText(String(metaObj.videoSuggestion.title || '')).replace(/\s+/g, ' ').trim();
        const lockTitle = grade ? checkOutOfGradeRequest(grade, rawTitle, rawTitle) : { blocked: false };
        if (rawTitle && !lockTitle.blocked && Array.isArray(metaObj.videoSuggestion.scenes)) {
            const validScenes = [];
            for (const sc of metaObj.videoSuggestion.scenes) {
                if (!sc || typeof sc !== 'object') continue;
                const scTitle = sanitizePlainText(String(sc.title || '')).replace(/\s+/g, ' ').trim();
                const narration = sanitizePlainText(String(sc.narration || '')).replace(/\s+/g, ' ').trim();
                const visualNote = sanitizePlainText(String(sc.visualNote || '')).replace(/\s+/g, ' ').trim();
                if (!narration) continue;
                const lockScene = grade
                    ? checkOutOfGradeRequest(grade, `${scTitle} ${narration} ${visualNote}`, scTitle)
                    : { blocked: false };
                if (lockScene.blocked) continue;
                const bullets = Array.isArray(sc.bulletPoints)
                    ? sc.bulletPoints.map(b => sanitizePlainText(String(b || '')).trim()).filter(Boolean).slice(0, 4)
                    : [];
                validScenes.push({
                    title: scTitle || rawTitle,
                    narration,
                    visualNote,
                    bulletPoints: bullets
                });
                if (validScenes.length >= 5) break;
            }
            if (validScenes.length > 0) {
                const autoPlay = Boolean(
                    metaObj.videoSuggestion.autoPlay === true
                    || nextAction === 'exibir_video'
                );
                videoSuggestion = {
                    title: rawTitle,
                    autoPlay,
                    scenes: validScenes
                };
            }
        }
    }

    let exerciseCard = null;
    if (metaObj && metaObj.exerciseCard && typeof metaObj.exerciseCard === 'object') {
        const exTitle = sanitizePlainText(String(metaObj.exerciseCard.title || '')).replace(/\s+/g, ' ').trim().slice(0, 90);
        const exPrompt = sanitizePlainText(String(metaObj.exerciseCard.prompt || '')).replace(/\s+/g, ' ').trim().slice(0, 320);
        const exHint = sanitizePlainText(String(metaObj.exerciseCard.hint || '')).replace(/\s+/g, ' ').trim().slice(0, 200);
        const rawOptions = Array.isArray(metaObj.exerciseCard.options) ? metaObj.exerciseCard.options : [];
        const safeOptions = [];
        for (const opt of rawOptions) {
            const cleanOpt = sanitizePlainText(String(opt || '')).replace(/\s+/g, ' ').trim().slice(0, 120);
            if (!cleanOpt) continue;
            if (grade && checkOutOfGradeRequest(grade, cleanOpt, exTitle).blocked) continue;
            safeOptions.push(cleanOpt);
            if (safeOptions.length >= 4) break;
        }
        const exCheckText = `${exTitle} ${exPrompt} ${exHint}`;
        const lockEx = grade ? checkOutOfGradeRequest(grade, exCheckText, exTitle) : { blocked: false };
        if (!lockEx.blocked && exPrompt) {
            exerciseCard = {
                title: exTitle || 'Exercício da aula',
                prompt: exPrompt,
                options: safeOptions,
                hint: exHint
            };
        }
    }

    let imageSuggestion = null;
    if (metaObj && metaObj.imageSuggestion && typeof metaObj.imageSuggestion === 'object') {
        const imgTitle = sanitizePlainText(String(metaObj.imageSuggestion.title || '')).replace(/\s+/g, ' ').trim();
        const rawType = typeof metaObj.imageSuggestion.diagramType === 'string'
            ? metaObj.imageSuggestion.diagramType.trim().toLowerCase()
            : '';
        const diagramType = VALID_DIAGRAM_TYPES.has(rawType) ? rawType : 'esquema';
        const rawAudioDesc = sanitizePlainText(String(metaObj.imageSuggestion.audioDescription || '')).replace(/\s+/g, ' ').trim();
        const rawElements = Array.isArray(metaObj.imageSuggestion.elements) ? metaObj.imageSuggestion.elements : [];
        const safeElements = [];
        for (const el of rawElements) {
            if (!el || typeof el !== 'object') continue;
            const label = sanitizePlainText(String(el.label || '')).replace(/\s+/g, ' ').trim().slice(0, 60);
            const detail = sanitizePlainText(String(el.detail || '')).replace(/\s+/g, ' ').trim().slice(0, 140);
            if (!label && !detail) continue;
            if (grade && checkOutOfGradeRequest(grade, `${label} ${detail}`, imgTitle).blocked) continue;
            safeElements.push({ label: label || 'Etapa', detail: detail || label });
            if (safeElements.length >= 4) break;
        }
        const lockImg = grade ? checkOutOfGradeRequest(grade, `${imgTitle} ${rawAudioDesc}`, imgTitle) : { blocked: false };
        if (!lockImg.blocked && safeElements.length > 0) {
            imageSuggestion = {
                title: imgTitle || (boardNotes ? boardNotes.title : 'Esquema da aula'),
                diagramType,
                elements: safeElements,
                audioDescription: descricaoPorModo(rawAudioDesc, contextInfo.visionMode)
            };
        }
    }
    const autoShowVideo = Boolean(videoSuggestion && videoSuggestion.autoPlay);

    let delegateToSubject = '';
    if (metaObj && typeof metaObj.delegateToSubject === 'string') {
        const rawDelegate = sanitizePlainText(metaObj.delegateToSubject).replace(/\s+/g, ' ').trim();
        if (rawDelegate && !(grade && checkOutOfGradeRequest(grade, rawDelegate, rawDelegate).blocked)) {
            const resolvedDelegate = resolveGradeSubjectByName(grade, rawDelegate);
            const currentSubjectNorm = String(contextInfo.subject || '').trim().toLowerCase();
            if (resolvedDelegate && resolvedDelegate.name.toLowerCase() !== currentSubjectNorm) {
                delegateToSubject = resolvedDelegate.name;
            }
        }
    }

    return {
        text: cleanText,
        delegateToSubject,
        classroom: {
            phase,
            phaseLabel: CLASSROOM_PHASE_LABELS[phase],
            nextAction,
            nextActionLabel: NEXT_ACTION_LABELS[nextAction],
            shouldAdvanceTrail,
            boardNotes,
            learnerInsight,
            autoShowVideo,
            exerciseCard,
            videoSuggestion,
            imageSuggestion
        }
    };
}

const FIGURA_SISTEMA = [
    'Você é o ilustrador pedagógico e o audiodescritor do Professor AI, o app de aula de uma escola brasileira. Você faz UMA figura didática para a lousa e a descrição dela, tudo a partir do conteúdo real da aula. Não existe desenho pronto nem modelo: a figura e o texto nascem do assunto de agora.',
    '',
    'Responda SOMENTE com um objeto JSON válido, sem texto antes ou depois, sem Markdown, neste formato:',
    '{"title":"título curto da figura","altText":"descrição curta, até 140 caracteres, que diz o que é a figura","description":"descrição longa e completa","figure":{"background":"#RRGGBB","ink":"#RRGGBB","items":[ ... ]}}',
    '',
    'A figura é desenhada numa tela de 1200 por 675 pixels (x vai de 0 a 1200 para a direita, y de 0 a 675 para baixo). Itens aceitos em figure.items (cores sempre #RRGGBB):',
    '{"type":"rect","x":0,"y":0,"w":100,"h":60,"fill":"#..","stroke":"#..","strokeWidth":3,"radius":10}',
    '{"type":"circle","cx":0,"cy":0,"r":40,"fill":"#..","stroke":"#.."} e {"type":"ellipse","cx":0,"cy":0,"rx":60,"ry":30,...}',
    '{"type":"arc","cx":0,"cy":0,"r":40,"start":0,"end":90,"stroke":"#..","strokeWidth":3} (graus, sentido horário a partir da direita)',
    '{"type":"line","x1":0,"y1":0,"x2":100,"y2":0,"stroke":"#..","strokeWidth":3,"arrow":true,"dash":false}',
    '{"type":"polygon","points":[[x,y],[x,y],[x,y]],"fill":"#..","stroke":"#.."} e {"type":"polyline","points":[[x,y],...],"stroke":"#..","strokeWidth":4} (use polyline com muitos pontos para curvas e gráficos)',
    '{"type":"text","x":0,"y":0,"text":"texto","size":28,"bold":true,"anchor":"left|center|right","fill":"#.."} (y é a linha de base do texto, como no SVG: dentro de uma caixa, use y perto do centro da caixa + um terço do size; use \n para quebrar linha; o texto NÃO quebra sozinho, então calcule a largura para caber)',
    '',
    'REGRAS DA FIGURA:',
    '1. Ela precisa ensinar o ponto principal DESTA aula, com os valores, nomes, datas, medidas e relações do conteúdo real. Nada de figura decorativa, genérica ou de outro assunto.',
    '2. Tudo certo: confira contas, proporções, ordem cronológica, nomes e fatos. Um erro numa figura de escola é grave. Desenhe em escala coerente (um gráfico de função tem os pontos certos, um triângulo tem as medidas ditas).',
    '3. Legível: no máximo 3 a 5 ideias, textos de 24 pixels ou mais, nada sobreposto, nada fora da tela, margem de 30 pixels. Rotule diretamente os elementos.',
    '4. Só o conteúdo do ano escolar do estudante.',
    '',
    'REGRAS DA DESCRIÇÃO (é a parte mais importante: o estudante pode ser cego, e a descrição tem de bastar sozinha):',
    '1. Descreva EXATAMENTE o que foi desenhado, sem inventar nada que não esteja na figura e sem deixar de fora nada que importe.',
    '2. Ordem fixa: primeiro o que é a figura e a ideia principal em uma ou duas frases; depois percorra de cima para baixo e da esquerda para a direita, dizendo formas, cores, posições, rótulos, valores e como as partes se ligam (setas, proporções); por fim, diga o que o estudante deve concluir.',
    '3. Gráfico: diga os eixos, as unidades, a escala e liste os pontos (x e y) e se a curva cresce, decresce ou muda. Figura geométrica: vértices, medidas, ângulos e relações. Mapa ou linha do tempo: lugares ou datas na ordem. Esquema ou fluxo: cada etapa numerada, 1, 2, 3.',
    '4. Nunca escreva "como você vê" nem "veja ao lado". Fale em linguagem natural, em texto puro, sem Markdown, sem símbolos soltos (escreva "3 sobre 4", "x ao quadrado", "raiz quadrada de 16").',
    '5. Tamanho conforme o perfil visual: estudante cego, o que for preciso para entender, normalmente entre 600 e 1600 caracteres; baixa visão ou perfil cego_curta, BEM concisa, uma ou duas frases entre 80 e 220 caracteres; vidente, uma frase só (não será mostrada).',
    '',
    'Se o estudante tem baixa visão: fundo #000000, traços e textos em branco e amarelo (#FFD600), strokeWidth 5 ou mais, textos de 32 pixels ou mais, no máximo 4 elementos.',
    'Se o estudante é cego: a figura continua sendo feita (ele pode estudar com alguém que enxerga), mas a descrição é a parte principal e deve ser a mais completa.'
].join('\n');

function figuraPrompt(ctx) {
    return [
        `Série: ${ctx.grade}`,
        `Matéria: ${ctx.subject}`,
        `Tema da aula: ${ctx.lessonTopic || '(o assunto da conversa)'}`,
        `Título sugerido: ${ctx.title || '(escolha o melhor)'}`,
        `Perfil visual do estudante: ${ctx.visionMode}`,
        ctx.hint ? `Sugestão já feita pelo professor para a figura: ${ctx.hint}` : '',
        '',
        'Conteúdo da aula que a figura deve ilustrar (resposta atual do professor):',
        (ctx.contextText || '').slice(0, 4500) || '(sem texto; use o tema da aula)'
    ].filter(x => x !== '').join('\n');
}

function validarFigura(json) {
    if (!json || typeof json !== 'object') return 'a resposta não veio em JSON';
    const fig = json.figure;
    if (!fig || !Array.isArray(fig.items) || fig.items.length < 3) return 'figure.items precisa ter pelo menos 3 itens';
    if (typeof json.description !== 'string' || json.description.trim().length < 80) return 'description está curta demais para ser uma descrição completa';
    if (typeof json.title !== 'string' || !json.title.trim()) return 'falta title';
    return '';
}

// Vídeo: UMA consulta ao modelo devolve a figura e a descrição de cada cena, no mesmo estilo da figura da lousa.
const CENAS_SISTEMA = [
    'Você é o ilustrador pedagógico e o audiodescritor do Professor AI. Recebe as cenas de um vídeo de aula e cria, para CADA cena, uma figura didática e a descrição dela, a partir do conteúdo real da cena.',
    '',
    'Responda SOMENTE com JSON válido, sem Markdown: {"scenes":[{"visualNote":"descrição da figura da cena","figure":{"background":"#RRGGBB","ink":"#RRGGBB","items":[ ... ]}}]} com exatamente um objeto por cena, na mesma ordem.',
    '',
    FIGURA_SISTEMA.slice(FIGURA_SISTEMA.indexOf('A figura é desenhada'), FIGURA_SISTEMA.indexOf('REGRAS DA DESCRIÇÃO')).trim(),
    '',
    'visualNote: descreva EXATAMENTE o que a figura mostra, de cima para baixo e da esquerda para a direita, com formas, cores, posições, rótulos e valores, em texto puro, em até 450 caracteres. Nunca use "veja" nem "ao lado".',
    'A figura ocupa um painel de 1200 por 675 pixels que será reduzido: use textos grandes (30 pixels ou mais) e poucos elementos.'
].join('\n');

async function anexarFigurasNasCenas(storyboard, ctx, skillsTexto) {
    const cenas = storyboard.scenes.map((sc, i) => `Cena ${i + 1}: ${sc.title}\nNarração: ${sc.narration}`).join('\n\n');
    const stdin = [`Série: ${ctx.grade}`, `Matéria: ${ctx.subject}`, `Tema: ${ctx.lessonTopic || storyboard.title}`,
        `Perfil visual do estudante: ${ctx.visionMode}`, '', cenas].join('\n');
    const r = await perguntarAoModelo(CENAS_SISTEMA + (skillsTexto ? '\n\nCONTEÚDO PEDAGÓGICO (guia de precisão e de nível):\n' + skillsTexto : ''),
        stdin, 'Crie a figura e a descrição de cada cena e responda somente o JSON.');
    const json = extractJsonObject(r.responseText) || extractJsonObject(r.rawStdout);
    const lista = json && Array.isArray(json.scenes) ? json.scenes : [];
    storyboard.scenes.forEach((sc, i) => {
        const feita = lista[i];
        if (!feita || !feita.figure || !Array.isArray(feita.figure.items) || feita.figure.items.length < 2) return;
        sc.figure = feita.figure;
        const nota = sanitizePlainText(String(feita.visualNote || '')).replace(/\s+/g, ' ').trim();
        if (nota.length >= 40) sc.visualNote = nota;
    });
}

// Pede ao modelo (Gemini; se falhar, Codex) e devolve o JSON da figura. Tenta de novo uma vez dizendo o que faltou.
async function gerarFiguraPeloModelo(ctx, skillsTexto) {
    const system = FIGURA_SISTEMA + (skillsTexto ? '\n\nCONTEÚDO PEDAGÓGICO DA SÉRIE E DA MATÉRIA (guia de precisão e de nível):\n' + skillsTexto : '');
    let stdin = figuraPrompt(ctx);
    let ultimoErro = '';
    for (let tentativa = 0; tentativa < 2; tentativa++) {
        const r = await perguntarAoModelo(system, stdin, 'Crie a figura e a descrição acessível desta aula e responda somente o JSON.');
        const json = extractJsonObject(r.responseText) || extractJsonObject(r.rawStdout);
        ultimoErro = validarFigura(json);
        if (!ultimoErro) return json;
        stdin = figuraPrompt(ctx) + `\n\nA sua resposta anterior não serviu (${ultimoErro}). Responda de novo, só o JSON completo.`;
    }
    throw { status: 502, message: `O professor não conseguiu montar a figura agora (${ultimoErro}). Tente de novo.` };
}

function buildVideoStoryboardFromContext({ grade, subject, lessonTopic, teacher, title, contextText, rawScenes, subjectData }) {
    const safeTeacher = teacher || teachers.getTeacherForSubject(subject);
    const safeTitle = sanitizePlainText(title || lessonTopic || `Aula de ${subject}`).replace(/\s+/g, ' ').trim();
    const cleanedScenes = [];

    if (Array.isArray(rawScenes) && rawScenes.length > 0) {
        for (const item of rawScenes) {
            if (!item || typeof item !== 'object') continue;
            const scTitle = sanitizePlainText(String(item.title || safeTitle)).replace(/\s+/g, ' ').trim();
            const narration = sanitizePlainText(String(item.narration || '')).replace(/\s+/g, ' ').trim();
            const visualNote = sanitizePlainText(String(item.visualNote || '')).replace(/\s+/g, ' ').trim();
            if (!narration) continue;
            const lock = grade ? checkOutOfGradeRequest(grade, `${scTitle} ${narration} ${visualNote}`, scTitle) : { blocked: false };
            if (lock.blocked) continue;
            const bulletPoints = Array.isArray(item.bulletPoints)
                ? item.bulletPoints.map(b => sanitizePlainText(String(b || '')).trim()).filter(Boolean).slice(0, 4)
                : narration.split(/(?<=[.!?])\s+/).map(s => s.trim()).filter(Boolean).slice(0, 3);
            cleanedScenes.push({
                title: scTitle || safeTitle,
                bulletPoints,
                narration,
                visualNote: visualNote || `Lousa organizada por ${safeTeacher.name} com os tópicos principais de ${scTitle || safeTitle}.`
            });
            if (cleanedScenes.length >= 5) break;
        }
    }

    if (cleanedScenes.length > 0) {
        return { title: safeTitle, scenes: cleanedScenes };
    }

    const cleanContext = sanitizePlainText(contextText || '')
        .replace(/^Solicita[çc][aã]o:\s*[^\n]*\n*/i, '')
        .trim();
    const chunks = cleanContext
        ? cleanContext.split(/\n+/).map(p => p.trim()).filter(p => p.length >= 15)
        : [];

    if (chunks.length > 0) {
        const maxScenes = Math.min(4, Math.max(1, chunks.length));
        const grouped = [];
        const perScene = Math.ceil(chunks.length / maxScenes);
        for (let i = 0; i < chunks.length; i += perScene) {
            grouped.push(chunks.slice(i, i + perScene).join(' '));
        }

        const sceneTitles = [
            `Abertura: ${safeTitle}`,
            'Conceito passo a passo',
            'Exemplo e prática em sala',
            'Resumo para fixação'
        ];
        for (let i = 0; i < grouped.length; i++) {
            const textBlock = grouped[i];
            const sentences = textBlock.split(/(?<=[.!?])\s+/).map(s => s.trim()).filter(Boolean);
            const bullets = sentences.slice(0, 3).map(s => s.length > 105 ? `${s.slice(0, 102)}...` : s);
            const st = sceneTitles[i] || `Parte ${i + 1}: ${safeTitle}`;
            cleanedScenes.push({
                title: st,
                bulletPoints: bullets.length > 0 ? bullets : [safeTitle],
                narration: textBlock,
                visualNote: `Quadro escolar com fundo escuro de alto contraste mostrando ${bullets.length} pontos sobre ${safeTitle}.`
            });
        }
        return { title: safeTitle, scenes: cleanedScenes };
    }

    const syllabusSample = subjectData && Array.isArray(subjectData.lessons) && subjectData.lessons.length > 0
        ? subjectData.lessons.slice(0, 3)
        : [safeTitle];
    return {
        title: safeTitle,
        scenes: [
            {
                title: `Objetivo da aula: ${safeTitle}`,
                bulletPoints: [
                    `${subject} • ${grade}`,
                    `Com ${safeTeacher.name}`,
                    `Foco: ${safeTitle}`
                ],
                narration: `Olá! Eu sou ${safeTeacher.name}. Nesta aula de ${subject} para o ${grade}, vamos estudar ${safeTitle} passo a passo.`,
                visualNote: `Capa azul e cinza escuro com o título ${safeTitle} e o nome ${safeTeacher.name}.`
            },
            {
                title: 'Ideia central do conteúdo',
                bulletPoints: syllabusSample,
                narration: `Este tema conecta conteúdos essenciais deste ano escolar em ${subject}, preparando você para aplicar o conceito em exercícios reais.`,
                visualNote: `Lista objetiva na lousa destacando ${syllabusSample.join(', ')}.`
            },
            {
                title: 'Hora de praticar na aula',
                bulletPoints: [
                    'Releia ou ouça a explicação com calma',
                    'Envie sua resposta ou dúvida ao professor',
                    'Avance na matéria etapa por etapa'
                ],
                narration: `Agora volte para a sala de aula e converse comigo para resolver um exemplo prático sobre ${safeTitle}.`,
                visualNote: 'Quadro final lembrando os três passos para praticar com o professor.'
            }
        ]
    };
}

function buildStudentStdin({ trailMemoryText, grade, subject, mode, lessonTopic, trailStage, lessonStage, lessonStageTitle, learnerProfile, visionMode, explanationStyle, responseLength, question, history, gradeData, subjectData, handoffFromSubject, handoffFromTeacher, guestConsultation, hostSubject, hostTeacherName, hostLessonTopic, allowDelegation }) {
    const modeLabel = mode === 'aula' ? 'Aula guiada de escola' : 'Tirar dúvida escolar';
    const styleDesc = EXPLANATION_STYLES[explanationStyle] || EXPLANATION_STYLES['passo-a-passo'];
    const lengthDesc = RESPONSE_LENGTHS[responseLength] || RESPONSE_LENGTHS.media;
    const stageDesc = TRAIL_STAGES[trailStage] || '';
    const lessonGuide = lessonStage && LESSON_STAGE_GUIDES[lessonStage] ? LESSON_STAGE_GUIDES[lessonStage] : null;
    const visionDesc = VISION_MODES[visionMode] || VISION_MODES.cego;
    const teacher = teachers.getTeacherForSubject(subject);
    const nowDate = new Date();
    const currentDateBr = nowDate.toLocaleDateString('pt-BR');
    const academicYear = nowDate.getFullYear();
    const lines = [
        `Data e ano letivo atual: ${currentDateBr} (ano letivo ${academicYear}). Sempre priorize informações atualizadas e verifique na web dados sujeitos a mudanças.`,
        `Série/Período selecionado: ${grade}`,
        `Etapa escolar: ${gradeData ? gradeData.level : 'Não informada'}`,
        `Matéria selecionada: ${subject}`,
        `Professor titular desta matéria: ${teacher.name}`,
        `Estilo docente deste professor: ${teacher.personality}`,
        `Apresentação típica do professor: ${teacher.greetingStyle}`,
        `Modo: ${modeLabel}`,
        `Modo visual informado pelo estudante: ${visionDesc}`,
        `Estilo de explicação preferido: ${styleDesc}`,
        `Tamanho preferido da resposta: ${lengthDesc}`
    ];

    if (lessonGuide || lessonStageTitle) {
        const titleToUse = lessonStageTitle || (lessonGuide ? lessonGuide.title : '');
        lines.push(`Tela atual da aula: ${titleToUse}`);
        if (lessonGuide) {
            lines.push(`Objetivo pedagógico desta tela: ${lessonGuide.instruction}`);
        }
    }

    if (stageDesc) {
        lines.push(`Etapa da trilha de estudo: ${stageDesc}`);
    }

    if (learnerProfile && typeof learnerProfile === 'object') {
        const speechDesc = typeof learnerProfile.speechStyleDescription === 'string'
            ? learnerProfile.speechStyleDescription.trim() : '';
        const paceDesc = typeof learnerProfile.learningPaceDescription === 'string'
            ? learnerProfile.learningPaceDescription.trim() : '';
        const prefersVoice = Boolean(learnerProfile.prefersVoice);
        const struggles = Array.isArray(learnerProfile.struggleTopics) ? learnerProfile.struggleTopics.filter(Boolean) : [];
        const mastered = Array.isArray(learnerProfile.masteredTopics) ? learnerProfile.masteredTopics.filter(Boolean) : [];
        const notes = Array.isArray(learnerProfile.recentTeacherNotes) ? learnerProfile.recentTeacherNotes.filter(Boolean) : [];
        lines.push('Perfil adaptativo do estudante (fala e aprendizado):');
        if (speechDesc) lines.push(`- Modo de fala do estudante: ${speechDesc}`);
        if (paceDesc) lines.push(`- Ritmo de aprendizado atual: ${paceDesc}`);
        lines.push(`- Interação preferida: ${prefersVoice ? 'Fala bastante por voz (capriche na clareza auditiva)' : 'Texto e voz combinados'}`);
        if (struggles.length > 0) lines.push(`- Pontos recentes de dificuldade: ${struggles.join('; ')}`);
        if (mastered.length > 0) lines.push(`- Temas já consolidados neste ano: ${mastered.join('; ')}`);
        if (notes.length > 0) lines.push(`- Observações pedagógicas anteriores: ${notes.join(' | ')}`);
    }

    if (lessonTopic) {
        lines.push(`Tema da aula selecionado: ${lessonTopic}`);
    }

    if (trailMemoryText) {
        lines.push(trailMemoryText);
    }

    if (handoffFromSubject && handoffFromTeacher) {
        lines.push(`Troca imediata de professor na sala: o aluno estava conversando com ${handoffFromTeacher} (${handoffFromSubject}), mas trouxe uma dúvida desta outra disciplina (${subject}). Entre falando imediatamente como ${teacher.name} com uma transição curta e acolhedora (por exemplo, dizendo que ${handoffFromTeacher} te chamou para ajudar agora) e responda direto à dúvida!`);
    }

    if (guestConsultation && hostSubject && hostTeacherName) {
        const topicHint = hostLessonTopic ? ` (${hostLessonTopic})` : '';
        lines.push(`Participação especial na chamada ao vivo: o estudante está em uma aula de ${hostSubject} com ${hostTeacherName}${topicHint}, mas trouxe uma dúvida específica da sua área (${subject}). Entre falando diretamente como ${teacher.name} com uma saudação bem curta e natural (por exemplo: Oi! Aqui é ${teacher.name}, de ${subject}, entrei rapidinho para te explicar isso), responda a dúvida com clareza de especialista dentro da série atual e encerre devolvendo a palavra para ${hostTeacherName}.`);
    } else if (trailStage || lessonStage) {
        lines.push(`REGRA DA TRILHA: você ensina somente ${subject}. Se a pergunta for de outra matéria, NÃO a ensine e deixe delegateToSubject nulo: diga que nas trilhas não entra outro professor, que essa dúvida pode ser tirada na conversa avulsa, e volte ao tópico.`);
    } else if (allowDelegation && gradeData && Array.isArray(gradeData.subjects)) {
        const otherSubjects = gradeData.subjects
            .map(s => s && s.name ? s.name : '')
            .filter(name => name && name !== subject);
        if (otherSubjects.length > 0) {
            lines.push(`REGRA DE ESPECIALISTA (NUNCA FORCE OUTRA MATÉRIA): se a pergunta atual do estudante NÃO tiver relação real com ${subject} e pertencer claramente a uma destas outras matérias do ${grade}: ${otherSubjects.join(', ')}, NÃO tente forçar uma resposta pela visão de ${subject}. Apenas preencha "delegateToSubject":"<Nome exato da matéria da lista>" em [[PROFESSOR_META:...]] e escreva uma frase bem curta chamando o colega. Quando a pergunta for da sua matéria ou continuação da aula, deixe "delegateToSubject":null.`);
        }
    }

    if (subjectData && Array.isArray(subjectData.lessons) && subjectData.lessons.length > 0) {
        lines.push(`Conteúdos previstos para este período nesta matéria: ${subjectData.lessons.join('; ')}.`);
    }

    const boundaryParts = [];
    if (gradeData && gradeData.outOfScopeNote) {
        boundaryParts.push(gradeData.outOfScopeNote);
    }
    if (subjectData && subjectData.boundaryNote) {
        boundaryParts.push(subjectData.boundaryNote);
    }
    if (boundaryParts.length > 0) {
        lines.push(`Restrição curricular obrigatória deste período: ${boundaryParts.join(' ')}`);
    }

    lines.push('');

    if (Array.isArray(history) && history.length > 0) {
        const recent = history.slice(-MAX_HISTORY_TURNS);
        lines.push('Histórico recente da conversa:');
        for (const turn of recent) {
            if (!turn || typeof turn.text !== 'string') continue;
            const text = turn.text.trim();
            if (!text) continue;
            const label = typeof turn.speaker === 'string' && turn.speaker.trim()
                ? turn.speaker.trim()
                : (turn.role === 'assistant' ? 'Professor AI' : 'Estudante');
            lines.push(`${label}: ${text}`);
        }
        lines.push('');
    }

    if (responseLength === 'ao-vivo') {
        // Conversa ao vivo por voz: instrucoes enxutas (menos tokens de entrada e de saida => resposta bem mais rapida).
        lines.push('Fale como um professor de escola real conversando ao vivo: natural, acolhedor, no ritmo do aluno, sem fugir do ano escolar. Responda direto, sem listas nem formatacao.');
        lines.push('Na ULTIMA linha, anexe somente: [[PROFESSOR_META:{"phase":"explicacao","nextAction":"fazer_pergunta","delegateToSubject":null}]]');
    } else {
        lines.push('Comportamento escolar esperado e autonomia pedagógica (cegos e videntes):');
        lines.push('- Assuma o papel completo de professor em escola brasileira inclusiva: acolhimento breve, retomada, explicação acessível (descrevendo mentalmente esquemas para estudantes cegos e estruturando notas claras na lousa visual para videntes), prática mediada e avaliação formativa.');
        lines.push('- Adapte o seu registro e ritmo de fala exatamente ao modo de falar e ao perfil de aprendizado do estudante informado acima, sem fugir do ano escolar.');
        lines.push('- Conduza a aula como uma conversa de escola real, tanto no chat inicial quanto nas trilhas: faça perguntas curtas de verificação, confirmações gentis ("isso ficou claro até aqui?", "quer tentar resolver a próxima parte comigo?") e convites abertos para deixar o aluno tranquilo para pensar e responder no ritmo dele.');
        lines.push('- Decida com autonomia segundo o avanço do aluno se o próximo passo é explicar mais, sondar, confirmar entendimento, propor exercício interativo ou exibir um mini-vídeo educativo automático no meio da aula.');
        lines.push('- Ao final da resposta, em uma ÚLTIMA linha separada (que será lida apenas pelo app), anexe os metadados exatamente no formato:');
        lines.push('[[PROFESSOR_META:{"phase":"explicacao","nextAction":"continuar_explicacao","shouldAdvanceTrail":false,"delegateToSubject":null,"boardNotes":{"title":"Resumo na lousa","points":["Ponto 1","Ponto 2"],"highlight":"Ideia central"},"learnerInsight":"Observação curta sobre como o aluno aprende","exerciseCard":null,"imageSuggestion":{"title":"Esquema da aula","diagramType":"fluxo","elements":[{"label":"Etapa 1","detail":"Ideia resumida"}],"audioDescription":"Descrição completa do esquema para estudantes cegos"},"videoSuggestion":null}]]');
        lines.push('- Os valores de phase são: acolhimento, retomada, explicacao, pratica, exercicio, revisao ou fechamento.');
        lines.push('- Os valores de nextAction são: continuar_explicacao, fazer_pergunta, propor_exercicio, corrigir_resposta, revisar_dificuldade, concluir_etapa ou exibir_video.');
        lines.push('- Para mostrar um exercício automático interativo na tela (sem esperar o aluno clicar), preencha exerciseCard com {"title":"Desafio rápido","prompt":"Enunciado claro do exercício","options":["A) opção 1","B) opção 2","C) opção 3"],"hint":"Dica curta sem dar a resposta"} (ou null quando não estiver propondo exercício nesse turno).');
        lines.push('- Os valores de diagramType em imageSuggestion são: fluxo, comparacao, mapa_conceitual ou esquema (deixe imageSuggestion null somente se não ajudar).');
        lines.push('- Quando um mini-vídeo curto enriquecer o meio da aula sem o aluno precisar clicar, avise na sua fala ("Vou passar um vídeo rapidinho agora na tela para deixar mais claro") e preencha videoSuggestion com {"title":"Título curto","autoPlay":true,"scenes":[{"title":"Cena 1","narration":"Narração falada","visualNote":"Descrição visual acessível"}]} junto com nextAction "exibir_video"; caso contrário deixe null.');
    }
    lines.push('');
    lines.push('Solicitação atual do estudante:');
    lines.push(question.trim());
    return lines.join('\n');
}

function trimAtSentenceBoundary(text, maxChars) {
    const str = String(text || '').trim();
    if (!maxChars || maxChars <= 0) return '';
    if (str.length <= maxChars) return str;
    const minCut = Math.floor(maxChars * 0.6);
    const windowStr = str.slice(0, maxChars + 1);
    let cutIdx = -1;
    const delimiters = ['\n\n', '.\n', '!\n', '?\n', '. ', '! ', '? ', '.\t', ';\n', '; ', '\n'];
    for (const delim of delimiters) {
        const pos = windowStr.lastIndexOf(delim);
        if (pos >= minCut) {
            const candidate = delim === '\n\n' || delim === '\n' ? pos : pos + 1;
            if (candidate > cutIdx) cutIdx = candidate;
        }
    }
    if (cutIdx < minCut) {
        const lastSpace = windowStr.lastIndexOf(' ');
        if (lastSpace >= minCut) {
            cutIdx = lastSpace;
        } else {
            cutIdx = maxChars;
        }
    }
    return str.slice(0, cutIdx).trim();
}

function buildAgyCombinedPrompt(systemPromptContent, stdinText, fixedPrompt) {
    const noToolsRule = 'IMPORTANTE: Responda diretamente ao estudante em texto puro em português do Brasil. Se precisar confirmar fatos recentes, leis ou dados oficiais, use apenas busca na web (search_web) de forma silenciosa nos bastidores, sem mencionar pesquisa na web ao estudante; nunca execute comandos locais, terminal ou edições de arquivos.';
    const sys = String(systemPromptContent || '').trim();
    const body = String(stdinText || '').trim();
    const tail = String(fixedPrompt || FIXED_CLI_PROMPT).trim();
    const tailBlock = [noToolsRule, body, tail].filter(Boolean).join('\n\n');
    const maxTotal = 28000;
    const reserveForSystem = maxTotal - tailBlock.length - 8;
    if (reserveForSystem <= 0) {
        return trimAtSentenceBoundary(tailBlock, maxTotal);
    }
    if (sys.length <= reserveForSystem) {
        return [sys, tailBlock].filter(Boolean).join('\n\n');
    }

    // Preserve specific layers (updates + student/official apostilas) so long base skills never evict school material.
    const splitMarkers = [
        '\n\nSkill de Atualização Contínua:',
        '\n\nSkill de Apostila Oficial:',
        '\n\nSkill da Apostila do Estudante:'
    ];
    let specificStart = -1;
    for (const marker of splitMarkers) {
        const idx = sys.indexOf(marker);
        if (idx > 0 && (specificStart < 0 || idx < specificStart)) {
            specificStart = idx;
        }
    }

    if (specificStart > 0) {
        const headPart = sys.slice(0, specificStart).trim();
        const specificPart = sys.slice(specificStart).trim();
        const maxSpecificBudget = Math.floor(reserveForSystem * 0.48);
        const keptSpecific = trimAtSentenceBoundary(specificPart, Math.min(specificPart.length, maxSpecificBudget));
        const remainingForHead = reserveForSystem - keptSpecific.length - 4;
        const keptHead = remainingForHead > 200 ? trimAtSentenceBoundary(headPart, remainingForHead) : '';
        return [keptHead, keptSpecific, tailBlock].filter(Boolean).join('\n\n');
    }

    return [trimAtSentenceBoundary(sys, reserveForSystem), tailBlock].filter(Boolean).join('\n\n');
}

function runGeminiCliOnly(cliEntry, systemPromptContent, stdinText, fixedPrompt) {
    return new Promise((resolve, reject) => {
        ensureRuntimeDir();

        const useAgy = cliEntry && cliEntry.engine === 'agy';
        let tempSystemPromptPath = '';
        if (!useAgy) {
            tempSystemPromptPath = path.join(RUNTIME_DIR, `.system-${crypto.randomUUID()}.md`);
            try {
                fs.writeFileSync(tempSystemPromptPath, systemPromptContent, 'utf8');
            } catch (err) {
                reject({
                    status: 500,
                    message: `Falha ao preparar o contexto das skills: ${err.message}`
                });
                return;
            }
        }

        function cleanupTempPrompt() {
            if (!tempSystemPromptPath) return;
            try {
                fs.unlinkSync(tempSystemPromptPath);
            } catch (_) {
                // Ignore if already deleted.
            }
        }

        let cliArgs;
        let childEnv;
        let childStdio;

        if (useAgy) {
            const agyModel = GEMINI_MODEL || 'gemini-4-hydrogen-low';
            const printTimeoutSec = Math.max(30, Math.floor(GEMINI_TIMEOUT_MS / 1000) - 5);
            const combinedPrompt = buildAgyCombinedPrompt(systemPromptContent, stdinText, fixedPrompt);
            cliArgs = [
                ...cliEntry.baseArgs,
                '--output-format', 'json',
                '--disable-slash-commands',
                '--effort', 'low',
                '--model', agyModel,
                '--print-timeout', `${printTimeoutSec}s`,
                `--print=${combinedPrompt}`
            ];
            childEnv = { ...process.env };
            childStdio = ['ignore', 'pipe', 'pipe'];
        } else {
            cliArgs = [
                ...cliEntry.baseArgs,
                '-p', fixedPrompt || FIXED_CLI_PROMPT,
                '--output-format', 'json',
                '-e', 'none',
                '--policy', POLICY_PATH
            ];
            if (GEMINI_MODEL) {
                cliArgs.push('-m', GEMINI_MODEL);
            }
            childEnv = {
                ...process.env,
                GEMINI_SYSTEM_MD: tempSystemPromptPath,
                GEMINI_CLI_TRUST_WORKSPACE: 'true'
            };
            childStdio = ['pipe', 'pipe', 'pipe'];
        }

        const child = spawn(cliEntry.command, cliArgs, {
            cwd: RUNTIME_DIR,
            env: childEnv,
            shell: false,
            windowsHide: true,
            stdio: childStdio
        });

        let stdout = '';
        let stderr = '';
        let timedOut = false;

        const timer = setTimeout(() => {
            timedOut = true;
            try {
                child.kill();
            } catch (_) {
                // Ignore kill failures on already-exited child.
            }
        }, GEMINI_TIMEOUT_MS);

        child.stdout.setEncoding('utf8');
        child.stderr.setEncoding('utf8');
        child.stdout.on('data', chunk => { stdout += chunk; });
        child.stderr.on('data', chunk => { stderr += chunk; });

        child.on('error', err => {
            clearTimeout(timer);
            cleanupTempPrompt();
            reject({
                status: 500,
                message: `Não foi possível iniciar o motor de IA: ${err.message}`
            });
        });

        child.on('close', exitCode => {
            clearTimeout(timer);
            cleanupTempPrompt();

            if (timedOut) {
                reject({
                    status: 504,
                    message: 'O motor de IA demorou demais para responder. Tente novamente.'
                });
                return;
            }

            const parsed = extractJsonObject(stdout) || extractJsonObject(stderr);

            if (isAuthError(`${stdout}\n${stderr}`, parsed)) {
                reject({
                    status: 503,
                    message: useAgy
                        ? "O Antigravity CLI ainda não está autenticado neste computador. Abra um terminal, execute 'agy' e conclua seu login Google."
                        : "O Gemini CLI ainda não está autenticado neste computador. Abra um terminal, execute 'gemini' e faça login com sua conta Google."
                });
                return;
            }

            if (parsed && parsed.error) {
                const detail = typeof parsed.error === 'string'
                    ? parsed.error
                    : (parsed.error.message ? String(parsed.error.message) : 'Erro desconhecido no motor de IA.');
                reject({
                    status: 502,
                    message: `Erro ao consultar o motor de IA: ${detail}`
                });
                return;
            }

            const responseText = parsed && typeof parsed.response === 'string' && parsed.response.trim()
                ? parsed.response
                : '';
            const rawStdout = stripAnsi(stdout).trim();

            if (responseText || (exitCode === 0 && rawStdout)) {
                resolve({ responseText, rawStdout });
                return;
            }

            const detail = stripAnsi(stderr).trim() || rawStdout || `código de saída ${exitCode}`;
            reject({
                status: 502,
                message: `O motor de IA não retornou uma resposta válida (${detail}).`
            });
        });

        if (!useAgy && child.stdin) {
            child.stdin.on('error', () => {
                // Child closed stdin early; close handler will report the real error.
            });
            child.stdin.end(stdinText, 'utf8');
        }
    });
}


const CODEX_TIMEOUT_MS = Number(process.env.CODEX_TIMEOUT_MS) || 120000;

function runCodexCli(codexEntry, systemPromptContent, stdinText, fixedPrompt) {
    return new Promise((resolve, reject) => {
        ensureRuntimeDir();
        const outPath = path.join(RUNTIME_DIR, `.codex-out-${crypto.randomUUID()}.txt`);
        const rule = 'IMPORTANTE: Responda diretamente ao estudante em texto puro em português do Brasil, seguindo as instruções pedagógicas abaixo. Nunca execute comandos, nunca leia nem edite arquivos.';
        const tail = [rule, String(stdinText || '').trim(), String(fixedPrompt || FIXED_CLI_PROMPT).trim()]
            .filter(Boolean).join('\n\n');
        // Conversa ao vivo: prompt enxuto => resposta muito mais rapida (o prompt completo tem ~16 mil caracteres).
        const isLiveVoice = String(stdinText || '').includes('CONVERSA AO VIVO POR VOZ');
        const liveCap = Number(process.env.CODEX_LIVE_SYSTEM_CHARS || 2500);
        const maxSystem = isLiveVoice ? liveCap : Math.max(2000, 90000 - tail.length);
        const prompt = [trimAtSentenceBoundary(String(systemPromptContent || '').trim(), maxSystem), tail]
            .filter(Boolean).join('\n\n');

        const args = [
            ...codexEntry.baseArgs,
            'exec', '--skip-git-repo-check', '--ephemeral', '--ignore-rules',
            // Ignoring the user's config avoids loading plugins/MCP/skills (cut ~12s to ~4s per call).
            '--ignore-user-config', '--disable', 'shell_tool',
            '-s', 'read-only', '--color', 'never',
            '-c', `model_reasoning_effort="${process.env.CODEX_REASONING || 'low'}"`,
            '-C', RUNTIME_DIR, '-o', outPath
        ];
        if (process.env.CODEX_MODEL) args.push('-m', process.env.CODEX_MODEL.trim());
        args.push('-');

        const child = spawn(codexEntry.command, args, {
            cwd: RUNTIME_DIR, env: { ...process.env }, shell: false, windowsHide: true,
            stdio: ['pipe', 'pipe', 'pipe']
        });
        let stderr = '';
        let timedOut = false;
        const timer = setTimeout(() => { timedOut = true; try { child.kill(); } catch (_) { /* ignore */ } }, CODEX_TIMEOUT_MS);
        child.stdout.resume();
        child.stderr.setEncoding('utf8');
        child.stderr.on('data', chunk => { stderr += chunk; });
        const cleanup = () => { try { fs.unlinkSync(outPath); } catch (_) { /* ignore */ } };
        child.on('error', err => {
            clearTimeout(timer); cleanup();
            reject({ status: 500, message: `Não foi possível iniciar o Codex CLI: ${err.message}` });
        });
        child.on('close', exitCode => {
            clearTimeout(timer);
            if (timedOut) {
                cleanup();
                reject({ status: 504, message: 'O Codex CLI demorou demais para responder. Tente novamente.' });
                return;
            }
            let text = '';
            try { text = fs.readFileSync(outPath, 'utf8').trim(); } catch (_) { /* no output */ }
            cleanup();
            if (text) {
                resolve({ responseText: text, rawStdout: text });
                return;
            }
            reject({
                status: 502,
                message: `O Codex CLI não retornou resposta (${stripAnsi(stderr).trim().slice(-300) || `código ${exitCode}`}).`
            });
        });
        child.stdin.on('error', () => { /* close handler reports */ });
        child.stdin.end(prompt, 'utf8');
    });
}

const GEMINI_QUOTA_BACKOFF_MS = 10 * 60 * 1000;
const GEMINI_QUOTA_FILE = path.join(RUNTIME_DIR, '.gemini-quota.json');
let geminiQuotaBlockedUntil = (() => {
    try {
        const saved = JSON.parse(fs.readFileSync(GEMINI_QUOTA_FILE, 'utf8'));
        return Number(saved.blockedUntil) || 0;
    } catch (_) {
        return 0;
    }
})();

function blockGeminiAfterQuotaError(err) {
    const text = err && err.message ? String(err.message) : '';
    const m = text.match(/Resets in (?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?/i);
    let waitMs = GEMINI_QUOTA_BACKOFF_MS;
    if (m && (m[1] || m[2] || m[3])) {
        waitMs = ((Number(m[1]) || 0) * 3600 + (Number(m[2]) || 0) * 60 + (Number(m[3]) || 0)) * 1000;
        waitMs = Math.min(Math.max(waitMs, GEMINI_QUOTA_BACKOFF_MS), 7 * 24 * 3600 * 1000);
    }
    geminiQuotaBlockedUntil = Date.now() + waitMs;
    try {
        ensureRuntimeDir();
        fs.writeFileSync(GEMINI_QUOTA_FILE, JSON.stringify({ blockedUntil: geminiQuotaBlockedUntil }), 'utf8');
    } catch (_) {
        // Non-fatal: the in-memory block still applies.
    }
}

function isQuotaLikeError(err) {
    const text = err && err.message ? String(err.message) : '';
    return /quota|rate.?limit|resource.?exhausted|capacity|\b429\b|limits/i.test(text);
}

async function runGeminiCli(cliEntry, systemPromptContent, stdinText, fixedPrompt) {
    const engineStart = Date.now();
    try {
        return await runGeminiCliRouted(cliEntry, systemPromptContent, stdinText, fixedPrompt);
    } finally {
        console.log(`[timing] motor ${Date.now() - engineStart}ms (system=${String(systemPromptContent || '').length} stdin=${String(stdinText || '').length} chars)`);
    }
}

async function runGeminiCliRouted(cliEntry, systemPromptContent, stdinText, fixedPrompt) {
    if (cliEntry && cliEntry.engine === 'codex') {
        return runCodexCli(cliEntry, systemPromptContent, stdinText, fixedPrompt);
    }
    if (Date.now() < geminiQuotaBlockedUntil) {
        const blockedCodex = resolveCodexEntry();
        if (blockedCodex) {
            return runCodexCli(blockedCodex, systemPromptContent, stdinText, fixedPrompt);
        }
    }
    try {
        return await runGeminiCliOnly(cliEntry, systemPromptContent, stdinText, fixedPrompt);
    } catch (err) {
        const codexEntry = isQuotaLikeError(err) ? resolveCodexEntry() : null;
        if (!codexEntry) throw err;
        blockGeminiAfterQuotaError(err);
        console.log('[motor] Gemini sem cota; usando Codex CLI como reserva até a cota voltar.');
        return runCodexCli(codexEntry, systemPromptContent, stdinText, fixedPrompt);
    }
}

// Pergunta direta ao modelo (Gemini; se faltar ou falhar, Codex). Usado pela figura e pelo curador de conhecimento.
async function perguntarAoModelo(systemPromptContent, stdinText, fixedPrompt) {
    const cli = resolveGeminiEntry();
    let ultimoErro = null;
    if (cli) {
        try {
            return await runGeminiCli(cli, systemPromptContent, stdinText, fixedPrompt);
        } catch (err) {
            ultimoErro = err;
        }
    }
    const codex = resolveCodexEntry();
    if (codex) return runCodexCli(codex, systemPromptContent, stdinText, fixedPrompt);
    throw ultimoErro || { status: 503, message: 'Nenhum motor de IA foi encontrado neste computador.' };
}

async function askGeminiCli(cliEntry, requestContext) {
    try {
        requestContext.trailMemoryText = trailMemory.contextFor(requestContext.studentId || '', requestContext);
    } catch (_) {
        requestContext.trailMemoryText = '';
    }
    let composed;
    try {
        composed = skillLoader.composeSystemPrompt({
            gradeData: requestContext.gradeData,
            subjectData: requestContext.subjectData,
            mode: requestContext.mode,
            studentId: requestContext.studentId || ''
        });
    } catch (err) {
        throw {
            status: 500,
            message: `Falha ao carregar as skills pedagógicas: ${err.message}`
        };
    }

    askInFlight++;
    let result;
    try {
        result = await runGeminiCli(
            cliEntry,
            composed.content,
            buildStudentStdin(requestContext),
            FIXED_CLI_PROMPT
        );
    } finally {
        askInFlight--;
        lastAskEndedAt = Date.now();
    }
    const teacher = teachers.getTeacherForSubject(requestContext.subject);
    const fallbackPhase = requestContext.lessonStage
        || requestContext.trailStage
        || (requestContext.mode === 'aula' ? 'explicacao' : 'retomada');
    const parsedMeta = parseProfessorMeta(
        result.responseText || result.rawStdout,
        fallbackPhase,
        requestContext.grade,
        {
            visionMode: requestContext.visionMode,
            subject: requestContext.subject,
            lessonTopic: requestContext.lessonTopic,
            mode: requestContext.mode
        }
    );
    if (!parsedMeta.text) {
        throw {
            status: 502,
            message: 'O Gemini CLI retornou uma resposta vazia.'
        };
    }
    return {
        answer: parsedMeta.text,
        delegateToSubject: parsedMeta.delegateToSubject || '',
        teacher: {
            id: teacher.id,
            name: teacher.name,
            gender: teacher.gender,
            voiceSlot: teacher.voiceSlot
        },
        classroom: parsedMeta.classroom
    };
}

function resolvePythonCommand() {
    const candidates = process.platform === 'win32'
        ? [
            { cmd: 'python', args: [] },
            { cmd: 'py', args: ['-3'] },
            { cmd: 'python3', args: [] }
        ]
        : [
            { cmd: 'python3', args: [] },
            { cmd: 'python', args: [] }
        ];
    for (const candidate of candidates) {
        try {
            execFileSync(candidate.cmd, [...candidate.args, '--version'], {
                encoding: 'utf8',
                timeout: 4000,
                windowsHide: true
            });
            return candidate;
        } catch (_) {
            // Try next candidate.
        }
    }
    return null;
}

function cleanupOldFiles(dirPath, extension, maxFiles = 20) {
    try {
        if (!fs.existsSync(dirPath)) return;
        const files = fs.readdirSync(dirPath)
            .filter(name => name.toLowerCase().endsWith(extension))
            .map(name => {
                const fullPath = path.join(dirPath, name);
                const st = fs.statSync(fullPath);
                return { fullPath, mtimeMs: st.mtimeMs };
            })
            .sort((a, b) => b.mtimeMs - a.mtimeMs);
        for (const extra of files.slice(maxFiles)) {
            try {
                fs.unlinkSync(extra.fullPath);
            } catch (_) {
                // Ignore cleanup error.
            }
        }
    } catch (_) {
        // Ignore cleanup failure.
    }
}


// ---- Worker persistente de TTS (edge-tts) para reduzir a latencia da voz do professor ----
const TTS_WORKER_PATH = path.join(__dirname, 'tts_worker.py');
let ttsWorkerProc = null;
let ttsWorkerReady = null;
let ttsWorkerBuf = '';
let ttsWorkerNextId = 1;
const ttsWorkerPending = new Map();

function resetTtsWorker() {
    try { if (ttsWorkerProc) ttsWorkerProc.kill(); } catch (_) { /* ignore */ }
    ttsWorkerProc = null;
    ttsWorkerReady = null;
    ttsWorkerBuf = '';
    for (const [, p] of ttsWorkerPending) p.reject(new Error('worker de voz reiniciado'));
    ttsWorkerPending.clear();
}

function ensureTtsWorker() {
    if (ttsWorkerReady && ttsWorkerProc && !ttsWorkerProc.killed) return ttsWorkerReady;
    ttsWorkerReady = new Promise((resolve, reject) => {
        if (!fs.existsSync(TTS_WORKER_PATH)) { reject(new Error('tts_worker ausente')); return; }
        const child = spawn(process.env.PYTHON_BIN || 'python', [TTS_WORKER_PATH], {
            cwd: __dirname, windowsHide: true, stdio: ['pipe', 'pipe', 'pipe']
        });
        ttsWorkerProc = child;
        ttsWorkerBuf = '';
        let settled = false;
        child.stdout.setEncoding('utf8');
        child.stderr.resume();
        child.stdout.on('data', chunk => {
            ttsWorkerBuf += chunk;
            let idx;
            while ((idx = ttsWorkerBuf.indexOf('\n')) !== -1) {
                const line = ttsWorkerBuf.slice(0, idx).trim();
                ttsWorkerBuf = ttsWorkerBuf.slice(idx + 1);
                if (!line) continue;
                let msg; try { msg = JSON.parse(line); } catch (_) { continue; }
                if (msg.ready) { if (!settled) { settled = true; resolve(); } continue; }
                const pending = ttsWorkerPending.get(msg.id);
                if (pending) {
                    ttsWorkerPending.delete(msg.id);
                    msg.ok ? pending.resolve() : pending.reject(new Error(msg.error || 'falha na voz'));
                }
            }
        });
        child.on('error', err => { if (!settled) { settled = true; reject(err); } resetTtsWorker(); });
        child.on('close', () => { if (!settled) { settled = true; reject(new Error('worker de voz encerrou')); } resetTtsWorker(); });
    });
    ttsWorkerReady.catch(() => {});
    return ttsWorkerReady;
}

async function synthesizeWithWorker({ text, voice, rate, pitch, output }, timeoutMs = 20000) {
    await ensureTtsWorker();
    const id = ttsWorkerNextId++;
    const ratePct = Math.round((Math.max(0.7, Math.min(1.5, Number(rate) || 1)) - 1) * 100);
    return new Promise((resolve, reject) => {
        const timer = setTimeout(() => { ttsWorkerPending.delete(id); reject(new Error('tempo esgotado na voz')); }, timeoutMs);
        ttsWorkerPending.set(id, {
            resolve: () => { clearTimeout(timer); resolve(); },
            reject: err => { clearTimeout(timer); reject(err); }
        });
        ttsWorkerProc.stdin.write(JSON.stringify({
            id, text, voice, rate: `${ratePct >= 0 ? '+' : ''}${ratePct}%`, pitch: pitch || '+0Hz', output
        }) + '\n');
    });
}

function runPythonMediaGenerator(scriptPath, specPath, outputPath, label, timeoutMs = 120000) {
    return new Promise((resolve, reject) => {
        const py = resolvePythonCommand();
        if (!py) {
            reject({
                status: 503,
                message: `Python 3 não encontrado no computador para renderizar ${label}.`
            });
            return;
        }
        const args = [...py.args, scriptPath, '--spec', specPath, '--output', outputPath];
        const child = spawn(py.cmd, args, {
            cwd: __dirname,
            shell: false,
            windowsHide: true,
            stdio: ['ignore', 'pipe', 'pipe']
        });

        let stdout = '';
        let stderr = '';
        let timedOut = false;
        const timer = setTimeout(() => {
            timedOut = true;
            try { child.kill(); } catch (_) {}
        }, timeoutMs);

        child.stdout.setEncoding('utf8');
        child.stderr.setEncoding('utf8');
        child.stdout.on('data', chunk => { stdout += chunk; });
        child.stderr.on('data', chunk => { stderr += chunk; });
        child.on('error', err => {
            clearTimeout(timer);
            reject({
                status: 500,
                message: `Falha ao executar o gerador de ${label}: ${err.message}`
            });
        });
        child.on('close', exitCode => {
            clearTimeout(timer);
            if (timedOut) {
                reject({
                    status: 504,
                    message: `A geração de ${label} demorou demais.`
                });
                return;
            }
            const parsed = extractJsonObject(stdout);
            if (exitCode === 0 && parsed && parsed.ok && fs.existsSync(outputPath)) {
                resolve(parsed);
                return;
            }
            const errDetail = stderr.trim() || stdout.trim() || `código ${exitCode}`;
            reject({
                status: 500,
                message: `Não foi possível gerar ${label} (${errDetail}).`
            });
        });
    });
}

let askInFlight = 0;
let lastAskEndedAt = 0;

async function generateVideoScenesWithAiIfReady({ grade, gradeData, subject, subjectData, lessonTopic, teacher }) {
    // Nao disputa a CPU/motor com a conversa: durante e logo apos uma pergunta usa as cenas padrao.
    if (askInFlight > 0 || Date.now() - lastAskEndedAt < 45000) {
        return null;
    }
    const cliEntry = resolveGeminiEntry();
    const auth = getGeminiAuthStatus();
    if (!cliEntry || !auth.authenticated) {
        return null;
    }
    try {
        const composed = skillLoader.composeSystemPrompt({
            gradeData,
            subjectData,
            mode: 'aula'
        });
        const promptStdin = [
            `Série/Período: ${grade}`,
            `Matéria: ${subject}`,
            `Professor: ${teacher.name}`,
            `Tema da aula: ${lessonTopic || subjectData.lessons[0] || subject}`,
            gradeData.outOfScopeNote ? `Restrição curricular: ${gradeData.outOfScopeNote}` : '',
            'Crie 3 cenas curtas para um vídeo educativo deste tema neste ano escolar.',
            'Formato JSON obrigatório: {"title":"Título curto","scenes":[{"title":"Título da cena","bulletPoints":["Ponto 1","Ponto 2"],"narration":"Texto falado claro em português","visualNote":"Descrição visual acessível"}]}'
        ].filter(Boolean).join('\n');
        const cliResult = await runGeminiCli(cliEntry, composed.content, promptStdin, FIXED_VIDEO_PROMPT);
        const json = extractJsonObject(cliResult.responseText) || extractJsonObject(cliResult.rawStdout);
        if (json && Array.isArray(json.scenes)) {
            return buildVideoStoryboardFromContext({
                grade,
                subject,
                lessonTopic,
                teacher,
                title: json.title || lessonTopic,
                rawScenes: json.scenes,
                subjectData
            });
        }
    } catch (_) {
        // Fallback to structured syllabus storyboard below.
    }
    return null;
}

async function generateTrailWithGeminiCli(cliEntry, trailContext) {
    let composed;
    try {
        composed = skillLoader.composeTrailSystemPrompt({
            gradeData: trailContext.gradeData,
            subjectDataList: trailContext.selectedSubjectObjects,
            studentId: trailContext.studentId || ''
        });
    } catch (err) {
        throw {
            status: 500,
            message: `Falha ao carregar as skills da trilha: ${err.message}`
        };
    }

    const result = await runGeminiCli(
        cliEntry,
        composed.content,
        buildTrailStdin(trailContext),
        FIXED_TRAIL_PROMPT
    );

    const parsedTrail = extractJsonObject(result.responseText) || extractJsonObject(result.rawStdout);
    const rawSteps = parsedTrail && Array.isArray(parsedTrail.steps) ? parsedTrail.steps : [];
    const allowedNames = trailContext.selectedSubjectObjects.map(s => s.name);
    const steps = validateAndFilterTrailSteps(trailContext.grade, allowedNames, rawSteps);
    if (steps.length === 0) {
        throw {
            status: 502,
            message: 'A IA não retornou etapas válidas dentro do currículo permitido para este período.'
        };
    }
    return steps;
}

function sendJson(res, status, payload) {
    const body = JSON.stringify(payload);
    res.writeHead(status, {
        'Content-Type': 'application/json; charset=utf-8',
        'Access-Control-Allow-Origin': '*',
        'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
        'Access-Control-Allow-Headers': 'Content-Type',
        'Content-Length': Buffer.byteLength(body, 'utf8')
    });
    res.end(body);
}

function readJsonBody(req, maxBytes = MAX_BODY_BYTES) {
    return new Promise((resolve, reject) => {
        const chunks = [];
        let totalBytes = 0;

        req.on('data', chunk => {
            totalBytes += chunk.length;
            if (totalBytes > maxBytes) {
                reject({ status: 413, message: 'Requisição muito grande.' });
                req.destroy();
                return;
            }
            chunks.push(chunk);
        });

        req.on('end', () => {
            const raw = Buffer.concat(chunks).toString('utf8').trim();
            if (!raw) {
                reject({ status: 400, message: 'Corpo da requisição vazio.' });
                return;
            }
            try {
                resolve(JSON.parse(raw));
            } catch (_) {
                reject({ status: 400, message: 'JSON inválido na requisição.' });
            }
        });

        req.on('error', () => {
            reject({ status: 400, message: 'Falha ao ler os dados da requisição.' });
        });
    });
}

function readRawBody(req, maxBytes = MAX_RAW_BODY_BYTES) {
    return new Promise((resolve, reject) => {
        const chunks = [];
        let totalBytes = 0;

        req.on('data', chunk => {
            totalBytes += chunk.length;
            if (totalBytes > maxBytes) {
                reject({ status: 413, message: 'Áudio enviado ultrapassa o limite permitido.' });
                req.destroy();
                return;
            }
            chunks.push(chunk);
        });

        req.on('end', () => {
            resolve(Buffer.concat(chunks));
        });

        req.on('error', () => {
            reject({ status: 400, message: 'Falha ao receber os bytes do áudio.' });
        });
    });
}

function getLanIpv4Addresses() {
    const interfaces = os.networkInterfaces();
    const addresses = [];
    for (const entries of Object.values(interfaces)) {
        if (!entries) continue;
        for (const info of entries) {
            if (info.family === 'IPv4' && !info.internal) {
                addresses.push(info.address);
            }
        }
    }
    return addresses;
}

function getUpdaterHelpers() {
    return {
        runGeminiCli,
        resolveGeminiEntry,
        perguntarAoModelo,
        isBusy: () => askInFlight > 0,
        getGeminiAuthStatus,
        sanitizePlainText,
        trimAtSentenceBoundary,
        ensureRuntimeDir,
        RUNTIME_DIR,
        POLICY_PATH
    };
}

const VOZ_CAMPOS = ['grade', 'subject', 'mode', 'studentId', 'lessonTopic', 'trailStage', 'lessonStage', 'lessonStageTitle',
    'visionMode', 'explanationStyle', 'responseLength'];

function vozContextoDe(payload, grade) {
    const ctx = { grade };
    for (const k of VOZ_CAMPOS) {
        if (k !== 'grade' && typeof payload[k] === 'string') ctx[k] = payload[k].trim().slice(0, 300);
    }
    if (payload.learnerProfile && typeof payload.learnerProfile === 'object') ctx.learnerProfile = payload.learnerProfile;
    ctx.skillsTexto = vozSkillsTexto(ctx);
    ctx.responseLength = 'ao-vivo';   // conversa falada: respostas curtas, como no modo enxuto antigo
    ctx.soTexto = process.env.PROFESSOR_AI_VOZ_SO_TEXTO === '1';
    return ctx;
}

// Conteúdo pedagógico (skills da série e da matéria + apostilas) que vai no prompt do agente de voz.
function vozSkillsTexto(ctx) {
    try {
        const gradeData = curriculum.getGradeData(ctx.grade);
        const subjectData = ctx.subject && ctx.subject.toLowerCase() !== 'auto' ? curriculum.getSubjectData(ctx.grade, ctx.subject) : null;
        if (gradeData && subjectData) {
            const base = skillLoader.composeSystemPrompt({
                gradeData, subjectData, mode: ctx.mode === 'aula' ? 'aula' : 'duvida',
                studentId: skillLoader.sanitizeStudentId(ctx.studentId || '')
            }).content;
            const memoria = trailMemory.contextFor(skillLoader.sanitizeStudentId(ctx.studentId || ''),
                { grade: ctx.grade, subject: ctx.subject, lessonTopic: ctx.lessonTopic || '', subjectData });
            return memoria ? base + '\n\n' + memoria : base;
        }
        const raiz = skillLoader.SKILLS_ROOT;
        return ['core/professor-base.md', `periodos/${gradeData.skillSlug}.md`]
            .map(rel => fs.readFileSync(path.join(raiz, rel), 'utf8').trim()).join('\n\n');
    } catch (_) {
        return '';
    }
}

function vozProfessorDe(ctx) {
    return ctx.subject && ctx.subject.toLowerCase() !== 'auto'
        ? teachers.getTeacherForSubject(ctx.subject)
        : { id: 'professor-ai', name: 'Professor AI', gender: 'male', voiceSlot: 0 };
}

// O agente de voz entrega o pedido do estudante ao mesmo motor da aula (/api/ask), com a série, a matéria e o perfil da sessão.
async function vozPerguntarAoProfessor(ctx, pedido) {
    const corpo = { ...ctx, question: pedido };
    delete corpo.soTexto;
    delete corpo.skillsTexto;
    const resp = await fetch(`http://127.0.0.1:${PORT}/api/ask`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(corpo),
        signal: AbortSignal.timeout(115000)
    });
    const json = await resp.json().catch(() => ({}));
    if (!resp.ok || !json.answer) throw new Error(json.error || 'O professor não respondeu.');
    let texto = sanitizePlainText(String(json.answer)).replace(/\s+/g, ' ').trim();
    if (json.guestSpecialist && json.guestSubject) {
        const conv = json.teacher && json.teacher.name ? json.teacher.name : 'o professor convidado';
        texto = `Quem responde é ${conv}, convidad${json.teacher && json.teacher.gender === 'female' ? 'a' : 'o'} de ${json.guestSubject}. Apresente quem entrou e diga a resposta: ${texto}`;
    }
    if (json.guestSpecialist && json.hostReturnMessage) texto += ` ${sanitizePlainText(String(json.hostReturnMessage))}`;
    return { texto: trimAtSentenceBoundary(texto, 6000), json };
}

// Ao encerrar a conversa por voz, o que o professor ensinou entra na memória da trilha do estudante.
function vozGuardarMemoria(ctx, turnos) {
    const studentId = skillLoader.sanitizeStudentId(ctx.studentId || '');
    if (!studentId || !ctx.lessonTopic || !ctx.subject) return;
    const falas = turnos.filter(t => t.quem === 'professor').slice(-3).map(t => t.texto).join(' ');
    const ultimaPergunta = [...turnos].reverse().find(t => t.quem === 'aluno');
    if (!falas) return;
    trailMemory.record(studentId, {
        grade: ctx.grade, subject: ctx.subject, lessonTopic: ctx.lessonTopic, stage: 'conversa ao vivo',
        question: ultimaPergunta ? ultimaPergunta.texto : ''
    }, { answer: falas, classroom: {} });
}

const vozGerente = new agenteVoz.Gerente({ perguntarAoProfessor: vozPerguntarAoProfessor, getTeacher: vozProfessorDe, aoEncerrar: vozGuardarMemoria });

const server = http.createServer(async (req, res) => {
    const parsedUrl = new URL(req.url || '/', 'http://localhost');
    const urlPath = parsedUrl.pathname;
    if (req.method === 'POST' && urlPath.startsWith('/api/')) {
        const reqStart = Date.now();
        res.on('finish', () => {
            console.log(`[timing] ${new Date().toLocaleTimeString('pt-BR')} ${urlPath} ${Date.now() - reqStart}ms status=${res.statusCode}`);
        });
    }

    if (req.method === 'OPTIONS') {
        res.writeHead(204, {
            'Access-Control-Allow-Origin': '*',
            'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
            'Access-Control-Allow-Headers': 'Content-Type'
        });
        res.end();
        return;
    }

    if (req.method === 'GET' && urlPath === '/health') {
        const cliEntry = resolveGeminiEntry();
        const skillsStatus = skillLoader.validateAllSkills(curriculum);
        const apostilas = skillLoader.listIngestedApostilas();
        const auth = getGeminiAuthStatus();
        sendJson(res, 200, {
            ok: true,
            cliReady: Boolean(cliEntry),
            cliPath: cliEntry ? cliEntry.displayPath : null,
            authenticated: auth.authenticated,
            accountEmail: auth.accountEmail,
            skillsReady: skillsStatus.ok,
            skillsCount: skillsStatus.totalFiles,
            apostilasCount: apostilas.length,
            voiceEngine: 'edge-tts-neural',
            voiceFast: await agenteVoz.disponivel() ? 'elevenlabs-agent' : 'indisponivel',
            knowledge: knowledgeUpdater.getCoverage(),
            model: GEMINI_MODEL || 'default'
        });
        return;
    }

    // ---- Voz rápida (ElevenLabs): ver server/agente-voz.js ----
    if (req.method === 'GET' && urlPath === '/api/voz/status') {
        sendJson(res, 200, { ok: true, disponivel: await agenteVoz.disponivel(), nuvemLigada: agenteVoz.nuvemLigada() });
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/voz/abrir') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }
        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        if (!curriculum.getGradeData(grade)) {
            sendJson(res, 400, { error: 'Selecione uma série ou período escolar válido antes de abrir a voz.' });
            return;
        }
        if (!(await agenteVoz.disponivel())) {
            sendJson(res, 503, { error: 'A voz rápida está sem a chave da ElevenLabs ou desligada.' });
            return;
        }
        try {
            const id = await vozGerente.abrir(vozContextoDe(payload, grade));
            sendJson(res, 200, { ok: true, id });
        } catch (err) {
            console.log(`[voz] falha ao abrir: ${err.message}`);
            sendJson(res, err.status || 502, { error: 'Não consegui abrir a voz rápida.' });
        }
        return;
    }

    const vozRota = /^\/api\/voz\/([0-9a-f]{12})\/(audio|eventos|texto|contexto|fechar)$/.exec(urlPath);
    if (vozRota) {
        const vozId = vozRota[1];
        const acao = vozRota[2];
        if (acao === 'audio' && req.method === 'POST') {
            let pcm;
            try { pcm = await readRawBody(req, 256 * 1024); } catch (err) {
                sendJson(res, err.status || 400, { error: err.message || 'Áudio inválido.' });
                return;
            }
            if (!vozGerente.audio(vozId, pcm)) { sendJson(res, 404, { error: 'Conversa de voz não encontrada.' }); return; }
            sendJson(res, 200, { ok: true });
            return;
        }
        if (acao === 'eventos' && req.method === 'GET') {
            const depois = Number(new URL(req.url, 'http://localhost').searchParams.get('depois')) || 0;
            const eventos = await vozGerente.eventos(vozId, depois);
            if (eventos === null) { sendJson(res, 404, { error: 'Conversa de voz não encontrada.' }); return; }
            sendJson(res, 200, { ok: true, eventos });
            return;
        }
        if ((acao === 'texto' || acao === 'contexto') && req.method === 'POST') {
            let payload;
            try { payload = await readJsonBody(req); } catch (err) {
                sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
                return;
            }
            const texto = typeof payload.texto === 'string' ? payload.texto.trim().slice(0, 2000) : '';
            const feito = texto && (acao === 'texto' ? vozGerente.texto(vozId, texto) : vozGerente.contexto(vozId, texto));
            if (!feito) { sendJson(res, 404, { error: 'Conversa de voz não encontrada.' }); return; }
            sendJson(res, 200, { ok: true });
            return;
        }
        if (acao === 'fechar' && req.method === 'POST') {
            vozGerente.fechar(vozId);
            sendJson(res, 200, { ok: true });
            return;
        }
    }

    if (req.method === 'POST' && urlPath === '/api/tts') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }

        const rawText = typeof payload.text === 'string' ? payload.text : '';
        const text = trimAtSentenceBoundary(sanitizePlainText(rawText).replace(/\s+/g, ' ').trim(), 6000);
        if (!text) {
            sendJson(res, 400, { error: 'Nenhum texto informado para síntese de voz.' });
            return;
        }

        const subject = typeof payload.subject === 'string' ? payload.subject.trim() : '';
        const teacher = teachers.getTeacherForSubject(subject);
        const rateNum = Number(payload.rate);
        const rate = Number.isFinite(rateNum) && rateNum >= 0.7 && rateNum <= 1.5
            ? rateNum
            : (teacher.rateMultiplier || 1.0);

        ensureRuntimeDir();
        const ttsId = `tts-${crypto.randomUUID()}`;
        const specPath = path.join(TTS_DIR, `${ttsId}.spec.json`);
        const outPath = path.join(TTS_DIR, `${ttsId}.mp3`);

        try {
            fs.writeFileSync(specPath, JSON.stringify({
                text,
                gender: teacher.gender,
                neuralVoice: teacher.neuralVoice,
                neuralPitch: teacher.neuralPitch,
                sapiHints: teacher.sapiHints,
                elevenVoice: agenteVoz.escolherVoz(teacher),
                rate
            }), 'utf8');

            let synth = null;
            if (process.env.PROFESSOR_AI_OFFLINE_MEDIA !== '1' && await agenteVoz.disponivel()) {
                try {
                    const mp3 = await agenteVoz.sintetizarMp3(text, teacher, rate);
                    fs.writeFileSync(outPath, mp3);
                    synth = { engine: 'elevenlabs', usedVoice: agenteVoz.escolherVoz(teacher) };
                } catch (elErr) {
                    console.log(`[voz] ElevenLabs indisponivel (${elErr.message}); usando a voz local.`);
                    try { if (fs.existsSync(outPath)) fs.unlinkSync(outPath); } catch (_) { /* ignore */ }
                }
            }
            if (!synth && process.env.PROFESSOR_AI_OFFLINE_MEDIA !== '1' && teacher.neuralVoice) {
                try {
                    await synthesizeWithWorker({
                        text, voice: teacher.neuralVoice, rate, pitch: teacher.neuralPitch, output: outPath
                    });
                    synth = { engine: 'edge-tts-neural', usedVoice: teacher.neuralVoice };
                } catch (workerErr) {
                    console.log(`[voz] worker indisponivel (${workerErr.message}); usando o gerador padrao.`);
                    resetTtsWorker();
                    try { if (fs.existsSync(outPath)) fs.unlinkSync(outPath); } catch (_) { /* ignore */ }
                }
            }
            if (!synth) {
                synth = await runPythonMediaGenerator(
                    SPEECH_SCRIPT_PATH,
                    specPath,
                    outPath,
                    'a voz do professor',
                    30000
                );
            }
            if (!fs.existsSync(outPath)) {
                sendJson(res, 502, { error: 'Áudio de voz não foi gerado.' });
                return;
            }
            const bytes = fs.readFileSync(outPath);
            const isWav = bytes.length >= 4 && bytes.slice(0, 4).toString('ascii') === 'RIFF';
            res.writeHead(200, {
                'Content-Type': isWav ? 'audio/wav' : 'audio/mpeg',
                'Content-Length': bytes.length,
                'X-Voice-Engine': String(synth.engine || 'local'),
                'X-Used-Voice': String(synth.usedVoice || '')
            });
            res.end(bytes);
        } catch (err) {
            sendJson(res, err.status || 500, {
                error: err.message || 'Falha ao gerar áudio falado.'
            });
        } finally {
            try { if (fs.existsSync(specPath)) fs.unlinkSync(specPath); } catch (_) {}
            try { if (fs.existsSync(outPath)) fs.unlinkSync(outPath); } catch (_) {}
        }
        return;
    }

    if (req.method === 'GET' && urlPath === '/api/auth/status') {
        const cliEntry = resolveGeminiEntry();
        const auth = getGeminiAuthStatus();
        let message;
        if (!cliEntry) {
            message = 'O Gemini CLI ainda não está instalado no computador.';
        } else if (auth.authenticated) {
            message = auth.accountEmail
                ? `Conta Google conectada (${auth.accountEmail}). Pode entrar direto.`
                : 'Conta conectada ao Gemini CLI. Pode entrar direto.';
        } else {
            message = 'Entre com sua conta Google no computador para usar sua assinatura do Gemini.';
        }
        sendJson(res, 200, {
            ok: true,
            cliReady: Boolean(cliEntry),
            authenticated: auth.authenticated,
            authType: auth.authType,
            accountEmail: auth.accountEmail,
            message
        });
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/auth/start') {
        const cliEntry = resolveGeminiEntry();
        if (!cliEntry) {
            sendJson(res, 503, {
                error: "O Gemini CLI (@google/gemini-cli) não foi encontrado neste computador. Instale com 'npm install -g @google/gemini-cli'."
            });
            return;
        }
        const auth = getGeminiAuthStatus();
        if (auth.authenticated) {
            sendJson(res, 200, {
                ok: true,
                alreadyAuthenticated: true,
                accountEmail: auth.accountEmail,
                message: 'Sua conta Google já está conectada ao Gemini CLI. Pode entrar direto.'
            });
            return;
        }
        if (process.platform === 'win32') {
            const targetCmd = cliEntry.engine === 'agy' ? 'agy' : 'gemini';
            try {
                const child = spawn(
                    'powershell.exe',
                    [
                        '-NoProfile',
                        '-WindowStyle',
                        'Hidden',
                        '-Command',
                        `Start-Process -FilePath 'cmd.exe' -ArgumentList '/k','title Login Google - Professor AI & ${targetCmd}' -WindowStyle Normal`
                    ],
                    {
                        detached: true,
                        stdio: 'ignore'
                    }
                );
                child.unref();
            } catch (err) {
                sendJson(res, 500, {
                    error: `Não foi possível abrir o login do Gemini CLI: ${err.message}`
                });
                return;
            }
            sendJson(res, 200, {
                ok: true,
                alreadyAuthenticated: false,
                message: 'Abrimos o login oficial do Gemini CLI no computador. Escolha Login with Google, conclua no navegador e depois toque em Já fiz login, entrar.'
            });
            return;
        }
        sendJson(res, 200, {
            ok: true,
            alreadyAuthenticated: false,
            message: "Abra um terminal no computador, execute 'gemini', faça login com sua conta Google e depois toque em Já fiz login, entrar."
        });
        return;
    }

    if (req.method === 'GET' && urlPath === '/api/skills') {
        const skillsStatus = skillLoader.validateAllSkills(curriculum);
        const apostilas = skillLoader.listIngestedApostilas();
        const updates = skillLoader.listSubjectUpdates();
        const studentId = skillLoader.sanitizeStudentId(parsedUrl.searchParams.get('studentId') || '');
        const gradeParam = String(parsedUrl.searchParams.get('grade') || '').trim();
        const subjectParam = String(parsedUrl.searchParams.get('subject') || '').trim();
        const gradeData = gradeParam ? curriculum.getGradeData(gradeParam) : null;
        const subjectData = gradeData && subjectParam ? curriculum.getSubjectData(gradeParam, subjectParam) : null;

        const studentApostilas = studentId
            ? skillLoader.listStudentApostilas(studentId, gradeData && subjectData
                ? { grade: gradeParam, subject: subjectParam }
                : {})
            : [];
        const knowledgeFreshness = gradeData && subjectData
            ? knowledgeUpdater.getKnowledgeFreshness(gradeData, subjectData)
            : null;

        sendJson(res, 200, {
            ok: true,
            skillsReady: skillsStatus.ok,
            skillsCount: skillsStatus.totalFiles,
            academicYear: new Date().getFullYear(),
            apostilasCount: apostilas.length,
            apostilas,
            updatesCount: updates.length,
            updates,
            studentApostilas,
            knowledgeFreshness
        });
        return;
    }

    if (req.method === 'GET' && urlPath === '/api/apostilas') {
        const gradeParam = String(parsedUrl.searchParams.get('grade') || '').trim();
        const subjectParam = String(parsedUrl.searchParams.get('subject') || '').trim();
        const studentId = skillLoader.sanitizeStudentId(parsedUrl.searchParams.get('studentId') || '');
        const gradeData = curriculum.getGradeData(gradeParam);
        if (!gradeData) {
            sendJson(res, 400, { error: 'Selecione uma série ou período escolar válido.' });
            return;
        }
        const subjectData = curriculum.getSubjectData(gradeParam, subjectParam);
        if (!subjectData) {
            sendJson(res, 400, { error: `A matéria "${subjectParam || 'não informada'}" não pertence à grade de ${gradeParam}.` });
            return;
        }

        const studentApostilas = studentId
            ? skillLoader.listStudentApostilas(studentId, { grade: gradeParam, subject: subjectParam })
            : [];
        const officialApostilas = skillLoader.listIngestedApostilas()
            .filter(item => item && item.periodSlug === gradeData.skillSlug && item.subjectSlug === subjectData.skillSlug);
        const knowledgeFreshness = knowledgeUpdater.getKnowledgeFreshness(gradeData, subjectData);

        sendJson(res, 200, {
            ok: true,
            grade: gradeParam,
            subject: subjectParam,
            academicYear: new Date().getFullYear(),
            knowledgeFreshness,
            studentApostilas,
            officialApostilas
        });
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/apostilas/upload') {
        let payload;
        try {
            payload = await readJsonBody(req, MAX_UPLOAD_BODY_BYTES);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Falha ao ler arquivo enviado.' });
            return;
        }

        const studentId = skillLoader.sanitizeStudentId(payload.studentId || '');
        if (!studentId) {
            sendJson(res, 400, { error: 'Identificação do estudante ausente ou inválida para isolar a apostila.' });
            return;
        }
        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        const gradeData = curriculum.getGradeData(grade);
        if (!gradeData) {
            sendJson(res, 400, { error: 'Selecione uma série ou período escolar válido antes de enviar a apostila.' });
            return;
        }
        const subject = typeof payload.subject === 'string' ? payload.subject.trim() : '';
        const subjectData = curriculum.getSubjectData(grade, subject);
        if (!subjectData) {
            sendJson(res, 400, { error: `A matéria "${subject || 'não informada'}" não pertence ao período "${grade}".` });
            return;
        }

        const rawFileName = typeof payload.fileName === 'string' ? path.basename(payload.fileName.trim()) : '';
        const mimeType = typeof payload.mimeType === 'string' ? payload.mimeType.trim().toLowerCase() : '';
        let ext = path.extname(rawFileName).toLowerCase();
        if (!ext) {
            if (mimeType.includes('pdf')) ext = '.pdf';
            else if (mimeType.includes('png')) ext = '.png';
            else if (mimeType.includes('webp')) ext = '.webp';
            else if (mimeType.includes('jpeg') || mimeType.includes('jpg')) ext = '.jpg';
            else if (mimeType.includes('wordprocessingml')) ext = '.docx';
            else if (mimeType.includes('text')) ext = '.txt';
        }
        if (!ALLOWED_APOSTILA_EXTENSIONS.has(ext)) {
            sendJson(res, 400, {
                error: 'Formato não aceito. Envie PDF, DOCX, TXT, MD ou foto da apostila (JPG, PNG, WEBP, BMP).'
            });
            return;
        }

        const rawBase64 = typeof payload.dataBase64 === 'string'
            ? payload.dataBase64.replace(/^data:[^;]+;base64,/, '').replace(/\s+/g, '')
            : '';
        if (!rawBase64) {
            sendJson(res, 400, { error: 'O arquivo enviado está vazio.' });
            return;
        }

        let fileBuffer;
        try {
            fileBuffer = Buffer.from(rawBase64, 'base64');
        } catch (_) {
            sendJson(res, 400, { error: 'Conteúdo Base64 inválido no envio da apostila.' });
            return;
        }
        if (!fileBuffer || fileBuffer.length === 0) {
            sendJson(res, 400, { error: 'Não foi possível decodificar o arquivo enviado.' });
            return;
        }
        if (fileBuffer.length > MAX_UPLOAD_DECODED_BYTES) {
            sendJson(res, 413, { error: 'O arquivo ultrapassa o limite de 10 MB por envio.' });
            return;
        }

        ensureRuntimeDir();
        const safeName = (rawFileName || `apostila${ext}`).replace(/[^a-zA-Z0-9._-]/g, '_');
        const tempFilePath = path.join(UPLOADS_DIR, `${crypto.randomUUID()}${ext}`);

        try {
            fs.writeFileSync(tempFilePath, fileBuffer);
            const ingestMode = payload.mode === 'extract' ? 'extract' : 'ai';
            const title = typeof payload.title === 'string' ? payload.title.trim() : '';
            const source = typeof payload.source === 'string' ? payload.source.trim() : 'Apostila da escola do estudante';
            const pages = typeof payload.pages === 'string' ? payload.pages.trim() : '';

            const result = await ingestApostila.ingestApostila({
                filePath: tempFilePath,
                originalFileName: safeName,
                grade,
                subject,
                source,
                title,
                pages,
                mode: ingestMode,
                studentId,
                helpers: getUpdaterHelpers()
            });

            const studentApostilas = skillLoader.listStudentApostilas(studentId, { grade, subject });
            const knowledgeFreshness = knowledgeUpdater.getKnowledgeFreshness(gradeData, subjectData);

            sendJson(res, 200, {
                ok: true,
                entry: result.entry,
                studentApostilas,
                knowledgeFreshness,
                aiFallbackUsed: Boolean(result.aiFallbackUsed),
                message: result.entry.ocrUsed
                    ? `Apostila "${result.entry.title}" lida por OCR em português e salva exclusivamente para seus estudos em ${subject}.`
                    : `Apostila "${result.entry.title}" aprendida e salva exclusivamente para seus estudos em ${subject}.`
            });
        } catch (err) {
            sendJson(res, err.status || 400, {
                error: err && err.message ? err.message : 'Não foi possível processar a apostila enviada.'
            });
        } finally {
            try {
                if (fs.existsSync(tempFilePath)) fs.unlinkSync(tempFilePath);
            } catch (_) {}
        }
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/apostilas/delete') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }
        try {
            const removed = ingestApostila.deleteStudentApostila({
                studentId: payload.studentId || '',
                entryId: payload.entryId || ''
            });
            sendJson(res, 200, {
                ok: true,
                deleted: removed.deleted,
                remainingCount: removed.remainingCount
            });
        } catch (err) {
            sendJson(res, 400, { error: err && err.message ? err.message : 'Erro ao remover apostila.' });
        }
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/skills/refresh') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }

        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        const subject = typeof payload.subject === 'string' ? payload.subject.trim() : '';
        const force = payload.force !== false;
        const mockContent = typeof payload.mockContent === 'string' ? payload.mockContent : null;

        try {
            const refreshed = await knowledgeUpdater.refreshSubjectKnowledge({
                grade,
                subject,
                force,
                helpers: getUpdaterHelpers(),
                mockContent
            });
            sendJson(res, 200, {
                ok: true,
                refreshed: refreshed.refreshed,
                freshness: refreshed.freshness,
                entry: refreshed.entry || null,
                message: refreshed.refreshed
                    ? `Conteúdo de ${subject} (${grade}) atualizado com fontes oficiais recentes.`
                    : `O conteúdo de ${subject} (${grade}) já está atualizado.`
            });
        } catch (err) {
            sendJson(res, err.status || 502, {
                error: err && err.message ? err.message : 'Não foi possível atualizar esta matéria agora.'
            });
        }
        return;
    }

    if (req.method === 'GET' && urlPath === '/api/curriculum') {
        const gradeParam = parsedUrl.searchParams.get('grade');
        const data = curriculum.getPublicCurriculum(gradeParam);
        if (!data) {
            sendJson(res, 400, {
                error: 'Série ou período escolar inválido.'
            });
            return;
        }
        sendJson(res, 200, data);
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/ask') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }

        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        const gradeData = curriculum.getGradeData(grade);
        if (!gradeData) {
            sendJson(res, 400, {
                error: 'Selecione uma série ou período escolar válido antes de enviar.'
            });
            return;
        }

        const rawSubject = typeof payload.subject === 'string' ? payload.subject.trim() : '';
        const isAutoSubject = !rawSubject || rawSubject.toLowerCase() === 'auto';
        let subject = isAutoSubject ? '' : rawSubject;
        let subjectData = isAutoSubject ? null : curriculum.getSubjectData(grade, subject);
        if (!isAutoSubject && !subjectData) {
            sendJson(res, 400, {
                error: `A matéria "${rawSubject}" não faz parte da grade de ${grade}. Selecione uma matéria válida desse período.`
            });
            return;
        }

        const studentId = skillLoader.sanitizeStudentId(payload.studentId || '');
        const mode = payload.mode === 'aula' ? 'aula' : 'duvida';
        let lessonTopic = typeof payload.lessonTopic === 'string' ? payload.lessonTopic.trim() : '';
        const trailStage = typeof payload.trailStage === 'string' && TRAIL_STAGES[payload.trailStage.trim()]
            ? payload.trailStage.trim()
            : '';
        const lessonStageRaw = typeof payload.lessonStage === 'string' ? payload.lessonStage.trim().toLowerCase() : '';
        const lessonStage = LESSON_STAGE_GUIDES[lessonStageRaw] ? lessonStageRaw : '';
        const lessonStageTitle = typeof payload.lessonStageTitle === 'string' ? payload.lessonStageTitle.trim() : '';
        const learnerProfile = payload.learnerProfile && typeof payload.learnerProfile === 'object'
            ? payload.learnerProfile
            : null;
        const rawVisionMode = typeof payload.visionMode === 'string' ? payload.visionMode.trim().toLowerCase() : '';
        const visionMode = VISION_MODES[rawVisionMode] ? rawVisionMode : 'cego';
        const explanationStyle = typeof payload.explanationStyle === 'string' && EXPLANATION_STYLES[payload.explanationStyle.trim()]
            ? payload.explanationStyle.trim()
            : 'passo-a-passo';
        const responseLength = typeof payload.responseLength === 'string' && RESPONSE_LENGTHS[payload.responseLength.trim()]
            ? payload.responseLength.trim()
            : 'media';
        const rawQuestion = typeof payload.question === 'string' ? payload.question.trim() : '';
        let question = rawQuestion;

        if (!question && mode === 'aula' && lessonTopic) {
            question = `Inicie a aula sobre: ${lessonTopic}`;
        }
        if (!question) {
            sendJson(res, 400, { error: 'Escreva ou dite uma pergunta antes de enviar.' });
            return;
        }
        if (question.length > MAX_QUESTION_CHARS) {
            sendJson(res, 400, { error: `A pergunta deve ter no máximo ${MAX_QUESTION_CHARS} caracteres.` });
            return;
        }

        const gradeLock = checkOutOfGradeRequest(grade, question, lessonTopic);
        if (gradeLock.blocked) {
            const lockTeacher = subject
                ? teachers.getTeacherForSubject(subject)
                : { id: 'professor-ai', name: 'Professor AI', gender: 'male', voiceSlot: 0 };
            sendJson(res, 200, {
                answer: gradeLock.reason,
                blockedByGradeLock: true,
                detectedSubject: subject || '',
                detectedLessonTopic: '',
                teacher: {
                    id: lockTeacher.id,
                    name: lockTeacher.name,
                    gender: lockTeacher.gender,
                    voiceSlot: lockTeacher.voiceSlot
                },
                classroom: {
                    phase: 'retomada',
                    phaseLabel: CLASSROOM_PHASE_LABELS.retomada,
                    nextAction: 'continuar_explicacao',
                    nextActionLabel: NEXT_ACTION_LABELS.continuar_explicacao,
                    shouldAdvanceTrail: false,
                    boardNotes: buildFallbackBoardNotes(gradeLock.reason, subject || 'Série atual', lessonTopic, grade),
                    learnerInsight: '',
                    imageSuggestion: null,
                    videoSuggestion: null
                }
            });
            return;
        }

        if (rawQuestion) {
            const unclearCheck = checkUnclearOrIncompleteInput(rawQuestion);
            if (unclearCheck.unclear) {
                const clarifyTeacher = subject
                    ? teachers.getTeacherForSubject(subject)
                    : { id: 'professor-ai', name: 'Professor AI', gender: 'male', voiceSlot: 0 };
                sendJson(res, 200, {
                    answer: unclearCheck.answer,
                    needsClarification: true,
                    clarificationKind: unclearCheck.kind,
                    detectedSubject: subject || '',
                    detectedLessonTopic: lessonTopic || '',
                    teacher: {
                        id: clarifyTeacher.id,
                        name: clarifyTeacher.name,
                        gender: clarifyTeacher.gender,
                        voiceSlot: clarifyTeacher.voiceSlot
                    },
                    classroom: {
                        phase: 'retomada',
                        phaseLabel: CLASSROOM_PHASE_LABELS.retomada,
                        nextAction: 'fazer_pergunta',
                        nextActionLabel: NEXT_ACTION_LABELS.fazer_pergunta,
                        shouldAdvanceTrail: false,
                        autoShowVideo: false,
                        boardNotes: null,
                        learnerInsight: '',
                        imageSuggestion: null,
                        videoSuggestion: null
                    }
                });
                return;
            }
        }

        const history = Array.isArray(payload.history) ? payload.history : [];
        const permanentSwitchAllowed = payload.allowSubjectSwitch !== false && !trailStage && !lessonStage;
        let detectedSubject = '';
        let detectedLessonTopic = '';
        let handoffFromSubject = '';
        let handoffFromTeacher = '';
        let guestConsultation = false;
        let hostSubject = '';
        let hostTeacherObj = null;
        let hostLessonTopic = '';
        let specialistSubject = '';

        if (isAutoSubject) {
            let detected = curriculum.detectSubjectForGrade(grade, `${lessonTopic} ${question}`.trim());
            if (!detected.matched && history.length > 0) {
                const recentText = history
                    .slice(-4)
                    .map(t => (t && typeof t.text === 'string' ? t.text.trim() : ''))
                    .filter(Boolean)
                    .join(' ');
                if (recentText) {
                    detected = curriculum.detectSubjectForGrade(grade, `${recentText} ${lessonTopic} ${question}`.trim());
                }
            }
            if (!detected.matched) {
                const clarificationText =
                    `Olá! Que bom conversar com você sobre seus estudos do ${grade}. `
                    + 'Me conte com calma qual matéria ou assunto você está aprendendo na escola hoje '
                    + '(por exemplo, um tema de Matemática, Português, Ciências, História ou outra disciplina deste ano) '
                    + 'que eu já identifico a matéria e chamo o professor certo para acompanhar você.';
                sendJson(res, 200, {
                    answer: clarificationText,
                    needsSubjectClarification: true,
                    detectedSubject: '',
                    detectedLessonTopic: '',
                    switchedFromSubject: '',
                    guestSpecialist: false,
                    guestSubject: '',
                    hostSubject: '',
                    hostTeacherName: '',
                    hostReturnMessage: '',
                    teacher: {
                        id: 'professor-ai',
                        name: 'Professor AI',
                        gender: 'male',
                        voiceSlot: 0
                    },
                    classroom: {
                        phase: 'acolhimento',
                        phaseLabel: CLASSROOM_PHASE_LABELS.acolhimento,
                        nextAction: 'fazer_pergunta',
                        nextActionLabel: NEXT_ACTION_LABELS.fazer_pergunta,
                        shouldAdvanceTrail: false,
                        boardNotes: {
                            title: `Recepção — ${grade}`,
                            points: [
                                'Conte qual matéria ou assunto você está vendo na escola hoje',
                                'Fale ou escreva no seu ritmo para o professor ajudar você'
                            ],
                            highlight: 'Assim que você disser o assunto, chamo o professor da matéria.'
                        },
                        learnerInsight: '',
                        imageSuggestion: null,
                        videoSuggestion: null
                    }
                });
                return;
            }
            subject = detected.subjectData.name;
            subjectData = detected.subjectData;
            detectedSubject = subject;
            detectedLessonTopic = detected.matchedLesson || '';
            if (!lessonTopic && detectedLessonTopic) {
                lessonTopic = detectedLessonTopic;
            }
        } else {
            const handoff = curriculum.detectSubjectSwitchForGrade(grade, subject, question);
            if (handoff.switched) {
                if (permanentSwitchAllowed && curriculum.isExplicitPermanentSubjectSwitch(question)) {
                    handoffFromSubject = subject;
                    handoffFromTeacher = teachers.getTeacherForSubject(subject).name;
                    subject = handoff.subjectData.name;
                    subjectData = handoff.subjectData;
                    detectedSubject = subject;
                    detectedLessonTopic = handoff.matchedLesson || '';
                    lessonTopic = detectedLessonTopic;
                } else if (trailStage || lessonStage) {
                    // Na trilha ninguém mais entra: só o professor da matéria. Outro professor só na conversa avulsa.
                    const dono = teachers.getTeacherForSubject(subject);
                    const outra = handoff.subjectData.name;
                    const topicoTxt = lessonTopic ? ` Vamos continuar com ${sanitizePlainText(lessonTopic)}?` : ' Vamos continuar a aula?';
                    const resposta = `Aqui é ${dono.gender === 'female' ? 'a' : 'o'} ${dono.name}. Essa dúvida é de ${outra}, mas nas trilhas não é permitido outro professor entrar: aqui só eu acompanho a aula de ${subject}. Para falar com o professor de ${outra}, use a conversa avulsa, fora da trilha, ou a conversa ao vivo.${topicoTxt}`;
                    sendJson(res, 200, {
                        answer: resposta,
                        detectedSubject: subject,
                        detectedLessonTopic: lessonTopic || '',
                        switchedFromSubject: '',
                        guestSpecialist: false,
                        guestSubject: '',
                        hostSubject: '',
                        hostTeacherName: '',
                        hostReturnMessage: '',
                        blockedGuest: outra,
                        teacher: { id: dono.id, name: dono.name, gender: dono.gender, voiceSlot: dono.voiceSlot },
                        classroom: {
                            phase: 'acolhimento',
                            phaseLabel: CLASSROOM_PHASE_LABELS.acolhimento,
                            nextAction: 'fazer_pergunta',
                            nextActionLabel: NEXT_ACTION_LABELS.fazer_pergunta,
                            shouldAdvanceTrail: false,
                            boardNotes: { title: `Trilha de ${subject}`, points: ['Na trilha só o professor desta matéria acompanha a aula', 'Dúvida de outra matéria: use a conversa avulsa'], highlight: lessonTopic || subject },
                            learnerInsight: '',
                            imageSuggestion: null,
                            videoSuggestion: null
                        }
                    });
                    return;
                } else {
                    guestConsultation = true;
                    hostSubject = subject;
                    hostTeacherObj = teachers.getTeacherForSubject(subject);
                    hostLessonTopic = lessonTopic;
                    specialistSubject = handoff.subjectData.name;
                    subject = specialistSubject;
                    subjectData = handoff.subjectData;
                    lessonTopic = handoff.matchedLesson || '';
                }
            }
        }

        const cliEntry = resolveGeminiEntry();
        if (!cliEntry) {
            sendJson(res, 503, {
                error: "O Gemini CLI (@google/gemini-cli) não foi encontrado neste computador. Instale com 'npm install -g @google/gemini-cli' e faça login executando 'gemini'."
            });
            return;
        }

        try {
            if (grade && subject && subjectData) {
                knowledgeUpdater.scheduleBackgroundRefreshIfStale(grade, subject, getUpdaterHelpers());
            }
            let askResult;
            if (guestConsultation) {
                askResult = await askGeminiCli(cliEntry, {
                    grade,
                    subject: specialistSubject,
                    mode: 'duvida',
                    lessonTopic,
                    trailStage: '',
                    lessonStage: '',
                    lessonStageTitle: '',
                    learnerProfile,
                    visionMode,
                    explanationStyle,
                    responseLength,
                    question,
                    history: history.slice(-4),
                    gradeData,
                    subjectData,
                    studentId,
                    handoffFromSubject: '',
                    handoffFromTeacher: '',
                    guestConsultation: true,
                    hostSubject,
                    hostTeacherName: hostTeacherObj.name,
                    hostLessonTopic,
                    allowDelegation: false
                });
                const specialistTeacherObj = teachers.getTeacherForSubject(specialistSubject);
                delete askResult.delegateToSubject;
                askResult.guestSpecialist = true;
                askResult.guestSubject = specialistSubject;
                askResult.hostSubject = hostSubject;
                askResult.hostTeacherName = hostTeacherObj.name;
                askResult.hostReturnMessage = buildHostReturnMessage(
                    hostTeacherObj,
                    hostSubject,
                    hostLessonTopic,
                    specialistTeacherObj,
                    specialistSubject
                );
                askResult.detectedSubject = hostSubject;
                askResult.detectedLessonTopic = hostLessonTopic || '';
                askResult.switchedFromSubject = '';
            } else {
                askResult = await askGeminiCli(cliEntry, {
                    grade,
                    subject,
                    mode,
                    lessonTopic,
                    trailStage,
                    lessonStage,
                    lessonStageTitle,
                    learnerProfile,
                    visionMode,
                    explanationStyle,
                    responseLength,
                    question,
                    history,
                    gradeData,
                    subjectData,
                    studentId,
                    handoffFromSubject,
                    handoffFromTeacher,
                    guestConsultation: false,
                    hostSubject: '',
                    hostTeacherName: '',
                    hostLessonTopic: '',
                    allowDelegation: !isAutoSubject && !(trailStage || lessonStage)
                });
                const delegatedName = (!isAutoSubject && !(trailStage || lessonStage)) ? (askResult.delegateToSubject || '') : '';
                const delegatedSubjectData = delegatedName
                    ? resolveGradeSubjectByName(grade, delegatedName)
                    : null;
                if (delegatedSubjectData && delegatedSubjectData.name !== subject) {
                    const savedHostSubject = subject;
                    const savedHostTeacherObj = teachers.getTeacherForSubject(savedHostSubject);
                    const savedHostLessonTopic = lessonTopic;
                    const guestResult = await askGeminiCli(cliEntry, {
                        grade,
                        subject: delegatedSubjectData.name,
                        mode: 'duvida',
                        lessonTopic: '',
                        trailStage: '',
                        lessonStage: '',
                        lessonStageTitle: '',
                        learnerProfile,
                        visionMode,
                        explanationStyle,
                        responseLength,
                        question,
                        history: history.slice(-4),
                        gradeData,
                        subjectData: delegatedSubjectData,
                        studentId,
                        handoffFromSubject: '',
                        handoffFromTeacher: '',
                        guestConsultation: true,
                        hostSubject: savedHostSubject,
                        hostTeacherName: savedHostTeacherObj.name,
                        hostLessonTopic: savedHostLessonTopic,
                        allowDelegation: false
                    });
                    const specialistTeacherObj = teachers.getTeacherForSubject(delegatedSubjectData.name);
                    delete guestResult.delegateToSubject;
                    guestResult.guestSpecialist = true;
                    guestResult.guestSubject = delegatedSubjectData.name;
                    guestResult.hostSubject = savedHostSubject;
                    guestResult.hostTeacherName = savedHostTeacherObj.name;
                    guestResult.hostReturnMessage = buildHostReturnMessage(
                        savedHostTeacherObj,
                        savedHostSubject,
                        savedHostLessonTopic,
                        specialistTeacherObj,
                        delegatedSubjectData.name
                    );
                    guestResult.detectedSubject = savedHostSubject;
                    guestResult.detectedLessonTopic = savedHostLessonTopic || '';
                    guestResult.switchedFromSubject = '';
                    askResult = guestResult;
                } else {
                    delete askResult.delegateToSubject;
                    askResult.guestSpecialist = false;
                    askResult.guestSubject = '';
                    askResult.hostSubject = '';
                    askResult.hostTeacherName = '';
                    askResult.hostReturnMessage = '';
                    askResult.detectedSubject = detectedSubject || subject;
                    askResult.detectedLessonTopic = detectedLessonTopic || lessonTopic || '';
                    askResult.switchedFromSubject = handoffFromSubject || '';
                }
            }
            try {
                if (studentId && lessonTopic && !askResult.guestSpecialist) {
                    trailMemory.record(studentId, { grade, subject, lessonTopic, stage: lessonStage || trailStage, question: rawQuestion }, askResult);
                }
            } catch (_) { /* a memória nunca derruba a aula */ }
            const activeSubjectData = subjectData || (subject ? curriculum.getSubjectData(grade, subject) : null);
            const freshness = knowledgeUpdater.getKnowledgeFreshness(gradeData, activeSubjectData);
            const studentApCount = studentId && activeSubjectData
                ? skillLoader.listStudentApostilas(studentId, { grade, subject }).length
                : 0;
            askResult.knowledgeFreshness = {
                ...freshness,
                activeApostilasCount: studentApCount
            };
            sendJson(res, 200, askResult);
        } catch (err) {
            sendJson(res, err.status || 500, { error: err.message || 'Erro interno ao consultar o tutor.' });
        }
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/trail/generate') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }

        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        const gradeData = curriculum.getGradeData(grade);
        if (!gradeData) {
            sendJson(res, 400, {
                error: 'Selecione uma série ou período escolar válido antes de montar a trilha.'
            });
            return;
        }

        const rawSubjects = Array.isArray(payload.subjects) ? payload.subjects : [];
        const selectedSubjectObjects = [];
        const seenSubjectNames = new Set();
        for (const item of rawSubjects) {
            const subjName = typeof item === 'string' ? item.trim() : '';
            if (!subjName) continue;
            const subjData = curriculum.getSubjectData(grade, subjName);
            if (!subjData) {
                sendJson(res, 400, {
                    error: `A matéria "${subjName}" não faz parte da grade de ${grade}. Não é permitido incluir matérias de outro ano escolar na trilha.`
                });
                return;
            }
            if (!seenSubjectNames.has(subjData.name)) {
                seenSubjectNames.add(subjData.name);
                selectedSubjectObjects.push(subjData);
            }
        }

        if (selectedSubjectObjects.length === 0) {
            sendJson(res, 400, {
                error: 'Selecione pelo menos uma matéria válida do seu ano escolar para montar a trilha.'
            });
            return;
        }

        const dailyMinutesRaw = Number(payload.dailyMinutes);
        const dailyMinutes = Number.isFinite(dailyMinutesRaw)
            ? Math.max(10, Math.min(120, Math.round(dailyMinutesRaw)))
            : 30;

        const goalRaw = typeof payload.goal === 'string' ? payload.goal.trim() : '';
        const goal = TRAIL_GOALS[goalRaw] ? goalRaw : 'escola';

        const completedTopics = Array.isArray(payload.completedTopics)
            ? payload.completedTopics.filter(t => typeof t === 'string' && t.trim()).map(t => t.trim()).slice(0, 30)
            : [];
        const difficultyTopics = Array.isArray(payload.difficultyTopics)
            ? payload.difficultyTopics.filter(t => typeof t === 'string' && t.trim()).map(t => t.trim()).slice(0, 20)
            : [];
        const studentId = skillLoader.sanitizeStudentId(payload.studentId || '');
        const learnerProfile = payload.learnerProfile && typeof payload.learnerProfile === 'object'
            ? payload.learnerProfile
            : null;

        const cliEntry = resolveGeminiEntry();
        if (!cliEntry) {
            sendJson(res, 503, {
                error: "O Gemini CLI (@google/gemini-cli) não foi encontrado neste computador. Instale com 'npm install -g @google/gemini-cli' e faça login executando 'gemini'."
            });
            return;
        }

        try {
            if (selectedSubjectObjects[0]) {
                knowledgeUpdater.scheduleBackgroundRefreshIfStale(
                    grade,
                    selectedSubjectObjects[0].name,
                    getUpdaterHelpers()
                );
            }
            const steps = await generateTrailWithGeminiCli(cliEntry, {
                grade,
                gradeData,
                selectedSubjectObjects,
                studentId,
                dailyMinutes,
                goal,
                completedTopics,
                difficultyTopics,
                learnerProfile
            });
            sendJson(res, 200, {
                source: 'ai',
                grade,
                dailyMinutes,
                goal,
                steps
            });
        } catch (err) {
            sendJson(res, err.status || 500, { error: err.message || 'Erro interno ao montar a trilha com a IA.' });
        }
        return;
    }

    if (req.method === 'GET' && urlPath === '/api/teachers') {
        sendJson(res, 200, {
            ok: true,
            teachers: teachers.listTeachers()
        });
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/video/generate') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }

        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        const gradeData = curriculum.getGradeData(grade);
        if (!gradeData) {
            sendJson(res, 400, {
                error: 'Selecione uma série ou período escolar válido antes de gerar o vídeo.'
            });
            return;
        }

        const subject = typeof payload.subject === 'string' ? payload.subject.trim() : '';
        const subjectData = curriculum.getSubjectData(grade, subject);
        if (!subjectData) {
            sendJson(res, 400, {
                error: `A matéria "${subject || 'não informada'}" não faz parte da grade de ${grade}.`
            });
            return;
        }

        const lessonTopic = typeof payload.lessonTopic === 'string' ? payload.lessonTopic.trim() : '';
        const title = typeof payload.title === 'string' ? payload.title.trim() : '';
        const contextText = typeof payload.contextText === 'string' ? payload.contextText.trim() : '';
        const rawScenes = Array.isArray(payload.scenes) ? payload.scenes : null;
        const rawVisionMode = typeof payload.visionMode === 'string' ? payload.visionMode.trim().toLowerCase() : '';
        const visionMode = VISION_MODES[rawVisionMode] ? rawVisionMode : 'cego';

        const lockCheck = checkOutOfGradeRequest(grade, `${title} ${contextText}`, lessonTopic);
        if (lockCheck.blocked) {
            sendJson(res, 400, { error: lockCheck.reason });
            return;
        }

        const teacher = teachers.getTeacherForSubject(subject);
        let storyboard = null;
        if (rawScenes && rawScenes.length > 0) {
            storyboard = buildVideoStoryboardFromContext({
                grade,
                subject,
                lessonTopic,
                teacher,
                title,
                rawScenes,
                subjectData
            });
        } else if (contextText.length >= 20) {
            storyboard = buildVideoStoryboardFromContext({
                grade,
                subject,
                lessonTopic,
                teacher,
                title,
                contextText,
                subjectData
            });
        } else {
            storyboard = await generateVideoScenesWithAiIfReady({
                grade,
                gradeData,
                subject,
                subjectData,
                lessonTopic,
                teacher
            });
            if (!storyboard) {
                storyboard = buildVideoStoryboardFromContext({
                    grade,
                    subject,
                    lessonTopic,
                    teacher,
                    title,
                    contextText: '',
                    subjectData
                });
            }
        }

        if (!storyboard || !Array.isArray(storyboard.scenes) || storyboard.scenes.length === 0) {
            sendJson(res, 400, {
                error: 'Não foi possível montar cenas válidas dentro do currículo do seu ano escolar.'
            });
            return;
        }

        ensureRuntimeDir();
        const videoId = `vid-${crypto.randomUUID()}`;
        const specPath = path.join(VIDEOS_DIR, `${videoId}.spec.json`);
        const outputPath = path.join(VIDEOS_DIR, `${videoId}.mp4`);

        try {
            const allowYoutube = payload.allowYoutube !== false
                && !visionMode.startsWith('cego')
                && process.env.PROFESSOR_AI_OFFLINE_MEDIA !== '1'
                && Boolean(lessonTopic || title)
                && (payload.preferYoutube === true || !rawScenes || rawScenes.length === 0);

            if (allowYoutube) {
                const ytSpecPath = path.join(VIDEOS_DIR, `${videoId}.yt.spec.json`);
                try {
                    fs.writeFileSync(ytSpecPath, JSON.stringify({
                        grade,
                        subject,
                        topic: lessonTopic || title,
                        title: storyboard.title
                    }, null, 2), 'utf8');
                    const ytRes = await runPythonMediaGenerator(
                        YOUTUBE_CLIPPER_PATH,
                        ytSpecPath,
                        outputPath,
                        'vídeo curto do YouTube',
                        28000
                    );
                    if (ytRes && ytRes.ok && ytRes.matched && fs.existsSync(outputPath)) {
                        cleanupOldFiles(VIDEOS_DIR, '.mp4', 20);
                        const ytTitle = String(ytRes.youtubeTitle || storyboard.title).trim();
                        const ytChannel = String(ytRes.youtubeChannel || 'YouTube Educacional').trim();
                        sendJson(res, 200, {
                            ok: true,
                            videoId,
                            source: 'youtube',
                            videoUrl: `/api/videos/${videoId}.mp4`,
                            title: ytTitle,
                            youtubeChannel: ytChannel,
                            youtubeUrl: String(ytRes.youtubeUrl || ''),
                            teacherName: teacher.name,
                            teacherGender: teacher.gender,
                            durationSeconds: ytRes.durationSeconds || 0,
                            usedVoice: ytChannel,
                            transcript: sanitizePlainText(
                                `Vídeo curto educativo selecionado para ${subject} (${grade}): ${ytTitle}, canal ${ytChannel}.`
                            ),
                            scenes: storyboard.scenes
                        });
                        return;
                    }
                } catch (_) {
                    // Fall back cleanly to local human-voiced illustrated video.
                } finally {
                    try {
                        if (fs.existsSync(ytSpecPath)) fs.unlinkSync(ytSpecPath);
                    } catch (_) {}
                }
            }

            try {
                const skillsVideo = skillLoader.composeSystemPrompt({ gradeData, subjectData, mode: 'aula', studentId: '' }).content;
                await anexarFigurasNasCenas(storyboard, { grade, subject, lessonTopic, visionMode }, skillsVideo);
            } catch (_) {
                // sem figura do modelo desta vez: o vídeo sai só com o texto e a descrição das cenas
            }

            fs.writeFileSync(specPath, JSON.stringify({
                title: storyboard.title,
                grade,
                subject,
                teacherName: teacher.name,
                teacherGender: teacher.gender,
                neuralVoice: teacher.neuralVoice,
                neuralPitch: teacher.neuralPitch,
                sapiHints: teacher.sapiHints,
                elevenVoice: agenteVoz.escolherVoz(teacher),
                includeAudioDescription: visionMode !== 'vidente',
                highContrast: visionMode === 'baixa_visao',
                scenes: storyboard.scenes.map(sc => ({ ...sc, audioNote: descricaoPorModo(sc.visualNote, visionMode) }))
            }, null, 2), 'utf8');

            const genResult = await runPythonMediaGenerator(
                VIDEO_SCRIPT_PATH,
                specPath,
                outputPath,
                'o vídeo educativo'
            );
            cleanupOldFiles(VIDEOS_DIR, '.mp4', 20);

            const transcriptLines = storyboard.scenes.map((sc, i) => {
                const header = `Cena ${i + 1}: ${sc.title}`;
                const nota = descricaoPorModo(sc.visualNote, visionMode);
                const desc = nota ? `Descrição visual: ${nota}` : '';
                return [header, sc.narration, desc].filter(Boolean).join('\n');
            });

            sendJson(res, 200, {
                ok: true,
                videoId,
                source: 'local_illustrated',
                videoUrl: `/api/videos/${videoId}.mp4`,
                title: storyboard.title,
                teacherName: teacher.name,
                teacherGender: teacher.gender,
                durationSeconds: genResult.durationSeconds || 0,
                usedVoice: genResult.usedVoice || '',
                voiceEngine: genResult.voiceEngine || 'local',
                transcript: sanitizePlainText(transcriptLines.join('\n\n')),
                scenes: storyboard.scenes.map(({ figure, ...resto }) => resto)
            });
        } catch (err) {
            sendJson(res, err.status || 500, {
                error: err.message || 'Não foi possível gerar o vídeo da aula.'
            });
        } finally {
            try {
                if (fs.existsSync(specPath)) fs.unlinkSync(specPath);
            } catch (_) {
                // Ignore temp spec cleanup failure.
            }
        }
        return;
    }

    if (req.method === 'GET' && urlPath.startsWith('/api/videos/')) {
        const match = urlPath.match(/^\/api\/videos\/(vid-[a-z0-9-]+)\.mp4$/i);
        if (!match) {
            sendJson(res, 404, { error: 'Vídeo não encontrado.' });
            return;
        }
        const filePath = path.join(VIDEOS_DIR, `${match[1]}.mp4`);
        if (!fs.existsSync(filePath)) {
            sendJson(res, 404, { error: 'Vídeo expirado ou não encontrado.' });
            return;
        }

        const stat = fs.statSync(filePath);
        const totalSize = stat.size;
        const rangeHeader = req.headers.range;

        if (rangeHeader) {
            const parts = rangeHeader.replace(/bytes=/i, '').split('-');
            const start = parseInt(parts[0], 10);
            const end = parts[1] ? parseInt(parts[1], 10) : totalSize - 1;
            if (!Number.isFinite(start) || start < 0 || start >= totalSize || end < start || end >= totalSize) {
                res.writeHead(416, { 'Content-Range': `bytes */${totalSize}` });
                res.end();
                return;
            }
            const chunkSize = (end - start) + 1;
            res.writeHead(206, {
                'Content-Range': `bytes ${start}-${end}/${totalSize}`,
                'Accept-Ranges': 'bytes',
                'Content-Length': chunkSize,
                'Content-Type': 'video/mp4'
            });
            fs.createReadStream(filePath, { start, end }).pipe(res);
            return;
        }

        res.writeHead(200, {
            'Content-Length': totalSize,
            'Accept-Ranges': 'bytes',
            'Content-Type': 'video/mp4'
        });
        fs.createReadStream(filePath).pipe(res);
        return;
    }

    if (req.method === 'POST' && urlPath === '/api/image/generate') {
        let payload;
        try {
            payload = await readJsonBody(req);
        } catch (err) {
            sendJson(res, err.status || 400, { error: err.message || 'Requisição inválida.' });
            return;
        }

        const grade = typeof payload.grade === 'string' ? payload.grade.trim() : '';
        const gradeData = curriculum.getGradeData(grade);
        if (!gradeData) {
            sendJson(res, 400, {
                error: 'Selecione uma série ou período escolar válido antes de gerar a imagem.'
            });
            return;
        }

        const subject = typeof payload.subject === 'string' ? payload.subject.trim() : '';
        const subjectData = curriculum.getSubjectData(grade, subject);
        if (!subjectData) {
            sendJson(res, 400, {
                error: `A matéria "${subject || 'não informada'}" não faz parte da grade de ${grade}.`
            });
            return;
        }

        const lessonTopic = typeof payload.lessonTopic === 'string' ? payload.lessonTopic.trim() : '';
        const title = typeof payload.title === 'string' ? payload.title.trim() : '';
        const contextText = typeof payload.contextText === 'string' ? payload.contextText.trim() : '';
        const audioDescription = typeof payload.audioDescription === 'string' ? payload.audioDescription.trim() : '';
        const rawVisionMode = typeof payload.visionMode === 'string' ? payload.visionMode.trim().toLowerCase().replace('-', '_') : '';
        const visionMode = VISION_MODES[rawVisionMode] ? rawVisionMode : 'vidente';

        const lockCheck = checkOutOfGradeRequest(grade, `${title} ${contextText} ${audioDescription}`, lessonTopic);
        if (lockCheck.blocked) {
            sendJson(res, 400, { error: lockCheck.reason });
            return;
        }

        const teacher = teachers.getTeacherForSubject(subject);
        const dica = [payload.diagramType, audioDescription,
            Array.isArray(payload.elements) ? JSON.stringify(payload.elements).slice(0, 800) : ''].filter(Boolean).join(' | ');
        let skillsTexto = '';
        try {
            skillsTexto = skillLoader.composeSystemPrompt({ gradeData, subjectData, mode: 'aula', studentId: '' }).content;
        } catch (_) { /* sem skills, segue só com o conteúdo da aula */ }

        ensureRuntimeDir();
        const imageId = `img-${crypto.randomUUID()}`;
        const specPath = path.join(IMAGES_DIR, `${imageId}.spec.json`);
        const outputPath = path.join(IMAGES_DIR, `${imageId}.png`);

        try {
            const feita = await gerarFiguraPeloModelo({
                grade, subject, lessonTopic, title, visionMode, contextText, hint: dica
            }, skillsTexto);
            const figTitle = sanitizePlainText(String(feita.title || title || lessonTopic)).replace(/\s+/g, ' ').trim().slice(0, 100);
            const longDesc = sanitizePlainText(String(feita.description || '')).replace(/\s+/g, ' ').trim();
            const altText = sanitizePlainText(String(feita.altText || figTitle)).replace(/\s+/g, ' ').trim().slice(0, 160);
            const lockFig = checkOutOfGradeRequest(grade, `${figTitle} ${longDesc}`, lessonTopic);
            if (lockFig.blocked) {
                sendJson(res, 400, { error: lockFig.reason });
                return;
            }
            fs.writeFileSync(specPath, JSON.stringify({ figure: feita.figure }, null, 2), 'utf8');
            await runPythonMediaGenerator(IMAGE_SCRIPT_PATH, specPath, outputPath, 'a figura da aula');
            cleanupOldFiles(IMAGES_DIR, '.png', 30);

            sendJson(res, 200, {
                ok: true,
                imageId,
                imageUrl: `/api/images/${imageId}.png`,
                title: figTitle,
                teacherName: teacher.name,
                diagramType: 'modelo',
                altText,
                audioDescription: descricaoPorModo(longDesc, visionMode)
            });
        } catch (err) {
            sendJson(res, err.status || 500, {
                error: err.message || 'Não foi possível gerar a imagem da aula.'
            });
        } finally {
            try {
                if (fs.existsSync(specPath)) fs.unlinkSync(specPath);
            } catch (_) {
                // Ignore temp spec cleanup failure.
            }
        }
        return;
    }

    if (req.method === 'GET' && urlPath.startsWith('/api/images/')) {
        const match = urlPath.match(/^\/api\/images\/(img-[a-z0-9-]+)\.png$/i);
        if (!match) {
            sendJson(res, 404, { error: 'Imagem não encontrada.' });
            return;
        }
        const filePath = path.join(IMAGES_DIR, `${match[1]}.png`);
        if (!fs.existsSync(filePath)) {
            sendJson(res, 404, { error: 'Imagem expirada ou não encontrada.' });
            return;
        }
        const stat = fs.statSync(filePath);
        res.writeHead(200, {
            'Content-Length': stat.size,
            'Content-Type': 'image/png',
            'Cache-Control': 'no-cache'
        });
        fs.createReadStream(filePath).pipe(res);
        return;
    }

    sendJson(res, 404, { error: 'Rota não encontrada.' });
});

if (require.main === module) {
    ensureRuntimeDir();
    ensureTtsWorker().catch(() => {});
    server.listen(PORT, HOST, () => {
        const cliEntry = resolveGeminiEntry();
        const engineLabel = cliEntry
            ? (cliEntry.engine === 'agy' ? 'Antigravity CLI (agy)' : 'Gemini CLI')
            : 'NAO ENCONTRADO';
        console.log('');
        console.log(`Professor AI - Servidor ponte ativo na porta ${PORT}`);
        console.log(`Motor de IA: ${engineLabel} (${cliEntry ? cliEntry.displayPath : 'ausente'})`);
        console.log(`Modelo: ${GEMINI_MODEL || (cliEntry && cliEntry.engine === 'agy' ? 'gemini-4-hydrogen-low' : 'padrão da conta')}`);
        console.log('Pesquisa na web: habilitada via google_web_search (ferramentas locais bloqueadas)');
        console.log('');
        console.log('Endereços para configurar no aplicativo Android:');
        console.log(`  - Cabo USB (execute antes: adb reverse tcp:${PORT} tcp:${PORT}): http://127.0.0.1:${PORT}`);
        console.log(`  - Emulador Android: http://10.0.2.2:${PORT}`);
        for (const ip of getLanIpv4Addresses()) {
            console.log(`  - Rede Wi-Fi local: http://${ip}:${PORT}`);
        }
        console.log('');
    });

    if (process.env.PROFESSOR_AI_AUTO_REFRESH !== '0') {
        // Curador: mantém as skills de TODAS as séries e matérias atualizadas, sem ninguém pedir.
        const passada = () => {
            if (!resolveGeminiEntry() && !resolveCodexEntry()) return;
            knowledgeUpdater.runCuratorPass(getUpdaterHelpers()).catch(() => {});
        };
        setTimeout(passada, 45 * 1000).unref();
        setInterval(passada, 2 * 60 * 60 * 1000).unref();
    }
}

module.exports = {
    sanitizePlainText,
    trimAtSentenceBoundary,
    buildAgyCombinedPrompt,
    parseProfessorMeta,
    buildHostReturnMessage,
    validarFigura,
    FIGURA_SISTEMA,
    resolveGradeSubjectByName,
    buildVideoStoryboardFromContext,
    buildStudentStdin,
    buildTrailStdin,
    checkOutOfGradeRequest,
    checkUnclearOrIncompleteInput,
    validateAndFilterTrailSteps,
    runGeminiCli,
    resolveGeminiEntry,
    getGeminiAuthStatus,
    extractJsonObject,
    stripAnsi,
    isAuthError,
    ensureRuntimeDir,
    POLICY_PATH,
    RUNTIME_DIR,
    VIDEOS_DIR,
    IMAGES_DIR,
    server
};
