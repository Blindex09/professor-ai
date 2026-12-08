package br.com.professorai;

import java.text.Normalizer;
import java.util.Locale;

final class SchoolCurriculum {
    static final String[] GRADES = {
        "5º ano do Ensino Fundamental",
        "6º ano do Ensino Fundamental",
        "7º ano do Ensino Fundamental",
        "8º ano do Ensino Fundamental",
        "9º ano do Ensino Fundamental",
        "1ª série do Ensino Médio",
        "2ª série do Ensino Médio",
        "3ª série do Ensino Médio"
    };

    static final class Subject {
        final String name;
        final String[] lessons;

        Subject(String name, String[] lessons) {
            this.name = name;
            this.lessons = lessons;
        }
    }

    private static final Subject[][] BY_GRADE = {
        // 5º ano do Ensino Fundamental
        {
            new Subject("Língua Portuguesa", new String[] {
                "Leitura e compreensão de contos, fábulas e notícias",
                "Ortografia, acentuação e pontuação básica",
                "Substantivos, adjetivos, artigos e verbos no cotidiano",
                "Sinônimos, antônimos e sentidos das palavras no texto",
                "Produção de pequenos textos narrativos e cartas"
            }),
            new Subject("Matemática", new String[] {
                "Sistema de numeração decimal e operações com números naturais",
                "Frações no cotidiano e comparação de quantidades",
                "Números decimais e uso do dinheiro (centavos e reais)",
                "Porcentagens simples (10%, 25%, 50% e 100%)",
                "Grandezas, medidas de tempo, comprimento, massa e capacidade",
                "Perímetro e área de figuras planas simples"
            }),
            new Subject("Ciências", new String[] {
                "Estados físicos da água e ciclo hidrológico",
                "Sistemas do corpo humano: digestório, respiratório e circulatório",
                "Alimentação saudável, nutrientes e hábitos de higiene",
                "Cadeia alimentar simples e preservação do meio ambiente",
                "Consumo consciente de água e reciclagem de materiais"
            }),
            new Subject("História", new String[] {
                "Povos indígenas, comunidades antigas e formação das cidades",
                "Primeiras formas de governo, cidadania e direitos humanos",
                "Patrimônio histórico, memória e culturas do Brasil",
                "Povos africanos, europeus e indígenas na história brasileira"
            }),
            new Subject("Geografia", new String[] {
                "População brasileira, migrações e diversidade regional",
                "Diferenças e conexões entre campo e cidade",
                "Meios de transporte, comunicação e trabalho no território",
                "Mapas simples, pontos cardeais e leitura de paisagens"
            }),
            new Subject("Arte", new String[] {
                "Cores, formas e colagens nas artes visuais",
                "Sons, ritmos e instrumentos musicais brasileiros",
                "Jogos teatrais e criação de histórias em cena",
                "Danças populares e expressões folclóricas do Brasil"
            }),
            new Subject("Educação Física", new String[] {
                "Brincadeiras e jogos populares do Brasil e do mundo",
                "Esportes de marca e de precisão",
                "Danças folclóricas e expressão corporal saudável",
                "Cooperação, respeito às regras e cuidado com o corpo"
            })
        },
        // 6º ano do Ensino Fundamental
        {
            new Subject("Língua Portuguesa", new String[] {
                "Leitura de crônicas, histórias em quadrinhos e relatos",
                "Classes de palavras: pronomes, advérbios e preposições",
                "Tempos e modos verbais no texto",
                "Sujeito e predicado em frases simples",
                "Discurso direto e indireto na narração"
            }),
            new Subject("Matemática", new String[] {
                "Números naturais, potência básica e expressões numéricas",
                "Múltiplos, divisores, números primos, MMC e MDC",
                "Operações com frações e números decimais",
                "Ângulos, retas paralelas e perpendiculares",
                "Polígonos, plano cartesiano e leitura de gráficos"
            }),
            new Subject("Ciências", new String[] {
                "Misturas homogêneas, heterogêneas e métodos de separação",
                "Transformações da matéria no dia a dia",
                "Introdução às células como unidade dos seres vivos",
                "Sistema nervoso, sentidos e movimento do corpo humano",
                "Camadas da Terra, rochas, fósseis e formato do planeta"
            }),
            new Subject("História", new String[] {
                "Fontes históricas, tempo cronológico e Pré-História",
                "Primeiras civilizações: Mesopotâmia e Egito Antigo",
                "Grécia Antiga e Roma Antiga",
                "Idade Média: feudalismo e mundo medieval",
                "Povos americanos antes da chegada dos europeus"
            }),
            new Subject("Geografia", new String[] {
                "Paisagem, lugar, território e espaço geográfico",
                "Orientação, coordenadas geográficas e introdução à cartografia",
                "Movimentos da Terra, fusos horários e estações do ano",
                "Relevo terrestre, rios, mares e zonas climáticas"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Saudações, apresentações e números em inglês",
                "Verbo to be no presente em frases afirmativas e negativas",
                "Simple present para rotina diária e gostos pessoais",
                "Vocabulário escolar, família e leitura de textos curtos"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Alfabeto, cumprimentos e apresentações em espanhol",
                "Números, dias da semana e meses do ano",
                "Verbos ser, estar e tener no presente simples",
                "Vocabulário de escola, família e casa em diálogos curtos"
            }),
            new Subject("Arte", new String[] {
                "Arte rupestre e expressões das primeiras civilizações",
                "Elementos da linguagem visual: ponto, linha, cor e textura",
                "Música, pulso, melodia e sons do ambiente",
                "Teatro, jogos de improvisação e danças tradicionais"
            }),
            new Subject("Educação Física", new String[] {
                "Jogos eletrônicos, brincadeiras e atividades ao ar livre",
                "Esportes de marca e de invasão iniciais",
                "Danças urbanas e movimentos corporais básicos",
                "Postura, alongamento e importância do movimento"
            })
        },
        // 7º ano do Ensino Fundamental
        {
            new Subject("Língua Portuguesa", new String[] {
                "Leitura de notícias, reportagens e poemas",
                "Transitividade verbal e complementos (objeto direto e indireto)",
                "Adjunto adverbial, vocativo e aposto na frase",
                "Pontuação expressiva e uso de conectivos simples",
                "Coesão e produção de relatos e resumos"
            }),
            new Subject("Matemática", new String[] {
                "Números inteiros positivos e negativos na reta numérica",
                "Operações com números racionais (frações e decimais negativos)",
                "Expressões algébricas e equações do 1º grau com uma incógnita",
                "Razão, proporção e regra de três simples",
                "Ângulos suplementares, complementares e triângulos básicos",
                "Simetrias, área de figuras e circunferência inicial"
            }),
            new Subject("Ciências", new String[] {
                "Máquinas simples (alavanca, roldana e plano inclinado)",
                "Calor, temperatura e formas de propagação térmica",
                "Ecossistemas brasileiros e biomas do Brasil",
                "Classificação dos seres vivos, fungos, bactérias e plantas",
                "Saúde pública, vacinação e indicadores de qualidade de vida"
            }),
            new Subject("História", new String[] {
                "Renascimento cultural, Humanismo e Reformas Religiosas",
                "Grandes Navegações e expansão marítima europeia",
                "América pré-colombiana e colonização espanhola e portuguesa",
                "Brasil Colônia: economia açucareira, escravidão e mineração"
            }),
            new Subject("Geografia", new String[] {
                "Formação territorial do Brasil e fronteiras",
                "População brasileira, diversidade cultural e urbanização",
                "Regiões brasileiras: Norte, Nordeste, Centro-Oeste, Sudeste e Sul",
                "Biomas, hidrografia e atividades econômicas do Brasil"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Simple past com verbos regulares e irregulares comuns",
                "Past continuous e narrativas curtas no passado",
                "Verbo modal can para habilidades e pedidos",
                "Leitura de biografias curtas e histórias em inglês"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Verbos reflexivos e descrição da rotina diária em espanhol",
                "Expressão de futuro próximo com ir a mais infinitivo",
                "Pretérito perfeito composto em relatos curtos",
                "Leitura de diálogos, convites e costumes hispânicos"
            }),
            new Subject("Arte", new String[] {
                "Arte indígena, africana e colonial no Brasil",
                "Perspectiva, volume e retrato nas artes visuais",
                "Gêneros musicais populares e folclore brasileiro",
                "Cenografia, figurino e expressão corporal no teatro e dança"
            }),
            new Subject("Educação Física", new String[] {
                "Esportes de precisão, marca e jogos populares regionais",
                "Lutas brasileiras (como capoeira) e respeito às tradições",
                "Danças regionais do Brasil e expressão rítmica",
                "Hábitos saudáveis e convivência respeitosa nos jogos"
            })
        },
        // 8º ano do Ensino Fundamental
        {
            new Subject("Língua Portuguesa", new String[] {
                "Textos de opinião e argumentação",
                "Orações subordinadas adverbiais e adjetivas",
                "Concordância verbal e nominal",
                "Coesão e coerência textual",
                "Produção de artigo de opinião e reportagem"
            }),
            new Subject("Matemática", new String[] {
                "Notação científica, potenciação e radiciação",
                "Porcentagens e dízimas periódicas (fração geratriz)",
                "Expressões algébricas e sistemas de equações do 1º grau",
                "Equações do 2º grau incompletas (ax ao quadrado igual a b)",
                "Grandezas direta e inversamente proporcionais",
                "Congruência de triângulos, quadriláteros e área de figuras planas",
                "Média, mediana, moda e probabilidade básica"
            }),
            new Subject("Ciências", new String[] {
                "Fontes e transformações de energia",
                "Circuitos elétricos e consumo consciente de energia",
                "Sistema endócrino, puberdade e sexualidade",
                "Saúde pública, saneamento e infecções sexualmente transmissíveis",
                "Sistema Sol-Terra-Lua, fases da Lua e eclipses",
                "Clima, tempo meteorológico e efeito estufa"
            }),
            new Subject("História", new String[] {
                "Iluminismo e Revolução Francesa",
                "Revolução Industrial",
                "Independência dos Estados Unidos e da América Espanhola",
                "Período Napoleônico e vinda da família real ao Brasil",
                "Independência do Brasil e Primeiro Reinado",
                "Segundo Reinado, escravidão e abolição",
                "Imperialismo na África e na Ásia"
            }),
            new Subject("Geografia", new String[] {
                "Dinâmica da população mundial e migrações",
                "Divisão internacional do trabalho e globalização",
                "Blocos econômicos mundiais",
                "Espaço geográfico da América",
                "Espaço geográfico da África"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Leitura e interpretação de textos informativos",
                "Futuro com will e going to",
                "Comparativos e superlativos",
                "Uso de pronomes relativos e conectivos básicos"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Apresentação, rotina e vocabulário do cotidiano em espanhol",
                "Presente do indicativo (verbos regulares e irregulares comuns)",
                "Artigos, contrações e heterogenéricos básicos",
                "Leitura e compreensão de textos curtos em espanhol"
            }),
            new Subject("Arte", new String[] {
                "Artes visuais e linguagem contemporânea",
                "Música, ritmo e culturas brasileiras",
                "Teatro e expressão cênica",
                "Dança e patrimônio cultural"
            }),
            new Subject("Educação Física", new String[] {
                "Esportes de rede, parede e invasão",
                "Ginásticas de condicionamento e consciência corporal",
                "Práticas corporais de aventura",
                "Saúde, sedentarismo e qualidade de vida"
            })
        },
        // 9º ano do Ensino Fundamental
        {
            new Subject("Língua Portuguesa", new String[] {
                "Leitura de crônicas, contos e poemas",
                "Período composto por coordenação e subordinação",
                "Vozes verbais e regência básica",
                "Figuras de linguagem",
                "Introdução ao texto dissertativo-argumentativo"
            }),
            new Subject("Matemática", new String[] {
                "Números reais e números irracionais",
                "Potências com expoentes negativos e fracionários",
                "Produtos notáveis e fatoração algébrica",
                "Equações completas do 2º grau (Bhaskara e soma e produto)",
                "Noção de função (1º e 2º graus)",
                "Semelhança de triângulos e Teorema de Tales",
                "Teorema de Pitágoras e relações métricas no triângulo retângulo",
                "Volume de sólidos geométricos e probabilidade"
            }),
            new Subject("Ciências", new String[] {
                "Estrutura da matéria e modelos atômicos",
                "Transformações da matéria no cotidiano",
                "Radiações eletromagnéticas e aplicações no cotidiano",
                "Hereditariedade e leis de Mendel",
                "Ideias evolucionistas (Lamarck e Darwin) e biodiversidade",
                "Composição do Sistema Solar e astronomia"
            }),
            new Subject("História", new String[] {
                "Primeira Guerra Mundial e Revolução Russa",
                "Crise de 1929 e regimes totalitários",
                "Segunda Guerra Mundial",
                "Era Vargas no Brasil",
                "Guerra Fria e descolonização",
                "Ditadura militar no Brasil e redemocratização",
                "Mundo contemporâneo e globalização"
            }),
            new Subject("Geografia", new String[] {
                "Espaço geográfico da Europa",
                "Espaço geográfico da Ásia",
                "Espaço geográfico da Oceania",
                "Geopolítica mundial e potências emergentes",
                "Meio ambiente, acordos climáticos e matrizes energéticas"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Leitura crítica e textos argumentativos",
                "Condicionais (first e second conditional)",
                "Conectivos de contraste e conclusão",
                "Voz passiva básica em inglês"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Pretéritos no espanhol (indefinido, imperfecto e perfecto)",
                "Falsos cognatos (heterosemánticos) mais frequentes",
                "Pronomes pessoais e possessivos",
                "Leitura crítica de notícias, tirinhas e anúncios em espanhol"
            }),
            new Subject("Arte", new String[] {
                "Arte moderna e contemporânea",
                "Cinema, fotografia e artes integradas",
                "Culturas juvenis e manifestações artísticas brasileiras",
                "Patrimônio material e imaterial"
            }),
            new Subject("Educação Física", new String[] {
                "Esportes técnico-combinatórios e de combate",
                "Lutas do mundo e respeito às regras",
                "Danças de salão e contemporâneas",
                "Treinamento físico saudável e padrões corporais"
            })
        },
        // 1ª série do Ensino Médio
        {
            new Subject("Língua Portuguesa e Literatura", new String[] {
                "Variação linguística e gêneros digitais",
                "Funções da linguagem e interpretação textual",
                "Trovadorismo, Humanismo e Classicismo",
                "Quinhentismo, Barroco e Arcadismo",
                "Morfologia e classes de palavras em contexto"
            }),
            new Subject("Redação", new String[] {
                "Estrutura do texto dissertativo-argumentativo",
                "Como construir tese e projeto de texto",
                "Parágrafo de introdução eficaz",
                "Coesão e progressão temática"
            }),
            new Subject("Matemática", new String[] {
                "Teoria dos conjuntos e intervalos reais",
                "Função afim (1º grau)",
                "Função quadrática (2º grau)",
                "Função modular e exponencial",
                "Logaritmos e função logarítmica",
                "Progressão aritmética (PA) e progressão geométrica (PG)"
            }),
            new Subject("Biologia", new String[] {
                "Origem da vida e bioquímica celular",
                "Citologia: membrana plasmática e organelas",
                "Metabolismo energético (fotossíntese e respiração celular)",
                "Divisão celular: mitose e meiose",
                "Histologia animal e vegetal básica"
            }),
            new Subject("Física", new String[] {
                "Grandezas físicas, unidades e cinemática escalar (MRU e MRUV)",
                "Queda livre e lançamentos",
                "Leis de Newton e aplicações da dinâmica",
                "Trabalho, potência e energia mecânica",
                "Quantidade de movimento, impulso e gravitação"
            }),
            new Subject("Química", new String[] {
                "Matéria, substâncias puras, misturas e separação",
                "Modelos atômicos e tabela periódica",
                "Ligações químicas e geometria molecular",
                "Funções inorgânicas (ácidos, bases, sais e óxidos)",
                "Reações químicas, balanceamento e estequiometria"
            }),
            new Subject("História", new String[] {
                "Antiguidade Oriental e Clássica (Grécia e Roma)",
                "Idade Média na Europa e mundo islâmico",
                "Renascimento, Reformas Religiosas e Grandes Navegações",
                "Formação dos Estados Modernos e Absolutismo",
                "Brasil Colônia: economia, sociedade e resistências"
            }),
            new Subject("Geografia", new String[] {
                "Cartografia, escalas e projeções",
                "Estrutura geológica e formação do relevo",
                "Climatologia e fenômenos atmosféricos",
                "Hidrografia e bacias hidrográficas brasileiras",
                "Biomas mundiais e domínios morfoclimáticos do Brasil"
            }),
            new Subject("Filosofia", new String[] {
                "Passagem do mito ao logos e pré-socráticos",
                "Sócrates, Platão e Aristóteles",
                "Filosofia medieval (patrística e escolástica)",
                "Introdução à lógica e teoria do conhecimento"
            }),
            new Subject("Sociologia", new String[] {
                "Surgimento da Sociologia e contexto histórico",
                "Clássicos da Sociologia (Comte, Durkheim, Weber e Marx)",
                "Cultura, etnocentrismo e relativismo cultural",
                "Processo de socialização e instituições sociais"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Estratégias de leitura (skimming e scanning)",
                "Tempos verbais do presente e passado em contexto",
                "Modal verbs e interpretação de textos autênticos"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Estratégias de leitura e compreensão textual em espanhol",
                "Presente, futuro e imperativo em contexto",
                "Acentuação gráfica e divergências léxicas (heterotônicos e heterogenéricos)",
                "Cultura hispânica: diversidade da América Latina e Espanha"
            }),
            new Subject("Arte", new String[] {
                "Estética e história da arte até o Renascimento",
                "Linguagens visuais, música e corpo",
                "Arte indígena e afro-brasileira na formação do Brasil"
            }),
            new Subject("Educação Física", new String[] {
                "Anatomia funcional básica e fisiologia do exercício",
                "Esportes coletivos e tática",
                "Práticas corporais e promoção da saúde"
            })
        },
        // 2ª série do Ensino Médio
        {
            new Subject("Língua Portuguesa e Literatura", new String[] {
                "Romantismo no Brasil (poesia e prosa)",
                "Realismo e Naturalismo (Machado de Assis e Aluísio Azevedo)",
                "Parnasianismo e Simbolismo",
                "Sintaxe do período composto e pontuação",
                "Coesão referencial e sequencial"
            }),
            new Subject("Redação", new String[] {
                "Desenvolvimento de argumentos consistentes",
                "Uso produtivo de repertório sociocultural",
                "Conectivos e coesão entre parágrafos",
                "Análise de temas atuais para dissertação"
            }),
            new Subject("Matemática", new String[] {
                "Trigonometria no triângulo e no ciclo trigonométrico",
                "Funções trigonométricas",
                "Matrizes, determinantes e sistemas lineares",
                "Análise combinatória (permutação, arranjo e combinação)",
                "Probabilidade",
                "Geometria espacial (prismas, pirâmides, cilindros, cones e esferas)"
            }),
            new Subject("Biologia", new String[] {
                "Taxonomia e classificação dos seres vivos",
                "Vírus, bactérias, protistas e fungos",
                "Botânica: grupos vegetais e fisiologia vegetal",
                "Zoologia: invertebrados e vertebrados",
                "Fisiologia humana (sistemas digestório, respiratório, circulatório, excretor, nervoso e endócrino)"
            }),
            new Subject("Física", new String[] {
                "Termometria e dilatação térmica",
                "Calorimetria e mudanças de estado físico",
                "Gases ideais e leis da termodinâmica",
                "Óptica geométrica (reflexão, refração, espelhos e lentes)",
                "Ondulatória e acústica"
            }),
            new Subject("Química", new String[] {
                "Soluções e cálculos de concentração",
                "Propriedades coligativas",
                "Termoquímica (entalpia e Lei de Hess)",
                "Cinética química",
                "Equilíbrio químico, pH e pOH",
                "Eletroquímica (pilhas e eletrólise)"
            }),
            new Subject("História", new String[] {
                "Revoluções inglesas, Iluminismo e Revolução Francesa",
                "Revolução Industrial e movimentos operários",
                "Independência das Américas e Era Napoleônica",
                "Brasil Império (Primeiro Reinado, Regência e Segundo Reinado)",
                "Primeira República no Brasil"
            }),
            new Subject("Geografia", new String[] {
                "Demografia e dinâmica populacional brasileira e mundial",
                "Urbanização e problemas das metrópoles",
                "Industrialização no mundo e no Brasil",
                "Espaço agrário, agricultura e reforma agrária",
                "Fontes e matrizes energéticas"
            }),
            new Subject("Filosofia", new String[] {
                "Racionalismo e empirismo na filosofia moderna",
                "Filosofia política moderna e contratualismo (Hobbes, Locke e Rousseau)",
                "Ética moderna e Kant",
                "Iluminismo filosófico"
            }),
            new Subject("Sociologia", new String[] {
                "Estratificação e desigualdade social",
                "Mundo do trabalho e transformações produtivas",
                "Poder, política e Estado",
                "Cidadania, democracia e movimentos sociais"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Present perfect e past perfect em leitura",
                "Voz passiva e discurso indireto",
                "Interpretação de artigos, infográficos e charges"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Tempos do passado em narrativas (indefinido, imperfecto e pluscuamperfecto)",
                "Falsos cognatos e expressões idiomáticas em textos autênticos",
                "Conectivos argumentativos e coesão em espanhol",
                "Interpretação de artigos, crônicas e charges hispânicas"
            }),
            new Subject("Arte", new String[] {
                "Arte moderna mundial e vanguardas europeias",
                "Semana de Arte Moderna de 1922",
                "Música popular brasileira e indústria cultural"
            }),
            new Subject("Educação Física", new String[] {
                "Qualidade de vida, ergonomia e saúde mental",
                "Esportes de marca, precisão e invasão",
                "Cultura corporal, mídia e inclusão"
            })
        },
        // 3ª série do Ensino Médio
        {
            new Subject("Língua Portuguesa e Literatura", new String[] {
                "Pré-Modernismo no Brasil",
                "Modernismo brasileiro (1ª, 2ª e 3ª gerações)",
                "Literatura brasileira contemporânea",
                "Semântica, intertextualidade e leitura crítica para o ENEM",
                "Revisão gramatical aplicada à interpretação"
            }),
            new Subject("Redação", new String[] {
                "As cinco competências da redação do ENEM",
                "Proposta de intervenção completa com cinco elementos",
                "Estratégias de argumentação e contra-argumentação",
                "Revisão final e correção de redações"
            }),
            new Subject("Matemática", new String[] {
                "Geometria analítica (ponto, reta e circunferência)",
                "Estatística aplicada e análise de gráficos e tabelas",
                "Matemática financeira e proporcionalidade no ENEM",
                "Revisão integrada de funções, geometria e probabilidade"
            }),
            new Subject("Biologia", new String[] {
                "Genética clássica (1ª e 2ª leis de Mendel e herança ligada ao sexo)",
                "Genética molecular (DNA, RNA e síntese proteica) e biotecnologia",
                "Teorias da evolução e especiação",
                "Ecologia: fluxos de energia, ciclos biogeoquímicos e impactos ambientais"
            }),
            new Subject("Física", new String[] {
                "Eletrostática (carga, campo e potencial elétrico)",
                "Eletrodinâmica (corrente, resistência, circuitos e potência elétrica)",
                "Eletromagnetismo (campo magnético e indução)",
                "Noções de física moderna (efeito fotoelétrico e radioatividade)"
            }),
            new Subject("Química", new String[] {
                "Introdução à Química Orgânica e cadeias carbônicas",
                "Funções orgânicas e nomenclatura IUPAC",
                "Isomeria plana e espacial",
                "Principais reações orgânicas e polímeros",
                "Química ambiental e sustentabilidade"
            }),
            new Subject("História", new String[] {
                "Primeira e Segunda Guerras Mundiais e crise de 1929",
                "Guerra Fria e nova ordem mundial",
                "Era Vargas e República Populista no Brasil",
                "Ditadura Militar brasileira (1964 a 1985)",
                "Redemocratização, Constituição de 1988 e Brasil contemporâneo"
            }),
            new Subject("Geografia", new String[] {
                "Geopolítica mundial e conflitos contemporâneos",
                "Globalização, comércio internacional e blocos econômicos",
                "Questões ambientais globais e desenvolvimento sustentável",
                "Geografia regional do Brasil e infraestrutura"
            }),
            new Subject("Filosofia", new String[] {
                "Filosofia contemporânea (existencialismo, fenomenologia e Escola de Frankfurt)",
                "Filosofia da ciência e epistemologia contemporânea",
                "Ética contemporânea, bioética e justiça",
                "Direitos humanos e filosofia política atual"
            }),
            new Subject("Sociologia", new String[] {
                "Globalização e transformações culturais",
                "Indústria cultural, mídia e redes digitais",
                "Desigualdades sociais, raciais e de gênero no Brasil",
                "Direitos humanos, violência e políticas públicas"
            }),
            new Subject("Língua Inglesa", new String[] {
                "Interpretação de textos literários, jornalísticos e científicos (ENEM)",
                "Falsos cognatos, expressões idiomáticas e inferência",
                "Revisão integrada de leitura em língua inglesa"
            }),
            new Subject("Língua Espanhola", new String[] {
                "Interpretação de textos literários, jornalísticos e músicas hispânicas (ENEM)",
                "Falsos cognatos, ironia e inferência em provas",
                "Variedades linguísticas do espanhol na América Latina e na Espanha",
                "Revisão integrada de leitura em língua espanhola para o ENEM"
            }),
            new Subject("Arte", new String[] {
                "Arte contemporânea brasileira e internacional",
                "Performance, arte urbana e novas mídias",
                "Análise crítica de obras de arte em exames"
            }),
            new Subject("Educação Física", new String[] {
                "Políticas públicas de esporte e lazer",
                "Saúde coletiva e prevenção de doenças",
                "Análise crítica das práticas corporais no ENEM"
            })
        }
    };

