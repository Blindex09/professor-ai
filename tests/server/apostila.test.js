'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const curriculum = require('../../server/curriculum');
const skillLoader = require('../../server/skill-loader');
const ingestApostila = require('../../server/ingest-apostila');

const ROOT = path.resolve(__dirname, '../..');
const EXTRACTOR = path.join(ROOT, 'server', 'extract_apostila.py');
const INGEST = path.join(ROOT, 'server', 'ingest-apostila.js');
const APOSTILAS_DIR = path.join(ROOT, 'server', 'skills', 'apostilas');

test('apostila extractor reads PNG photos and scanned PDFs via Portuguese OCR and isolates per studentId', async () => {
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'prof-ai-ocr-'));
    const tmpImg = path.join(tmpDir, 'pagina-apostila.png');
    const tmpScannedPdf = path.join(tmpDir, 'apostila-escaneada.pdf');
    const studentA = 'teste-aluna-ocr-a';
    const studentB = 'teste-aluna-ocr-b';

    try {
        execFileSync('python', [
            '-c',
            [
                'import os, pymupdf',
                'from PIL import Image, ImageDraw, ImageFont',
                'img = Image.new("RGB", (1400, 460), "white")',
                'draw = ImageDraw.Draw(img)',
                'font = ImageFont.truetype("C:/Windows/Fonts/arial.ttf", 44) if os.path.exists("C:/Windows/Fonts/arial.ttf") else ImageFont.load_default()',
                'draw.text((50, 70), "Apostila Anglo - 7o ano", fill="black", font=font)',
                'draw.text((50, 170), "Equacoes do primeiro grau e razoes.", fill="black", font=font)',
                `img.save(${JSON.stringify(tmpImg)})`,
                'doc = pymupdf.open()',
                'page = doc.new_page(width=700, height=260)',
                `page.insert_image(page.rect, filename=${JSON.stringify(tmpImg)})`,
                `doc.save(${JSON.stringify(tmpScannedPdf)})`,
                'doc.close()'
            ].join('\n')
        ], { windowsHide: true });

        const imgRes = JSON.parse(execFileSync('python', [EXTRACTOR, '--file', tmpImg], {
            encoding: 'utf8',
            windowsHide: true
        }));
        assert.equal(imgRes.ok, true);
        assert.equal(imgRes.ocrUsed, true);
        assert.ok(/Equac|primeiro grau/i.test(imgRes.text), `Texto OCR inesperado: ${imgRes.text}`);

        const pdfRes = JSON.parse(execFileSync('python', [EXTRACTOR, '--file', tmpScannedPdf], {
            encoding: 'utf8',
            windowsHide: true
        }));
        assert.equal(pdfRes.ok, true);
        assert.equal(pdfRes.ocrUsed, true);
        assert.ok(pdfRes.text.includes('Página 1 (OCR)'));

        const ingA = await ingestApostila.ingestApostila({
            filePath: tmpImg,
            originalFileName: 'anglo-7ano.png',
            grade: '7ª série do Ensino Fundamental',
            subject: 'Matemática',
            title: 'Apostila Escolar Anglo',
            mode: 'extract',
            studentId: studentA
        });
        assert.equal(ingA.ok, true);
        assert.equal(ingA.entry.scope, 'student');
        assert.equal(ingA.entry.ocrUsed, true);

        const g7 = curriculum.getGradeData('7ª série do Ensino Fundamental');
        const m7 = curriculum.getSubjectData('7ª série do Ensino Fundamental', 'Matemática');

        const loadedA = skillLoader.composeSystemPrompt({
            gradeData: g7,
            subjectData: m7,
            mode: 'aula',
            studentId: studentA
        }).loadedSkills;
        const loadedB = skillLoader.composeSystemPrompt({
            gradeData: g7,
            subjectData: m7,
            mode: 'aula',
            studentId: studentB
        }).loadedSkills;

        assert.ok(loadedA.includes(`apostilas/alunos/${studentA}/7-ano-ef/matematica.md`));
        assert.ok(!loadedB.includes(`apostilas/alunos/${studentA}/7-ano-ef/matematica.md`));

        const delRes = ingestApostila.deleteStudentApostila({
            studentId: studentA,
            entryId: ingA.entry.id
        });
        assert.equal(delRes.deleted, true);
        assert.equal(delRes.remainingCount, 0);
    } finally {
        fs.rmSync(tmpDir, { recursive: true, force: true });
        fs.rmSync(skillLoader.getStudentApostilaDir(studentA), { recursive: true, force: true });
        fs.rmSync(skillLoader.getStudentApostilaDir(studentB), { recursive: true, force: true });
    }
});

