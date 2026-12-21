'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const server = path.join(__dirname, '..', '..', 'server');
const knowledge = require(path.join(server, 'knowledge-updater.js'));
const skillLoader = require(path.join(server, 'skill-loader.js'));
const curriculum = require(path.join(server, 'curriculum.js'));

test('toda matéria tem acessibilidade para cegos e baixa visão, e o núcleo a exige em todas', () => {
    const core = fs.readFileSync(path.join(skillLoader.SKILLS_ROOT, 'core', 'professor-base.md'), 'utf8');
    assert.match(core, /ACESSIBILIDADE OBRIGATÓRIA EM TODAS AS MATÉRIAS/);
    for (const f of fs.readdirSync(path.join(skillLoader.SKILLS_ROOT, 'materias'))) {
        const txt = fs.readFileSync(path.join(skillLoader.SKILLS_ROOT, 'materias', f), 'utf8');
        assert.match(txt, /Acessibilidade/, `a skill ${f} precisa falar de acessibilidade`);
    }
});

test('o curador conhece todas as combinações de série e matéria e valida a cobertura', () => {
    const pares = knowledge.getAllCurriculumPairs();
    let esperado = 0;
    for (const g of curriculum.GRADES) esperado += curriculum.getGradeData(g).subjects.length;
    assert.equal(pares.length, esperado);
    const cob = knowledge.getCoverage();
    assert.equal(cob.total, esperado);
    assert.equal(cob.fresh + cob.due + cob.missing + cob.refreshing, esperado);
});

test('a atualização é pedida antes de vencer, e uma matéria sem atualização está sempre pendente', () => {
    const par = knowledge.getAllCurriculumPairs().find(p => knowledge.getKnowledgeFreshness(p.gradeData, p.subjectData).status === 'missing');
    if (par) assert.equal(knowledge.isDue(par.gradeData, par.subjectData), true);
    assert.ok(knowledge.KNOWLEDGE_TTL_DAYS <= 7);
});

test('não sobrou nenhum desenho pronto nem classificador de assunto por palavra-chave', () => {
    assert.equal(fs.existsSync(path.join(server, 'lesson_illustrator.py')), false);
    const gerador = fs.readFileSync(path.join(server, 'generate_lesson_image.py'), 'utf8');
    assert.doesNotMatch(gerador, /classify_visual_theme|keywords|solar_system|water_cycle/);
});

test('a figura precisa vir do modelo completa: itens, título e descrição de verdade', () => {
    process.env.PROFESSOR_AI_AUTO_REFRESH = '0';
    const { validarFigura, FIGURA_SISTEMA } = require(path.join(server, 'index.js'));
    assert.match(validarFigura(null), /JSON/);
    assert.match(validarFigura({ title: 'x', description: 'curta', figure: { items: [{}, {}, {}] } }), /curta/);
    assert.match(validarFigura({ title: 'x', description: 'a'.repeat(120), figure: { items: [{}] } }), /3 itens/);
    assert.equal(validarFigura({ title: 'x', description: 'a'.repeat(120), figure: { items: [{}, {}, {}] } }), '');
    assert.match(FIGURA_SISTEMA, /cego/);
    assert.match(FIGURA_SISTEMA, /de cima para baixo e da esquerda para a direita/);
});

test('o desenhista só obedece à especificação do modelo e gera o PNG', () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'figura-'));
    const spec = path.join(dir, 'spec.json');
    const out = path.join(dir, 'fig.png');
    fs.writeFileSync(spec, JSON.stringify({ figure: { background: '#000000', ink: '#ffffff', items: [
        { type: 'rect', x: 100, y: 100, w: 300, h: 100, stroke: '#ffd600', radius: 10 },
        { type: 'text', x: 250, y: 130, text: 'Olá', anchor: 'center', bold: true, size: 40 },
        { type: 'line', x1: 400, y1: 150, x2: 700, y2: 150, arrow: true, strokeWidth: 5 }
    ] } }), 'utf8');
    const r = spawnSync('python', [path.join(server, 'generate_lesson_image.py'), '--spec', spec, '--output', out], { encoding: 'utf8' });
    assert.equal(r.status, 0, r.stderr);
    assert.ok(fs.statSync(out).size > 1000);
    const vazio = path.join(dir, 'vazio.json');
    fs.writeFileSync(vazio, JSON.stringify({ figure: { items: [] } }), 'utf8');
    assert.notEqual(spawnSync('python', [path.join(server, 'generate_lesson_image.py'), '--spec', vazio, '--output', out], { encoding: 'utf8' }).status, 0);
    fs.rmSync(dir, { recursive: true, force: true });
});