    private SchoolCurriculum() {}

    static Subject[] subjectsForGrade(int gradeIndex) {
        if (gradeIndex < 0 || gradeIndex >= BY_GRADE.length) {
            return new Subject[0];
        }
        return BY_GRADE[gradeIndex];
    }

    static Subject subjectAt(int gradeIndex, int subjectIndex) {
        Subject[] subjects = subjectsForGrade(gradeIndex);
        if (subjectIndex < 0 || subjectIndex >= subjects.length) {
            return null;
        }
        return subjects[subjectIndex];
    }

    static String[] lessonsFor(int gradeIndex, int subjectIndex) {
        Subject subject = subjectAt(gradeIndex, subjectIndex);
        return subject == null ? new String[0] : subject.lessons;
    }

    private static final String[] NARRATIVE_HISTORY_PHRASES = {
        " historia do texto ",
        " historia do livro ",
        " historia do conto ",
        " historia da narrativa ",
        " historia em quadrinhos ",
        " contar uma historia ",
        " essa historia "
    };

    private static int[] scoreSubjects(Subject[] subjects, String text, boolean suppressNarrativeHistory) {
        String normalized = normalizeForMatch(text);
        if (suppressNarrativeHistory) {
            for (String phrase : NARRATIVE_HISTORY_PHRASES) {
                normalized = normalized.replace(phrase, " ");
            }
        }
        boolean hasEdFisica = normalized.contains(" educacao fisica ") || normalized.contains(" ed fisica ");
        String withoutEdFisica = hasEdFisica
            ? normalized.replace(" educacao fisica ", " ").replace(" ed fisica ", " ")
            : normalized;

        int[] scores = new int[subjects.length];
        for (int i = 0; i < subjects.length; i++) {
            Subject subj = subjects[i];
            String subjNorm = normalizeForMatch(subj.name).trim();
            String haystack = "Física".equals(subj.name) ? withoutEdFisica : normalized;
            int score = 0;

            if (haystack.contains(" " + subjNorm + " ")) {
                score += 25;
            }
            for (String alias : subjectAliases(subj.name)) {
                if ("fisica".equals(alias) && hasEdFisica && !withoutEdFisica.contains(" fisica ")) {
                    continue;
                }
                if (haystack.contains(" " + alias + " ")) {
                    score += alias.contains(" ") ? 16 : 11;
                }
            }
            for (String lesson : subj.lessons) {
                String lessonNorm = normalizeForMatch(lesson).trim();
                if (lessonNorm.isEmpty()) continue;
                if (haystack.contains(" " + lessonNorm + " ")) {
                    score += 18;
                    continue;
                }
                String[] tokens = lessonNorm.split(" ");
                for (String token : tokens) {
                    if (token.length() >= 4 && !isStopWord(token) && haystack.contains(" " + token + " ")) {
                        score += 4;
                    }
                }
            }
            scores[i] = score;
        }
        return scores;
    }

