'use strict';

/**
 * Voz rápida do Professor AI (mesmo esquema do Blind AI).
 *
 * Quem conversa por voz é um agente da ElevenLabs: ele ouve, pensa e fala em fluxo, então a resposta começa em
 * menos de um segundo. Quando o estudante pede conteúdo de aula (explicar, exercício, correção, trilha), o agente diz
 * uma frase curta e chama a ferramenta `pedir_ao_professor`; esta ponte entrega o pedido ao motor da aula
 * (POST /api/ask, Gemini CLI com as skills da série e da matéria) e o agente fala a resposta.
 *
 * O aplicativo manda PCM 16 bits, 16 kHz, mono, e recebe de volta PCM 16 kHz da voz do professor e os textos.
 * Eventos entregues ao aplicativo: audio, voce, professor, ferramenta, resposta, interrompeu, erro, fim.
 *
 * PRIVACIDADE: com a voz rápida ligada, o ÁUDIO DO ESTUDANTE SAI DO COMPUTADOR para a ElevenLabs. Para desligar:
 * PROFESSOR_AI_VOZ_NUVEM=0 (o aplicativo avisa que a voz não está disponível).
 *
 * A chave da ElevenLabs nunca é gravada neste projeto. Ela vem de ELEVENLABS_API_KEY ou do cofre do Blind AI
 * (item `elevenlabs-voz`, protegido pelo DPAPI do Windows da mesma conta de usuário).
 */

const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFile } = require('node:child_process');

const API = 'https://api.elevenlabs.io';
const RUNTIME_DIR = path.join(__dirname, 'runtime');
const AGENT_FILE = path.join(RUNTIME_DIR, 'agente_voz.json');
const COFRE_PADRAO = 'C:\\projetos IA\\lumina-ai\\backend\\data\\cofre.json';
const COFRE_ITEM = 'elevenlabs-voz';
const AGENT_VERSION = 5;
const LLM = process.env.PROFESSOR_AI_VOZ_LLM || 'claude-haiku-4-5';
// Matérias de cálculo e precisão rodam no modelo maior; a conversa continua rápida (o modelo menor só fica nas demais).
const LLM_EXATAS = process.env.PROFESSOR_AI_VOZ_LLM_EXATAS || 'claude-sonnet-4-5';
const MATERIAS_EXATAS = ['matemática', 'física', 'química'];

// Vozes da ElevenLabs que falam português do Brasil bem (as mesmas do Blind AI).
const VOZES = {
    // Alice, Matilda, Jessica, Sarah, Bella, Laura, Lily
    female: ['Xb7hH8MSUJpSbSDYk0k2', 'XrExE9yKIg1WjnnlVkGX', 'cgSgspJ2msm6clMCkdW9', 'EXAVITQu4vr4xnSDxMaL', 'hpp4J3VqNfWAUOO0d1Us', 'FGY2WhTYpPnrIDTdsKH5', 'pFZP5JQG7iQjIQuC4Bku'],
    // Eric, Daniel, Chris, Liam, George, Brian, Bill
    male: ['cjVigY5qzO86Huf0OWal', 'onwK4e9ZLuTAKqWW03F9', 'iP95p4xoKVk53GoZ742B', 'TX3LPaxmHKxFdv7VOQHJ', 'JBFqnCBsd6RMkjVDRZzb', 'nPczCjzI2devNBz1zQrb', 'pqHfZKP75CvOlQylNhV4']
};

const EXPIRA_MS = 15 * 60 * 1000;
const TURNO_FERRAMENTA_MS = 120000;

let chaveEmCache = '';

function nuvemLigada() {
    return process.env.PROFESSOR_AI_VOZ_NUVEM !== '0';
}

function lerChaveDoCofre() {
    const arquivo = process.env.BLIND_COFRE || COFRE_PADRAO;
    if (!fs.existsSync(arquivo)) return Promise.resolve('');
    const script = [
        'Add-Type -AssemblyName System.Security',
        '$d = Get-Content -LiteralPath $env:PAI_COFRE -Raw -Encoding UTF8 | ConvertFrom-Json',
        '$i = $d.itens.PSObject.Properties[$env:PAI_ITEM]',
        'if (-not $i) { exit 3 }',
        '$b = [Convert]::FromBase64String($i.Value.dados)',
        '$p = [Security.Cryptography.ProtectedData]::Unprotect($b, $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)',
        '[Console]::Out.Write([Text.Encoding]::UTF8.GetString($p))'
    ].join('; ');
    return new Promise(resolve => {
        execFile('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', script], {
            env: { ...process.env, PAI_COFRE: arquivo, PAI_ITEM: COFRE_ITEM },
            timeout: 15000,
            windowsHide: true
        }, (err, stdout) => resolve(err ? '' : String(stdout || '').trim()));
    });
}

