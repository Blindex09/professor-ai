'use strict';

const fs = require('fs');
const path = require('path');

const SKILLS_ROOT = path.join(__dirname, 'skills');
const APOSTILAS_INDEX_PATH = path.join(SKILLS_ROOT, 'apostilas', 'index.json');
const STUDENT_APOSTILAS_ROOT = path.join(SKILLS_ROOT, 'apostilas', 'alunos');
const UPDATES_ROOT = path.join(SKILLS_ROOT, 'atualizacoes');
const UPDATES_INDEX_PATH = path.join(UPDATES_ROOT, 'index.json');
const CORE_SKILL = 'core/professor-base.md';
const MODE_SKILLS = {
    aula: 'modos/aula-guiada.md',
    duvida: 'modos/tirar-duvida.md'
};

function sanitizeStudentId(raw) {
    if (typeof raw !== 'string') return '';
    const trimmed = raw.trim();
    return /^[a-zA-Z0-9_-]{4,64}$/.test(trimmed) ? trimmed : '';
}

function readSkill(relPath) {
    const fullPath = path.join(SKILLS_ROOT, relPath);
    if (!fs.existsSync(fullPath)) {
        throw new Error(`Skill não encontrada: ${relPath}`);
    }
    const content = fs.readFileSync(fullPath, 'utf8').trim();
    if (!content) {
        throw new Error(`Skill vazia: ${relPath}`);
    }
    return content;
}

function getApostilaSkillRelPath(gradeData, subjectData) {
    return `apostilas/${gradeData.skillSlug}/${subjectData.skillSlug}.md`;
}

function getSubjectUpdateRelPath(gradeData, subjectData) {
    return `atualizacoes/${gradeData.skillSlug}/${subjectData.skillSlug}.md`;
}

function getStudentApostilaDir(studentId) {
    const safeId = sanitizeStudentId(studentId);
    if (!safeId) return '';
    return path.join(STUDENT_APOSTILAS_ROOT, safeId);
}

function getStudentApostilaIndexPath(studentId) {
    const dir = getStudentApostilaDir(studentId);
    return dir ? path.join(dir, 'index.json') : '';
}

function getStudentApostilaSkillRelPath(studentId, gradeData, subjectData) {
    const safeId = sanitizeStudentId(studentId);
    if (!safeId) return '';
    return `apostilas/alunos/${safeId}/${gradeData.skillSlug}/${subjectData.skillSlug}.md`;
}

function readJsonList(filePath) {
    if (!filePath || !fs.existsSync(filePath)) return [];
    try {
        const parsed = JSON.parse(fs.readFileSync(filePath, 'utf8'));
        return Array.isArray(parsed) ? parsed : [];
    } catch (_) {
        return [];
    }
}

function listIngestedApostilas() {
    return readJsonList(APOSTILAS_INDEX_PATH);
}

function listStudentApostilas(studentId, filters = {}) {
    const indexPath = getStudentApostilaIndexPath(studentId);
    const all = readJsonList(indexPath);
    if (!filters || (!filters.grade && !filters.subject && !filters.periodSlug && !filters.subjectSlug)) {
        return all;
    }
    return all.filter(item => {
        if (!item) return false;
        if (filters.grade && item.grade !== filters.grade) return false;
        if (filters.subject && item.subject !== filters.subject) return false;
        if (filters.periodSlug && item.periodSlug !== filters.periodSlug) return false;
        if (filters.subjectSlug && item.subjectSlug !== filters.subjectSlug) return false;
        return true;
    });
}

function listSubjectUpdates() {
    return readJsonList(UPDATES_INDEX_PATH);
}

function getSubjectUpdateMeta(gradeData, subjectData) {
    if (!gradeData || !subjectData) return null;
    const all = listSubjectUpdates();
    return all.find(item =>
        item
        && item.periodSlug === gradeData.skillSlug
        && item.subjectSlug === subjectData.skillSlug
    ) || null;
}

function isSubjectUpdateStale(meta, maxAgeDays = 14) {
    if (!meta || !meta.updatedAt) return true;
    const updatedMs = Date.parse(meta.updatedAt);
    if (!Number.isFinite(updatedMs)) return true;
    const ttlDays = Number.isFinite(Number(meta.ttlDays)) && Number(meta.ttlDays) > 0
        ? Number(meta.ttlDays)
        : maxAgeDays;
    return (Date.now() - updatedMs) > (ttlDays * 24 * 60 * 60 * 1000);
}

function appendOptionalSkill(relPath, loadedSkills, sections) {
    if (!relPath || loadedSkills.includes(relPath)) return false;
    const fullPath = path.join(SKILLS_ROOT, relPath);
    if (!fs.existsSync(fullPath)) return false;
    const text = fs.readFileSync(fullPath, 'utf8').trim();
    if (!text) return false;
    loadedSkills.push(relPath);
    sections.push(text);
    return true;
}

