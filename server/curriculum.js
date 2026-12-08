'use strict';

const GRADES = [
    '5º ano do Ensino Fundamental',
    '6º ano do Ensino Fundamental',
    '7º ano do Ensino Fundamental',
    '8º ano do Ensino Fundamental',
    '9º ano do Ensino Fundamental',
    '1ª série do Ensino Médio',
    '2ª série do Ensino Médio',
    '3ª série do Ensino Médio'
];

const CURRICULUM = {
    '5º ano do Ensino Fundamental': {
        level: 'Ensino Fundamental',
        skillSlug: '5-ano-ef',
        outOfScopeNote: 'Este período pertence ao 5º ano do Ensino Fundamental. Não ensine matérias exclusivas do Ensino Médio (como Biologia, Física, Química, Filosofia, Sociologia ou Redação no modelo ENEM) nem antecipe conteúdos do 6º ao 9º ano como se fossem deste ano.',
        subjects: [
            {
                name: 'Língua Portuguesa',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Leitura e compreensão de contos, fábulas e notícias',
                    'Ortografia, acentuação e pontuação básica',
                    'Substantivos, adjetivos, artigos e verbos no cotidiano',
                    'Sinônimos, antônimos e sentidos das palavras no texto',
                    'Produção de pequenos textos narrativos e cartas'
                ],
                boundaryNote: 'Mantenha a linguagem simples para o 5º ano, sem sintaxe complexa ou orações subordinadas do 8º e 9º ano.'
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Sistema de numeração decimal e operações com números naturais',
                    'Frações no cotidiano e comparação de quantidades',
                    'Números decimais e uso do dinheiro (centavos e reais)',
                    'Porcentagens simples (10%, 25%, 50% e 100%)',
                    'Grandezas, medidas de tempo, comprimento, massa e capacidade',
                    'Perímetro e área de figuras planas simples'
                ],
                boundaryNote: 'NÃO ensine números negativos, equações algébricas, fórmula de Bhaskara, Teorema de Pitágoras nem conteúdos do 6º ao 9º ano.'
            },
            {
                name: 'Ciências',
                skillSlug: 'ciencias',
                lessons: [
                    'Estados físicos da água e ciclo hidrológico',
                    'Sistemas do corpo humano: digestório, respiratório e circulatório',
                    'Alimentação saudável, nutrientes e hábitos de higiene',
                    'Cadeia alimentar simples e preservação do meio ambiente',
                    'Consumo consciente de água e reciclagem de materiais'
                ],
                boundaryNote: 'Aborde o corpo humano e a natureza em linguagem concreta do 5º ano, sem genética ou termos de Física/Química do Ensino Médio.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Povos indígenas, comunidades antigas e formação das cidades',
                    'Primeiras formas de governo, cidadania e direitos humanos',
                    'Patrimônio histórico, memória e culturas do Brasil',
                    'Povos africanos, europeus e indígenas na história brasileira'
                ],
                boundaryNote: 'Concentre-se na formação cultural e cidadania previstas para o 5º ano.'
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'População brasileira, migrações e diversidade regional',
                    'Diferenças e conexões entre campo e cidade',
                    'Meios de transporte, comunicação e trabalho no território',
                    'Mapas simples, pontos cardeais e leitura de paisagens'
                ],
                boundaryNote: 'Mantenha o foco em território brasileiro, paisagens e noções iniciais de mapas.'
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Cores, formas e colagens nas artes visuais',
                    'Sons, ritmos e instrumentos musicais brasileiros',
                    'Jogos teatrais e criação de histórias em cena',
                    'Danças populares e expressões folclóricas do Brasil'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Brincadeiras e jogos populares do Brasil e do mundo',
                    'Esportes de marca e de precisão',
                    'Danças folclóricas e expressão corporal saudável',
                    'Cooperação, respeito às regras e cuidado com o corpo'
                ],
                boundaryNote: ''
            }
        ]
    },
    '6º ano do Ensino Fundamental': {
        level: 'Ensino Fundamental',
        skillSlug: '6-ano-ef',
        outOfScopeNote: 'Este período pertence ao 6º ano do Ensino Fundamental. Não ensine matérias exclusivas do Ensino Médio (como Biologia, Física, Química, Filosofia, Sociologia ou Redação no modelo ENEM) nem antecipe conteúdos do 7º ao 9º ano como se fossem deste ano.',
        subjects: [
            {
                name: 'Língua Portuguesa',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Leitura de crônicas, histórias em quadrinhos e relatos',
                    'Classes de palavras: pronomes, advérbios e preposições',
                    'Tempos e modos verbais no texto',
                    'Sujeito e predicado em frases simples',
                    'Discurso direto e indireto na narração'
                ],
                boundaryNote: 'Mantenha o foco em orações simples e interpretação do 6º ano, sem período composto avançado.'
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Números naturais, potência básica e expressões numéricas',
                    'Múltiplos, divisores, números primos, MMC e MDC',
                    'Operações com frações e números decimais',
                    'Ângulos, retas paralelas e perpendiculares',
                    'Polígonos, plano cartesiano e leitura de gráficos'
                ],
                boundaryNote: 'NÃO ensine equações do 2º grau, fórmula de Bhaskara, Teorema de Pitágoras nem conteúdos do 7º ao 9º ano.'
            },
            {
                name: 'Ciências',
                skillSlug: 'ciencias',
                lessons: [
                    'Misturas homogêneas, heterogêneas e métodos de separação',
                    'Transformações da matéria no dia a dia',
                    'Introdução às células como unidade dos seres vivos',
                    'Sistema nervoso, sentidos e movimento do corpo humano',
                    'Camadas da Terra, rochas, fósseis e formato do planeta'
                ],
                boundaryNote: 'Não antecipe genética, leis de Mendel nem química ou física formais.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Fontes históricas, tempo cronológico e Pré-História',
                    'Primeiras civilizações: Mesopotâmia e Egito Antigo',
                    'Grécia Antiga e Roma Antiga',
                    'Idade Média: feudalismo e mundo medieval',
                    'Povos americanos antes da chegada dos europeus'
                ],
                boundaryNote: 'Concentre-se da Pré-História à Idade Média previstas para o 6º ano.'
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Paisagem, lugar, território e espaço geográfico',
                    'Orientação, coordenadas geográficas e introdução à cartografia',
                    'Movimentos da Terra, fusos horários e estações do ano',
                    'Relevo terrestre, rios, mares e zonas climáticas'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Saudações, apresentações e números em inglês',
                    'Verbo to be no presente em frases afirmativas e negativas',
                    'Simple present para rotina diária e gostos pessoais',
                    'Vocabulário escolar, família e leitura de textos curtos'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Alfabeto, cumprimentos e apresentações em espanhol',
                    'Números, dias da semana e meses do ano',
                    'Verbos ser, estar e tener no presente simples',
                    'Vocabulário de escola, família e casa em diálogos curtos'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Arte rupestre e expressões das primeiras civilizações',
                    'Elementos da linguagem visual: ponto, linha, cor e textura',
                    'Música, pulso, melodia e sons do ambiente',
                    'Teatro, jogos de improvisação e danças tradicionais'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Jogos eletrônicos, brincadeiras e atividades ao ar livre',
                    'Esportes de marca e de invasão iniciais',
                    'Danças urbanas e movimentos corporais básicos',
                    'Postura, alongamento e importância do movimento'
                ],
                boundaryNote: ''
            }
        ]
    },
    '7º ano do Ensino Fundamental': {
        level: 'Ensino Fundamental',
        skillSlug: '7-ano-ef',
        outOfScopeNote: 'Este período pertence ao 7º ano do Ensino Fundamental. Não ensine matérias exclusivas do Ensino Médio (como Biologia, Física, Química, Filosofia, Sociologia ou Redação no modelo ENEM) nem antecipe conteúdos do 8º ou 9º ano como se fossem deste ano.',
        subjects: [
            {
                name: 'Língua Portuguesa',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Leitura de notícias, reportagens e poemas',
                    'Transitividade verbal e complementos (objeto direto e indireto)',
                    'Adjunto adverbial, vocativo e aposto na frase',
                    'Pontuação expressiva e uso de conectivos simples',
                    'Coesão e produção de relatos e resumos'
                ],
                boundaryNote: 'Não antecipe orações subordinadas complexas do 8º/9º ano nem escolas literárias do Ensino Médio.'
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Números inteiros positivos e negativos na reta numérica',
                    'Operações com números racionais (frações e decimais negativos)',
                    'Expressões algébricas e equações do 1º grau com uma incógnita',
                    'Razão, proporção e regra de três simples',
                    'Ângulos suplementares, complementares e triângulos básicos',
                    'Simetrias, área de figuras e circunferência inicial'
                ],
                boundaryNote: 'NÃO ensine sistemas completos do 8º ano, Bhaskara nem Teorema de Pitágoras do 9º ano.'
            },
            {
                name: 'Ciências',
                skillSlug: 'ciencias',
                lessons: [
                    'Máquinas simples (alavanca, roldana e plano inclinado)',
                    'Calor, temperatura e formas de propagação térmica',
                    'Ecossistemas brasileiros e biomas do Brasil',
                    'Classificação dos seres vivos, fungos, bactérias e plantas',
                    'Saúde pública, vacinação e indicadores de qualidade de vida'
                ],
                boundaryNote: 'Mantenha a abordagem do 7º ano, sem leis de Mendel ou termodinâmica do Ensino Médio.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Renascimento cultural, Humanismo e Reformas Religiosas',
                    'Grandes Navegações e expansão marítima europeia',
                    'América pré-colombiana e colonização espanhola e portuguesa',
                    'Brasil Colônia: economia açucareira, escravidão e mineração'
                ],
                boundaryNote: 'Concentre-se nos séculos XV a XVIII previstos para o 7º ano.'
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Formação territorial do Brasil e fronteiras',
                    'População brasileira, diversidade cultural e urbanização',
                    'Regiões brasileiras: Norte, Nordeste, Centro-Oeste, Sudeste e Sul',
                    'Biomas, hidrografia e atividades econômicas do Brasil'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Simple past com verbos regulares e irregulares comuns',
                    'Past continuous e narrativas curtas no passado',
                    'Verbo modal can para habilidades e pedidos',
                    'Leitura de biografias curtas e histórias em inglês'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Verbos reflexivos e descrição da rotina diária em espanhol',
                    'Expressão de futuro próximo com ir a mais infinitivo',
                    'Pretérito perfeito composto em relatos curtos',
                    'Leitura de diálogos, convites e costumes hispânicos'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Arte indígena, africana e colonial no Brasil',
                    'Perspectiva, volume e retrato nas artes visuais',
                    'Gêneros musicais populares e folclore brasileiro',
                    'Cenografia, figurino e expressão corporal no teatro e dança'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Esportes de precisão, marca e jogos populares regionais',
                    'Lutas brasileiras (como capoeira) e respeito às tradições',
                    'Danças regionais do Brasil e expressão rítmica',
                    'Hábitos saudáveis e convivência respeitosa nos jogos'
                ],
                boundaryNote: ''
            }
        ]
    },
    '8º ano do Ensino Fundamental': {
        level: 'Ensino Fundamental',
        skillSlug: '8-ano-ef',
        outOfScopeNote: 'Este período pertence ao 8º ano do Ensino Fundamental. Não ensine matérias exclusivas do Ensino Médio (como Biologia, Física, Química, Filosofia, Sociologia ou Redação no modelo ENEM) nem antecipe conteúdos do 9º ano ou do Ensino Médio como se fossem deste ano.',
        subjects: [
            {
                name: 'Língua Portuguesa',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Textos de opinião e argumentação',
                    'Orações subordinadas adverbiais e adjetivas',
                    'Concordância verbal e nominal',
                    'Coesão e coerência textual',
                    'Produção de artigo de opinião e reportagem'
                ],
                boundaryNote: 'Mantenha o foco em interpretação, argumentação e gramática do 8º ano, sem entrar em escolas literárias ou redação avançada do Ensino Médio.'
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Notação científica, potenciação e radiciação',
                    'Porcentagens e dízimas periódicas (fração geratriz)',
                    'Expressões algébricas e sistemas de equações do 1º grau',
                    'Equações do 2º grau incompletas (ax ao quadrado igual a b)',
                    'Grandezas direta e inversamente proporcionais',
                    'Congruência de triângulos, quadriláteros e área de figuras planas',
                    'Média, mediana, moda e probabilidade básica'
                ],
                boundaryNote: 'NÃO ensine fórmula de Bhaskara completa do 9º ano nem funções, logaritmos, matrizes ou trigonometria do Ensino Médio.'
            },
            {
                name: 'Ciências',
                skillSlug: 'ciencias',
                lessons: [
                    'Fontes e transformações de energia',
                    'Circuitos elétricos e consumo consciente de energia',
                    'Sistema endócrino, puberdade e sexualidade',
                    'Saúde pública, saneamento e infecções sexualmente transmissíveis',
                    'Sistema Sol-Terra-Lua, fases da Lua e eclipses',
                    'Clima, tempo meteorológico e efeito estufa'
                ],
                boundaryNote: 'NÃO ensine leis de Mendel completas nem estequiometria ou modelos atômicos avançados do 9º ano e do Ensino Médio.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Iluminismo e Revolução Francesa',
                    'Revolução Industrial',
                    'Independência dos Estados Unidos e da América Espanhola',
                    'Período Napoleônico e vinda da família real ao Brasil',
                    'Independência do Brasil e Primeiro Reinado',
                    'Segundo Reinado, escravidão e abolição',
                    'Imperialismo na África e na Ásia'
                ],
                boundaryNote: 'Concentre-se nos processos históricos do século XVIII e século XIX previstos para o 8º ano.'
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Dinâmica da população mundial e migrações',
                    'Divisão internacional do trabalho e globalização',
                    'Blocos econômicos mundiais',
                    'Espaço geográfico da América',
                    'Espaço geográfico da África'
                ],
                boundaryNote: 'Não troque o foco regional de América e África pelos continentes do 9º ano (Europa, Ásia e Oceania).'
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Leitura e interpretação de textos informativos',
                    'Futuro com will e going to',
                    'Comparativos e superlativos',
                    'Uso de pronomes relativos e conectivos básicos'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Apresentação, rotina e vocabulário do cotidiano em espanhol',
                    'Presente do indicativo (verbos regulares e irregulares comuns)',
                    'Artigos, contrações e heterogenéricos básicos',
                    'Leitura e compreensão de textos curtos em espanhol'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Artes visuais e linguagem contemporânea',
                    'Música, ritmo e culturas brasileiras',
                    'Teatro e expressão cênica',
                    'Dança e patrimônio cultural'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Esportes de rede, parede e invasão',
                    'Ginásticas de condicionamento e consciência corporal',
                    'Práticas corporais de aventura',
                    'Saúde, sedentarismo e qualidade de vida'
                ],
                boundaryNote: ''
            }
        ]
    },
    '9º ano do Ensino Fundamental': {
        level: 'Ensino Fundamental',
        skillSlug: '9-ano-ef',
        outOfScopeNote: 'Este período pertence ao 9º ano do Ensino Fundamental. Não ensine disciplinas separadas exclusivas do Ensino Médio (Biologia, Física, Química, Filosofia, Sociologia) nem conteúdos próprios da 1ª, 2ª ou 3ª série do Ensino Médio.',
        subjects: [
            {
                name: 'Língua Portuguesa',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Leitura de crônicas, contos e poemas',
                    'Período composto por coordenação e subordinação',
                    'Vozes verbais e regência básica',
                    'Figuras de linguagem',
                    'Introdução ao texto dissertativo-argumentativo'
                ],
                boundaryNote: ''
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Números reais e números irracionais',
                    'Potências com expoentes negativos e fracionários',
                    'Produtos notáveis e fatoração algébrica',
                    'Equações completas do 2º grau (Bhaskara e soma e produto)',
                    'Noção de função (1º e 2º graus)',
                    'Semelhança de triângulos e Teorema de Tales',
                    'Teorema de Pitágoras e relações métricas no triângulo retângulo',
                    'Volume de sólidos geométricos e probabilidade'
                ],
                boundaryNote: 'NÃO ensine ciclo trigonométrico, matrizes, logaritmos ou geometria analítica do Ensino Médio.'
            },
            {
                name: 'Ciências',
                skillSlug: 'ciencias',
                lessons: [
                    'Estrutura da matéria e modelos atômicos',
                    'Transformações da matéria no cotidiano',
                    'Radiações eletromagnéticas e aplicações no cotidiano',
                    'Hereditariedade e leis de Mendel',
                    'Ideias evolucionistas (Lamarck e Darwin) e biodiversidade',
                    'Composição do Sistema Solar e astronomia'
                ],
                boundaryNote: 'Aborde química, física e genética no nível introdutório do 9º ano, sem formalismo avançado do Ensino Médio.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Primeira Guerra Mundial e Revolução Russa',
                    'Crise de 1929 e regimes totalitários',
                    'Segunda Guerra Mundial',
                    'Era Vargas no Brasil',
                    'Guerra Fria e descolonização',
                    'Ditadura militar no Brasil e redemocratização',
                    'Mundo contemporâneo e globalização'
                ],
                boundaryNote: 'Concentre-se nos séculos XX e XXI previstos para o 9º ano.'
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Espaço geográfico da Europa',
                    'Espaço geográfico da Ásia',
                    'Espaço geográfico da Oceania',
                    'Geopolítica mundial e potências emergentes',
                    'Meio ambiente, acordos climáticos e matrizes energéticas'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Leitura crítica e textos argumentativos',
                    'Condicionais (first e second conditional)',
                    'Conectivos de contraste e conclusão',
                    'Voz passiva básica em inglês'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Pretéritos no espanhol (indefinido, imperfecto e perfecto)',
                    'Falsos cognatos (heterosemánticos) mais frequentes',
                    'Pronomes pessoais e possessivos',
                    'Leitura crítica de notícias, tirinhas e anúncios em espanhol'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Arte moderna e contemporânea',
                    'Cinema, fotografia e artes integradas',
                    'Culturas juvenis e manifestações artísticas brasileiras',
                    'Patrimônio material e imaterial'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Esportes técnico-combinatórios e de combate',
                    'Lutas do mundo e respeito às regras',
                    'Danças de salão e contemporâneas',
                    'Treinamento físico saudável e padrões corporais'
                ],
                boundaryNote: ''
            }
        ]
    },
    '1ª série do Ensino Médio': {
        level: 'Ensino Médio',
        skillSlug: '1-serie-em',
        outOfScopeNote: 'Este período pertence à 1ª série do Ensino Médio. Não ensine como conteúdo desta série assuntos típicos da 2ª série (como óptica, termodinâmica, soluções químicas, matrizes ou Romantismo) nem da 3ª série (como eletrodinâmica, química orgânica, Modernismo ou revisão geral do ENEM), a menos que seja apenas um exemplo breve sem sair da aula atual.',
        subjects: [
            {
                name: 'Língua Portuguesa e Literatura',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Variação linguística e gêneros digitais',
                    'Funções da linguagem e interpretação textual',
                    'Trovadorismo, Humanismo e Classicismo',
                    'Quinhentismo, Barroco e Arcadismo',
                    'Morfologia e classes de palavras em contexto'
                ],
                boundaryNote: 'Em literatura, mantenha o foco até o Arcadismo; Romantismo, Realismo e Modernismo pertencem às séries seguintes.'
            },
            {
                name: 'Redação',
                skillSlug: 'redacao',
                lessons: [
                    'Estrutura do texto dissertativo-argumentativo',
                    'Como construir tese e projeto de texto',
                    'Parágrafo de introdução eficaz',
                    'Coesão e progressão temática'
                ],
                boundaryNote: ''
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Teoria dos conjuntos e intervalos reais',
                    'Função afim (1º grau)',
                    'Função quadrática (2º grau)',
                    'Função modular e exponencial',
                    'Logaritmos e função logarítmica',
                    'Progressão aritmética (PA) e progressão geométrica (PG)'
                ],
                boundaryNote: 'NÃO misture trigonometria no ciclo, matrizes ou análise combinatória da 2ª série nem geometria analítica da 3ª série.'
            },
            {
                name: 'Biologia',
                skillSlug: 'biologia',
                lessons: [
                    'Origem da vida e bioquímica celular',
                    'Citologia: membrana plasmática e organelas',
                    'Metabolismo energético (fotossíntese e respiração celular)',
                    'Divisão celular: mitose e meiose',
                    'Histologia animal e vegetal básica'
                ],
                boundaryNote: ''
            },
            {
                name: 'Física',
                skillSlug: 'fisica',
                lessons: [
                    'Grandezas físicas, unidades e cinemática escalar (MRU e MRUV)',
                    'Queda livre e lançamentos',
                    'Leis de Newton e aplicações da dinâmica',
                    'Trabalho, potência e energia mecânica',
                    'Quantidade de movimento, impulso e gravitação'
                ],
                boundaryNote: 'Mantenha o foco em mecânica clássica da 1ª série; termologia, óptica e eletricidade pertencem às séries seguintes.'
            },
            {
                name: 'Química',
                skillSlug: 'quimica',
                lessons: [
                    'Matéria, substâncias puras, misturas e separação',
                    'Modelos atômicos e tabela periódica',
                    'Ligações químicas e geometria molecular',
                    'Funções inorgânicas (ácidos, bases, sais e óxidos)',
                    'Reações químicas, balanceamento e estequiometria'
                ],
                boundaryNote: 'Mantenha o foco em Química Geral e Inorgânica da 1ª série; físico-química e orgânica pertencem à 2ª e 3ª séries.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Antiguidade Oriental e Clássica (Grécia e Roma)',
                    'Idade Média na Europa e mundo islâmico',
                    'Renascimento, Reformas Religiosas e Grandes Navegações',
                    'Formação dos Estados Modernos e Absolutismo',
                    'Brasil Colônia: economia, sociedade e resistências'
                ],
                boundaryNote: ''
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Cartografia, escalas e projeções',
                    'Estrutura geológica e formação do relevo',
                    'Climatologia e fenômenos atmosféricos',
                    'Hidrografia e bacias hidrográficas brasileiras',
                    'Biomas mundiais e domínios morfoclimáticos do Brasil'
                ],
                boundaryNote: ''
            },
            {
                name: 'Filosofia',
                skillSlug: 'filosofia',
                lessons: [
                    'Passagem do mito ao logos e pré-socráticos',
                    'Sócrates, Platão e Aristóteles',
                    'Filosofia medieval (patrística e escolástica)',
                    'Introdução à lógica e teoria do conhecimento'
                ],
                boundaryNote: ''
            },
            {
                name: 'Sociologia',
                skillSlug: 'sociologia',
                lessons: [
                    'Surgimento da Sociologia e contexto histórico',
                    'Clássicos da Sociologia (Comte, Durkheim, Weber e Marx)',
                    'Cultura, etnocentrismo e relativismo cultural',
                    'Processo de socialização e instituições sociais'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Estratégias de leitura (skimming e scanning)',
                    'Tempos verbais do presente e passado em contexto',
                    'Modal verbs e interpretação de textos autênticos'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Estratégias de leitura e compreensão textual em espanhol',
                    'Presente, futuro e imperativo em contexto',
                    'Acentuação gráfica e divergências léxicas (heterotônicos e heterogenéricos)',
                    'Cultura hispânica: diversidade da América Latina e Espanha'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Estética e história da arte até o Renascimento',
                    'Linguagens visuais, música e corpo',
                    'Arte indígena e afro-brasileira na formação do Brasil'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Anatomia funcional básica e fisiologia do exercício',
                    'Esportes coletivos e tática',
                    'Práticas corporais e promoção da saúde'
                ],
                boundaryNote: ''
            }
        ]
    },
    '2ª série do Ensino Médio': {
        level: 'Ensino Médio',
        skillSlug: '2-serie-em',
        outOfScopeNote: 'Este período pertence à 2ª série do Ensino Médio. Mantenha os conteúdos próprios da 2ª série, sem avançar para temas específicos da 3ª série (como eletrodinâmica, química orgânica, Modernismo brasileiro ou geometria analítica).',
        subjects: [
            {
                name: 'Língua Portuguesa e Literatura',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Romantismo no Brasil (poesia e prosa)',
                    'Realismo e Naturalismo (Machado de Assis e Aluísio Azevedo)',
                    'Parnasianismo e Simbolismo',
                    'Sintaxe do período composto e pontuação',
                    'Coesão referencial e sequencial'
                ],
                boundaryNote: ''
            },
            {
                name: 'Redação',
                skillSlug: 'redacao',
                lessons: [
                    'Desenvolvimento de argumentos consistentes',
                    'Uso produtivo de repertório sociocultural',
                    'Conectivos e coesão entre parágrafos',
                    'Análise de temas atuais para dissertação'
                ],
                boundaryNote: ''
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Trigonometria no triângulo e no ciclo trigonométrico',
                    'Funções trigonométricas',
                    'Matrizes, determinantes e sistemas lineares',
                    'Análise combinatória (permutação, arranjo e combinação)',
                    'Probabilidade',
                    'Geometria espacial (prismas, pirâmides, cilindros, cones e esferas)'
                ],
                boundaryNote: 'Não misture geometria analítica (ponto, reta e circunferência) da 3ª série.'
            },
            {
                name: 'Biologia',
                skillSlug: 'biologia',
                lessons: [
                    'Taxonomia e classificação dos seres vivos',
                    'Vírus, bactérias, protistas e fungos',
                    'Botânica: grupos vegetais e fisiologia vegetal',
                    'Zoologia: invertebrados e vertebrados',
                    'Fisiologia humana (sistemas digestório, respiratório, circulatório, excretor, nervoso e endócrino)'
                ],
                boundaryNote: ''
            },
            {
                name: 'Física',
                skillSlug: 'fisica',
                lessons: [
                    'Termometria e dilatação térmica',
                    'Calorimetria e mudanças de estado físico',
                    'Gases ideais e leis da termodinâmica',
                    'Óptica geométrica (reflexão, refração, espelhos e lentes)',
                    'Ondulatória e acústica'
                ],
                boundaryNote: 'Mantenha o foco em Termologia, Óptica e Ondulatória; eletrodinâmica e eletromagnetismo pertencem à 3ª série.'
            },
            {
                name: 'Química',
                skillSlug: 'quimica',
                lessons: [
                    'Soluções e cálculos de concentração',
                    'Propriedades coligativas',
                    'Termoquímica (entalpia e Lei de Hess)',
                    'Cinética química',
                    'Equilíbrio químico, pH e pOH',
                    'Eletroquímica (pilhas e eletrólise)'
                ],
                boundaryNote: 'Mantenha o foco em Físico-Química da 2ª série; Química Orgânica pertence à 3ª série.'
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Revoluções inglesas, Iluminismo e Revolução Francesa',
                    'Revolução Industrial e movimentos operários',
                    'Independência das Américas e Era Napoleônica',
                    'Brasil Império (Primeiro Reinado, Regência e Segundo Reinado)',
                    'Primeira República no Brasil'
                ],
                boundaryNote: ''
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Demografia e dinâmica populacional brasileira e mundial',
                    'Urbanização e problemas das metrópoles',
                    'Industrialização no mundo e no Brasil',
                    'Espaço agrário, agricultura e reforma agrária',
                    'Fontes e matrizes energéticas'
                ],
                boundaryNote: ''
            },
            {
                name: 'Filosofia',
                skillSlug: 'filosofia',
                lessons: [
                    'Racionalismo e empirismo na filosofia moderna',
                    'Filosofia política moderna e contratualismo (Hobbes, Locke e Rousseau)',
                    'Ética moderna e Kant',
                    'Iluminismo filosófico'
                ],
                boundaryNote: ''
            },
            {
                name: 'Sociologia',
                skillSlug: 'sociologia',
                lessons: [
                    'Estratificação e desigualdade social',
                    'Mundo do trabalho e transformações produtivas',
                    'Poder, política e Estado',
                    'Cidadania, democracia e movimentos sociais'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Present perfect e past perfect em leitura',
                    'Voz passiva e discurso indireto',
                    'Interpretação de artigos, infográficos e charges'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Tempos do passado em narrativas (indefinido, imperfecto e pluscuamperfecto)',
                    'Falsos cognatos e expressões idiomáticas em textos autênticos',
                    'Conectivos argumentativos e coesão em espanhol',
                    'Interpretação de artigos, crônicas e charges hispânicas'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Arte moderna mundial e vanguardas europeias',
                    'Semana de Arte Moderna de 1922',
                    'Música popular brasileira e indústria cultural'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Qualidade de vida, ergonomia e saúde mental',
                    'Esportes de marca, precisão e invasão',
                    'Cultura corporal, mídia e inclusão'
                ],
                boundaryNote: ''
            }
        ]
    },
    '3ª série do Ensino Médio': {
        level: 'Ensino Médio',
        skillSlug: '3-serie-em',
        outOfScopeNote: 'Este período pertence à 3ª série do Ensino Médio (conclusão do Ensino Médio e preparação para o ENEM). Priorize os conteúdos específicos da 3ª série listados na matéria atual.',
        subjects: [
            {
                name: 'Língua Portuguesa e Literatura',
                skillSlug: 'lingua-portuguesa',
                lessons: [
                    'Pré-Modernismo no Brasil',
                    'Modernismo brasileiro (1ª, 2ª e 3ª gerações)',
                    'Literatura brasileira contemporânea',
                    'Semântica, intertextualidade e leitura crítica para o ENEM',
                    'Revisão gramatical aplicada à interpretação'
                ],
                boundaryNote: ''
            },
            {
                name: 'Redação',
                skillSlug: 'redacao',
                lessons: [
                    'As cinco competências da redação do ENEM',
                    'Proposta de intervenção completa com cinco elementos',
                    'Estratégias de argumentação e contra-argumentação',
                    'Revisão final e correção de redações'
                ],
                boundaryNote: ''
            },
            {
                name: 'Matemática',
                skillSlug: 'matematica',
                lessons: [
                    'Geometria analítica (ponto, reta e circunferência)',
                    'Estatística aplicada e análise de gráficos e tabelas',
                    'Matemática financeira e proporcionalidade no ENEM',
                    'Revisão integrada de funções, geometria e probabilidade'
                ],
                boundaryNote: ''
            },
            {
                name: 'Biologia',
                skillSlug: 'biologia',
                lessons: [
                    'Genética clássica (1ª e 2ª leis de Mendel e herança ligada ao sexo)',
                    'Genética molecular (DNA, RNA e síntese proteica) e biotecnologia',
                    'Teorias da evolução e especiação',
                    'Ecologia: fluxos de energia, ciclos biogeoquímicos e impactos ambientais'
                ],
                boundaryNote: ''
            },
            {
                name: 'Física',
                skillSlug: 'fisica',
                lessons: [
                    'Eletrostática (carga, campo e potencial elétrico)',
                    'Eletrodinâmica (corrente, resistência, circuitos e potência elétrica)',
                    'Eletromagnetismo (campo magnético e indução)',
                    'Noções de física moderna (efeito fotoelétrico e radioatividade)'
                ],
                boundaryNote: ''
            },
            {
                name: 'Química',
                skillSlug: 'quimica',
                lessons: [
                    'Introdução à Química Orgânica e cadeias carbônicas',
                    'Funções orgânicas e nomenclatura IUPAC',
                    'Isomeria plana e espacial',
                    'Principais reações orgânicas e polímeros',
                    'Química ambiental e sustentabilidade'
                ],
                boundaryNote: ''
            },
            {
                name: 'História',
                skillSlug: 'historia',
                lessons: [
                    'Primeira e Segunda Guerras Mundiais e crise de 1929',
                    'Guerra Fria e nova ordem mundial',
                    'Era Vargas e República Populista no Brasil',
                    'Ditadura Militar brasileira (1964 a 1985)',
                    'Redemocratização, Constituição de 1988 e Brasil contemporâneo'
                ],
                boundaryNote: ''
            },
            {
                name: 'Geografia',
                skillSlug: 'geografia',
                lessons: [
                    'Geopolítica mundial e conflitos contemporâneos',
                    'Globalização, comércio internacional e blocos econômicos',
                    'Questões ambientais globais e desenvolvimento sustentável',
                    'Geografia regional do Brasil e infraestrutura'
                ],
                boundaryNote: ''
            },
            {
                name: 'Filosofia',
                skillSlug: 'filosofia',
                lessons: [
                    'Filosofia contemporânea (existencialismo, fenomenologia e Escola de Frankfurt)',
                    'Filosofia da ciência e epistemologia contemporânea',
                    'Ética contemporânea, bioética e justiça',
                    'Direitos humanos e filosofia política atual'
                ],
                boundaryNote: ''
            },
            {
                name: 'Sociologia',
                skillSlug: 'sociologia',
                lessons: [
                    'Globalização e transformações culturais',
                    'Indústria cultural, mídia e redes digitais',
                    'Desigualdades sociais, raciais e de gênero no Brasil',
                    'Direitos humanos, violência e políticas públicas'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Inglesa',
                skillSlug: 'lingua-inglesa',
                lessons: [
                    'Interpretação de textos literários, jornalísticos e científicos (ENEM)',
                    'Falsos cognatos, expressões idiomáticas e inferência',
                    'Revisão integrada de leitura em língua inglesa'
                ],
                boundaryNote: ''
            },
            {
                name: 'Língua Espanhola',
                skillSlug: 'lingua-espanhola',
                lessons: [
                    'Interpretação de textos literários, jornalísticos e músicas hispânicas (ENEM)',
                    'Falsos cognatos, ironia e inferência em provas',
                    'Variedades linguísticas do espanhol na América Latina e na Espanha',
                    'Revisão integrada de leitura em língua espanhola para o ENEM'
                ],
                boundaryNote: ''
            },
            {
                name: 'Arte',
                skillSlug: 'arte',
                lessons: [
                    'Arte contemporânea brasileira e internacional',
                    'Performance, arte urbana e novas mídias',
                    'Análise crítica de obras de arte em exames'
                ],
                boundaryNote: ''
            },
            {
                name: 'Educação Física',
                skillSlug: 'educacao-fisica',
                lessons: [
                    'Políticas públicas de esporte e lazer',
                    'Saúde coletiva e prevenção de doenças',
                    'Análise crítica das práticas corporais no ENEM'
                ],
                boundaryNote: ''
            }
        ]
    }
};

