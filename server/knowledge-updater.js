'use strict';

const fs = require('fs');
const path = require('path');

const curriculum = require('./curriculum');
const skillLoader = require('./skill-loader');

const KNOWLEDGE_TTL_DAYS = Math.max(1, Number(process.env.KNOWLEDGE_TTL_DAYS) || 14);
const ERROR_COOLDOWN_MS = 30 * 60 * 1000;
const MAX_UPDATE_CHARS = 9000;

const inFlightByKey = new Map();
const lastErrorByKey = new Map();

function buildKey(gradeData, subjectData) {
    return `${gradeData.skillSlug}::${subjectData.skillSlug}`;
}

function getKnowledgeFreshness(gradeData, subjectData) {
    if (!gradeData || !subjectData) {
        return {
            status: 'missing',
            updatedAt: null,
            expiresAt: null,
            academicYear: new Date().getFullYear(),
            ttlDays: KNOWLEDGE_TTL_DAYS
        };
    }

    const key = buildKey(gradeData, subjectData);
    const meta = skillLoader.getSubjectUpdateMeta(gradeData, subjectData);
    const relPath = skillLoader.getSubjectUpdateRelPath(gradeData, subjectData);
    const fullPath = path.join(skillLoader.SKILLS_ROOT, relPath);
    const fileExists = fs.existsSync(fullPath);

    let status = 'missing';
    let expiresAt = null;
    if (meta && meta.updatedAt && fileExists) {
        const updatedMs = Date.parse(meta.updatedAt);
        const ttlDays = Number.isFinite(Number(meta.ttlDays)) && Number(meta.ttlDays) > 0
            ? Number(meta.ttlDays)
            : KNOWLEDGE_TTL_DAYS;
        if (Number.isFinite(updatedMs)) {
            expiresAt = new Date(updatedMs + (ttlDays * 24 * 60 * 60 * 1000)).toISOString();
            status = skillLoader.isSubjectUpdateStale(meta, ttlDays) ? 'stale' : 'fresh';
        }
    }

    if (inFlightByKey.has(key)) {
        status = 'refreshing';
    }

    return {
        status,
        updatedAt: meta && meta.updatedAt ? meta.updatedAt : null,
        expiresAt,
        academicYear: (meta && meta.academicYear) || new Date().getFullYear(),
        ttlDays: (meta && meta.ttlDays) || KNOWLEDGE_TTL_DAYS
    };
}

