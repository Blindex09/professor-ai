'use strict';

const fs = require('fs');
const path = require('path');
const http = require('http');
const https = require('https');
const crypto = require('crypto');
const { execFileSync } = require('child_process');

const curriculum = require('./curriculum');
const skillLoader = require('./skill-loader');

const DOWNLOADS_DIR = path.join(__dirname, 'apostilas', 'downloads');
const EXTRACTOR_PATH = path.join(__dirname, 'extract_apostila.py');
const MAX_DOWNLOAD_BYTES = 50 * 1024 * 1024;
const MAX_APOSTILA_FILE_CHARS = 18000;
const MAX_EXTRACT_BLOCK_CHARS = 10000;

function fallbackSanitizePlainText(text) {
    if (typeof text !== 'string') return '';
    return text
        .replace(/\r\n?/g, '\n')
        .replace(/[*_#`~|^\\<>\[\]{}$]/g, '')
        .replace(/[ \t]{2,}/g, ' ')
        .replace(/\n{3,}/g, '\n\n')
        .trim();
}

function resolveHelpers(provided) {
    if (provided && typeof provided.sanitizePlainText === 'function') {
        return provided;
    }
    try {
        // Loaded lazily to prevent circular dependency when server/index.js imports this module.
        return require('./index');
    } catch (_) {
        return {
            sanitizePlainText: fallbackSanitizePlainText
        };
    }
}

function parseArgs(argv) {
    const opts = {
        mode: 'ai',
        source: 'Apostila Oficial',
        pages: ''
    };
    for (let i = 0; i < argv.length; i++) {
        const arg = argv[i];
        if (!arg.startsWith('--')) continue;
        const key = arg.slice(2);
        const value = i + 1 < argv.length && !argv[i + 1].startsWith('--') ? argv[++i] : 'true';
        opts[key] = value;
    }
    return opts;
}

function printUsage() {
    console.log('Uso:');
    console.log('  node server/ingest-apostila.js --file <caminho> --grade "<período>" --subject "<matéria>" [--source "<origem>"] [--title "<título>"] [--pages "1-20"] [--student "<id>"] [--mode ai|extract]');
    console.log('  node server/ingest-apostila.js --url <https://...> --grade "<período>" --subject "<matéria>" [--source "<origem>"] [--title "<título>"] [--pages "1-20"] [--student "<id>"] [--mode ai|extract]');
}

function downloadFile(rawUrl, redirectsLeft = 5) {
    return new Promise((resolve, reject) => {
        let parsed;
        try {
            parsed = new URL(rawUrl);
        } catch (_) {
            reject(new Error(`URL inválida: ${rawUrl}`));
            return;
        }
        if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
            reject(new Error('Apenas URLs http ou https são permitidas.'));
            return;
        }

        fs.mkdirSync(DOWNLOADS_DIR, { recursive: true });
        const client = parsed.protocol === 'https:' ? https : http;
        const req = client.get(parsed, res => {
            if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
                res.resume();
                if (redirectsLeft <= 0) {
                    reject(new Error('Muitos redirecionamentos ao baixar a apostila.'));
                    return;
                }
                const nextUrl = new URL(res.headers.location, parsed).toString();
                downloadFile(nextUrl, redirectsLeft - 1).then(resolve, reject);
                return;
            }
            if (res.statusCode < 200 || res.statusCode >= 300) {
                res.resume();
                reject(new Error(`Falha ao baixar a apostila (HTTP ${res.statusCode}).`));
                return;
            }

            const baseName = path.basename(parsed.pathname) || 'apostila-oficial.pdf';
            const safeBase = baseName.replace(/[^a-zA-Z0-9._-]/g, '_');
            const ext = path.extname(safeBase) || '.pdf';
            const hash = crypto.createHash('sha256').update(rawUrl).digest('hex').slice(0, 8);
            const destPath = path.join(DOWNLOADS_DIR, `${path.basename(safeBase, ext)}-${hash}${ext}`);

            let totalBytes = 0;
            const out = fs.createWriteStream(destPath);
            res.on('data', chunk => {
                totalBytes += chunk.length;
                if (totalBytes > MAX_DOWNLOAD_BYTES) {
                    req.destroy();
                    out.destroy();
                    try { fs.unlinkSync(destPath); } catch (_) {}
                    reject(new Error('O arquivo ultrapassa o limite de 50 MB.'));
                }
            });
            res.pipe(out);
            out.on('finish', () => {
                out.close(() => resolve(destPath));
            });
            out.on('error', err => {
                try { fs.unlinkSync(destPath); } catch (_) {}
                reject(err);
            });
        });
        req.on('error', err => reject(err));
        req.setTimeout(30000, () => {
            req.destroy(new Error('Tempo esgotado ao baixar a apostila.'));
        });
    });
}