function normalizeDetectionText(text) {
    return ' ' + String(text || '')
        .toLowerCase()
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .replace(/[^a-z0-9]+/g, ' ')
        .trim() + ' ';
}

const DETECTION_STOPWORDS = new Set([
    'para', 'como', 'sobre', 'entre', 'mais', 'menos', 'muito', 'pelo', 'pela',
    'pelos', 'pelas', 'este', 'esta', 'esse', 'essa', 'isso', 'aqui', 'onde',
    'quando', 'qual', 'quais', 'estou', 'estudando', 'aprendendo', 'aprender',
    'aula', 'hoje', 'escola', 'materia', 'disciplina', 'professor', 'professora',
    'duvida', 'revisao', 'integrada', 'analise', 'basica', 'geral', 'nocoes',
    'introducao', 'temas', 'tema', 'parte', 'exames', 'enem', 'serie', 'fundamental',
    'medio', 'ensino', 'obras', 'textos', 'texto'
]);

const PORTUGUESE_ALIAS_KEYWORDS = [
    'lingua portuguesa', 'portugues', 'gramatica', 'oracao', 'oracoes', 'concordancia',
    'crase', 'pontuacao', 'sintaxe', 'morfologia', 'interpretacao', 'genero textual',
    'figura de linguagem', 'regencia', 'verbo', 'verbos', 'substantivo', 'adjetivo',
    'sujeito', 'predicado', 'ortografia', 'acentuacao', 'literatura'
];