function composeSystemPrompt({ gradeData, subjectData, mode, studentId = '' }) {
    if (!gradeData || !gradeData.skillSlug) {
        throw new Error('Dados do período escolar ausentes para carregar a skill.');
    }
    if (!subjectData || !subjectData.skillSlug) {
        throw new Error('Dados da matéria escolar ausentes para carregar a skill.');
    }

    const modeRelPath = mode === 'aula' ? MODE_SKILLS.aula : MODE_SKILLS.duvida;
    const periodRelPath = `periodos/${gradeData.skillSlug}.md`;
    const subjectRelPath = `materias/${subjectData.skillSlug}.md`;

    const loadedSkills = [
        CORE_SKILL,
        modeRelPath,
        periodRelPath,
        subjectRelPath
    ];

    const sections = loadedSkills.map(relPath => readSkill(relPath));

    appendOptionalSkill(getSubjectUpdateRelPath(gradeData, subjectData), loadedSkills, sections);
    appendOptionalSkill(getApostilaSkillRelPath(gradeData, subjectData), loadedSkills, sections);
    const safeStudentId = sanitizeStudentId(studentId);
    if (safeStudentId) {
        appendOptionalSkill(getStudentApostilaSkillRelPath(safeStudentId, gradeData, subjectData), loadedSkills, sections);
    }

    return {
        content: sections.join('\n\n'),
        loadedSkills
    };
}

function composeTrailSystemPrompt({ gradeData, subjectDataList, studentId = '' }) {
    if (!gradeData || !gradeData.skillSlug) {
        throw new Error('Dados do período escolar ausentes para carregar a skill da trilha.');
    }
    if (!Array.isArray(subjectDataList) || subjectDataList.length === 0) {
        throw new Error('Nenhuma matéria informada para carregar as skills da trilha.');
    }

    const loadedSkills = [
        CORE_SKILL,
        MODE_SKILLS.aula,
        `periodos/${gradeData.skillSlug}.md`
    ];
    const sections = loadedSkills.map(relPath => readSkill(relPath));
    const safeStudentId = sanitizeStudentId(studentId);

    for (const subjectData of subjectDataList) {
        if (!subjectData || !subjectData.skillSlug) {
            throw new Error('Dados de matéria inválidos ao compor trilha.');
        }
        const subjectRelPath = `materias/${subjectData.skillSlug}.md`;
        if (!loadedSkills.includes(subjectRelPath)) {
            loadedSkills.push(subjectRelPath);
            sections.push(readSkill(subjectRelPath));
        }

        appendOptionalSkill(getSubjectUpdateRelPath(gradeData, subjectData), loadedSkills, sections);
        appendOptionalSkill(getApostilaSkillRelPath(gradeData, subjectData), loadedSkills, sections);
        if (safeStudentId) {
            appendOptionalSkill(getStudentApostilaSkillRelPath(safeStudentId, gradeData, subjectData), loadedSkills, sections);
        }
    }

    return {
        content: sections.join('\n\n'),
        loadedSkills
    };
}

function validateAllSkills(curriculumModule) {
    const requiredSet = new Set([
        CORE_SKILL,
        MODE_SKILLS.aula,
        MODE_SKILLS.duvida
    ]);

    for (const gradeName of curriculumModule.GRADES) {
        const gradeData = curriculumModule.getGradeData(gradeName);
        if (!gradeData || !gradeData.skillSlug) {
            return { ok: false, totalFiles: 0, missing: [`grade:${gradeName}`] };
        }
        requiredSet.add(`periodos/${gradeData.skillSlug}.md`);
        for (const subject of gradeData.subjects) {
            if (!subject.skillSlug) {
                return { ok: false, totalFiles: 0, missing: [`subject:${gradeName}/${subject.name}`] };
            }
            requiredSet.add(`materias/${subject.skillSlug}.md`);
        }
    }

    const missing = [];
    for (const relPath of requiredSet) {
        const fullPath = path.join(SKILLS_ROOT, relPath);
        if (!fs.existsSync(fullPath)) {
            missing.push(relPath);
            continue;
        }
        const text = fs.readFileSync(fullPath, 'utf8').trim();
        if (!text) {
            missing.push(`${relPath} (vazia)`);
        }
    }

    return {
        ok: missing.length === 0,
        totalFiles: requiredSet.size,
        missing
    };
}

module.exports = {
    SKILLS_ROOT,
    APOSTILAS_INDEX_PATH,
    STUDENT_APOSTILAS_ROOT,
    UPDATES_ROOT,
    UPDATES_INDEX_PATH,
    sanitizeStudentId,
    getApostilaSkillRelPath,
    getSubjectUpdateRelPath,
    getStudentApostilaDir,
    getStudentApostilaIndexPath,
    getStudentApostilaSkillRelPath,
    listIngestedApostilas,
    listStudentApostilas,
    listSubjectUpdates,
    getSubjectUpdateMeta,
    isSubjectUpdateStale,
    composeSystemPrompt,
    composeTrailSystemPrompt,
    validateAllSkills
};