function runPythonExtractor(filePath, pagesSpec) {
    const args = [EXTRACTOR_PATH, '--file', filePath, '--max-chars', '45000'];
    if (pagesSpec && pagesSpec.trim()) {
        args.push('--pages', pagesSpec.trim());
    }

    const candidates = process.platform === 'win32'
        ? [['python', args], ['py', ['-3', ...args]]]
        : [['python3', args], ['python', args]];

    let lastError = null;
    for (const [cmd, cmdArgs] of candidates) {
        try {
            const stdout = execFileSync(cmd, cmdArgs, {
                encoding: 'utf8',
                maxBuffer: 10 * 1024 * 1024,
                windowsHide: true
            });
            const parsed = JSON.parse(stdout);
            if (!parsed.ok) {
                throw new Error(parsed.error || 'Falha na extração da apostila.');
            }
            return parsed;
        } catch (err) {
            if (err && err.stdout) {
                try {
                    const parsedErr = JSON.parse(String(err.stdout));
                    if (parsedErr && parsedErr.error) {
                        throw new Error(parsedErr.error);
                    }
                } catch (inner) {
                    if (inner instanceof Error && inner.message && !inner.message.includes('JSON')) {
                        throw inner;
                    }
                }
            }
            lastError = err;
        }
    }
    throw lastError || new Error('Não foi possível executar o extrator Python.');
}

async function distillWithAi({ grade, subject, source, title, extractedText, ocrUsed, helpers }) {
    const h = resolveHelpers(helpers);
    if (typeof h.resolveGeminiEntry !== 'function' || typeof h.runGeminiCli !== 'function') {
        throw new Error('Motor Gemini CLI indisponível para sintetizar a apostila.');
    }
    const cliEntry = h.resolveGeminiEntry();
    if (!cliEntry) {
        throw new Error('O Gemini CLI não foi encontrado neste computador.');
    }

    const distillSystemPrompt = [
        'Você é um especialista pedagógico brasileiro encarregado de transformar trechos de apostilas escolares (oficiais ou da escola do aluno, incluindo textos lidos por foto OCR) em uma Skill de Conhecimento enxuta e fiel ao material para o Professor AI.',
        '',
        'Regras obrigatórias:',
        `1. Mantenha o conteúdo estritamente dentro do período "${grade}" e da matéria "${subject}". Se houver trechos de outro ano escolar no material, ignore-os ou sinalize apenas como pré-requisito fora deste período.`,
        '2. Preserve exatamente os temas, definições, nomenclaturas, exemplos e exercícios presentes na apostila enviada, corrigindo apenas eventuais falhas óbvias de leitura OCR quando o sentido estiver claro.',
        '3. Nunca invente informações que não estejam na apostila ou confirmadas com precisão por busca na web.',
        '4. Escreva exclusivamente em texto puro em português do Brasil. É proibido usar **, *, _, #, crases, ~, |, >, $, \\, [, ], {, }, marcadores com hífen ou LaTeX.',
        '5. Estruture a resposta exatamente nestas 5 seções numeradas:',
        '1. Temas cobertos nesta apostila',
        '2. Conceitos e definições essenciais para a série',
        '3. Procedimentos e exemplos resolvidos passo a passo',
        '4. Erros frequentes dos estudantes e cuidados pedagógicos',
        '5. Sugestões de exercícios de fixação compatíveis com o material'
    ].join('\n');

    const fixedPrompt = 'Sintetize o texto da apostila escolar fornecido na entrada padrão em uma skill pedagógica limpa, fiel ao material e sem Markdown.';
    const stdinPayload = [
        `Origem do material: ${source}`,
        `Título do material: ${title}`,
        `Período escolar: ${grade}`,
        `Matéria: ${subject}`,
        `Origem por OCR de imagem: ${ocrUsed ? 'sim' : 'não'}`,
        '',
        'Conteúdo extraído da apostila:',
        extractedText
    ].join('\n');

    const result = await h.runGeminiCli(cliEntry, distillSystemPrompt, stdinPayload, fixedPrompt);
    const raw = (result && (result.responseText || result.rawStdout)) || '';
    const cleaned = h.sanitizePlainText(raw);
    if (!cleaned) {
        throw new Error('A IA não retornou conteúdo válido ao sintetizar a apostila.');
    }
    return cleaned;
}