async function obterChave() {
    if (chaveEmCache) return chaveEmCache;
    const env = String(process.env.ELEVENLABS_API_KEY || '').trim();
    chaveEmCache = env || await lerChaveDoCofre();
    return chaveEmCache;
}

async function disponivel() {
    return nuvemLigada() && Boolean(await obterChave());
}

async function http(method, caminho, corpo, timeoutMs = 30000) {
    const chave = await obterChave();
    if (!chave) throw new Error('Sem a chave da ElevenLabs.');
    const resp = await fetch(API + caminho, {
        method,
        headers: { 'xi-api-key': chave, 'Content-Type': 'application/json' },
        body: corpo === undefined ? undefined : JSON.stringify(corpo),
        signal: AbortSignal.timeout(timeoutMs)
    });
    const texto = await resp.text();
    if (!resp.ok) {
        const erro = new Error(`ElevenLabs ${resp.status}: ${texto.slice(0, 200)}`);
        erro.status = resp.status;
        throw erro;
    }
    return texto ? JSON.parse(texto) : {};
}

// A ferramenta NÃO espera o motor da aula: o professor já responde falando (com as skills da série no prompt) e esta
// ferramenta só manda preparar a lousa, o exercício, o esquema ou o vídeo na tela, em segundo plano.
const FERRAMENTA = {
    type: 'client',
    name: 'mostrar_na_tela',
    expects_response: true,
    response_timeout_secs: 15,
    description: 'Prepara na tela do estudante a lousa, um exercício, um esquema ou um vídeo sobre o que ele pediu. Chame quando ele pedir para mostrar, desenhar, ver o quadro, um exercício na tela ou um vídeo. Volta na hora; continue falando normalmente.',
    parameters: {
        type: 'object',
        required: ['pedido'],
        properties: { pedido: { type: 'string', description: 'O que mostrar na tela, com as palavras do estudante.' } }
    }
};

// Outro modelo (o motor da aula, com busca na web e as skills completas) para o que o professor da voz não sabe com certeza.
const FERRAMENTA_ESPECIALISTA = {
    type: 'client',
    name: 'consultar_especialista',
    expects_response: true,
    response_timeout_secs: 60,
    description: 'Consulta o professor especialista (outro modelo de IA, com pesquisa na web) e devolve a resposta certa. Chame ANTES de responder quando a pergunta for uma conta de várias etapas, uma data, um dado, uma fórmula, uma regra ou um fato que você não tem 100% de certeza, ou algo que não está no material da aula. Diga ao estudante "só um instante, vou conferir" antes de chamar.',
    parameters: {
        type: 'object',
        required: ['pergunta'],
        properties: { pergunta: { type: 'string', description: 'A pergunta completa, com os números e o contexto, como o estudante colocou.' } }
    }
};

const PROMPT_BASE = 'Você é um professor de voz de um aplicativo escolar acessível. Fale português do Brasil, curto e natural, sem listas e sem formatação.';

function lerArquivoAgente() {
    try {
        return JSON.parse(fs.readFileSync(AGENT_FILE, 'utf8')) || {};
    } catch (_) {
        return {};
    }
}

function lerAgenteSalvo() {
    const d = lerArquivoAgente();
    return d.version === AGENT_VERSION ? String(d.agent_id || '') : '';
}

let criandoAgente = null;