const SUBJECT_ALIAS_KEYWORDS = {
    'Língua Portuguesa': PORTUGUESE_ALIAS_KEYWORDS,
    'Língua Portuguesa e Literatura': PORTUGUESE_ALIAS_KEYWORDS,
    'Matemática': ['matematica', 'equacao', 'equacoes', 'fracao', 'fracoes', 'porcentagem', 'juros', 'geometria', 'triangulo', 'triangulos', 'algebra', 'funcao', 'funcoes', 'trigonometria', 'seno', 'cosseno', 'probabilidade', 'estatistica', 'matriz', 'logaritmo', 'raiz quadrada', 'bhaskara', 'pitagoras', 'tales', 'polinomio', 'pa', 'pg', 'area', 'volume', 'calculo', 'regra de tres', 'tabuada', 'divisao', 'multiplicacao', 'potenciacao', 'radiciacao'],
    'Ciências': ['ciencias', 'celula', 'celulas', 'sistema nervoso', 'endocrino', 'digestorio', 'respiratorio', 'circulatorio', 'atomo', 'tabela periodica', 'eletricidade', 'circuito eletrico', 'energia', 'genetica', 'hereditariedade', 'mendel', 'sistema solar', 'planeta', 'planetas', 'eclipse', 'fases da lua', 'ecologia', 'corpo humano', 'vacina', 'fotossintese', 'ondas', 'som', 'luz'],
    'Física': ['fisica', 'cinematica', 'mru', 'mruv', 'leis de newton', 'newton', 'dinamica', 'velocidade', 'aceleracao', 'optica', 'espelho', 'lente', 'termodinamica', 'calorimetria', 'temperatura', 'eletromagnetismo', 'corrente eletrica', 'resistor', 'ohm', 'gravidade', 'gravitacao', 'impulso', 'trabalho mecanico'],
    'Química': ['quimica', 'estequiometria', 'quimica organica', 'hidrocarboneto', 'hidrocarbonetos', 'ligacao quimica', 'ligacoes quimicas', 'ionica', 'covalente', 'acido', 'acidos', 'base', 'bases', 'oxido', 'molaridade', 'solucao', 'solucoes', 'reacao quimica', 'balanceamento', 'tabela periodica', 'eletroquimica', 'ph'],
    'Biologia': ['biologia', 'citologia', 'dna', 'rna', 'mitose', 'meiose', 'sintese proteica', 'genetica', 'darwin', 'lamarck', 'evolucao', 'ecossistema', 'cadeia alimentar', 'botanica', 'zoologia', 'bacterias', 'virus', 'fungos', 'fisiologia humana'],
    'História': ['historia', 'revolucao', 'imperio', 'republica', 'idade media', 'brasil colonia', 'vargas', 'era vargas', 'ditadura', 'independencia', 'descobrimento', 'dom pedro', 'primeira guerra', 'segunda guerra', 'guerra mundial', 'guerra fria', 'escravidao', 'abolicao', 'renascimento', 'iluminismo', 'feudalismo', 'antiguidade', 'revolucao francesa', 'revolucao industrial'],
    'Geografia': ['geografia', 'cartografia', 'escala cartografica', 'relevo', 'clima', 'climatologia', 'bioma', 'biomas', 'globalizacao', 'urbanizacao', 'populacao', 'demografia', 'hidrografia', 'bacias hidrograficas', 'geopolitica', 'placas tectonicas', 'agropecuaria', 'continente', 'continentes', 'oceano', 'oceanos', 'mapa', 'mapas', 'vulcao', 'terremoto', 'capital'],
    'Filosofia': ['filosofia', 'socrates', 'platao', 'aristoteles', 'kant', 'descartes', 'nietzsche', 'maquiavel', 'etica', 'epistemologia', 'logica', 'estetica', 'bioetica', 'pre socraticos', 'patristica', 'escolastica'],
    'Sociologia': ['sociologia', 'durkheim', 'weber', 'marx', 'comte', 'etnocentrismo', 'relativismo cultural', 'desigualdade social', 'cidadania', 'industria cultural', 'estratificacao', 'movimentos sociais', 'socializacao'],
    'Língua Inglesa': ['lingua inglesa', 'ingles', 'english', 'verb to be', 'simple past', 'present perfect', 'phrasal', 'false friends', 'cognatos', 'modal verbs', 'passive voice', 'traducao em ingles'],
    'Língua Espanhola': ['lingua espanhola', 'espanhol', 'spanish', 'espanol', 'hispanicas', 'falsos cognatos', 'heterogenericos', 'acentuacion'],
    'Arte': ['arte', 'artes', 'pintura', 'escultura', 'teatro', 'musica', 'barroco', 'modernismo', 'semana de 22', 'arte urbana', 'danca contemporanea', 'vanguardas'],
    'Educação Física': ['educacao fisica', 'ed fisica', 'esporte', 'esportes', 'atletismo', 'ginastica', 'futsal', 'volei', 'basquete', 'handebol', 'lazer', 'praticas corporais', 'sedentarismo', 'qualidade de vida'],
    'Redação': ['redacao', 'dissertativo', 'dissertacao', 'proposta de intervencao', 'repertorio sociocultural', 'tese', 'argumentacao', 'competencias do enem']
};

