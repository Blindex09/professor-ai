'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const path = require('node:path');
const { spawn } = require('node:child_process');

const SERVER_ENTRY = path.resolve(__dirname, '../../server/index.js');
const TEST_PORT = 18791;

// Estes testes não falam com a ElevenLabs: eles nunca leem a chave real do cofre do Blind AI.
process.env.BLIND_COFRE = path.join(__dirname, 'nao-existe-cofre.json');
delete process.env.ELEVENLABS_API_KEY;
const agenteVoz = require('../../server/agente-voz.js');

const ctxBase = { grade: '6ª série do Ensino Fundamental', subject: 'Matemática', visionMode: 'cego', lessonTopic: 'Frações' };
const professor = { name: 'Professor Carlos', gender: 'male', voiceSlot: 2, personality: 'Paciente e metódico.' };

test('o prompt do professor de voz leva série, matéria, tema, perfil visual e a regra de usar a ferramenta', () => {
    const prompt = agenteVoz.montarPrompt(ctxBase, professor);
    assert.match(prompt, /Professor Carlos/);
    assert.match(prompt, /Matemática/);
    assert.match(prompt, /6ª série do Ensino Fundamental/);
    assert.match(prompt, /Frações/);
    assert.match(prompt, /mostrar_na_tela/);
    assert.match(prompt, /cego/i);
    assert.doesNotMatch(prompt, /undefined|null/);

    const baixa = agenteVoz.montarPrompt({ ...ctxBase, visionMode: 'baixa-visao' }, professor);
    assert.match(baixa, /baixa visão/i);
    // fala clara e precisão valem para qualquer perfil; a descrição de figuras segue o perfil visual
    const vidente = agenteVoz.montarPrompt({ ...ctxBase, visionMode: 'vidente' }, professor);
    for (const p of [prompt, baixa, vidente]) {
        assert.match(p, /ACESSIBILIDADE SEMPRE/);
        assert.match(p, /consultar_especialista/);
    }
    assert.match(prompt, /Descreva em palavras qualquer figura/);
    assert.match(baixa, /BEM conciso/);
    assert.match(vidente, /não descreva imagens/);
    assert.doesNotMatch(vidente, /Descreva em palavras/);
    assert.match(agenteVoz.montarPrompt({ ...ctxBase, visionMode: 'baixa_visao' }, professor), /BEM conciso/);
});

test('matérias de cálculo usam o modelo maior na voz; as outras, o rápido', () => {
    assert.equal(agenteVoz.escolherLlm({ subject: 'Matemática' }), process.env.PROFESSOR_AI_VOZ_LLM_EXATAS || 'claude-sonnet-4-5');
    assert.equal(agenteVoz.escolherLlm({ subject: 'Física' }), process.env.PROFESSOR_AI_VOZ_LLM_EXATAS || 'claude-sonnet-4-5');
    assert.equal(agenteVoz.escolherLlm({ subject: 'História' }), process.env.PROFESSOR_AI_VOZ_LLM || 'claude-haiku-4-5');
    assert.equal(agenteVoz.FERRAMENTA_ESPECIALISTA.name, 'consultar_especialista');
    assert.deepEqual(agenteVoz.FERRAMENTA_ESPECIALISTA.parameters.required, ['pergunta']);
});

test('a voz do professor segue o gênero dele, só com vozes de português do Brasil conhecidas', () => {
    const masculina = agenteVoz.escolherVoz({ gender: 'male', voiceSlot: 5 });
    const feminina = agenteVoz.escolherVoz({ gender: 'female', voiceSlot: 0 });
    assert.ok(agenteVoz.VOZES.male.includes(masculina));
    assert.ok(agenteVoz.VOZES.female.includes(feminina));
    assert.ok(agenteVoz.VOZES.female.includes(agenteVoz.escolherVoz(undefined)));
});

test('a ferramenta do agente só prepara a tela e volta na hora', () => {
    assert.equal(agenteVoz.FERRAMENTA.name, 'mostrar_na_tela');
    assert.deepEqual(agenteVoz.FERRAMENTA.parameters.required, ['pedido']);
    assert.equal(agenteVoz.FERRAMENTA.expects_response, true);
});

test('sem a chave da ElevenLabs a voz rápida fica indisponível e a conversa não abre', async () => {
    assert.equal(await agenteVoz.disponivel(), false);
    const gerente = new agenteVoz.Gerente({ perguntarAoProfessor: async () => ({ texto: '', json: {} }), getTeacher: () => professor });
    await assert.rejects(() => gerente.abrir(ctxBase));
    assert.equal(gerente.audio('naoexiste00', Buffer.alloc(10)), false);
    assert.equal(await gerente.eventos('naoexiste00', 0, 50), null);
});

