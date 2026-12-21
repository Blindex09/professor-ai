'use strict';

/**
 * Memória da trilha de cada estudante (no computador, em server/runtime/memoria/<studentId>.json).
 * Guarda o que cada professor JÁ ENSINOU em cada tópico (título e pontos da lousa, resumo da fala, exercício proposto),
 * para a aula seguir de onde parou em vez de recomeçar: a prática usa os exemplos da explicação, o exercício cobra o
 * que foi explicado, a revisão volta ao ponto fraco, e nada se repete nem se perde entre etapas, dias e aparelhos.
 */

const fs = require('fs');
const path = require('path');

const DIR = path.join(__dirname, 'runtime', 'memoria');
const MAX_ENTRIES = 240;
const STAGE_LABEL = { explicacao: 'explicação', pratica: 'prática guiada', exercicio: 'exercício', revisao: 'revisão' };

function file(studentId) {
    return path.join(DIR, `${studentId}.json`);
}

function load(studentId) {
    try {
        const d = JSON.parse(fs.readFileSync(file(studentId), 'utf8'));
        return Array.isArray(d.entries) ? d.entries : [];
    } catch (_) {
        return [];
    }
}

function clean(text, max) {
    const t = String(text || '').replace(/\s+/g, ' ').trim();
    return t.length > max ? t.slice(0, max - 1).trimEnd() + '…' : t;
}

/** Guarda o que acabou de ser ensinado. Só registra aulas de verdade (com tema e resposta). */
function record(studentId, { grade, subject, lessonTopic, stage, question }, result) {
    if (!studentId || !grade || !subject || !lessonTopic || !result || !result.answer) return false;
    const board = (result.classroom && result.classroom.boardNotes) || {};
    const exercise = (result.classroom && result.classroom.exerciseCard) || null;
    const entries = load(studentId);
    entries.push({
        at: new Date().toISOString(),
        grade, subject, topic: lessonTopic,
        stage: stage || '',
        question: clean(question, 160),
        boardTitle: clean(board.title, 120),
        points: Array.isArray(board.points) ? board.points.map(p => clean(p, 150)).slice(0, 5) : [],
        highlight: clean(board.highlight, 150),
        digest: clean(result.answer, 360),
        exercise: exercise && exercise.prompt ? clean(exercise.prompt, 220) : ''
    });
    try {
        fs.mkdirSync(DIR, { recursive: true });
        fs.writeFileSync(file(studentId), JSON.stringify({ entries: entries.slice(-MAX_ENTRIES) }), 'utf8');
        return true;
    } catch (_) {
        return false;
    }
}

function dataBr(iso) {
    return String(iso).slice(0, 10).split('-').reverse().join('/');
}

/**
 * Texto que vai para o professor: onde o estudante está no ano, o que já foi ensinado neste tópico e nos anteriores e como
 * continuar. Vazio quando não há aluno identificado ou matéria definida.
 */
function contextFor(studentId, { grade, subject, lessonTopic, subjectData }) {
    if (!studentId || !subjectData || !Array.isArray(subjectData.lessons) || subjectData.lessons.length === 0) return '';
    const lessons = subjectData.lessons;
    const idx = lessonTopic ? lessons.findIndex(l => l === lessonTopic) : -1;
    const mine = load(studentId).filter(e => e.grade === grade && e.subject === subject);
    const lines = ['PLANO DO ANO E MEMÓRIA DA TRILHA (siga como uma escola de verdade: continue de onde parou, sem recomeçar, sem repetir e sem pular):'];
    lines.push('Tópicos do ano nesta matéria, em ordem: ' + lessons.map((l, i) => `${i + 1}. ${l}`).join(' | ') + '.');
    if (idx >= 0) {
        lines.push(`O estudante está agora no tópico ${idx + 1} de ${lessons.length}: ${lessons[idx]}.` +
            (idx + 1 < lessons.length ? ` O próximo será: ${lessons[idx + 1]}.` : ' Este é o último tópico do ano.'));
    }
    const doTopico = idx >= 0 ? mine.filter(e => e.topic === lessonTopic).slice(-4) : [];
    if (doTopico.length > 0) {
        lines.push('O que você JÁ ENSINOU neste tópico (não repita; apoie-se nisso e avance):');
        for (const e of doTopico) {
            const partes = [`${STAGE_LABEL[e.stage] || 'aula'} em ${dataBr(e.at)}`];
            if (e.boardTitle) partes.push(`lousa "${e.boardTitle}"`);
            if (e.points.length) partes.push('pontos: ' + e.points.join('; '));
            if (e.highlight) partes.push('destaque: ' + e.highlight);
            if (e.exercise) partes.push('exercício proposto: ' + e.exercise);
            if (!e.points.length && e.digest) partes.push('resumo: ' + e.digest);
            lines.push('- ' + partes.join(' | '));
        }
    } else if (idx >= 0) {
        lines.push('Este tópico ainda não foi ensinado a este estudante: comece pela base dele, no nível do ano.');
    }
    const anteriores = [];
    for (let i = 0; i < (idx >= 0 ? idx : lessons.length); i++) {
        const vistos = mine.filter(e => e.topic === lessons[i]);
        if (vistos.length) anteriores.push(`${lessons[i]} (${vistos.length} etapa${vistos.length > 1 ? 's' : ''} vista${vistos.length > 1 ? 's' : ''})`);
    }
    if (anteriores.length) lines.push('Tópicos anteriores que ele já estudou, que você pode retomar como ponte: ' + anteriores.slice(-5).join('; ') + '.');
    if (mine.length === 0) {
        lines.push('SONDAGEM INICIAL (este estudante ainda não estudou esta matéria aqui): você não conhece o nível real dele. Antes de explicar, faça uma sondagem curta e acolhedora, de 3 perguntas faladas, UMA por vez, de dificuldade crescente (base do ano anterior, conteúdo do tópico, um passo além), sem avisar que é prova. Pelas respostas, descubra o ponto de partida: se errar a base, revise o pré-requisito antes; se acertar tudo, avance mais rápido e proponha um desafio. Diga em uma frase o que você entendeu do nível dele e ajuste a explicação a isso. Se o estudante já tiver feito a sondagem nesta conversa, não repita.');
    } else {
        lines.push('Você já conhece este estudante: use o histórico acima (dificuldades, ritmo, o que acertou e errou) para ajustar a dificuldade, sem refazer sondagem.');
    }
    lines.push('Regras de continuidade: 1) se já houve aula neste tópico, retome em uma frase o que foi visto e siga adiante, sem cumprimentar de novo como se fosse a primeira vez; 2) a prática usa os exemplos e a fórmula da explicação; o exercício cobra só o que foi ensinado, com a dificuldade do ano; a revisão volta ao ponto em que o estudante mais errou; 3) nunca pule para o próximo tópico sem fechar este; 4) se o estudante perguntar algo fora do fio, responda curto e devolva à trilha.');
    return lines.join('\n');
}

module.exports = { record, contextFor, load };