function saveSubjectUpdateEntry({ gradeData, subjectData, gradeName, subjectName, bodyText, sourceSummary, academicYear, sanitizePlainText }) {
    const relPath = skillLoader.getSubjectUpdateRelPath(gradeData, subjectData);
    const fullPath = path.join(skillLoader.SKILLS_ROOT, relPath);
    fs.mkdirSync(path.dirname(fullPath), { recursive: true });

    const clean = typeof sanitizePlainText === 'function'
        ? sanitizePlainText
        : (txt => String(txt || '').replace(/[*_#`~|^\\<>\[\]{}$]/g, '').trim());

    const nowIso = new Date().toISOString();
    const dateBr = nowIso.slice(0, 10).split('-').reverse().join('/');
    let safeBody = clean(bodyText);
    if (!safeBody) {
        throw new Error('Conteúdo de atualização vazio após limpeza.');
    }

    const header = [
        `Skill de Atualização Contínua: ${subjectName} (${gradeName})`,
        `Atualizada em: ${dateBr} | Ano letivo: ${academicYear}`,
        sourceSummary ? `Referências consultadas: ${clean(sourceSummary)}` : ''
    ].filter(Boolean).join('\n');

    let combined = clean(`${header}\n\n${safeBody}`);
    if (combined.length > MAX_UPDATE_CHARS) {
        const minCut = Math.floor(MAX_UPDATE_CHARS * 0.65);
        const w = combined.slice(0, MAX_UPDATE_CHARS + 1);
        let cut = Math.max(w.lastIndexOf('\n\n'), w.lastIndexOf('. ') + 1);
        if (cut < minCut) cut = w.lastIndexOf(' ') >= minCut ? w.lastIndexOf(' ') : MAX_UPDATE_CHARS;
        combined = combined.slice(0, cut).trim();
    }
    fs.writeFileSync(fullPath, `${combined}\n`, 'utf8');

    const indexPath = skillLoader.UPDATES_INDEX_PATH;
    fs.mkdirSync(path.dirname(indexPath), { recursive: true });
    const all = skillLoader.listSubjectUpdates();
    const entry = {
        key: buildKey(gradeData, subjectData),
        grade: gradeName,
        subject: subjectName,
        periodSlug: gradeData.skillSlug,
        subjectSlug: subjectData.skillSlug,
        skillFile: relPath,
        academicYear,
        ttlDays: KNOWLEDGE_TTL_DAYS,
        updatedAt: nowIso
    };
    const pos = all.findIndex(item => item && item.key === entry.key);
    if (pos >= 0) {
        all[pos] = entry;
    } else {
        all.push(entry);
    }
    fs.writeFileSync(indexPath, `${JSON.stringify(all, null, 2)}\n`, 'utf8');
    return { entry, fullPath, relPath, charCount: combined.length };
}

async function refreshSubjectKnowledge({ grade, subject, force = false, helpers = null, mockContent = null }) {
    const gradeName = String(grade || '').trim();
    const subjectName = String(subject || '').trim();
    const gradeData = curriculum.getGradeData(gradeName);
    if (!gradeData) {
        throw new Error(`Período escolar inválido ("${gradeName}").`);
    }
    const subjectData = curriculum.getSubjectData(gradeName, subjectName);
    if (!subjectData) {
        throw new Error(`A matéria "${subjectName}" não pertence ao período "${gradeName}".`);
    }

    const key = buildKey(gradeData, subjectData);
    const currentFreshness = getKnowledgeFreshness(gradeData, subjectData);
    if (!force && !mockContent && currentFreshness.status === 'fresh') {
        return {
            ok: true,
            refreshed: false,
            freshness: currentFreshness,
            entry: skillLoader.getSubjectUpdateMeta(gradeData, subjectData)
        };
    }

    if (inFlightByKey.has(key)) {
        return inFlightByKey.get(key);
    }

    const job = (async () => {
        const academicYear = new Date().getFullYear();
        const sanitizeFn = helpers && typeof helpers.sanitizePlainText === 'function'
            ? helpers.sanitizePlainText
            : null;

        if (typeof mockContent === 'string' && mockContent.trim()) {
            const saved = saveSubjectUpdateEntry({
                gradeData,
                subjectData,
                gradeName,
                subjectName,
                bodyText: mockContent,
                sourceSummary: 'Teste automatizado / curadoria oficial',
                academicYear,
                sanitizePlainText: sanitizeFn
            });
            lastErrorByKey.delete(key);
            return {
                ok: true,
                refreshed: true,
                freshness: getKnowledgeFreshness(gradeData, subjectData),
                entry: saved.entry
            };
        }

        const h = helpers || require('./index');
        const cliEntry = h.resolveGeminiEntry();
        if (!cliEntry) {
            throw new Error('Motor de IA não encontrado neste computador para atualizar a matéria.');
        }

        const dateStr = new Date().toLocaleDateString('pt-BR');
        const systemPrompt = [
            'Você é o curador pedagógico do Professor AI para o currículo brasileiro.',
            `Pesquise na web informações oficiais e recentes (${academicYear}) sobre o ensino de "${subjectName}" no período "${gradeName}".`,
            '',
            'Regras obrigatórias:',
            '1. Priorize fontes oficiais brasileiras (MEC, BNCC, INEP, ENEM, PNLD, IBGE, ABL e legislação educacional como a Lei nº 14.945/2024 no Ensino Médio).',
            '2. Inclua apenas conteúdos próprios desta série, sem antecipar temas de anos seguintes.',
            '3. Escreva exclusivamente em texto puro em português do Brasil, sem asteriscos, #, crases, links Markdown, colchetes ou LaTeX.',
            '4. Organize exatamente nestas 3 seções numeradas:',
            '1. Atualizações curriculares e oficiais recentes para esta série e matéria',
            '2. Dados e referências atuais que evitam conteúdo desatualizado nas aulas',
            '3. Orientações práticas para o professor conduzir a aula hoje'
        ].join('\n');

        const stdinPayload = [
            `Data atual: ${dateStr} (ano letivo ${academicYear})`,
            `Período escolar: ${gradeName}`,
            `Matéria: ${subjectName}`,
            `Tópicos previstos na grade do app: ${(subjectData.lessons || []).join('; ')}`,
            '',
            'Pesquise na web agora se houver dados demográficos (IBGE), regras do ENEM/INEP, diretrizes da BNCC/MEC, descobertas científicas recentes ou atualizações curriculares pertinentes a esta série e matéria, e produza uma skill de atualização enxuta e confiável.'
        ].join('\n');

        const fixedPrompt = 'Pesquise na web as informações escolares mais atualizadas para esta série e matéria e responda apenas em texto puro, sem Markdown.';
        const result = await h.runGeminiCli(cliEntry, systemPrompt, stdinPayload, fixedPrompt);
        const raw = (result && (result.responseText || result.rawStdout)) || '';
        if (!raw.trim()) {
            throw new Error('A IA não retornou conteúdo ao pesquisar atualizações.');
        }

        const saved = saveSubjectUpdateEntry({
            gradeData,
            subjectData,
            gradeName,
            subjectName,
            bodyText: raw,
            sourceSummary: 'Pesquisa web oficial MEC, BNCC, INEP, IBGE',
            academicYear,
            sanitizePlainText: h.sanitizePlainText
        });
        lastErrorByKey.delete(key);
        inFlightByKey.delete(key);
        return {
            ok: true,
            refreshed: true,
            freshness: getKnowledgeFreshness(gradeData, subjectData),
            entry: saved.entry
        };
    })().catch(err => {
        lastErrorByKey.set(key, Date.now());
        throw err;
    }).finally(() => {
        inFlightByKey.delete(key);
    });

    inFlightByKey.set(key, job);
    return job;
}

function scheduleBackgroundRefreshIfStale(grade, subject, helpers) {
    if (process.env.PROFESSOR_AI_AUTO_REFRESH === '0') {
        return false;
    }
    const gradeData = curriculum.getGradeData(grade);
    const subjectData = gradeData ? curriculum.getSubjectData(grade, subject) : null;
    if (!gradeData || !subjectData) {
        return false;
    }

    const freshness = getKnowledgeFreshness(gradeData, subjectData);
    if (freshness.status !== 'missing' && freshness.status !== 'stale') {
        return false;
    }

    const key = buildKey(gradeData, subjectData);
    const lastErrMs = lastErrorByKey.get(key) || 0;
    if ((Date.now() - lastErrMs) < ERROR_COOLDOWN_MS) {
        return false;
    }

    const h = helpers || require('./index');
    if (typeof h.resolveGeminiEntry === 'function' && !h.resolveGeminiEntry()) {
        return false;
    }
    if (typeof h.getGeminiAuthStatus === 'function') {
        const auth = h.getGeminiAuthStatus();
        if (!auth || !auth.authenticated) {
            return false;
        }
    }

    setImmediate(() => {
        refreshSubjectKnowledge({
            grade: gradeData.name || grade,
            subject: subjectData.name || subject,
            force: false,
            helpers: h
        }).catch(() => {});
    });
    return true;
}

function getAllCurriculumPairs() {
    const pairs = [];
    for (const gradeName of curriculum.GRADES) {
        const gradeData = curriculum.getGradeData(gradeName);
        if (!gradeData) continue;
        for (const subjectData of gradeData.subjects) {
            pairs.push({ gradeName, subjectName: subjectData.name, gradeData, subjectData });
        }
    }
    return pairs;
}

module.exports = {
    KNOWLEDGE_TTL_DAYS,
    getKnowledgeFreshness,
    refreshSubjectKnowledge,
    scheduleBackgroundRefreshIfStale,
    getAllCurriculumPairs
};