const PORTUGUESE_NARRATIVE_HISTORY_PHRASES = [
    'historia do texto',
    'historia do livro',
    'historia do conto',
    'historia da narrativa',
    'historia em quadrinhos',
    'contar uma historia',
    'essa historia'
];

function scoreSubjectsForGrade(gradeData, text, suppressNarrativeHistory) {
    let normalized = normalizeDetectionText(text);
    if (suppressNarrativeHistory) {
        for (const phrase of PORTUGUESE_NARRATIVE_HISTORY_PHRASES) {
            normalized = normalized.replace(new RegExp(` ${phrase} `, 'g'), ' ');
        }
    }
    const hasEdFisicaPhrase = normalized.includes(' educacao fisica ') || normalized.includes(' ed fisica ');
    const normalizedWithoutEdFisica = hasEdFisicaPhrase
        ? normalized.replace(/ educacao fisica /g, ' ').replace(/ ed fisica /g, ' ')
        : normalized;

    const scored = [];
    for (let sIdx = 0; sIdx < gradeData.subjects.length; sIdx++) {
        const subj = gradeData.subjects[sIdx];
        const normalizedName = normalizeDetectionText(subj.name).trim();
        const haystack = subj.name === 'Física' ? normalizedWithoutEdFisica : normalized;
        let score = 0;

        if (haystack.includes(` ${normalizedName} `)) {
            score += 25;
        }

        const aliases = SUBJECT_ALIAS_KEYWORDS[subj.name] || [];
        for (const alias of aliases) {
            if (alias === 'fisica' && hasEdFisicaPhrase && !normalizedWithoutEdFisica.includes(' fisica ')) {
                continue;
            }
            if (haystack.includes(` ${alias} `)) {
                score += alias.includes(' ') ? 16 : 11;
            }
        }

        let topLesson = '';
        let topLessonHits = 0;
        for (const lesson of subj.lessons) {
            const lessonNorm = normalizeDetectionText(lesson).trim();
            if (!lessonNorm) continue;
            if (haystack.includes(` ${lessonNorm} `)) {
                score += 18;
                topLesson = lesson;
                topLessonHits = Math.max(topLessonHits, 3);
                continue;
            }
            const tokens = lessonNorm.split(' ').filter(t => t.length >= 4 && !DETECTION_STOPWORDS.has(t));
            let hits = 0;
            for (const token of tokens) {
                if (haystack.includes(` ${token} `)) {
                    hits++;
                }
            }
            if (hits > 0) {
                score += hits * 4;
                if (hits > topLessonHits) {
                    topLessonHits = hits;
                    topLesson = lesson;
                }
            }
        }

        scored.push({
            subjectIndex: sIdx,
            subjectData: subj,
            score,
            matchedLesson: topLesson
        });
    }
    return scored;
}

