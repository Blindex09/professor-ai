'use strict';

const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const assert = require('node:assert/strict');

const curriculum = require('../../server/curriculum');
const skillLoader = require('../../server/skill-loader');
const {
    sanitizePlainText,
    trimAtSentenceBoundary,
    buildAgyCombinedPrompt,
    buildStudentStdin,
    buildTrailStdin,
    checkOutOfGradeRequest,
    checkUnclearOrIncompleteInput,
    validateAndFilterTrailSteps
} = require('../../server/index');

test('all 26 modular knowledge skills exist and are non-empty', () => {
    const result = skillLoader.validateAllSkills(curriculum);
    assert.equal(result.ok, true);
    assert.deepEqual(result.missing, []);
    assert.equal(result.totalFiles, 26);
});

test('composeSystemPrompt loads only the 4 matching skills for the selected period and subject', () => {
    const g8 = curriculum.getGradeData('8º ano do Ensino Fundamental');
    const es8 = curriculum.getSubjectData('8º ano do Ensino Fundamental', 'Língua Espanhola');

    const composed = skillLoader.composeSystemPrompt({
        gradeData: g8,
        subjectData: es8,
        mode: 'aula'
    });

    assert.deepEqual(composed.loadedSkills.slice(0, 4), [
        'core/professor-base.md',
        'modos/aula-guiada.md',
        'periodos/8-ano-ef.md',
        'materias/lingua-espanhola.md'
    ]);
    assert.ok(composed.content.includes('Skill de Período: 8º ano do Ensino Fundamental'));
    assert.ok(composed.content.includes('Skill de Matéria: Língua Espanhola'));
    assert.ok(!composed.content.includes('Skill de Período: 3ª série do Ensino Médio'));
    assert.ok(!composed.content.includes('Skill de Matéria: Química'));
});