test('apostila extractor and ingestion isolate learned skills per period and subject', () => {
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'prof-ai-apostila-'));
    const tmpPdf = path.join(tmpDir, 'apostila-8ano-ciencias-teste.pdf');

    const indexPath = skillLoader.APOSTILAS_INDEX_PATH;
    const prevIndexContent = fs.existsSync(indexPath) ? fs.readFileSync(indexPath, 'utf8') : null;
    const skillDir8 = path.join(APOSTILAS_DIR, '8-ano-ef');
    const skillFile8 = path.join(skillDir8, 'ciencias.md');
    const prevSkillContent = fs.existsSync(skillFile8) ? fs.readFileSync(skillFile8, 'utf8') : null;

    try {
        execFileSync('python', [
            '-c',
            [
                'import pymupdf',
                'doc = pymupdf.open()',
                'p1 = doc.new_page()',
                'p1.insert_text((72, 72), "## Energia Eletrica\\n**Circuitos** em serie e paralelo no 8o ano.")',
                'p2 = doc.new_page()',
                'p2.insert_text((72, 72), "Pagina 2: Consumo consciente em kWh.")',
                `doc.save(${JSON.stringify(tmpPdf)})`,
                'doc.close()'
            ].join('\n')
        ], { windowsHide: true });

        // 1. Page-sliced PDF extraction
        const extractedRaw = execFileSync('python', [EXTRACTOR, '--file', tmpPdf, '--pages', '1-1'], {
            encoding: 'utf8',
            windowsHide: true
        });
        const extracted = JSON.parse(extractedRaw);
        assert.equal(extracted.ok, true);
        assert.equal(extracted.pagesTotal, 2);
        assert.equal(extracted.pagesExtracted, 1);
        assert.ok(extracted.text.includes('Circuitos'));

        // 2. Reject cross-grade mismatch (8ª série EF + Química)
        assert.throws(() => {
            execFileSync(process.execPath, [
                INGEST,
                '--file', tmpPdf,
                '--grade', '8ª série do Ensino Fundamental',
                '--subject', 'Química',
                '--mode', 'extract'
            ], { encoding: 'utf8', windowsHide: true, stdio: 'pipe' });
        });

        // 3. Ingest valid 8ª série Ciências apostila in extract mode
        execFileSync(process.execPath, [
            INGEST,
            '--file', tmpPdf,
            '--grade', '8ª série do Ensino Fundamental',
            '--subject', 'Ciências',
            '--source', 'Teste Automatizado',
            '--mode', 'extract'
        ], { encoding: 'utf8', windowsHide: true });

        assert.ok(fs.existsSync(skillFile8));
        const writtenSkill = fs.readFileSync(skillFile8, 'utf8');
        assert.equal(/[*_#`~|^\\<>\[\]{}$]/.test(writtenSkill), false);
        assert.ok(writtenSkill.includes('Circuitos'));

        // 4. Verify skillLoader loads it ONLY for 8ª série / Ciências
        const g8 = curriculum.getGradeData('8ª série do Ensino Fundamental');
        const g9 = curriculum.getGradeData('9ª série do Ensino Fundamental');
        const c8 = curriculum.getSubjectData('8ª série do Ensino Fundamental', 'Ciências');
        const m8 = curriculum.getSubjectData('8ª série do Ensino Fundamental', 'Matemática');
        const c9 = curriculum.getSubjectData('9ª série do Ensino Fundamental', 'Ciências');

        assert.ok(
            skillLoader.composeSystemPrompt({ gradeData: g8, subjectData: c8, mode: 'aula' })
                .loadedSkills.includes('apostilas/8-ano-ef/ciencias.md')
        );
        assert.ok(
            !skillLoader.composeSystemPrompt({ gradeData: g8, subjectData: m8, mode: 'aula' })
                .loadedSkills.includes('apostilas/8-ano-ef/ciencias.md')
        );
        assert.ok(
            !skillLoader.composeSystemPrompt({ gradeData: g9, subjectData: c9, mode: 'aula' })
                .loadedSkills.includes('apostilas/8-ano-ef/ciencias.md')
        );
    } finally {
        fs.rmSync(tmpDir, { recursive: true, force: true });

        if (prevSkillContent !== null) {
            fs.writeFileSync(skillFile8, prevSkillContent, 'utf8');
        } else if (fs.existsSync(skillFile8)) {
            fs.unlinkSync(skillFile8);
            if (fs.existsSync(skillDir8) && fs.readdirSync(skillDir8).length === 0) {
                fs.rmdirSync(skillDir8);
            }
        }

        if (prevIndexContent !== null) {
            fs.writeFileSync(indexPath, prevIndexContent, 'utf8');
        } else {
            fs.writeFileSync(indexPath, '[]\n', 'utf8');
        }
    }
});