function detectSubjectForGrade(grade, text) {
    const gradeData = getGradeData(grade);
    if (!gradeData || typeof text !== 'string' || !text.trim()) {
        return { matched: false, score: 0, subjectIndex: -1, subjectData: null, matchedLesson: '' };
    }

    const scored = scoreSubjectsForGrade(gradeData, text, false);
    let best = null;
    for (const item of scored) {
        if (!best || item.score > best.score) {
            best = item;
        }
    }

    if (!best || best.score < 6) {
        return { matched: false, score: 0, subjectIndex: -1, subjectData: null, matchedLesson: '' };
    }

    return {
        matched: true,
        score: best.score,
        subjectIndex: best.subjectIndex,
        subjectData: best.subjectData,
        matchedLesson: best.matchedLesson
    };
}

function detectSubjectSwitchForGrade(grade, currentSubjectName, text) {
    const gradeData = getGradeData(grade);
    if (!gradeData || typeof currentSubjectName !== 'string' || !currentSubjectName.trim()
        || typeof text !== 'string' || !text.trim()) {
        return { switched: false };
    }
    const trimmedCurrent = currentSubjectName.trim();
    const suppressNarrative = trimmedCurrent === 'Língua Portuguesa'
        || trimmedCurrent === 'Língua Portuguesa e Literatura';
    const scored = scoreSubjectsForGrade(gradeData, text, suppressNarrative);

    let currentScore = 0;
    let best = null;
    for (const item of scored) {
        if (item.subjectData.name === trimmedCurrent) {
            currentScore = item.score;
        }
        if (!best || item.score > best.score) {
            best = item;
        }
    }

    if (!best || best.score < 11 || best.subjectData.name === trimmedCurrent) {
        return { switched: false };
    }
    if (currentScore > 0 && best.score < currentScore + 12) {
        return { switched: false };
    }

    return {
        switched: true,
        fromSubject: trimmedCurrent,
        subjectIndex: best.subjectIndex,
        subjectData: best.subjectData,
        matchedLesson: best.matchedLesson,
        score: best.score
    };
}