function fallbackTrimAtSentence(text, maxChars) {
    const str = String(text || '').trim();
    if (!maxChars || str.length <= maxChars) return str;
    const minCut = Math.floor(maxChars * 0.6);
    const w = str.slice(0, maxChars + 1);
    let cut = -1;
    for (const d of ['\n\n', '.\n', '. ', '! ', '? ', '\n']) {
        const p = w.lastIndexOf(d);
        if (p >= minCut) {
            const c = d.startsWith('\n') ? p : p + 1;
            if (c > cut) cut = c;
        }
    }
    if (cut < minCut) {
        const sp = w.lastIndexOf(' ');
        cut = sp >= minCut ? sp : maxChars;
    }
    return str.slice(0, cut).trim();
}

function formatDirectExtract({ extractedText, helpers }) {
    const h = resolveHelpers(helpers);
    const cleaned = h.sanitizePlainText(extractedText);
    if (cleaned.length <= MAX_EXTRACT_BLOCK_CHARS) {
        return cleaned;
    }
    const trimFn = typeof h.trimAtSentenceBoundary === 'function' ? h.trimAtSentenceBoundary : fallbackTrimAtSentence;
    return trimFn(cleaned, MAX_EXTRACT_BLOCK_CHARS);
}

function upsertApostilaSkillFile({
    gradeData,
    subjectData,
    entryId,
    title,
    source,
    bodyText,
    studentId = '',
    academicYear = new Date().getFullYear(),
    helpers = null
}) {
    const h = resolveHelpers(helpers);
    const safeStudentId = skillLoader.sanitizeStudentId(studentId);
    const relPath = safeStudentId
        ? skillLoader.getStudentApostilaSkillRelPath(safeStudentId, gradeData, subjectData)
        : skillLoader.getApostilaSkillRelPath(gradeData, subjectData);
    const fullPath = path.join(skillLoader.SKILLS_ROOT, relPath);
    fs.mkdirSync(path.dirname(fullPath), { recursive: true });

    const headerTitle = h.sanitizePlainText(
        safeStudentId
            ? `Skill da Apostila do Estudante: ${subjectData.name} (${gradeData.skillSlug}) — Ano letivo ${academicYear}`
            : `Skill de Apostila Oficial: ${subjectData.name} (${gradeData.skillSlug})`
    );
    const safeBody = h.sanitizePlainText(bodyText);
    const safeTitle = h.sanitizePlainText(title);
    const safeSource = h.sanitizePlainText(source);

    const startMarker = `=== APOSTILA ${entryId} ===`;
    const endMarker = `=== FIM APOSTILA ${entryId} ===`;
    const newBlock = [
        startMarker,
        `Título: ${safeTitle}`,
        `Fonte: ${safeSource}`,
        `Ano letivo: ${academicYear}`,
        '',
        safeBody,
        endMarker
    ].join('\n');

    let existing = '';
    if (fs.existsSync(fullPath)) {
        existing = fs.readFileSync(fullPath, 'utf8').trim();
    }

    const escapedId = entryId.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const blockRegex = new RegExp(`=== APOSTILA ${escapedId} ===[\\s\\S]*?=== FIM APOSTILA ${escapedId} ===`, 'g');

    let updated;
    if (!existing) {
        updated = `${headerTitle}\n\n${newBlock}`;
    } else if (blockRegex.test(existing)) {
        updated = existing.replace(blockRegex, newBlock);
    } else {
        updated = `${existing}\n\n${newBlock}`;
    }

    updated = h.sanitizePlainText(updated);
    let truncatedFile = false;
    if (updated.length > MAX_APOSTILA_FILE_CHARS) {
        const trimFn = typeof h.trimAtSentenceBoundary === 'function' ? h.trimAtSentenceBoundary : fallbackTrimAtSentence;
        updated = trimFn(updated, MAX_APOSTILA_FILE_CHARS);
        truncatedFile = true;
    }

    fs.writeFileSync(fullPath, `${updated}\n`, 'utf8');
    return { relPath, fullPath, truncatedFile, charCount: updated.length };
}