    static int detectSubjectIndex(int gradeIndex, String text) {
        Subject[] subjects = subjectsForGrade(gradeIndex);
        if (subjects.length == 0 || text == null || text.trim().isEmpty()) {
            return -1;
        }
        int[] scores = scoreSubjects(subjects, text, false);
        int bestIdx = -1;
        int bestScore = 0;
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > bestScore) {
                bestScore = scores[i];
                bestIdx = i;
            }
        }
        return bestScore >= 6 ? bestIdx : -1;
    }

    static int detectSubjectSwitchIndex(int gradeIndex, int currentSubjectIndex, String text) {
        Subject[] subjects = subjectsForGrade(gradeIndex);
        if (subjects.length == 0 || currentSubjectIndex < 0 || currentSubjectIndex >= subjects.length
            || text == null || text.trim().isEmpty()) {
            return -1;
        }
        boolean suppressNarrative = "Língua Portuguesa".equals(subjects[currentSubjectIndex].name);
        int[] scores = scoreSubjects(subjects, text, suppressNarrative);
        int currentScore = scores[currentSubjectIndex];
        int bestIdx = -1;
        int bestScore = 0;
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > bestScore) {
                bestScore = scores[i];
                bestIdx = i;
            }
        }
        if (bestIdx < 0 || bestScore < 11 || bestIdx == currentSubjectIndex) {
            return -1;
        }
        if (currentScore > 0 && bestScore < currentScore + 12) {
            return -1;
        }
        return bestIdx;
    }

    private static String normalizeForMatch(String input) {
        String decomposed = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFD);
        String stripped = decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", " ")
            .trim();
        return " " + stripped + " ";
    }

    private static boolean isStopWord(String token) {
        return "para".equals(token) || "como".equals(token) || "sobre".equals(token)
            || "entre".equals(token) || "mais".equals(token) || "menos".equals(token)
            || "muito".equals(token) || "pelo".equals(token) || "pela".equals(token)
            || "este".equals(token) || "esta".equals(token) || "esse".equals(token)
            || "essa".equals(token) || "isso".equals(token) || "estou".equals(token)
            || "estudando".equals(token) || "aprendendo".equals(token) || "aprender".equals(token)
            || "aula".equals(token) || "hoje".equals(token) || "escola".equals(token)
            || "materia".equals(token) || "disciplina".equals(token) || "professor".equals(token)
            || "professora".equals(token) || "duvida".equals(token) || "revisao".equals(token)
            || "integrada".equals(token) || "analise".equals(token) || "basica".equals(token)
            || "geral".equals(token) || "nocoes".equals(token) || "introducao".equals(token)
            || "temas".equals(token) || "tema".equals(token) || "exames".equals(token)
            || "enem".equals(token) || "serie".equals(token) || "fundamental".equals(token)
            || "medio".equals(token) || "ensino".equals(token) || "obras".equals(token)
            || "textos".equals(token) || "texto".equals(token);
    }

    private static String[] subjectAliases(String subjectName) {
        if ("Língua Portuguesa".equals(subjectName)) {
            return new String[] { "lingua portuguesa", "portugues", "gramatica", "oracao", "oracoes", "concordancia", "crase", "pontuacao", "sintaxe", "morfologia", "interpretacao", "verbo", "verbos", "literatura" };
        }
        if ("Matemática".equals(subjectName)) {
            return new String[] { "matematica", "equacao", "equacoes", "fracao", "fracoes", "porcentagem", "juros", "geometria", "triangulo", "triangulos", "algebra", "funcao", "funcoes", "trigonometria", "probabilidade", "estatistica", "matriz", "logaritmo", "bhaskara", "pitagoras", "tales", "calculo" };
        }
        if ("Ciências".equals(subjectName)) {
            return new String[] { "ciencias", "celula", "celulas", "sistema nervoso", "endocrino", "digestorio", "respiratorio", "atomo", "tabela periodica", "eletricidade", "energia", "genetica", "hereditariedade", "sistema solar", "ecologia", "corpo humano", "vacina", "fotossintese" };
        }
        if ("Física".equals(subjectName)) {
            return new String[] { "fisica", "cinematica", "mru", "mruv", "leis de newton", "newton", "dinamica", "velocidade", "aceleracao", "optica", "termodinamica", "calorimetria", "eletromagnetismo", "corrente eletrica", "ohm", "gravidade" };
        }
        if ("Química".equals(subjectName)) {
            return new String[] { "quimica", "estequiometria", "quimica organica", "hidrocarboneto", "ligacao quimica", "ligacoes quimicas", "acido", "acidos", "base", "oxido", "molaridade", "solucao", "reacao quimica", "balanceamento", "tabela periodica", "eletroquimica" };
        }
        if ("Biologia".equals(subjectName)) {
            return new String[] { "biologia", "citologia", "dna", "rna", "mitose", "meiose", "genetica", "darwin", "evolucao", "ecossistema", "botanica", "zoologia", "fisiologia humana" };
        }
        if ("História".equals(subjectName)) {
            return new String[] { "historia", "revolucao", "imperio", "republica", "idade media", "brasil colonia", "vargas", "ditadura", "independencia", "guerra mundial", "guerra fria", "escravidao", "renascimento", "iluminismo" };
        }
        if ("Geografia".equals(subjectName)) {
            return new String[] { "geografia", "cartografia", "relevo", "clima", "climatologia", "bioma", "biomas", "globalizacao", "urbanizacao", "populacao", "hidrografia", "geopolitica", "placas tectonicas" };
        }
        if ("Filosofia".equals(subjectName)) {
            return new String[] { "filosofia", "socrates", "platao", "aristoteles", "kant", "descartes", "etica", "epistemologia", "logica", "estetica", "bioetica" };
        }
        if ("Sociologia".equals(subjectName)) {
            return new String[] { "sociologia", "durkheim", "weber", "marx", "etnocentrismo", "desigualdade social", "cidadania", "industria cultural" };
        }
        if ("Língua Inglesa".equals(subjectName)) {
            return new String[] { "lingua inglesa", "ingles", "english", "verb to be", "simple past", "present perfect", "cognatos" };
        }
        if ("Língua Espanhola".equals(subjectName)) {
            return new String[] { "lingua espanhola", "espanhol", "spanish", "falsos cognatos", "hispanicas" };
        }
        if ("Arte".equals(subjectName)) {
            return new String[] { "arte", "artes", "pintura", "escultura", "teatro", "musica", "barroco", "modernismo", "arte urbana" };
        }
        if ("Educação Física".equals(subjectName)) {
            return new String[] { "educacao fisica", "ed fisica", "esporte", "esportes", "atletismo", "ginastica", "futsal", "volei", "basquete", "handebol", "lazer", "praticas corporais" };
        }
        if ("Redação".equals(subjectName)) {
            return new String[] { "redacao", "dissertativo", "dissertacao", "proposta de intervencao", "tese", "argumentacao" };
        }
        return new String[0];
    }
}