const PERMANENT_SWITCH_PHRASES = [
    'mudar para',
    'trocar para',
    'troca para',
    'mudar de materia',
    'trocar de materia',
    'mudar de aula',
    'trocar de aula',
    'quero estudar',
    'vamos estudar',
    'quero aula de',
    'me da aula de',
    'agora quero',
    'abrir aula de',
    'passar para'
];

function isExplicitPermanentSubjectSwitch(text) {
    if (typeof text !== 'string' || !text.trim()) return false;
    const normalized = normalizeDetectionText(text);
    return PERMANENT_SWITCH_PHRASES.some(phrase => normalized.includes(` ${phrase} `));
}

function getGrades() {
    return GRADES.slice();
}

function getGradeData(grade) {
    if (typeof grade !== 'string') return null;
    return CURRICULUM[grade.trim()] || null;
}

function getSubjectData(grade, subject) {
    const gradeData = getGradeData(grade);
    if (!gradeData || typeof subject !== 'string') return null;
    const normalized = subject.trim();
    return gradeData.subjects.find(item => item.name === normalized) || null;
}

function getPublicCurriculum(grade) {
    if (grade !== undefined && grade !== null && String(grade).trim() !== '') {
        const gradeName = String(grade).trim();
        const gradeData = getGradeData(gradeName);
        if (!gradeData) return null;
        return {
            grade: gradeName,
            level: gradeData.level,
            subjects: gradeData.subjects.map(item => ({
                name: item.name,
                lessons: item.lessons.slice()
            }))
        };
    }

    const mapped = {};
    for (const gradeName of GRADES) {
        const gradeData = CURRICULUM[gradeName];
        mapped[gradeName] = {
            level: gradeData.level,
            subjects: gradeData.subjects.map(item => ({
                name: item.name,
                lessons: item.lessons.slice()
            }))
        };
    }
    return {
        grades: getGrades(),
        curriculum: mapped
    };
}

module.exports = {
    GRADES,
    CURRICULUM,
    getGrades,
    getGradeData,
    getSubjectData,
    getPublicCurriculum,
    detectSubjectForGrade,
    detectSubjectSwitchForGrade,
    isExplicitPermanentSubjectSwitch
};
