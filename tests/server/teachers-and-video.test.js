'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');
const { spawn, execFileSync } = require('node:child_process');

const curriculum = require('../../server/curriculum');
const teachers = require('../../server/teachers');
const {
    parseProfessorMeta,
    buildHostReturnMessage,
    sanitizePlainText,
    VIDEOS_DIR,
    IMAGES_DIR
} = require('../../server/index');

const SERVER_ENTRY = path.resolve(__dirname, '../../server/index.js');
const TEACHER_FACULTY_JAVA = path.resolve(__dirname, '../../app/src/main/java/br/com/professorai/TeacherFaculty.java');
const TEST_PORT = 18788;

function requestRaw(method, urlPath, bodyObj, extraHeaders = {}) {
    return new Promise((resolve, reject) => {
        const body = bodyObj !== undefined ? JSON.stringify(bodyObj) : null;
        const headers = { ...extraHeaders };
        if (body) {
            headers['Content-Type'] = 'application/json; charset=utf-8';
            headers['Content-Length'] = Buffer.byteLength(body, 'utf8');
        }
        const req = http.request({
            hostname: '127.0.0.1',
            port: TEST_PORT,
            path: urlPath,
            method,
            headers
        }, res => {
            const chunks = [];
            res.on('data', chunk => chunks.push(chunk));
            res.on('end', () => {
                resolve({
                    status: res.statusCode,
                    headers: res.headers,
                    buffer: Buffer.concat(chunks)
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
            const res = await requestRaw('GET', '/health');
            if (res.status === 200) return;
        } catch (_) {
            await new Promise(r => setTimeout(r, 150));
        }
    }
    throw new Error('Servidor de teste de vídeo não iniciou a tempo.');
}

test('server/teachers.js covers every curriculum subject and matches TeacherFaculty.java 1-to-1', () => {
    const javaSource = fs.readFileSync(TEACHER_FACULTY_JAVA, 'utf8');

    for (const gradeName of curriculum.GRADES) {
        const gradeData = curriculum.getGradeData(gradeName);
        for (const subj of gradeData.subjects) {
            const teacher = teachers.getTeacherForSubject(subj.name);
            assert.notEqual(teacher.id, 'professor-ai', `Matéria sem professor: ${subj.name}`);
            assert.ok(javaSource.includes(`"${teacher.name}"`), `TeacherFaculty.java sem ${teacher.name}`);
            assert.ok(javaSource.includes(`"${subj.name}"`), `TeacherFaculty.java sem matéria ${subj.name}`);
            assert.ok(typeof teacher.neuralVoice === 'string' && teacher.neuralVoice.endsWith('Neural'),
                `Professor sem voz neural pt-BR: ${teacher.name}`);
        }
    }
});

test('parseProfessorMeta extracts pedagogy flags, cleans metadata tag, populates boardNotes, and grade-locks suggestions', () => {
    const raw = [
        '**Excelente** raciocínio sobre frações!',
        'Vamos treinar agora um exercício de fixação.',
        '[[PROFESSOR_META:{"phase":"exercicio","nextAction":"propor_exercicio","shouldAdvanceTrail":true,"boardNotes":{"title":"Frações equivalentes","points":["Metade igual a 2 quartos","Multiplique numerador e denominador"],"highlight":"Mesma quantidade escrita diferente"},"learnerInsight":"Entende rápido com exemplos visuais","videoSuggestion":{"title":"Frações na cozinha","scenes":[{"title":"Cena 1","narration":"Imagine uma pizza dividida em 4 partes iguais.","visualNote":"Círculo dividido em 4 fatias iguais."}]}}]]'
    ].join('\n');

    const parsed = parseProfessorMeta(raw, 'explicacao', '8º ano do Ensino Fundamental', {
        subject: 'Matemática',
        lessonTopic: 'Frações'
    });
    assert.equal(parsed.text.includes('PROFESSOR_META'), false);
    assert.equal(parsed.text.includes('**'), false);
    assert.equal(parsed.classroom.phase, 'exercicio');
    assert.equal(parsed.classroom.nextAction, 'propor_exercicio');
    assert.equal(parsed.classroom.shouldAdvanceTrail, true);
    assert.equal(parsed.classroom.boardNotes.title, 'Frações equivalentes');
    assert.equal(parsed.classroom.boardNotes.points.length, 2);
    assert.equal(parsed.classroom.learnerInsight, 'Entende rápido com exemplos visuais');
    assert.ok(parsed.classroom.videoSuggestion);
    assert.equal(parsed.classroom.videoSuggestion.title, 'Frações na cozinha');

    // Fallback boardNotes generated cleanly even when AI omits metadata
    const plainOnly = parseProfessorMeta(
        'Porcentagem representa uma razão de base cem. No dia a dia usamos em descontos e juros simples.',
        'explicacao',
        '8º ano do Ensino Fundamental',
        { subject: 'Matemática', lessonTopic: 'Porcentagens' }
    );
    assert.ok(plainOnly.classroom.boardNotes);
    assert.equal(plainOnly.classroom.boardNotes.title, 'Porcentagens');
    assert.ok(plainOnly.classroom.boardNotes.points.length >= 1);

    // Video suggestion mentioning Ensino Médio Química in 9º ano must be blocked
    const forbidden = parseProfessorMeta(
        'Explicação de Ciências.\n[[PROFESSOR_META:{"phase":"explicacao","nextAction":"exibir_video","videoSuggestion":{"title":"Estequiometria de Química Orgânica","scenes":[{"title":"Aula","narration":"Reações orgânicas","visualNote":"Quadro"}]},"exerciseCard":{"title":"Química Orgânica","prompt":"Calcule hidrocarbonetos do Ensino Médio"}}]]',
        'explicacao',
        '9º ano do Ensino Fundamental'
    );
    assert.equal(forbidden.classroom.videoSuggestion, null);
    assert.equal(forbidden.classroom.autoShowVideo, false);
    assert.equal(forbidden.classroom.exerciseCard, null);

    // Valid exerciseCard + autoShowVideo extracted cleanly
    const autoMedia = parseProfessorMeta(
        'Vou soltar um vídeo rapidinho e deixar um exercício interativo.\n[[PROFESSOR_META:{"phase":"pratica","nextAction":"exibir_video","exerciseCard":{"title":"Desafio de Porcentagem","prompt":"Quanto é 10 por cento de 80?","options":["A) 8","B) 10","C) 16"],"hint":"Divida 80 por 10"},"videoSuggestion":{"title":"Porcentagem na prática","autoPlay":true,"scenes":[{"title":"Exemplo","narration":"Dez por cento equivale a dividir por dez.","visualNote":"Barra dividida em dez partes"}]}}]]',
        'explicacao',
        '8º ano do Ensino Fundamental'
    );
    assert.equal(autoMedia.classroom.autoShowVideo, true);
    assert.ok(autoMedia.classroom.exerciseCard);
    assert.equal(autoMedia.classroom.exerciseCard.title, 'Desafio de Porcentagem');
    assert.equal(autoMedia.classroom.exerciseCard.options.length, 3);
    assert.equal(autoMedia.classroom.exerciseCard.hint, 'Divida 80 por 10');

    // Unclosed tag cleanup
    assert.equal(
        sanitizePlainText('Texto limpo\n[[PROFESSOR_META:{"phase":"explicacao"').includes('PROFESSOR_META'),
        false
    );

    // delegateToSubject resolves valid same-grade delegation, blocks self-delegation and out-of-grade subjects
    const delegated = parseProfessorMeta(
        'Vou chamar o professor certo.\n[[PROFESSOR_META:{"phase":"explicacao","delegateToSubject":"História"}]]',
        'explicacao',
        '8º ano do Ensino Fundamental',
        { subject: 'Matemática', lessonTopic: 'Porcentagens' }
    );
    assert.equal(delegated.delegateToSubject, 'História');

    const selfDelegated = parseProfessorMeta(
        'Continuando.\n[[PROFESSOR_META:{"phase":"explicacao","delegateToSubject":"Matemática"}]]',
        'explicacao',
        '8º ano do Ensino Fundamental',
        { subject: 'Matemática' }
    );
    assert.equal(selfDelegated.delegateToSubject, '');

    const outOfGradeDelegated = parseProfessorMeta(
        'Vou verificar.\n[[PROFESSOR_META:{"phase":"explicacao","delegateToSubject":"Física"}]]',
        'explicacao',
        '9º ano do Ensino Fundamental',
        { subject: 'Língua Portuguesa' }
    );
    assert.equal(outOfGradeDelegated.delegateToSubject, '');

    const hostReturn = buildHostReturnMessage(
        teachers.getTeacherForSubject('Língua Portuguesa'),
        'Língua Portuguesa',
        'Concordância verbal',
        teachers.getTeacherForSubject('História'),
        'História'
    );
    assert.ok(hostReturn.includes('Obrigada, Professor Antônio'));
    assert.ok(hostReturn.includes('Língua Portuguesa'));
    assert.ok(hostReturn.includes('Concordância verbal'));
    assert.equal(hostReturn.includes('*'), false);
});

test('POST /api/video/generate and /api/image/generate adapt by visionMode and enforce grade lock', async t => {
    const serverProc = spawn(process.execPath, [SERVER_ENTRY], {
        env: {
            ...process.env,
            PORT: String(TEST_PORT),
            HOST: '127.0.0.1',
            PROFESSOR_AI_OFFLINE_MEDIA: '1'
        },
        stdio: ['ignore', 'pipe', 'pipe'],
        windowsHide: true
    });

    const createdVideos = [];
    const createdImages = [];
    t.after(() => {
        if (!serverProc.killed) {
            serverProc.kill();
        }
        for (const videoId of createdVideos) {
            const p = path.join(VIDEOS_DIR, `${videoId}.mp4`);
            try {
                if (fs.existsSync(p)) fs.unlinkSync(p);
            } catch (_) {
                // Ignore test video cleanup error.
            }
        }
        for (const imageId of createdImages) {
            const p = path.join(IMAGES_DIR, `${imageId}.png`);
            try {
                if (fs.existsSync(p)) fs.unlinkSync(p);
            } catch (_) {
                // Ignore test image cleanup error.
            }
        }
    });

    await waitForServer();

    const teachersResp = await requestRaw('GET', '/api/teachers');
    assert.equal(teachersResp.status, 200);
    const teachersJson = JSON.parse(teachersResp.buffer.toString('utf8'));
    assert.equal(teachersJson.ok, true);
    assert.ok(teachersJson.teachers.length >= 15);

    // Física is forbidden in 9º ano EF (for both video and image)
    const blockedVideo = await requestRaw('POST', '/api/video/generate', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'Física',
        lessonTopic: 'Leis de Newton',
        contextText: 'Movimento e força.'
    });
    assert.equal(blockedVideo.status, 400);

    const blockedImage = await requestRaw('POST', '/api/image/generate', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'Física',
        lessonTopic: 'Leis de Newton',
        contextText: 'Movimento e força.'
    });
    assert.equal(blockedImage.status, 400);

    // Generate high-contrast educational diagram PNG with audioDescription for baixa_visao
    const imageResp = await requestRaw('POST', '/api/image/generate', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'Ciências',
        lessonTopic: 'Hereditariedade e leis de Mendel',
        title: 'Leis de Mendel em 3 passos',
        visionMode: 'baixa_visao',
        diagramType: 'fluxo',
        elements: [
            { label: 'Geração P', detail: 'Cruzamento de plantas puras de ervilha.' },
            { label: 'Geração F1', detail: 'Todos os descendentes exibem traço dominante.' },
            { label: 'Geração F2', detail: 'Reaparece o traço recessivo na proporção 3 para 1.' }
        ]
    });
    assert.equal(imageResp.status, 200, imageResp.buffer.toString('utf8'));
    const imageJson = JSON.parse(imageResp.buffer.toString('utf8'));
    assert.equal(imageJson.ok, true);
    assert.equal(imageJson.teacherName, 'Professora Clara');
    assert.ok(imageJson.imageUrl.startsWith('/api/images/'));
    assert.ok(imageJson.audioDescription.includes('Geração P'));
    createdImages.push(imageJson.imageId);

    const pngFetch = await requestRaw('GET', imageJson.imageUrl);
    assert.equal(pngFetch.status, 200);
    assert.equal(pngFetch.headers['content-type'], 'image/png');
    assert.equal(pngFetch.buffer[0], 0x89);
    assert.equal(pngFetch.buffer.toString('ascii', 1, 4), 'PNG');

    // Valid Ciências lesson in 9º ano EF generates a real MP4 adapted for blind student
    const videoResp = await requestRaw('POST', '/api/video/generate', {
        grade: '9º ano do Ensino Fundamental',
        subject: 'Ciências',
        lessonTopic: 'Hereditariedade e leis de Mendel',
        title: 'Hereditariedade no 9º ano',
        visionMode: 'cego',
        contextText: 'Olá! Eu sou a Professora Clara.\nNesta aula vamos entender como características passam de pais para filhos.\nMendel observou ervilhas para descobrir padrões simples de herança.'
    });
    assert.equal(videoResp.status, 200, videoResp.buffer.toString('utf8'));
    const videoJson = JSON.parse(videoResp.buffer.toString('utf8'));
    assert.equal(videoJson.ok, true);
    assert.equal(videoJson.teacherName, 'Professora Clara');
    assert.ok(videoJson.videoId);
    assert.ok(videoJson.videoUrl.startsWith('/api/videos/'));
    assert.ok(videoJson.durationSeconds > 0);
    assert.ok(videoJson.transcript.includes('Descrição visual:'));
    createdVideos.push(videoJson.videoId);

    // Verify HTTP Range 206 streaming for Android VideoView
    const rangeResp = await requestRaw('GET', videoJson.videoUrl, undefined, {
        Range: 'bytes=0-511'
    });
    assert.equal(rangeResp.status, 206);
    assert.equal(rangeResp.headers['content-type'], 'video/mp4');
    assert.equal(rangeResp.headers['accept-ranges'], 'bytes');
    assert.ok(String(rangeResp.headers['content-range']).startsWith('bytes 0-511/'));
    assert.equal(rangeResp.buffer.length, 512);
    assert.ok(rangeResp.buffer.toString('ascii', 0, 32).includes('ftyp'));

    // Verify /api/tts returns valid audio bytes
    const ttsResp = await requestRaw('POST', '/api/tts', {
        text: 'Olá, eu sou a Professora Clara e hoje vamos estudar o ciclo da água.',
        subject: 'Ciências',
        rate: 1.0
    });
    assert.equal(ttsResp.status, 200);
    assert.ok(ttsResp.buffer.length > 512);
});

test('youtube_clipper strict filter accepts short on-topic lessons and blocks long, off-topic, and out-of-grade videos', () => {
    const serverDir = path.resolve(__dirname, '../../server');
    const pyCode = [
        'import json',
        'from youtube_clipper import score_and_filter_candidate',
        'good = {"title": "Ciclo da água e estados físicos - Ciências 5º ano", "channel": "Escola Brasil", "duration": 95, "description": "Explicação curta sobre evaporação e chuva"}',
        'too_long = {"title": "Ciclo da água completo", "channel": "Aula", "duration": 420, "description": ""}',
        'clickbait = {"title": "Ciclo da água no Minecraft gameplay!", "channel": "Gamer", "duration": 80, "description": ""}',
        'wrong_grade = {"title": "Fórmula de Bhaskara rápida - 9º ano", "channel": "Prof Mat", "duration": 90, "description": "Equação do 2º grau"}',
        'off_topic = {"title": "Receita de bolo de chocolate fácil", "channel": "Culinária", "duration": 90, "description": ""}',
        'out = {',
        '  "good": score_and_filter_candidate(good, "5º ano do Ensino Fundamental", "Ciências", "Ciclo da água estados físicos"),',
        '  "too_long": score_and_filter_candidate(too_long, "5º ano do Ensino Fundamental", "Ciências", "Ciclo da água"),',
        '  "clickbait": score_and_filter_candidate(clickbait, "5º ano do Ensino Fundamental", "Ciências", "Ciclo da água"),',
        '  "wrong_grade": score_and_filter_candidate(wrong_grade, "7º ano do Ensino Fundamental", "Matemática", "Bhaskara"),',
        '  "off_topic": score_and_filter_candidate(off_topic, "5º ano do Ensino Fundamental", "Ciências", "Ciclo da água")',
        '}',
        'print(json.dumps(out))'
    ].join('\n');

    const pyCmd = process.platform === 'win32' ? 'python' : 'python3';
    const raw = execFileSync(pyCmd, ['-c', pyCode], { cwd: serverDir, encoding: 'utf8', windowsHide: true });
    const res = JSON.parse(raw);
    assert.equal(res.good.accepted, true);
    assert.equal(res.too_long.accepted, false);
    assert.equal(res.clickbait.accepted, false);
    assert.equal(res.wrong_grade.accepted, false);
    assert.equal(res.off_topic.accepted, false);
});
