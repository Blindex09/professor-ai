'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawn, execFileSync } = require('node:child_process');

const SERVER_ENTRY = path.resolve(__dirname, '../../server/index.js');
const TEST_PORT = 18787;

function requestJson(method, urlPath, bodyObj) {
    return new Promise((resolve, reject) => {
        const body = bodyObj !== undefined ? JSON.stringify(bodyObj) : null;
        const req = http.request({
            hostname: '127.0.0.1',
            port: TEST_PORT,
            path: urlPath,
            method,
            headers: body ? {
                'Content-Type': 'application/json; charset=utf-8',
                'Content-Length': Buffer.byteLength(body, 'utf8')
            } : {}
        }, res => {
            let raw = '';
            res.setEncoding('utf8');
            res.on('data', chunk => { raw += chunk; });
            res.on('end', () => {
                resolve({
                    status: res.statusCode,
                    json: raw ? JSON.parse(raw) : null
                });
            });
        });
        req.on('error', reject);
        if (body) req.write(body);
        req.end();
    });
}

async function waitForServer(timeoutMs = 5000) {
    const start = Date.now();
    while (Date.now() - start < timeoutMs) {
        try {
            const res = await requestJson('GET', '/health');
            if (res.status === 200) return;
        } catch (_) {
            await new Promise(r => setTimeout(r, 150));
        }
    }
    throw new Error('Servidor de teste não iniciou a tempo.');
}

test('HTTP API endpoints enforce curriculum boundaries and report skills health', async t => {
    const serverProc = spawn(process.execPath, [SERVER_ENTRY], {
        env: { ...process.env, PORT: String(TEST_PORT), HOST: '127.0.0.1', PROFESSOR_AI_AUTO_REFRESH: '0' },
        stdio: ['ignore', 'pipe', 'pipe'],
        windowsHide: true
    });

    t.after(() => {
        if (!serverProc.killed) {
            serverProc.kill();
        }
    });

    await waitForServer();

    const health = await requestJson('GET', '/health');
    assert.equal(health.status, 200);
    assert.equal(health.json.ok, true);
    assert.equal(health.json.skillsReady, true);
    assert.equal(health.json.skillsCount, 26);
    assert.equal(typeof health.json.authenticated, 'boolean');

    const authStatus = await requestJson('GET', '/api/auth/status');
    assert.equal(authStatus.status, 200);
    assert.equal(authStatus.json.ok, true);
    assert.equal(typeof authStatus.json.cliReady, 'boolean');
    assert.equal(typeof authStatus.json.authenticated, 'boolean');
    assert.ok(typeof authStatus.json.message === 'string' && authStatus.json.message.length > 0);

    const skills = await requestJson('GET', '/api/skills');
    assert.equal(skills.status, 200);
    assert.equal(skills.json.ok, true);
    assert.ok(Array.isArray(skills.json.apostilas));

    const allCurriculum = await requestJson('GET', '/api/curriculum');
    assert.equal(allCurriculum.status, 200);
    assert.equal(allCurriculum.json.grades.length, 8);

    const grade8 = await requestJson('GET', `/api/curriculum?grade=${encodeURIComponent('8º ano do Ensino Fundamental')}`);
    assert.equal(grade8.status, 200);
    assert.ok(grade8.json.subjects.some(s => s.name === 'Ciências'));
    assert.ok(!grade8.json.subjects.some(s => s.name === 'Química'));

    const invalidGrade = await requestJson('GET', '/api/curriculum?grade=Invalido');
    assert.equal(invalidGrade.status, 400);

    const trilhaOutraMateria = await requestJson('POST', '/api/ask', {
        grade: '1ª série do Ensino Médio',
        subject: 'Física',
        mode: 'aula',
        trailStage: 'explicacao',
        lessonTopic: 'Cinemática escalar: Movimento Retilíneo Uniforme (MRU)',
        question: 'Me explica a Revolução Francesa'
    });
    assert.equal(trilhaOutraMateria.status, 200);
    assert.equal(trilhaOutraMateria.json.guestSpecialist, false, 'na trilha nenhum outro professor entra');
    assert.equal(trilhaOutraMateria.json.blockedGuest, 'História');
    assert.match(trilhaOutraMateria.json.answer, /nas trilhas não é permitido outro professor/);
    assert.match(trilhaOutraMateria.json.answer, /conversa avulsa/);

    const mismatchAsk = await requestJson('POST', '/api/ask', {
        grade: '8º ano do Ensino Fundamental',
        subject: 'Química',
        question: 'O que é estequiometria?'
    });
    assert.equal(mismatchAsk.status, 400);
    assert.ok(mismatchAsk.json.error.includes('não faz parte da grade'));

    const blockedGrade9Ask = await requestJson('POST', '/api/ask', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'Ciências',
        question: 'Mesmo sendo do 9º ano, quero aprender Física e Química do Ensino Médio agora.'
    });
    assert.equal(blockedGrade9Ask.status, 200);
    assert.equal(blockedGrade9Ask.json.blockedByGradeLock, true);
    assert.ok(blockedGrade9Ask.json.answer.includes('não são liberados no 9º ano do Ensino Fundamental'));

    const autoClarificationAsk = await requestJson('POST', '/api/ask', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'auto',
        question: 'Oi professor, hoje fui para a escola cedo.'
    });
    assert.equal(autoClarificationAsk.status, 200);
    assert.equal(autoClarificationAsk.json.needsSubjectClarification, true);
    assert.equal(autoClarificationAsk.json.detectedSubject, '');

    const autoGradeLockAsk = await requestJson('POST', '/api/ask', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'auto',
        question: 'Quero estudar estequiometria e química orgânica do Ensino Médio.'
    });
    assert.equal(autoGradeLockAsk.status, 200);
    assert.equal(autoGradeLockAsk.json.blockedByGradeLock, true);

    const mismatchTrail = await requestJson('POST', '/api/trail/generate', {
        grade: '9º ano do Ensino Fundamental',
        subjects: ['Matemática', 'Física'],
        dailyMinutes: 30,
        goal: 'escola',
        completedTopics: [],
        difficultyTopics: []
    });
    assert.equal(mismatchTrail.status, 400);
    assert.ok(mismatchTrail.json.error.includes('não faz parte da grade de 9º ano'));

    const unclearNoiseAsk = await requestJson('POST', '/api/ask', {
        grade: '8º ano do Ensino Fundamental',
        subject: 'Ciências',
        question: 'hum ah...'
    });
    assert.equal(unclearNoiseAsk.status, 200);
    assert.equal(unclearNoiseAsk.json.needsClarification, true);
    assert.equal(unclearNoiseAsk.json.clarificationKind, 'noise');
    assert.ok(unclearNoiseAsk.json.answer.includes('Pode repetir'));

    const unclearHalfAsk = await requestJson('POST', '/api/ask', {
        grade: '8º ano do Ensino Fundamental',
        subject: 'Ciências',
        question: 'professora eu queria entender porque'
    });
    assert.equal(unclearHalfAsk.status, 200);
    assert.equal(unclearHalfAsk.json.needsClarification, true);
    assert.equal(unclearHalfAsk.json.clarificationKind, 'half_spoken');
    assert.ok(unclearHalfAsk.json.answer.includes('professora eu queria entender porque'));

    // A voz rápida (ElevenLabs) é testada em tests/server/agente-voz.test.js; o antigo /api/stt não existe mais.
    const removedStt = await requestJson('POST', '/api/stt', {});
    assert.equal(removedStt.status, 404);

    const unknownRoute = await requestJson('GET', '/nao-existe');
    assert.equal(unknownRoute.status, 404);
});
