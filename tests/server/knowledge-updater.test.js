'use strict';

process.env.PROFESSOR_AI_AUTO_REFRESH = '0';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');

const curriculum = require('../../server/curriculum');
const skillLoader = require('../../server/skill-loader');
const knowledgeUpdater = require('../../server/knowledge-updater');
const serverModule = require('../../server/index');

const UPDATES_INDEX = skillLoader.UPDATES_INDEX_PATH;

function listenEphemeral(server) {
    return new Promise((resolve, reject) => {
        const onError = err => reject(err);
        server.once('error', onError);
        server.listen(0, '127.0.0.1', () => {
            server.off('error', onError);
            const addr = server.address();
            resolve(addr.port);
        });
    });
}

function requestJson(port, method, urlPath, bodyObj) {
    return new Promise((resolve, reject) => {
        const body = bodyObj !== undefined ? JSON.stringify(bodyObj) : null;
        const req = http.request({
            hostname: '127.0.0.1',
            port,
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

test('High School period skills align explicitly with Lei 14.945/2024 and base skill mandates up-to-date facts', () => {
    const base = fs.readFileSync(path.join(skillLoader.SKILLS_ROOT, 'core/professor-base.md'), 'utf8');
    assert.ok(base.includes('atualização constante'));
    assert.ok(base.includes('Skill da Apostila do Estudante'));

    for (const file of ['1-serie-em.md', '2-serie-em.md', '3-serie-em.md']) {
        const content = fs.readFileSync(path.join(skillLoader.SKILLS_ROOT, 'periodos', file), 'utf8');
        assert.ok(content.includes('14.945/2024'), `Falta referência à Lei 14.945/2024 em ${file}`);
    }
});

test('continuous knowledge update layer loads in classroom & trail prompts and respects TTL staleness', async () => {
    const grade = '1º ano do Ensino Médio';
    const subject = 'Biologia';
    const gradeData = curriculum.getGradeData(grade);
    const subjectData = curriculum.getSubjectData(grade, subject);
    const updatePath = path.join(skillLoader.SKILLS_ROOT, skillLoader.getSubjectUpdateRelPath(gradeData, subjectData));
    const prevUpdate = fs.existsSync(updatePath) ? fs.readFileSync(updatePath, 'utf8') : null;
    const prevIndex = fs.existsSync(UPDATES_INDEX) ? fs.readFileSync(UPDATES_INDEX, 'utf8') : null;

    try {
        const res = await knowledgeUpdater.refreshSubjectKnowledge({
            grade,
            subject,
            force: true,
            mockContent: '1. Atualizações curriculares\nLei 14.945 de 2024.\n2. Referências\nBNCC atualizada.'
        });
        assert.equal(res.ok, true);
        assert.equal(res.refreshed, true);
        assert.equal(res.freshness.status, 'fresh');

        const prompt = skillLoader.composeSystemPrompt({ gradeData, subjectData, mode: 'aula' });
        assert.ok(prompt.loadedSkills.includes('atualizacoes/1-serie-em/biologia.md'));
        assert.ok(prompt.content.includes('Lei 14.945 de 2024'));

        const trailPrompt = skillLoader.composeTrailSystemPrompt({
            gradeData,
            subjectDataList: [subjectData]
        });
        assert.ok(trailPrompt.loadedSkills.includes('atualizacoes/1-serie-em/biologia.md'));

        // TTL expiry check
        const twentyDaysAgo = new Date(Date.now() - (20 * 24 * 60 * 60 * 1000)).toISOString();
        assert.equal(skillLoader.isSubjectUpdateStale({ updatedAt: twentyDaysAgo, ttlDays: 14 }), true);
        assert.equal(skillLoader.isSubjectUpdateStale({ updatedAt: new Date().toISOString(), ttlDays: 14 }), false);
    } finally {
        if (prevUpdate !== null) {
            fs.writeFileSync(updatePath, prevUpdate, 'utf8');
        } else if (fs.existsSync(updatePath)) {
            fs.unlinkSync(updatePath);
            const dir = path.dirname(updatePath);
            if (fs.existsSync(dir) && fs.readdirSync(dir).length === 0) fs.rmdirSync(dir);
        }
        if (prevIndex !== null) {
            fs.writeFileSync(UPDATES_INDEX, prevIndex, 'utf8');
        } else if (fs.existsSync(UPDATES_INDEX)) {
            fs.unlinkSync(UPDATES_INDEX);
        }
    }
});

test('HTTP endpoints support per-student apostila upload, listing, deletion, and subject knowledge refresh', async t => {
    const port = await listenEphemeral(serverModule.server);
    t.after(() => new Promise(resolve => serverModule.server.close(resolve)));

    const studentA = 'http-test-aluna-a';
    const studentB = 'http-test-aluna-b';
    const grade = '6ª série do Ensino Fundamental';
    const subject = 'História';
    const g6 = curriculum.getGradeData(grade);
    const h6 = curriculum.getSubjectData(grade, subject);
    const updatePath = path.join(skillLoader.SKILLS_ROOT, skillLoader.getSubjectUpdateRelPath(g6, h6));
    const prevUpdate = fs.existsSync(updatePath) ? fs.readFileSync(updatePath, 'utf8') : null;
    const prevIndex = fs.existsSync(UPDATES_INDEX) ? fs.readFileSync(UPDATES_INDEX, 'utf8') : null;

    try {
        const txtContent = 'Capítulo 2: Mesopotâmia e Egito Antigo na 6ª série.\nExemplos da apostila da escola.';
        const uploadRes = await requestJson(port, 'POST', '/api/apostilas/upload', {
            studentId: studentA,
            grade,
            subject,
            title: 'Caderno Escola Modelo Cap 2',
            fileName: 'historia-cap2.txt',
            mimeType: 'text/plain',
            mode: 'extract',
            dataBase64: Buffer.from(txtContent, 'utf8').toString('base64')
        });
        assert.equal(uploadRes.status, 200);
        assert.equal(uploadRes.json.ok, true);
        assert.equal(uploadRes.json.entry.scope, 'student');

        const listA = await requestJson(
            port,
            'GET',
            `/api/apostilas?grade=${encodeURIComponent(grade)}&subject=${encodeURIComponent(subject)}&studentId=${encodeURIComponent(studentA)}`
        );
        assert.equal(listA.status, 200);
        assert.equal(listA.json.studentApostilas.length, 1);

        const listB = await requestJson(
            port,
            'GET',
            `/api/apostilas?grade=${encodeURIComponent(grade)}&subject=${encodeURIComponent(subject)}&studentId=${encodeURIComponent(studentB)}`
        );
        assert.equal(listB.status, 200);
        assert.equal(listB.json.studentApostilas.length, 0);

        const refreshRes = await requestJson(port, 'POST', '/api/skills/refresh', {
            grade,
            subject,
            force: true,
            mockContent: '1. Atualizações\nHistória da 6ª série alinhada à BNCC.\n2. Referências\nIPHAN e MEC.'
        });
        assert.equal(refreshRes.status, 200);
        assert.equal(refreshRes.json.ok, true);
        assert.equal(refreshRes.json.freshness.status, 'fresh');

        const delRes = await requestJson(port, 'POST', '/api/apostilas/delete', {
            studentId: studentA,
            entryId: uploadRes.json.entry.id
        });
        assert.equal(delRes.status, 200);
        assert.equal(delRes.json.deleted, true);
        assert.equal(delRes.json.remainingCount, 0);
    } finally {
        fs.rmSync(skillLoader.getStudentApostilaDir(studentA), { recursive: true, force: true });
        fs.rmSync(skillLoader.getStudentApostilaDir(studentB), { recursive: true, force: true });
        if (prevUpdate !== null) {
            fs.writeFileSync(updatePath, prevUpdate, 'utf8');
        } else if (fs.existsSync(updatePath)) {
            fs.unlinkSync(updatePath);
            const dir = path.dirname(updatePath);
            if (fs.existsSync(dir) && fs.readdirSync(dir).length === 0) fs.rmdirSync(dir);
        }
        if (prevIndex !== null) {
            fs.writeFileSync(UPDATES_INDEX, prevIndex, 'utf8');
        } else if (fs.existsSync(UPDATES_INDEX)) {
            fs.unlinkSync(UPDATES_INDEX);
        }
    }
});