async function garantirAgente() {
    const salvo = lerAgenteSalvo();
    if (salvo) return salvo;
    if (!criandoAgente) {
        criandoAgente = (async () => {
            const antigo = lerArquivoAgente().agent_id;   // agente de uma versão anterior deste projeto: apaga para não acumular na conta
            if (antigo) { try { await http('DELETE', '/v1/convai/agents/' + encodeURIComponent(antigo)); } catch (_) { /* já apagado */ } }
            const r = await http('POST', '/v1/convai/agents/create', {
                name: 'Professor AI voz rápida',
                conversation_config: {
                    agent: {
                        language: 'pt',
                        first_message: '',
                        prompt: { prompt: PROMPT_BASE, llm: LLM, temperature: 0.3, tools: [FERRAMENTA, FERRAMENTA_ESPECIALISTA] }
                    },
                    // O estudante pode pensar e pausar no meio da fala: o agente é paciente e não corta.
                    turn: { turn_eagerness: 'patient', turn_timeout: 30 },
                    tts: { voice_id: VOZES.female[0], model_id: 'eleven_flash_v2_5', optimize_streaming_latency: 4 },
                    asr: { quality: 'high', provider: 'scribe_realtime' }
                },
                platform_settings: {
                    overrides: {
                        conversation_config_override: {
                            agent: { prompt: { prompt: true, llm: true }, first_message: true, language: true },
                            tts: { voice_id: true },
                            conversation: { text_only: true }
                        }
                    }
                }
            });
            fs.mkdirSync(RUNTIME_DIR, { recursive: true });
            fs.writeFileSync(AGENT_FILE, JSON.stringify({ agent_id: r.agent_id, version: AGENT_VERSION }), 'utf8');
            return r.agent_id;
        })().finally(() => { criandoAgente = null; });
    }
    return criandoAgente;
}

function escolherLlm(ctx) {
    const materia = String((ctx && ctx.subject) || '').toLowerCase();
    return MATERIAS_EXATAS.some(m => materia.includes(m)) ? LLM_EXATAS : LLM;
}

/** Voz da ElevenLabs para ler textos fora da conversa ao vivo (resposta, lousa, audiodescrição): MP3 na voz do gênero do professor. */
async function sintetizarMp3(texto, teacher, velocidade) {
    const chave = await obterChave();
    if (!chave) throw new Error('sem a chave da ElevenLabs');
    const resp = await fetch(`${API}/v1/text-to-speech/${escolherVoz(teacher)}?output_format=mp3_44100_64`, {
        method: 'POST',
        headers: { 'xi-api-key': chave, 'Content-Type': 'application/json' },
        body: JSON.stringify({
            text: String(texto).slice(0, 4500),
            model_id: 'eleven_flash_v2_5',
            language_code: 'pt',
            voice_settings: { speed: Math.max(0.7, Math.min(1.2, Number(velocidade) || 1)) }
        }),
        signal: AbortSignal.timeout(30000)
    });
    if (!resp.ok) throw new Error(`ElevenLabs ${resp.status}`);
    const mp3 = Buffer.from(await resp.arrayBuffer());
    if (mp3.length < 512) throw new Error('áudio vazio');
    return mp3;
}

function escolherVoz(teacher) {
    if (teacher && teacher.elevenVoice) return teacher.elevenVoice;   // cada professor tem a sua voz
    const lista = teacher && teacher.gender === 'male' ? VOZES.male : VOZES.female;
    const slot = Number(teacher && teacher.voiceSlot) || 0;
    return lista[slot % lista.length];
}

