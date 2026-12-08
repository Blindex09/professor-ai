'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const curriculum = require('../../server/curriculum');

const ROOT = path.resolve(__dirname, '../..');
const JAVA_CURRICULUM_PATH = path.join(ROOT, 'app', 'src', 'main', 'java', 'br', 'com', 'professorai', 'SchoolCurriculum.java');

test('BNCC grade isolation separates Fundamental and Ensino Médio subjects', () => {
    assert.equal(curriculum.GRADES.length, 8);

    const efGrades = [
        '5º ano do Ensino Fundamental',
        '6º ano do Ensino Fundamental',
        '7º ano do Ensino Fundamental',
        '8º ano do Ensino Fundamental',
        '9º ano do Ensino Fundamental'
    ];
    const emOnly = ['Biologia', 'Física', 'Química', 'Filosofia', 'Sociologia', 'Redação'];

    for (const grade of efGrades) {
        const names = curriculum.CURRICULUM[grade].subjects.map(s => s.name);
        assert.ok(names.includes('Ciências'), `${grade} deve conter Ciências`);
        if (grade !== '5º ano do Ensino Fundamental') {
            assert.ok(names.includes('Língua Espanhola'), `${grade} deve conter Língua Espanhola`);
            assert.ok(names.includes('Língua Inglesa'), `${grade} deve conter Língua Inglesa`);
        } else {
            assert.equal(names.length, 7, '5º ano deve conter 7 disciplinas BNCC Anos Iniciais');
        }
        for (const forbidden of emOnly) {
            assert.ok(!names.includes(forbidden), `${grade} não deve conter ${forbidden}`);
        }
    }

    const emGrades = ['1ª série do Ensino Médio', '2ª série do Ensino Médio', '3ª série do Ensino Médio'];
    for (const grade of emGrades) {
        const names = curriculum.CURRICULUM[grade].subjects.map(s => s.name);
        assert.ok(!names.includes('Ciências'), `${grade} não deve conter Ciências`);
        assert.ok(names.includes('Língua Espanhola'), `${grade} deve conter Língua Espanhola`);
        for (const required of emOnly) {
            assert.ok(names.includes(required), `${grade} deve conter ${required}`);
        }
    }
});

test('getPublicCurriculum returns all grades or a single filtered grade', () => {
    const all = curriculum.getPublicCurriculum();
    assert.equal(all.grades.length, 8);
    assert.ok(all.curriculum['5º ano do Ensino Fundamental']);
    assert.ok(all.curriculum['8º ano do Ensino Fundamental']);

    const single = curriculum.getPublicCurriculum('8º ano do Ensino Fundamental');
    assert.equal(single.grade, '8º ano do Ensino Fundamental');
    assert.ok(single.subjects.some(s => s.name === 'Ciências'));
    assert.ok(!single.subjects.some(s => s.name === 'Química'));

    assert.equal(curriculum.getPublicCurriculum('Período Inexistente'), null);
});

test('server/curriculum.js stays 1-to-1 synchronized with SchoolCurriculum.java', () => {
    const javaSource = fs.readFileSync(JAVA_CURRICULUM_PATH, 'utf8');

    for (const grade of curriculum.GRADES) {
        assert.ok(javaSource.includes(`"${grade}"`), `Série ausente no Java: ${grade}`);
        for (const subject of curriculum.CURRICULUM[grade].subjects) {
            assert.ok(
                javaSource.includes(`new Subject("${subject.name}"`),
                `Matéria ausente no Java: ${grade} / ${subject.name}`
            );
            for (const lesson of subject.lessons) {
                assert.ok(
                    javaSource.includes(`"${lesson}"`),
                    `Aula ausente no Java: ${grade} / ${subject.name} / ${lesson}`
                );
            }
        }
    }
});

