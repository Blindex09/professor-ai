'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const server = path.join(__dirname, '..', '..', 'server');
const memoria = require(path.join(server, 'trail-memory.js'));
const curriculum = require(path.join(server, 'curriculum.js'));

const grade = '8ª série do Ensino Fundamental';
const subjectData = curriculum.getSubjectData(grade, 'Matemática');
const aluno = `teste-memoria-${process.pid}`;
const arquivo = path.join(server, 'runtime', 'memoria', `${aluno}.json`);

test.after(() => { try { fs.unlinkSync(arquivo); } catch (_) { /* nada a limpar */ } });

test('sem aluno identificado ou sem matéria não há memória (a aula segue normal)', () => {
    assert.equal(memoria.contextFor('', { grade, subject: 'Matemática', lessonTopic: '', subjectData }), '');
    assert.equal(memoria.contextFor(aluno, { grade, subject: 'Matemática', lessonTopic: '', subjectData: null }), '');
    assert.equal(memoria.record(aluno, { grade, subject: 'Matemática', lessonTopic: '' }, { answer: 'x' }), false);
});

test('a trilha mostra a posição no ano e que o tópico ainda não foi ensinado', () => {
    const topico = subjectData.lessons[1];
    const txt = memoria.contextFor(aluno, { grade, subject: 'Matemática', lessonTopic: topico, subjectData });
    assert.match(txt, new RegExp(`tópico 2 de ${subjectData.lessons.length}`));
    assert.ok(txt.includes(subjectData.lessons[2]), 'diz qual é o próximo tópico');
    assert.match(txt, /ainda não foi ensinado/);
});

test('a prática lembra o que a explicação ensinou e a trilha não perde o fio', () => {
    const topico = subjectData.lessons[0];
    assert.equal(memoria.record(aluno, { grade, subject: 'Matemática', lessonTopic: topico, stage: 'explicacao', question: 'explique' }, {
        answer: 'Notação científica escreve números muito grandes como produto de um número entre 1 e 10 por uma potência de 10.',
        classroom: { boardNotes: { title: 'Notação científica', points: ['Forma a vezes 10 elevado a n', 'Mantissa entre 1 e 10'], highlight: 'Expoente positivo para números grandes' },
            exerciseCard: { prompt: 'Escreva 45000 em notação científica.' } }
    }), true);
    const txt = memoria.contextFor(aluno, { grade, subject: 'Matemática', lessonTopic: topico, subjectData });
    assert.match(txt, /JÁ ENSINOU/);
    assert.match(txt, /Mantissa entre 1 e 10/);
    assert.match(txt, /exercício proposto: Escreva 45000/);
    assert.match(txt, /sem cumprimentar de novo/);
    // no tópico seguinte, o anterior aparece como ponte
    const seguinte = memoria.contextFor(aluno, { grade, subject: 'Matemática', lessonTopic: subjectData.lessons[1], subjectData });
    assert.ok(seguinte.includes(subjectData.lessons[0]) && /Tópicos anteriores/.test(seguinte));
});

test('a memória de um aluno não aparece para outro, nem de outra série ou matéria', () => {
    const topico = subjectData.lessons[0];
    assert.doesNotMatch(memoria.contextFor('outro-aluno-123', { grade, subject: 'Matemática', lessonTopic: topico, subjectData }), /JÁ ENSINOU/);
    assert.doesNotMatch(memoria.contextFor(aluno, { grade: '9ª série do Ensino Fundamental', subject: 'Matemática', lessonTopic: topico, subjectData }), /JÁ ENSINOU/);
});

test('aluno novo na matéria recebe a sondagem inicial; quem já estudou, não', () => {
    const outro = `teste-sondagem-${process.pid}`;
    const novo = memoria.contextFor(outro, { grade, subject: 'Matemática', lessonTopic: subjectData.lessons[0], subjectData });
    assert.match(novo, /SONDAGEM INICIAL/);
    assert.match(novo, /3 perguntas/);
    const antigo = memoria.contextFor(aluno, { grade, subject: 'Matemática', lessonTopic: subjectData.lessons[0], subjectData });
    assert.doesNotMatch(antigo, /SONDAGEM INICIAL/);
});