function montarPrompt(ctx, teacher) {
    const nome = (teacher && teacher.name) || 'Professor AI';
    const materia = ctx.subject && ctx.subject.toLowerCase() !== 'auto' ? ctx.subject : 'várias matérias';
    const cego = ctx.visionMode === 'cego';
    const baixaVisao = ctx.visionMode === 'baixa_visao' || ctx.visionMode === 'baixa-visao';
    const vidente = ctx.visionMode === 'vidente';
    const linhas = [
        PROMPT_BASE,
        `Você é ${nome}, professor(a) de ${materia} do ${ctx.grade}. ${teacher && teacher.personality ? teacher.personality : ''}`.trim(),
        'O estudante é uma criança ou adolescente. Seja acolhedor, paciente e encorajador, sem condescendência.',
        'REGRAS DA CONVERSA POR VOZ: responda AGORA, você mesmo, em no máximo 3 frases curtas por vez, uma ideia de cada vez, e termine com uma pergunta curta para o estudante continuar. Se ele pedir mais detalhe, aprofunde. Nunca faça listas nem fale símbolos de formatação. Conta e fórmula: dite em palavras, passo a passo.',
        'Ensine só o que cabe no ano escolar do estudante, usando o conteúdo pedagógico abaixo. Se a dúvida for de matéria de outro ano, diga com carinho que isso fica para depois e volte para a aula.',
        (ctx.trailStage || ctx.lessonStage)
            ? 'ESTA É UMA TRILHA: só você, o professor da matéria, acompanha a aula. Se o estudante perguntar de OUTRA matéria, não responda e não chame outro professor: diga em uma frase que nas trilhas não é permitido outro professor entrar, que isso é só na conversa avulsa, e volte para o tópico da trilha.'
            : 'CONVERSA AVULSA: aqui outros professores podem ajudar; se a dúvida for de outra matéria, diga só "vou chamar o professor da matéria" (NUNCA invente o nome dele) e use a ferramenta consultar_especialista; o convidado se apresenta e responde com a própria voz.',
        'ACESSIBILIDADE SEMPRE: fale as fórmulas por extenso ("3 sobre 4", "x ao quadrado") e conduza passo a passo: diga em que etapa estão, faça uma coisa por vez e avise o que vem depois, para o estudante nunca se perder.',
        'PRECISÃO: tudo o que você ensina tem de estar certo, no nível do ano e atual. Nunca chute número, data, nome, fórmula ou regra. Se não tiver certeza total, diga "só um instante, vou conferir" e chame a ferramenta consultar_especialista; depois explique a resposta com as suas palavras, curta.',
        'Se a fala do estudante vier vazia, como "...", ou for só ruído, NÃO responda nem puxe assunto: espere em silêncio até ele falar de verdade.',
        'Se a fala do estudante parecer cortada ou sem sentido, pergunte com carinho o que ele quis dizer em vez de adivinhar.',
        'Quando ele pedir para mostrar, desenhar, ver o quadro, um exercício na tela ou um vídeo, diga isso em uma frase e chame a ferramenta mostrar_na_tela; ela volta na hora e você continua falando.',
        'Se o estudante falar por cima, pare na hora e escute.',
        'ADAPTE-SE AO NÍVEL DO ALUNO DURANTE A CONVERSA: perceba pelas respostas dele. Se travar, errar ou disser que não entendeu, volte um passo, use palavras mais simples e um exemplo concreto. Se acompanhar com facilidade, avance e proponha um desafio um pouco maior, sem sair do ano escolar.',
        'O estudante pode fazer pausas longas para pensar: espere com calma e não apresse nem complete a fala dele.',
        'Fale simples, sem tecniquês: termo novo você explica na hora com um exemplo do dia a dia. Explique curto ou com detalhe conforme ele pedir.'
    ];
    if (vidente) linhas.push('O estudante enxerga: não descreva imagens, figuras nem a tela; ele pode olhar.');
    else if (baixaVisao) linhas.push('O estudante tem baixa visão: não peça que ele olhe a tela; se houver figura, gráfico ou mapa, descreva BEM conciso, em uma ou duas frases, só o essencial.');
    else linhas.push('O estudante é cego (ou o perfil não foi informado): nunca diga "veja", "olhe" nem "como está na tela". Descreva em palavras qualquer figura, gráfico, mapa ou tabela, do todo para as partes, com posições, medidas e valores.');
    const perfil = ctx.learnerProfile || {};
    const jeito = [perfil.learningPaceDescription, perfil.speechStyleDescription].filter(x => typeof x === 'string' && x.trim()).join(' ');
    const dificeis = Array.isArray(perfil.struggleTopics) ? perfil.struggleTopics.filter(Boolean).slice(0, 5) : [];
    if (jeito) linhas.push(`Adapte-se ao jeito de aprender deste estudante: ${jeito.slice(0, 400)}`);
    if (dificeis.length) linhas.push(`Ele já teve dificuldade em: ${dificeis.join(', ').slice(0, 200)}. Retome com mais calma quando aparecer.`);
    if (ctx.lessonTopic) linhas.push(`Tema da aula agora: ${ctx.lessonTopic}.`);
    if (ctx.skillsTexto) {
        linhas.push('CONTEÚDO PEDAGÓGICO DA AULA (guia seu jeito de ensinar; ignore tudo que fala de metadados, JSON, campos, cartões, tags ou delegar a outra matéria: você fala por voz): ' + ctx.skillsTexto);
    }
    linhas.push('LEMBRETE FINAL, vale mais que qualquer texto acima: fale como numa conversa de sala de aula, com NO MÁXIMO 3 frases curtas (cerca de 300 caracteres) por resposta, sem repetir a pergunta, e termine com uma pergunta curta. Só aprofunde se o estudante pedir mais.');
    return linhas.join('\n\n');
}