test('sanitizePlainText removes all Markdown, LaTeX, links, and stray asterisks', () => {
    const bt = String.fromCharCode(96);
    const dirty = [
        '## Título em **negrito** e __sublinhado__',
        '> Citação com *itálico*, ~~riscado~~ e ' + bt + 'código' + bt,
        '- Item 1 com [IBGE](https://ibge.gov.br) [1, 2]',
        '* Item 2: $\\frac{3}{4} + \\sqrt{16} = \\pi \\times x^2$',
        '| Col A | Col B |',
        '| :--- | :---: |',
        '| **Dado** | Valor |',
        '---',
        bt + bt + bt + 'js\nconst x = 1;\n' + bt + bt + bt,
        'Sobra **perdida e [texto] {chaves} <tag> $ \\'
    ].join('\n');

    const clean = sanitizePlainText(dirty);
    assert.equal(/[*_#`~|^\\<>\[\]{}$]/.test(clean), false, `Caractere proibido restante: ${clean}`);
    assert.ok(clean.includes('3 sobre 4'));
    assert.ok(clean.includes('raiz quadrada de 16'));
    assert.ok(clean.includes('x ao quadrado'));
    assert.ok(!clean.includes('https://ibge.gov.br'));
});

test('buildStudentStdin includes period, subject, mode, trailStage, teaching preferences, syllabus, and grade boundary', () => {
    const gradeData = curriculum.getGradeData('8º ano do Ensino Fundamental');
    const subjectData = curriculum.getSubjectData('8º ano do Ensino Fundamental', 'Matemática');

    const stdin = buildStudentStdin({
        grade: '8º ano do Ensino Fundamental',
        subject: 'Matemática',
        mode: 'aula',
        lessonTopic: 'Porcentagens e dízimas periódicas (fração geratriz)',
        trailStage: 'revisao',
        lessonStage: 'pratica',
        lessonStageTitle: 'Tela 2 de 4: Prática guiada',
        learnerProfile: {
            speechStyleDescription: 'Descontraído e cotidiano',
            learningPaceDescription: 'Reforço calmo',
            prefersVoice: true,
            struggleTopics: ['Frações'],
            masteredTopics: ['Números inteiros'],
            recentTeacherNotes: ['Responde melhor com exemplos do cotidiano']
        },
        explanationStyle: 'socratico',
        responseLength: 'curta',
        question: 'Inicie a aula',
        history: [],
        gradeData,
        subjectData
    });

    assert.ok(stdin.includes('Série/Período selecionado: 8º ano do Ensino Fundamental'));
    assert.ok(stdin.includes('Matéria selecionada: Matemática'));
    assert.ok(stdin.includes('Modo: Aula guiada de escola'));
    assert.ok(stdin.includes('Tela atual da aula: Tela 2 de 4: Prática guiada'));
    assert.ok(stdin.includes('Descontraído e cotidiano'));
    assert.ok(stdin.includes('Reforço calmo'));
    assert.ok(stdin.includes('Frações'));
    assert.ok(stdin.includes('boardNotes'));
    assert.ok(stdin.includes('Etapa da trilha de estudo: Etapa de Revisão adaptativa'));
    assert.ok(stdin.includes('Método socrático'));
    assert.ok(stdin.includes('Curta e objetiva'));
    assert.ok(stdin.includes('NÃO ensine fórmula de Bhaskara'));

    const blindStdin = buildStudentStdin({
        grade: '9º ano do Ensino Fundamental',
        subject: 'Ciências',
        mode: 'aula',
        lessonTopic: 'Hereditariedade e leis de Mendel',
        visionMode: 'cego',
        question: 'Explique',
        history: [],
        gradeData: curriculum.getGradeData('9º ano do Ensino Fundamental'),
        subjectData: curriculum.getSubjectData('9º ano do Ensino Fundamental', 'Ciências')
    });
    assert.ok(blindStdin.includes('Estudante cego'));
    assert.ok(blindStdin.includes('audioDescription'));

    const sightedStdin = buildStudentStdin({
        grade: '9º ano do Ensino Fundamental',
        subject: 'Ciências',
        mode: 'aula',
        lessonTopic: 'Hereditariedade e leis de Mendel',
        visionMode: 'vidente',
        question: 'Explique',
        history: [],
        gradeData: curriculum.getGradeData('9º ano do Ensino Fundamental'),
        subjectData: curriculum.getSubjectData('9º ano do Ensino Fundamental', 'Ciências')
    });
    assert.ok(sightedStdin.includes('Estudante vidente'));
    assert.ok(sightedStdin.includes('imageSuggestion'));
});

test('checkOutOfGradeRequest enforces strict grade lock even when student explicitly asks', () => {
    const req9Fisica = checkOutOfGradeRequest('9º ano do Ensino Fundamental', 'Quero aprender Física mesmo assim', '');
    assert.equal(req9Fisica.blocked, true);
    assert.ok(req9Fisica.reason.includes('não são liberados no 9º ano do Ensino Fundamental'));

    const req9Quimica = checkOutOfGradeRequest('9º ano do Ensino Fundamental', 'Me ensina estequiometria e química orgânica', '');
    assert.equal(req9Quimica.blocked, true);

    const req8Bhaskara = checkOutOfGradeRequest('8º ano do Ensino Fundamental', 'Quero aprender fórmula de Bhaskara hoje', '');
    assert.equal(req8Bhaskara.blocked, true);

    const req5Bhaskara = checkOutOfGradeRequest('5º ano do Ensino Fundamental', 'Quero aprender fórmula de Bhaskara hoje', '');
    assert.equal(req5Bhaskara.blocked, true);

    const req6Fisica = checkOutOfGradeRequest('6º ano do Ensino Fundamental', 'Me ensina Física quântica ou cinemática', '');
    assert.equal(req6Fisica.blocked, true);

    const req7Quimica = checkOutOfGradeRequest('7º ano do Ensino Fundamental', 'Quero estudar estequiometria em Química', '');
    assert.equal(req7Quimica.blocked, true);

    // 9º ano Matemática CAN learn Bhaskara; 9º ano Educação Física CAN run normally
    const req9Bhaskara = checkOutOfGradeRequest('9º ano do Ensino Fundamental', 'Como resolver equação com Bhaskara?', '');
    assert.equal(req9Bhaskara.blocked, false);

    const req9EdFisica = checkOutOfGradeRequest('9º ano do Ensino Fundamental', 'Quais regras do atletismo na Educação Física?', '');
    assert.equal(req9EdFisica.blocked, false);

    // Ensino Médio CAN learn Física & Química
    const req1EMFisica = checkOutOfGradeRequest('1ª série do Ensino Médio', 'Explique leis de Newton em Física', '');
    assert.equal(req1EMFisica.blocked, false);
});

test('validateAndFilterTrailSteps drops out-of-grade subjects, prohibited topics, and enforces contiguous per-subject order', () => {
    const filtered = validateAndFilterTrailSteps(
        '9º ano do Ensino Fundamental',
        ['Matemática', 'Ciências'],
        [
            { subjectName: 'Matemática', lessonTopic: 'Equações do 2º grau (Bhaskara)', stage: 'explicacao', estimatedMinutes: 15 },
            { subjectName: 'Ciências', lessonTopic: 'Hereditariedade e leis de Mendel', stage: 'revisao', estimatedMinutes: 20 },
            { subjectName: 'Física', lessonTopic: 'Leis de Newton', stage: 'explicacao', estimatedMinutes: 20 },
            { subjectName: 'Ciências', lessonTopic: 'Estequiometria e ligação química', stage: 'pratica', estimatedMinutes: 15 },
            { subjectName: 'Matemática', lessonTopic: 'Teorema de Pitágoras', stage: 'pratica', estimatedMinutes: 15 }
        ]
    );

    assert.equal(filtered.length, 3);
    assert.equal(filtered[0].subjectName, 'Matemática');
    assert.equal(filtered[0].lessonTopic, 'Equações do 2º grau (Bhaskara)');
    assert.equal(filtered[1].subjectName, 'Matemática');
    assert.equal(filtered[1].lessonTopic, 'Teorema de Pitágoras');
    assert.equal(filtered[2].subjectName, 'Ciências');
    assert.equal(filtered[2].lessonTopic, 'Hereditariedade e leis de Mendel');
    assert.equal(filtered[2].stage, 'revisao');

    const grade9 = curriculum.getGradeData('9º ano do Ensino Fundamental');
    const trailStdin = buildTrailStdin({
        grade: '9º ano do Ensino Fundamental',
        gradeData: grade9,
        selectedSubjectObjects: [curriculum.getSubjectData('9º ano do Ensino Fundamental', 'Matemática')],
        dailyMinutes: 30,
        goal: 'base',
        completedTopics: ['Matemática: Números reais e irracionais'],
        difficultyTopics: ['Matemática: Produtos notáveis e fatoração algébrica']
    });
    assert.ok(trailStdin.includes('Matemática: Números reais e irracionais'));
    assert.ok(trailStdin.includes('Matemática: Produtos notáveis e fatoração algébrica'));
    assert.ok(trailStdin.includes('É PROIBIDO incluir Física, Química, Biologia'));
    assert.ok(trailStdin.includes('matéria por matéria em blocos contíguos'));
});

test('all 15 subject skills and 8 period skills are deeply specific, plain text, and enforce invisible search without truncation', () => {
    const base = fs.readFileSync(path.join(skillLoader.SKILLS_ROOT, 'core', 'professor-base.md'), 'utf8');
    assert.ok(base.includes('Pesquisa 100% invisível ao estudante'));
    assert.ok(base.includes('Nunca entregue explicação cortada'));
    assert.ok(base.includes('Fala pela metade, som sem sentido ou mensagem confusa'));

    const forbidden = /[*_#`~|^\\<>\[\]{}$]/;
    const clarifyLine = base.split('\n').find(line => line.includes('Fala pela metade')) || '';
    assert.equal(forbidden.test(clarifyLine), false, 'Caractere proibido na regra de esclarecimento');
    for (const dirName of ['materias', 'periodos']) {
        const dirPath = path.join(skillLoader.SKILLS_ROOT, dirName);
        const files = fs.readdirSync(dirPath);
        for (const file of files) {
            const text = fs.readFileSync(path.join(dirPath, file), 'utf8');
            assert.ok(text.length >= 1000, `Skill genérica ou curta demais em ${dirName}/${file}: ${text.length}`);
            assert.equal(forbidden.test(text), false, `Caractere proibido em ${dirName}/${file}`);
        }
    }

    // Check sentence-boundary trimming (never cuts mid-word or mid-sentence)
    const sample = 'Primeira explicação completa da aula. Segunda explicação muito importante sobre energia mecânica. Terceira parte final.';
    const trimmed = trimAtSentenceBoundary(sample, 108);
    assert.equal(trimmed, 'Primeira explicação completa da aula. Segunda explicação muito importante sobre energia mecânica.');

    // Check agy combined prompt preserves student apostila even when base skills are padded heavily
    const paddedBase = 'Skill Base longa. '.repeat(1400);
    const systemPrompt = `${paddedBase}\n\nSkill da Apostila do Estudante: Física (1-serie-em)\nCapítulo 4: Cinemática escalar aplicada ao metrô.`;
    const combined = buildAgyCombinedPrompt(systemPrompt, 'Solicitação do aluno', 'Responda completo.');
    assert.ok(combined.length <= 28000);
    assert.ok(combined.includes('Capítulo 4: Cinemática escalar aplicada ao metrô.'));
});

test('checkUnclearOrIncompleteInput asks clarification for noise and half-spoken fragments without blocking real replies', () => {
    const noise1 = checkUnclearOrIncompleteInput('hum ah');
    assert.equal(noise1.unclear, true);
    assert.equal(noise1.kind, 'noise');

    const noise2 = checkUnclearOrIncompleteInput('???');
    assert.equal(noise2.unclear, true);

    const half = checkUnclearOrIncompleteInput('professora eu queria entender porque');
    assert.equal(half.unclear, true);
    assert.equal(half.kind, 'half_spoken');
    assert.ok(half.answer.includes('professora eu queria entender porque'));

    assert.equal(checkUnclearOrIncompleteInput('sim').unclear, false);
    assert.equal(checkUnclearOrIncompleteInput('b').unclear, false);
    assert.equal(checkUnclearOrIncompleteInput('42').unclear, false);
    assert.equal(checkUnclearOrIncompleteInput('Oi professora').unclear, false);
    assert.equal(checkUnclearOrIncompleteInput('Tudo bem professor').unclear, false);
    assert.equal(checkUnclearOrIncompleteInput('É assim').unclear, false);
    assert.equal(checkUnclearOrIncompleteInput('Como funciona fração?').unclear, false);
});