function updateApostilasIndex(entry, studentId = '') {
    const safeStudentId = skillLoader.sanitizeStudentId(studentId);
    const indexPath = safeStudentId
        ? skillLoader.getStudentApostilaIndexPath(safeStudentId)
        : skillLoader.APOSTILAS_INDEX_PATH;
    const list = safeStudentId
        ? skillLoader.listStudentApostilas(safeStudentId)
        : skillLoader.listIngestedApostilas();

    fs.mkdirSync(path.dirname(indexPath), { recursive: true });
    const pos = list.findIndex(item => item && item.id === entry.id);
    if (pos >= 0) {
        list[pos] = entry;
    } else {
        list.push(entry);
    }
    fs.writeFileSync(indexPath, `${JSON.stringify(list, null, 2)}\n`, 'utf8');
    return list.length;
}

function deleteStudentApostila({ studentId, entryId }) {
    const safeStudentId = skillLoader.sanitizeStudentId(studentId);
    if (!safeStudentId) {
        throw new Error('Identificação do estudante inválida para remover a apostila.');
    }
    const cleanEntryId = typeof entryId === 'string' ? entryId.trim() : '';
    if (!/^[a-zA-Z0-9_-]{4,32}$/.test(cleanEntryId)) {
        throw new Error('Identificador de apostila inválido.');
    }

    const indexPath = skillLoader.getStudentApostilaIndexPath(safeStudentId);
    const list = skillLoader.listStudentApostilas(safeStudentId);
    const pos = list.findIndex(item => item && item.id === cleanEntryId);
    if (pos < 0) {
        return { deleted: false, remainingCount: list.length };
    }

    const removed = list[pos];
    const nextList = list.filter(item => item && item.id !== cleanEntryId);
    fs.mkdirSync(path.dirname(indexPath), { recursive: true });
    fs.writeFileSync(indexPath, `${JSON.stringify(nextList, null, 2)}\n`, 'utf8');

    if (removed && removed.skillFile) {
        const fullSkillPath = path.join(skillLoader.SKILLS_ROOT, removed.skillFile);
        if (fs.existsSync(fullSkillPath)) {
            const current = fs.readFileSync(fullSkillPath, 'utf8');
            const escapedId = cleanEntryId.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
            const blockRegex = new RegExp(`=== APOSTILA ${escapedId} ===[\\s\\S]*?=== FIM APOSTILA ${escapedId} ===\\s*`, 'g');
            const cleaned = current.replace(blockRegex, '').replace(/\n{3,}/g, '\n\n').trim();
            const hasOtherBlocks = /=== APOSTILA [a-zA-Z0-9_-]+ ===/.test(cleaned);
            if (!hasOtherBlocks) {
                try { fs.unlinkSync(fullSkillPath); } catch (_) {}
            } else {
                fs.writeFileSync(fullSkillPath, `${cleaned}\n`, 'utf8');
            }
        }
    }

    return {
        deleted: true,
        entry: removed,
        remainingCount: nextList.length
    };
}