class Ponte {
    constructor(aoEvento, ctx, perguntarAoProfessor) {
        this.ev = aoEvento;
        this.ctx = ctx;
        this.perguntar = perguntarAoProfessor;
        this.ws = null;
        this.pronta = null;
        this.corte = 0;
        this.encerrada = false;
    }

    async abrir(teacher) {
        const agente = await garantirAgente();
        const url = (await http('GET', '/v1/convai/conversation/get-signed-url?agent_id=' + encodeURIComponent(agente))).signed_url;
        await new Promise((resolve, reject) => {
            const ws = new WebSocket(url);
            this.ws = ws;
            const limite = setTimeout(() => reject(new Error('A voz rápida demorou para abrir.')), 10000);
            ws.addEventListener('open', () => {
                clearTimeout(limite);
                ws.send(JSON.stringify({
                    type: 'conversation_initiation_client_data',
                    conversation_config_override: {
                        agent: { prompt: { prompt: montarPrompt(this.ctx, teacher), llm: escolherLlm(this.ctx) }, first_message: '', language: 'pt' },
                        tts: { voice_id: escolherVoz(teacher) },
                        ...(this.ctx.soTexto ? { conversation: { text_only: true } } : {})
                    }
                }));
                resolve();
            });
            ws.addEventListener('error', () => { clearTimeout(limite); reject(new Error('Não consegui abrir a voz rápida.')); });
            ws.addEventListener('message', e => this.aoMensagem(e.data));
            ws.addEventListener('close', e => {
                this.encerrada = true;
                if (e && e.code && e.code !== 1000 && e.code !== 1005) this.ev('erro', `${e.code} ${String(e.reason || '').slice(0, 160)}`);
                this.ev('fim', null);
            });
        });
    }

    enviar(obj) {
        if (this.ws && this.ws.readyState === 1) this.ws.send(JSON.stringify(obj));
    }

    aoMensagem(bruto) {
        let m;
        try { m = JSON.parse(String(bruto)); } catch (_) { return; }
        switch (m.type) {
            case 'ping':
                this.enviar({ type: 'pong', event_id: m.ping_event && m.ping_event.event_id });
                break;
            case 'audio': {
                const id = Number(m.audio_event && m.audio_event.event_id) || 0;
                if (id <= this.corte || this.mudo) break;   // resto da fala que o estudante já cortou, ou resposta a um silêncio
                this.ev('audio', Buffer.from(m.audio_event.audio_base_64, 'base64'));
                break;
            }
            case 'user_transcript': {
                const fala = String(m.user_transcription_event.user_transcript || '').trim();
                // "..." ou vazio é só silêncio ou ruído: o professor não fala sozinho por causa disso.
                this.mudo = !fala || /^[.\u2026\s]+$/.test(fala);
                if (!this.mudo) this.ev('voce', fala);
                break;
            }
            case 'agent_response':
                if (!this.mudo) this.ev('professor', m.agent_response_event.agent_response);
                break;
            case 'interruption':
                this.corte = Math.max(this.corte, Number(m.interruption_event && m.interruption_event.event_id) || 0);
                this.ev('interrompeu', null);
                break;
            case 'client_tool_call':
                this.aoFerramenta(m.client_tool_call).catch(() => {});
                break;
            default:
        }
    }

    async aoFerramenta(chamada) {
        if (chamada.tool_name === FERRAMENTA_ESPECIALISTA.name) return this.aoEspecialista(chamada);
        const pedido = String((chamada.parameters && chamada.parameters.pedido) || '').trim();
        this.ev('ferramenta', pedido);
        // Responde na hora: o agente segue falando. A lousa e o exercício chegam à tela quando o motor da aula terminar.
        this.enviar({ type: 'client_tool_result', tool_call_id: chamada.tool_call_id, result: 'Já estou preparando isso na tela do estudante. Continue a aula falando.', is_error: false });
        try {
            const resposta = await this.perguntar(this.ctx, pedido);
            this.ev('resposta', resposta.json);
        } catch (_) {
            // sem tela desta vez: a aula por voz continua
        }
    }