test('detectSubjectForGrade resolves subject within grade and avoids Educação Física / Física collision', () => {
    const ciencias9 = curriculum.detectSubjectForGrade(
        '9º ano do Ensino Fundamental',
        'Hoje na escola estudamos genética e hereditariedade'
    );
    assert.equal(ciencias9.matched, true);
    assert.equal(ciencias9.subjectData.name, 'Ciências');

    const edFisicaEm = curriculum.detectSubjectForGrade(
        '1ª série do Ensino Médio',
        'A professora falou sobre atletismo na educação física'
    );
    assert.equal(edFisicaEm.matched, true);
    assert.equal(edFisicaEm.subjectData.name, 'Educação Física');

    const fisicaEm = curriculum.detectSubjectForGrade(
        '1ª série do Ensino Médio',
        'Estou com dúvida nas leis de Newton e cinemática'
    );
    assert.equal(fisicaEm.matched, true);
    assert.equal(fisicaEm.subjectData.name, 'Física');

    const grade5Sci = curriculum.detectSubjectForGrade(
        '5º ano do Ensino Fundamental',
        'Qual é o ciclo da água nos estados físicos?'
    );
    assert.equal(grade5Sci.matched, true);
    assert.equal(grade5Sci.subjectData.name, 'Ciências');

    const grade6Hist = curriculum.detectSubjectForGrade(
        '6º ano do Ensino Fundamental',
        'Vamos estudar Grécia Antiga e Egito Antigo em História'
    );
    assert.equal(grade6Hist.matched, true);
    assert.equal(grade6Hist.subjectData.name, 'História');

    const grade7Math = curriculum.detectSubjectForGrade(
        '7º ano do Ensino Fundamental',
        'Como resolver regra de três simples e números inteiros?'
    );
    assert.equal(grade7Math.matched, true);
    assert.equal(grade7Math.subjectData.name, 'Matemática');

    const unclear = curriculum.detectSubjectForGrade(
        '9º ano do Ensino Fundamental',
        'Oi professor, tudo bem?'
    );
    assert.equal(unclear.matched, false);
});

test('detectSubjectSwitchForGrade switches cleanly across subjects without false narrative triggers', () => {
    // Switching from Língua Portuguesa to História when explicitly asking about História
    const toHistory = curriculum.detectSubjectSwitchForGrade(
        '8º ano do Ensino Fundamental',
        'Língua Portuguesa',
        'Professor, me explica a Independência do Brasil em História?'
    );
    assert.equal(toHistory.switched, true);
    assert.equal(toHistory.fromSubject, 'Língua Portuguesa');
    assert.equal(toHistory.subjectData.name, 'História');

    // Staying on Língua Portuguesa when saying "história do conto" / "interpretação de texto"
    const stayPortuguese = curriculum.detectSubjectSwitchForGrade(
        '8º ano do Ensino Fundamental',
        'Língua Portuguesa',
        'Não entendi a história do conto nessa interpretação de texto de português'
    );
    assert.equal(stayPortuguese.switched, false);

    // Grade lock intact: 9º ano does not switch to Física/Química
    const stayInGrade9 = curriculum.detectSubjectSwitchForGrade(
        '9º ano do Ensino Fundamental',
        'Língua Portuguesa',
        'Oi, tudo bem com você hoje?'
    );
    assert.equal(stayInGrade9.switched, false);

    // Everyday spoken topics in Ciencias, Matematica, and High School Portugues
    const mathToScience = curriculum.detectSubjectSwitchForGrade(
        '8º ano do Ensino Fundamental',
        'Matemática',
        'Professor, por que acontecem os eclipses e fases da lua?'
    );
    assert.equal(mathToScience.switched, true);
    assert.equal(mathToScience.subjectData.name, 'Ciências');

    const historyToMath = curriculum.detectSubjectSwitchForGrade(
        '9º ano do Ensino Fundamental',
        'História',
        'Como calculo regra de três e porcentagem?'
    );
    assert.equal(historyToMath.switched, true);
    assert.equal(historyToMath.subjectData.name, 'Matemática');

    const emPortToBio = curriculum.detectSubjectSwitchForGrade(
        '1ª série do Ensino Médio',
        'Língua Portuguesa e Literatura',
        'O que é mitose na biologia celular?'
    );
    assert.equal(emPortToBio.switched, true);
    assert.equal(emPortToBio.subjectData.name, 'Biologia');

    const emStayNarrative = curriculum.detectSubjectSwitchForGrade(
        '1ª série do Ensino Médio',
        'Língua Portuguesa e Literatura',
        'Não entendi a história do conto nessa análise de texto'
    );
    assert.equal(emStayNarrative.switched, false);

    assert.equal(curriculum.isExplicitPermanentSubjectSwitch('Quero mudar para Matemática agora'), true);
    assert.equal(curriculum.isExplicitPermanentSubjectSwitch('Vamos estudar História hoje?'), true);
    assert.equal(curriculum.isExplicitPermanentSubjectSwitch('O que foi a Segunda Guerra Mundial?'), false);
});
