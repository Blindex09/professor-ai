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
        '5ª série do Ensino Fundamental',
        '6ª série do Ensino Fundamental',
        '7ª série do Ensino Fundamental',
        '8ª série do Ensino Fundamental',
        '9ª série do Ensino Fundamental'
    ];
    const emOnly = ['Biologia', 'Física', 'Química', 'Filosofia', 'Sociologia', 'Redação'];

    for (const grade of efGrades) {
        const names = curriculum.CURRICULUM[grade].subjects.map(s => s.name);
        assert.ok(names.includes('Ciências'), `${grade} deve conter Ciências`);
        if (grade !== '5ª série do Ensino Fundamental') {
            assert.ok(names.includes('Língua Espanhola'), `${grade} deve conter Língua Espanhola`);
            assert.ok(names.includes('Língua Inglesa'), `${grade} deve conter Língua Inglesa`);
        } else {
            assert.equal(names.length, 7, '5ª série deve conter 7 disciplinas BNCC Anos Iniciais');
        }
        for (const forbidden of emOnly) {
            assert.ok(!names.includes(forbidden), `${grade} não deve conter ${forbidden}`);
        }
    }

    const emGrades = ['1º ano do Ensino Médio', '2º ano do Ensino Médio', '3º ano do Ensino Médio'];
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
    assert.ok(all.curriculum['5ª série do Ensino Fundamental']);
    assert.ok(all.curriculum['8ª série do Ensino Fundamental']);

    const single = curriculum.getPublicCurriculum('8ª série do Ensino Fundamental');
    assert.equal(single.grade, '8ª série do Ensino Fundamental');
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