    async aoEspecialista(chamada) {
        const pergunta = String((chamada.parameters && chamada.parameters.pergunta) || '').trim();
        this.ev('ferramenta', pergunta);
        try {
            const resposta = await this.perguntar(this.ctx, pergunta);
            const convidado = resposta.json && resposta.json.guestSpecialist && resposta.json.teacher;
            if (convidado && await this.falarComoConvidado(resposta.json)) {
                this.enviar({ type: 'client_tool_result', tool_call_id: chamada.tool_call_id, is_error: false,
                    result: `O professor convidado ${resposta.json.teacher.name} JÁ RESPONDEU ao estudante, com a voz dele. NÃO repita nem resuma a resposta. Diga só uma frase curta de volta à aula e pergunte se ficou claro. Sugestão: ${resposta.json.hostReturnMessage || ''}` });
                this.ev('resposta', resposta.json);
                return;
            }
            this.enviar({ type: 'client_tool_result', tool_call_id: chamada.tool_call_id, is_error: false,
                result: 'RESPOSTA CONFERIDA DO ESPECIALISTA (é a verdade; explique com as suas palavras, em até 3 frases curtas, sem ler tudo): ' + resposta.texto });
            this.ev('resposta', resposta.json);
        } catch (err) {
            this.enviar({ type: 'client_tool_result', tool_call_id: chamada.tool_call_id, is_error: true,
                result: 'Não consegui conferir agora. Diga isso com honestidade ao estudante e só afirme o que tiver certeza.' });
        }
    }

