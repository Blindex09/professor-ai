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
const AGENT_VERSION = 2;

// Vozes da ElevenLabs que falam português do Brasil bem (as mesmas do Blind AI).
const VOZES = {
    female: ['Xb7hH8MSUJpSbSDYk0k2', 'XrExE9yKIg1WjnnlVkGX'],   // Alice, Matilda
    male: ['cjVigY5qzO86Huf0OWal', 'onwK4e9ZLuTAKqWW03F9']      // Eric, Daniel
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

const FERRAMENTA = {
    type: 'client',
    name: 'pedir_ao_professor',
    expects_response: true,
    response_timeout_secs: 120,
    description: 'Entrega ao professor da aula qualquer pedido de conteúdo escolar (explicar, dar exemplo, exercício, corrigir resposta, resumo, tirar dúvida da matéria) e devolve a resposta em texto.',
    parameters: {
        type: 'object',
        required: ['pedido'],
        properties: { pedido: { type: 'string', description: 'O pedido ou a pergunta do estudante, completo e com as palavras dele.' } }
    }
};

const PROMPT_BASE = 'Você é um professor de voz de um aplicativo escolar acessível. Fale português do Brasil, curto e natural, sem listas e sem formatação.';

function lerAgenteSalvo() {
    try {
        const d = JSON.parse(fs.readFileSync(AGENT_FILE, 'utf8'));
        return d && d.version === AGENT_VERSION ? String(d.agent_id || '') : '';
    } catch (_) {
        return '';
    }
}

let criandoAgente = null;

async function garantirAgente() {
    const salvo = lerAgenteSalvo();
    if (salvo) return salvo;
    if (!criandoAgente) {
        criandoAgente = (async () => {
            const r = await http('POST', '/v1/convai/agents/create', {
                name: 'Professor AI voz rápida',
                conversation_config: {
                    agent: {
                        language: 'pt',
                        first_message: '',
                        prompt: { prompt: PROMPT_BASE, llm: 'claude-sonnet-4-5', temperature: 0.3, tools: [FERRAMENTA] }
                    },
                    tts: { voice_id: VOZES.female[0], model_id: 'eleven_flash_v2_5' },
                    asr: { quality: 'high', provider: 'scribe_realtime' }
                },
                platform_settings: {
                    overrides: {
                        conversation_config_override: {
                            agent: { prompt: { prompt: true }, first_message: true, language: true },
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

function escolherVoz(teacher) {
    const lista = teacher && teacher.gender === 'male' ? VOZES.male : VOZES.female;
    const slot = Number(teacher && teacher.voiceSlot) || 0;
    return lista[slot % lista.length];
}

function montarPrompt(ctx, teacher) {
    const nome = (teacher && teacher.name) || 'Professor AI';
    const materia = ctx.subject && ctx.subject.toLowerCase() !== 'auto' ? ctx.subject : 'várias matérias';
    const cego = ctx.visionMode === 'cego';
    const baixaVisao = ctx.visionMode === 'baixa-visao';
    const linhas = [
        PROMPT_BASE,
        `Você é ${nome}, professor(a) de ${materia} do ${ctx.grade}. ${teacher && teacher.personality ? teacher.personality : ''}`.trim(),
        'O estudante é uma criança ou adolescente. Seja acolhedor, paciente e encorajador, sem condescendência. Frases curtas, uma ideia por vez, e termine convidando a continuar.',
        'Converse direto, sem usar a ferramenta, só em papo de sala de aula: cumprimento, confirmação, "pode repetir?", incentivo, pedido de calma ou de mais devagar.',
        'Para qualquer CONTEÚDO escolar (explicar, exemplo, exercício, corrigir resposta, resumo, dúvida da matéria), diga uma frase curtinha como "já vejo isso" ou "vamos lá" e chame a ferramenta pedir_ao_professor com o pedido completo do estudante. Depois fale a resposta que a ferramenta devolveu, quase palavra por palavra, em tom de aula, sem inventar nada que ela não trouxe.',
        'Nunca invente conteúdo escolar por conta própria: o conteúdo certo para a série vem sempre da ferramenta.',
        'Se o estudante falar por cima, pare na hora e escute.'
    ];
    if (cego) linhas.push('O estudante é cego: nunca diga "veja", "olhe" ou "como está na tela". Descreva o que for visual e dite fórmulas, tabelas e contas passo a passo.');
    else if (baixaVisao) linhas.push('O estudante tem baixa visão: prefira descrições faladas a pedir que ele olhe a tela.');
    if (ctx.lessonTopic) linhas.push(`Tema da aula agora: ${ctx.lessonTopic}.`);
    return linhas.join(' ');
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
                        agent: { prompt: { prompt: montarPrompt(this.ctx, teacher) }, first_message: '', language: 'pt' },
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
                if (id <= this.corte) break;   // resto da fala que o estudante já cortou
                this.ev('audio', Buffer.from(m.audio_event.audio_base_64, 'base64'));
                break;
            }
            case 'user_transcript':
                this.ev('voce', m.user_transcription_event.user_transcript);
                break;
            case 'agent_response':
                this.ev('professor', m.agent_response_event.agent_response);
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
        const pedido = String((chamada.parameters && chamada.parameters.pedido) || '').trim();
        this.ev('ferramenta', pedido);
        let resultado;
        let erro = false;
        try {
            const resposta = await Promise.race([
                this.perguntar(this.ctx, pedido),
                new Promise((_, rej) => setTimeout(() => rej(new Error('O professor demorou demais.')), TURNO_FERRAMENTA_MS))
            ]);
            this.ev('resposta', resposta.json);
            resultado = resposta.texto;
        } catch (e) {
            erro = true;
            resultado = `Não consegui buscar isso agora: ${e && e.message ? e.message : 'erro desconhecido'}`;
        }
        this.enviar({ type: 'client_tool_result', tool_call_id: chamada.tool_call_id, result: resultado, is_error: erro });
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
    constructor({ perguntarAoProfessor, getTeacher }) {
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
        const reg = { ev: [], seq: 0, vivo: Date.now(), esperando: [], ponte: null };
        const ao = (tipo, dado) => {
            reg.seq += 1;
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
    }
}

module.exports = { Gerente, Ponte, disponivel, nuvemLigada, montarPrompt, escolherVoz, obterChave, VOZES, FERRAMENTA };