async function ingestApostila({
    filePath = '',
    originalFileName = '',
    sourceUrl = '',
    grade,
    subject,
    source = 'Apostila Escolar',
    title = '',
    pages = '',
    mode = 'ai',
    studentId = '',
    academicYear = new Date().getFullYear(),
    helpers = null
}) {
    const gradeName = String(grade || '').trim();
    const subjectName = String(subject || '').trim();
    const gradeData = curriculum.getGradeData(gradeName);
    if (!gradeData) {
        throw new Error(`Período escolar inválido ("${gradeName}"). Opções: ${curriculum.GRADES.join(', ')}`);
    }
    const subjectData = curriculum.getSubjectData(gradeName, subjectName);
    if (!subjectData) {
        const valid = gradeData.subjects.map(s => s.name).join(', ');
        throw new Error(`A matéria "${subjectName}" não pertence ao período "${gradeName}". Matérias válidas: ${valid}`);
    }

    const safeStudentId = skillLoader.sanitizeStudentId(studentId);
    if (studentId && !safeStudentId) {
        throw new Error('Identificação do estudante inválida.');
    }

    let localFile = filePath ? path.resolve(filePath) : '';
    let resolvedUrl = '';
    if (sourceUrl) {
        resolvedUrl = String(sourceUrl).trim();
        localFile = await downloadFile(resolvedUrl);
    }
    if (!localFile || !fs.existsSync(localFile)) {
        throw new Error('Arquivo da apostila não encontrado.');
    }

    const fileName = (originalFileName && String(originalFileName).trim()) || path.basename(localFile);
    const defaultTitle = path.basename(fileName, path.extname(fileName)) || 'Apostila da escola';
    const finalTitle = (title && String(title).trim()) || defaultTitle;
    const finalSource = (source && String(source).trim())
        || (safeStudentId ? 'Apostila da escola do estudante' : 'Apostila Oficial');
    const cleanPages = (pages && String(pages).trim()) || '';
    const requestedMode = mode === 'extract' ? 'extract' : 'ai';

    const extracted = runPythonExtractor(localFile, cleanPages);
    let actualMode = requestedMode;
    let skillBody;
    let aiFallbackUsed = false;

    if (requestedMode === 'ai') {
        try {
            skillBody = await distillWithAi({
                grade: gradeName,
                subject: subjectName,
                source: finalSource,
                title: finalTitle,
                extractedText: extracted.text,
                ocrUsed: Boolean(extracted.ocrUsed),
                helpers
            });
        } catch (_) {
            actualMode = 'extract';
            aiFallbackUsed = true;
            skillBody = formatDirectExtract({
                extractedText: extracted.text,
                helpers
            });
        }
    } else {
        skillBody = formatDirectExtract({
            extractedText: extracted.text,
            helpers
        });
    }

    const idSeed = `${safeStudentId || 'global'}|${gradeData.skillSlug}|${subjectData.skillSlug}|${resolvedUrl || fileName}|${finalTitle}|${cleanPages}`;
    const entryId = crypto.createHash('sha256').update(idSeed).digest('hex').slice(0, 12);

    const saved = upsertApostilaSkillFile({
        gradeData,
        subjectData,
        entryId,
        title: finalTitle,
        source: finalSource,
        bodyText: skillBody,
        studentId: safeStudentId,
        academicYear,
        helpers
    });

    const entry = {
        id: entryId,
        title: finalTitle,
        source: finalSource,
        fileName,
        sourceUrl: resolvedUrl || null,
        grade: gradeName,
        subject: subjectName,
        periodSlug: gradeData.skillSlug,
        subjectSlug: subjectData.skillSlug,
        skillFile: saved.relPath,
        pagesTotal: extracted.pagesTotal,
        pagesExtracted: extracted.pagesExtracted,
        ocrUsed: Boolean(extracted.ocrUsed),
        academicYear: Number(academicYear) || new Date().getFullYear(),
        mode: actualMode,
        scope: safeStudentId ? 'student' : 'global',
        updatedAt: new Date().toISOString()
    };

    const totalEntries = updateApostilasIndex(entry, safeStudentId);
    return {
        ok: true,
        entry,
        saved,
        totalEntries,
        aiFallbackUsed,
        extractedCharCount: extracted.charCount,
        extractedTruncated: Boolean(extracted.truncated)
    };
}

async function main() {
    const opts = parseArgs(process.argv.slice(2));
    if (opts.help === 'true' || (!opts.file && !opts.url) || !opts.grade || !opts.subject) {
        printUsage();
        process.exit(opts.help === 'true' ? 0 : 1);
    }

    const result = await ingestApostila({
        filePath: opts.file || '',
        sourceUrl: opts.url || '',
        grade: opts.grade,
        subject: opts.subject,
        source: opts.source || '',
        title: opts.title || '',
        pages: opts.pages || '',
        mode: opts.mode === 'extract' ? 'extract' : 'ai',
        studentId: opts.student || ''
    });

    console.log(
        `Extraído(s) ${result.entry.pagesExtracted} de ${result.entry.pagesTotal} página(s)`
        + `${result.entry.ocrUsed ? ' (com OCR em português)' : ''}.`
    );
    if (result.aiFallbackUsed) {
        console.warn('Aviso: síntese por IA indisponível no momento; usado modo extração direta.');
    }
    if (result.saved.truncatedFile) {
        console.warn('Aviso: a skill atingiu o limite máximo de 14.000 caracteres e foi ajustada ao limite seguro.');
    }
    console.log(`Skill atualizada com sucesso: server/skills/${result.saved.relPath} (${result.saved.charCount} caracteres).`);
    console.log(`Total de apostilas registradas neste escopo: ${result.totalEntries}.`);
}

if (require.main === module) {
    main().catch(err => {
        console.error(`Erro: ${err && err.message ? err.message : String(err)}`);
        process.exit(1);
    });
}

module.exports = {
    ingestApostila,
    deleteStudentApostila,
    upsertApostilaSkillFile,
    updateApostilasIndex,
    formatDirectExtract,
    runPythonExtractor
};