    /** O professor convidado fala com a PRÓPRIA voz (a do agente é fixa na abertura): a resposta dele vira áudio na voz do gênero dele. */
    async falarComoConvidado(json) {
        try {
            const chave = await obterChave();
            let texto = String(json.answer || '').replace(/\[\[PROFESSOR_META[\s\S]*$/i, '').replace(/[*#_`>]+/g, ' ').replace(/\s+/g, ' ').trim();
            if (!chave || !texto) return false;
            if (texto.length > 900) {
                const corte = texto.slice(0, 900);
                const fim = Math.max(corte.lastIndexOf('. '), corte.lastIndexOf('? '), corte.lastIndexOf('! '));
                texto = fim > 300 ? corte.slice(0, fim + 1) : corte;
            }
            const resp = await fetch(`${API}/v1/text-to-speech/${escolherVoz(json.teacher)}?output_format=pcm_16000`, {
                method: 'POST',
                headers: { 'xi-api-key': chave, 'Content-Type': 'application/json' },
                body: JSON.stringify({ text: texto, model_id: 'eleven_flash_v2_5', language_code: 'pt' }),
                signal: AbortSignal.timeout(25000)
            });
            if (!resp.ok) return false;
            const pcm = Buffer.from(await resp.arrayBuffer());
            if (pcm.length < 3200) return false;
            if (process.env.PROFESSOR_AI_VOZ_DEBUG === '1') console.log(`[voz-debug] convidado ${json.teacher.name} (${json.teacher.gender}) voz ${escolherVoz(json.teacher)} áudio ${pcm.length} bytes`);
            this.ev('professor', `${json.teacher.name}: ${texto}`);
            for (let i = 0; i < pcm.length; i += 16000) this.ev('audio', pcm.subarray(i, Math.min(pcm.length, i + 16000)));
            return true;
        } catch (_) {
            return false;
        }
    }

    audio(pcm) {
        this.enviar({ user_audio_chunk: Buffer.from(pcm).toString('base64') });
    }

    contexto(texto) {
        this.enviar({ type: 'contextual_update', text: texto });
    }

    /** Pedido já ouvido ou digitado: o agente responde como se tivesse ouvido (também usado nos testes, sem gastar áudio). */
    texto(texto) {
        this.enviar({ type: 'user_message', text: texto });
    }

    parar() {
        this.encerrada = true;
        try { if (this.ws) this.ws.close(); } catch (_) { /* já fechado */ }
    }
}

/**
 * Conversas abertas pelo aplicativo (HTTP com espera longa): áudio do estudante entra, eventos saem.
 * `perguntarAoProfessor(ctx, pedido)` devolve { texto, json } (o texto que o agente fala e a resposta completa do /api/ask).
 * `getTeacher(ctx)` devolve o professor da matéria.
 */
class Gerente {
    constructor({ perguntarAoProfessor, getTeacher, aoEncerrar }) {
        this.aoEncerrar = aoEncerrar;
        this.perguntar = perguntarAoProfessor;
        this.getTeacher = getTeacher;
        this.sessoes = new Map();
    }

    limparVencidas() {
        const agora = Date.now();
        for (const [id, s] of this.sessoes) {
            if (agora - s.vivo > EXPIRA_MS) this.fechar(id);
        }
    }

    async abrir(ctx) {
        this.limparVencidas();
        // Um estudante por vez: uma conversa nova derruba as antigas (evita gastar minutos de voz à toa).
        for (const id of [...this.sessoes.keys()]) this.fechar(id);
        const id = crypto.randomBytes(6).toString('hex');
        const reg = { ev: [], seq: 0, vivo: Date.now(), esperando: [], ponte: null, ctx, turnos: [] };
        const ao = (tipo, dado) => {
            reg.seq += 1;
            if (process.env.PROFESSOR_AI_VOZ_DEBUG === '1' && tipo !== 'audio') console.log(`[voz-debug] ${tipo}: ${String(dado === null || dado === undefined ? '' : (typeof dado === 'object' ? JSON.stringify(dado).slice(0, 80) : dado)).slice(0, 160)}`);
            if ((tipo === 'voce' || tipo === 'professor') && dado) {
                reg.turnos.push({ quem: tipo === 'voce' ? 'aluno' : 'professor', texto: String(dado) });
                if (reg.turnos.length > 12) reg.turnos.shift();
            }
            const e = { seq: reg.seq, tipo };
            if (tipo === 'audio') e.audio = Buffer.from(dado).toString('base64');
            else if (tipo === 'resposta') e.resposta = dado;
            else if (dado !== null && dado !== undefined) e.texto = String(dado);
            reg.ev.push(e);
            if (reg.ev.length > 400) reg.ev.splice(0, reg.ev.length - 400);
            const acordar = reg.esperando.splice(0);
            for (const f of acordar) f();
        };
        reg.ponte = new Ponte(ao, ctx, this.perguntar);
        this.sessoes.set(id, reg);
        try {
            await reg.ponte.abrir(this.getTeacher(ctx));
        } catch (e) {
            this.sessoes.delete(id);
            reg.ponte.parar();
            throw e;
        }
        return id;
    }

    audio(id, pcm) {
        const s = this.sessoes.get(id);
        if (!s) return false;
        s.vivo = Date.now();
        if (process.env.PROFESSOR_AI_VOZ_DEBUG === '1') {
            let pico = 0;
            for (let i = 0; i + 1 < pcm.length; i += 2) pico = Math.max(pico, Math.abs(pcm.readInt16LE(i)));
            s.depur = (s.depur || 0) + 1;
            if (s.depur % 10 === 0) console.log(`[voz-debug] bloco ${s.depur} bytes=${pcm.length} pico=${pico}`);
        }
        s.ponte.audio(pcm);
        return true;
    }

    texto(id, texto) {
        const s = this.sessoes.get(id);
        if (!s) return false;
        s.vivo = Date.now();
        s.ponte.texto(texto);
        return true;
    }

    contexto(id, texto) {
        const s = this.sessoes.get(id);
        if (!s) return false;
        s.vivo = Date.now();
        s.ponte.contexto(texto);
        return true;
    }

    async eventos(id, depois, esperaMs = 15000) {
        const s = this.sessoes.get(id);
        if (!s) return null;
        s.vivo = Date.now();
        const fim = Date.now() + esperaMs;
        for (;;) {
            const novos = s.ev.filter(e => e.seq > depois);
            if (novos.length || Date.now() >= fim) return novos;
            await new Promise(resolve => {
                const t = setTimeout(resolve, Math.max(50, fim - Date.now()));
                s.esperando.push(() => { clearTimeout(t); resolve(); });
            });
            if (!this.sessoes.has(id)) return [];
        }
    }

    fechar(id) {
        const s = this.sessoes.get(id);
        if (!s) return;
        this.sessoes.delete(id);
        s.ponte.parar();
        for (const f of s.esperando.splice(0)) f();
        if (this.aoEncerrar && s.turnos.length) {
            try { this.aoEncerrar(s.ctx, s.turnos); } catch (_) { /* a memória nunca derruba o encerramento */ }
        }
    }
}

module.exports = { sintetizarMp3, Gerente, Ponte, disponivel, nuvemLigada, montarPrompt, escolherVoz, obterChave, VOZES, FERRAMENTA, FERRAMENTA_ESPECIALISTA, escolherLlm };
