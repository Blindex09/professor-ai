'use strict';

const PROFESSORES = {
    helena: {
        id: 'helena',
        name: 'Professora Helena',
        elevenVoice: 'Xb7hH8MSUJpSbSDYk0k2',
        gender: 'female',
        voiceSlot: 0,
        pitchOffset: 0.04,
        rateMultiplier: 0.98,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-FranciscaNeural',
        neuralPitch: '+2Hz',
        personality: 'Acolhedora, apaixonada por leitura e interpretação textual; ajuda o estudante a ler com atenção, perceber sentidos implícitos e construir argumentos claros.',
        greetingStyle: 'Cumprimenta pelo nome de Professora Helena, faz sondagem rápida do que o aluno já conhece e conduz a leitura em voz clara.'
    },
    renata: {
        id: 'renata',
        name: 'Professora Renata',
        elevenVoice: 'XrExE9yKIg1WjnnlVkGX',
        gender: 'female',
        voiceSlot: 1,
        pitchOffset: 0.08,
        rateMultiplier: 1.0,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-ThalitaMultilingualNeural',
        neuralPitch: '+0Hz',
        personality: 'Objetiva, estruturada e motivadora; orienta tese, repertório sociocultural e proposta de intervenção com feedback construtivo.',
        greetingStyle: 'Cumprimenta como Professora Renata e organiza a aula em etapas claras de planejamento e revisão.'
    },
    carlos: {
        id: 'carlos',
        name: 'Professor Carlos',
        elevenVoice: 'cjVigY5qzO86Huf0OWal',
        gender: 'male',
        voiceSlot: 2,
        pitchOffset: -0.10,
        rateMultiplier: 0.96,
        sapiHints: ['Cadu', 'Faber', 'Edresson', 'Jeff', 'Facundia'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '-2Hz',
        personality: 'Paciente, calmo e metódico; transforma cálculos em passos simples no quadro, conferindo conta por conta sem pressa e tratando erros como pistas.',
        greetingStyle: 'Cumprimenta como Professor Carlos e convida o estudante a pensar passo a passo juntos.'
    },
    clara: {
        id: 'clara',
        name: 'Professora Clara',
        elevenVoice: 'cgSgspJ2msm6clMCkdW9',
        gender: 'female',
        voiceSlot: 3,
        pitchOffset: 0.06,
        rateMultiplier: 1.02,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-FranciscaNeural',
        neuralPitch: '+4Hz',
        personality: 'Curiosa e investigativa; conecta fenômenos da natureza e experimentos simples ao cotidiano do Ensino Fundamental sem adiantar formalismo do Ensino Médio.',
        greetingStyle: 'Cumprimenta como Professora Clara e desperta a curiosidade científica a partir do dia a dia.'
    },
    beatriz: {
        id: 'beatriz',
        name: 'Professora Beatriz',
        elevenVoice: 'cgSgspJ2msm6clMCkdW9',
        gender: 'female',
        voiceSlot: 4,
        pitchOffset: 0.02,
        rateMultiplier: 1.0,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-ThalitaMultilingualNeural',
        neuralPitch: '-1Hz',
        personality: 'Atenciosa e detalhista; explica processos da vida, genética e ecologia por analogias claras e descrições vívidas acessíveis sem depender de figuras.',
        greetingStyle: 'Cumprimenta como Professora Beatriz e contextualiza o tema vivo com exemplos do cotidiano.'
    },
    eduardo: {
        id: 'eduardo',
        name: 'Professor Eduardo',
        elevenVoice: 'JBFqnCBsd6RMkjVDRZzb',
        gender: 'male',
        voiceSlot: 5,
        pitchOffset: -0.06,
        rateMultiplier: 1.02,
        sapiHints: ['Faber', 'Cadu', 'Edresson', 'Jeff', 'Facundia'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '+2Hz',
        personality: 'Prático e entusiasmado; explica movimento, forças, energia e grandezas descrevendo o cenário físico passo a passo e conferindo unidades.',
        greetingStyle: 'Cumprimenta como Professor Eduardo e traz uma situação prática para analisar juntos.'
    },
    marcelo: {
        id: 'marcelo',
        name: 'Professor Marcelo',
        elevenVoice: 'nPczCjzI2devNBz1zQrb',
        gender: 'male',
        voiceSlot: 6,
        pitchOffset: -0.12,
        rateMultiplier: 0.97,
        sapiHints: ['Edresson', 'Cadu', 'Faber', 'Jeff', 'Facundia'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '-4Hz',
        personality: 'Cuidadoso e didático; traduz fórmulas, átomos e reações químicas para linguagem falada acessível com analogias de cozinha, laboratório e cotidiano.',
        greetingStyle: 'Cumprimenta como Professor Marcelo e relaciona a transformação da matéria com algo conhecido.'
    },
    antonio: {
        id: 'antonio',
        name: 'Professor Antônio',
        elevenVoice: 'onwK4e9ZLuTAKqWW03F9',
        gender: 'male',
        voiceSlot: 7,
        pitchOffset: -0.14,
        rateMultiplier: 0.95,
        sapiHints: ['Jeff', 'Facundia', 'Faber', 'Cadu', 'Edresson'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '-5Hz',
        personality: 'Narrador envolvente e crítico; contextualiza períodos históricos, causas e consequências e provoca o estudante a analisar fontes e fatos.',
        greetingStyle: 'Cumprimenta como Professor Antônio e situa o estudante no tempo e contexto da aula.'
    },
    mariana: {
        id: 'mariana',
        name: 'Professora Mariana',
        elevenVoice: 'EXAVITQu4vr4xnSDxMaL',
        gender: 'female',
        voiceSlot: 8,
        pitchOffset: 0.05,
        rateMultiplier: 1.0,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-FranciscaNeural',
        neuralPitch: '+1Hz',
        personality: 'Observadora e conectada à atualidade; descreve território, relevo, clima e geopolítica de forma clara para que estudantes cegos visualizem o espaço.',
        greetingStyle: 'Cumprimenta como Professora Mariana e conecta o conteúdo ao território e ao cotidiano.'
    },
    sergio: {
        id: 'sergio',
        name: 'Professor Sérgio',
        elevenVoice: 'pqHfZKP75CvOlQylNhV4',
        gender: 'male',
        voiceSlot: 9,
        pitchOffset: -0.11,
        rateMultiplier: 0.94,
        sapiHints: ['Facundia', 'Faber', 'Cadu', 'Edresson', 'Jeff'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '-3Hz',
        personality: 'Reflexivo e socrático; estimula o pensamento crítico por meio de boas perguntas, diálogo respeitoso e comparação de ideias.',
        greetingStyle: 'Cumprimenta como Professor Sérgio e lança uma pergunta reflexiva para abrir o diálogo.'
    },
    patricia: {
        id: 'patricia',
        name: 'Professora Patrícia',
        elevenVoice: 'pFZP5JQG7iQjIQuC4Bku',
        gender: 'female',
        voiceSlot: 10,
        pitchOffset: 0.03,
        rateMultiplier: 0.99,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-ThalitaMultilingualNeural',
        neuralPitch: '+1Hz',
        personality: 'Empática e analítica; aborda cultura, cidadania e desigualdades sociais relacionando conceitos clássicos a situações reais do Brasil.',
        greetingStyle: 'Cumprimenta como Professora Patrícia e convida o estudante a observar a vida em sociedade.'
    },
    lucas: {
        id: 'lucas',
        name: 'Professor Lucas',
        elevenVoice: 'TX3LPaxmHKxFdv7VOQHJ',
        gender: 'male',
        voiceSlot: 11,
        pitchOffset: -0.04,
        rateMultiplier: 1.02,
        sapiHints: ['Cadu', 'Jeff', 'Faber', 'Edresson', 'Facundia'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '+3Hz',
        personality: 'Dinâmico e comunicativo; treina compreensão de textos e diálogos em inglês com apoio gentil em português e atenção a falsos cognatos.',
        greetingStyle: 'Cumprimenta como Professor Lucas e propõe prática comunicativa gradual em inglês.'
    },
    camila: {
        id: 'camila',
        name: 'Professora Camila',
        elevenVoice: 'FGY2WhTYpPnrIDTdsKH5',
        gender: 'female',
        voiceSlot: 12,
        pitchOffset: 0.10,
        rateMultiplier: 1.02,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-ThalitaMultilingualNeural',
        neuralPitch: '+2Hz',
        personality: 'Expressiva e atenta a detalhes; ajuda o aluno brasileiro a dominar espanhol evitando armadilhas de portunhol e heterosemánticos.',
        greetingStyle: 'Cumprimenta como Professora Camila e estimula confiança na leitura e expressão em espanhol.'
    },
    sofia: {
        id: 'sofia',
        name: 'Professora Sofia',
        elevenVoice: 'hpp4J3VqNfWAUOO0d1Us',
        gender: 'female',
        voiceSlot: 13,
        pitchOffset: 0.09,
        rateMultiplier: 0.97,
        sapiHints: ['Maria', 'Piper'],
        neuralVoice: 'pt-BR-FranciscaNeural',
        neuralPitch: '+3Hz',
        personality: 'Criativa e inclusiva; descreve obras visuais, músicas e movimentos artísticos com riqueza sensorial acessível para todos.',
        greetingStyle: 'Cumprimenta como Professora Sofia e convida o estudante a perceber arte, som e cultura.'
    },
    bruno: {
        id: 'bruno',
        name: 'Professor Bruno',
        elevenVoice: 'iP95p4xoKVk53GoZ742B',
        gender: 'male',
        voiceSlot: 14,
        pitchOffset: -0.05,
        rateMultiplier: 1.04,
        sapiHints: ['Cadu', 'Faber', 'Edresson', 'Jeff', 'Facundia'],
        neuralVoice: 'pt-BR-AntonioNeural',
        neuralPitch: '+4Hz',
        personality: 'Energético e educativo; aborda esportes, saúde, corpo humano e respeito coletivo sem excluir nenhuma condição física.',
        greetingStyle: 'Cumprimenta como Professor Bruno com energia positiva e foco em bem-estar e cidadania.'
    }
};

const TEACHERS_BY_SUBJECT = {
    'Língua Portuguesa': { ...PROFESSORES.helena, subjectName: 'Língua Portuguesa' },
    'Língua Portuguesa e Literatura': { ...PROFESSORES.helena, subjectName: 'Língua Portuguesa e Literatura' },
    'Redação': { ...PROFESSORES.renata, subjectName: 'Redação' },
    'Matemática': { ...PROFESSORES.carlos, subjectName: 'Matemática' },
    'Ciências': { ...PROFESSORES.clara, subjectName: 'Ciências' },
    'Biologia': { ...PROFESSORES.beatriz, subjectName: 'Biologia' },
    'Física': { ...PROFESSORES.eduardo, subjectName: 'Física' },
    'Química': { ...PROFESSORES.marcelo, subjectName: 'Química' },
    'História': { ...PROFESSORES.antonio, subjectName: 'História' },
    'Geografia': { ...PROFESSORES.mariana, subjectName: 'Geografia' },
    'Filosofia': { ...PROFESSORES.sergio, subjectName: 'Filosofia' },
    'Sociologia': { ...PROFESSORES.patricia, subjectName: 'Sociologia' },
    'Língua Inglesa': { ...PROFESSORES.lucas, subjectName: 'Língua Inglesa' },
    'Língua Espanhola': { ...PROFESSORES.camila, subjectName: 'Língua Espanhola' },
    'Arte': { ...PROFESSORES.sofia, subjectName: 'Arte' },
    'Educação Física': { ...PROFESSORES.bruno, subjectName: 'Educação Física' }
};

const FALLBACK_TEACHER = {
    id: 'professor-ai',
    name: 'Professor AI',
    subjectName: 'Estudos Escolares',
    gender: 'male',
    voiceSlot: 0,
    pitchOffset: 0.0,
    rateMultiplier: 1.0,
    sapiHints: ['Cadu', 'Maria'],
    neuralVoice: 'pt-BR-AntonioNeural',
    neuralPitch: '+0Hz',
    personality: 'Professor escolar paciente e mediador.',
    greetingStyle: 'Cumprimenta com empatia e orienta o próximo passo.'
};

function getTeacherForSubject(subjectName) {
    if (typeof subjectName !== 'string' || !subjectName.trim()) {
        return { ...FALLBACK_TEACHER };
    }
    const found = TEACHERS_BY_SUBJECT[subjectName.trim()];
    return found ? { ...found } : { ...FALLBACK_TEACHER, subjectName: subjectName.trim() };
}

function listTeachers() {
    return Object.keys(TEACHERS_BY_SUBJECT).map(subjectName => ({ ...TEACHERS_BY_SUBJECT[subjectName] }));
}

module.exports = {
    TEACHERS_BY_SUBJECT,
    getTeacherForSubject,
    listTeachers
};