function request(method, urlPath, bodyObj) {
    return new Promise((resolve, reject) => {
        const body = bodyObj !== undefined ? JSON.stringify(bodyObj) : null;
        const req = http.request({
            hostname: '127.0.0.1', port: TEST_PORT, path: urlPath, method,
            headers: body ? { 'Content-Type': 'application/json; charset=utf-8', 'Content-Length': Buffer.byteLength(body) } : {}
        }, res => {
            let raw = '';
            res.setEncoding('utf8');
            res.on('data', c => { raw += c; });
            res.on('end', () => resolve({ status: res.statusCode, json: raw ? JSON.parse(raw) : null }));
        });
        req.on('error', reject);
        if (body) req.write(body);
        req.end();
    });
}

test('rotas /api/voz: desligada por variável, recusa abrir e não conhece conversas inexistentes', async t => {
    const proc = spawn(process.execPath, [SERVER_ENTRY], {
        env: { ...process.env, PORT: String(TEST_PORT), HOST: '127.0.0.1', PROFESSOR_AI_AUTO_REFRESH: '0', PROFESSOR_AI_VOZ_NUVEM: '0' },
        stdio: ['ignore', 'pipe', 'pipe'],
        windowsHide: true
    });
    t.after(() => { if (!proc.killed) proc.kill(); });
    for (let i = 0; i < 40; i++) {
        try { if ((await request('GET', '/health')).status === 200) break; } catch (_) { await new Promise(r => setTimeout(r, 150)); }
    }

    const status = await request('GET', '/api/voz/status');
    assert.equal(status.status, 200);
    assert.equal(status.json.disponivel, false);
    assert.equal(status.json.nuvemLigada, false);

    const semSerie = await request('POST', '/api/voz/abrir', { subject: 'Matemática' });
    assert.equal(semSerie.status, 400);

    const desligada = await request('POST', '/api/voz/abrir', { grade: '6ª série do Ensino Fundamental', subject: 'Matemática' });
    assert.equal(desligada.status, 503);

    assert.equal((await request('GET', '/api/voz/aaaaaaaaaaaa/eventos?depois=0')).status, 404);
    assert.equal((await request('POST', '/api/voz/aaaaaaaaaaaa/texto', { texto: 'oi' })).status, 404);
    assert.equal((await request('POST', '/api/voz/aaaaaaaaaaaa/fechar', {})).status, 200);
});

test('todo professor fala com voz do próprio gênero: voz rápida, voz neural da leitura e nome', () => {
    const teachersMod = require('../../server/teachers.js');
    const femininas = ['pt-BR-FranciscaNeural', 'pt-BR-ThalitaMultilingualNeural'];
    for (const t of teachersMod.listTeachers()) {
        const feminino = /^Professora /.test(t.name);
        assert.equal(t.gender, feminino ? 'female' : 'male', `${t.name}: gênero do cadastro`);
        assert.equal(femininas.includes(t.neuralVoice), feminino, `${t.name}: voz neural`);
        const lista = feminino ? agenteVoz.VOZES.female : agenteVoz.VOZES.male;
        assert.ok(lista.includes(agenteVoz.escolherVoz(t)), `${t.name}: voz rápida`);
    }
});

test('em cada ano escolar, matérias de professores diferentes têm vozes diferentes', () => {
    const teachersMod = require('../../server/teachers.js');
    const curriculum = require('../../server/curriculum.js');
    for (const grade of curriculum.GRADES) {
        const nome = typeof grade === 'string' ? grade : grade.name;
        const vozDe = new Map();
        for (const materia of curriculum.getGradeData(nome).subjects) {
            const professor = teachersMod.getTeacherForSubject(materia.name);
            const voz = agenteVoz.escolherVoz(professor);
            assert.equal(vozDe.get(voz) || professor.name, professor.name, `${nome}: voz repetida em ${materia.name}`);
            vozDe.set(voz, professor.name);
        }
    }
});

test('a voz ao vivo espera pausas, fala simples e usa o jeito de aprender do estudante', () => {
    const prompt = agenteVoz.montarPrompt({ ...ctxBase, learnerProfile: { learningPaceDescription: 'Ritmo calmo', struggleTopics: ['Frações'] } }, professor);
    assert.match(prompt, /pausas longas/);
    assert.match(prompt, /sem tecniquês/);
    assert.match(prompt, /ADAPTE-SE AO NÍVEL/);
    assert.match(prompt, /Ritmo calmo/);
    assert.match(prompt, /dificuldade em: Frações/);
});
