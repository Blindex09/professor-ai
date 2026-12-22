# Professor AI para Android

Aplicativo escolar em português do Brasil conectado à sua **assinatura do Gemini** por meio do **Gemini CLI** (`@google/gemini-cli`), sem necessidade de chave de API paga, rodando em um servidor ponte local no computador. Opcionalmente, o **Codex CLI** (`@openai/codex`, login com a conta ChatGPT) funciona como **motor reserva**: se o Gemini ficar sem cota, o servidor passa a usar o Codex automaticamente (veja [Motores de IA](#motores-de-ia-gemini-e-codex)).

O aplicativo funciona como uma sala de aula inclusiva organizada por período escolar (**5ª, 6ª, 7ª, 8ª e 9ª série do Ensino Fundamental** e **1º, 2º e 3º ano do Ensino Médio**), seguindo a BNCC:

- **Trava rigorosa por período e matéria (8 períodos, sem atalhos):** o estudante escolhe seu período na aba **Matérias** (ou na primeira entrada após o login, com migração automática `gradeSchemaVersion = 2`) e vê apenas as disciplinas daquele ano escolar:
  - **5ª à 9ª série do Ensino Fundamental (9 matérias):** **Língua Portuguesa**, **Matemática**, **Ciências**, **História**, **Geografia**, **Língua Inglesa**, **Língua Espanhola**, **Arte** e **Educação Física**.
  - **1º, 2º e 3º ano do Ensino Médio (14 matérias):** **Língua Portuguesa e Literatura**, **Redação**, **Matemática**, **Biologia**, **Física**, **Química**, **História**, **Geografia**, **Filosofia**, **Sociologia**, **Língua Inglesa**, **Língua Espanhola**, **Arte** e **Educação Física**.
  - No **Ensino Fundamental (5ª à 9ª série)**, Física, Química, Biologia, Filosofia, Sociologia, Redação ENEM e conteúdos do Ensino Médio **nunca aparecem e não são liberados mesmo quando o estudante pede diretamente**. O servidor valida `(grade, subject)` e bloqueia pedidos e trilhas fora da série atual.
- **26 skills modulares de conhecimento + aprendizado contínuo e apostila da escola (`server/skills/`):** o servidor combina deterministicamente as 4 skills do contexto atual — núcleo (`core/professor-base.md`), modo (`modos/aula-guiada.md` ou `modos/tirar-duvida.md`), período (`periodos/`: `5-ano-ef.md` a `3-serie-em.md`, com Ensino Médio alinhado explicitamente à **Lei nº 14.945/2024**) e matéria (`materias/`, 15 arquivos) — somando ainda atualizações web recentes (`atualizacoes/`, renovadas periodicamente via `server/knowledge-updater.js`), apostilas oficiais da rede (`apostilas/`) e **apostilas da escola do próprio estudante (`apostilas/alunos/<studentId>/`) enviadas por PDF ou foto OCR direto no aplicativo**.
- **Participação especial automática e retorno ao professor titular (`guestSpecialist` / `hostReturnMessage`):** se o estudante estiver na aula de uma disciplina (por exemplo, Língua Portuguesa) e fizer uma pergunta pontual de outra matéria do mesmo período (por exemplo, História), o servidor identifica em duas camadas (palavras-chave + decisão da IA) e chama automaticamente o professor especialista para responder com a voz dele, devolvendo em seguida a aula para o professor titular (`hostReturnMessage`) sem perder a trilha nem o histórico da turma.
- **Trilhas personalizadas pela IA com progressão sequencial (`POST /api/trail/generate` + `StudyTrailEngine.java`):** na aba **Trilha**, o estudante escolhe uma ou mais matérias do seu ano, o tempo diário (`15`, `30`, `45` ou `60` min) e o objetivo (*Acompanhar a escola*, *Reforçar base* ou *Preparar para prova*) e toca em **Montar trilha com o Professor AI**. A própria IA via Gemini CLI monta dinamicamente as aulas e etapas reais (**Explicação** → **Prática guiada** → **Exercício** → **Revisão guiada**) considerando temas concluídos, dificuldades e o perfil do aluno, sempre validadas dentro da série atual. O estudante conclui todas as etapas da matéria atual antes de liberar a próxima; ao marcar dificuldade, o app agenda uma **Revisão guiada** prioritária.
- **Aulas da trilha com botões `Voltar` e `Próximo` sempre visíveis (`LessonSessionEngine.java` + `lessonNavigationCard`):** cada aula segue uma sequência didática natural (**Explicação** → **Prática guiada** → **Exercício** → **Resumo final**) sem numeração confusa de "Tela 1 / Tela 2". Logo abaixo da conversa e dos botões **Ouvir resposta** / **Parar leitura**, um cartão próprio mantém sempre visíveis os botões **Voltar** (para revisar o momento anterior, voltar à aula anterior ou retornar à Trilha), **Próximo** (que conduz pela prática, exercício, resumo final e próxima lição da trilha, mantendo a trava pedagógica com orientação falada quando ainda falta resposta do aluno) e **Tive dificuldade (agendar revisão)**.
- **Vozes neurais humanas gratuitas (`server/synthesize_speech.py` + `POST /api/tts`):** além das vozes `pt-BR` de rede/aparelho em `TeacherFaculty.java`, o servidor sintetiza vozes neurais naturais via `edge-tts` em português do Brasil (`pt-BR-FranciscaNeural`, `pt-BR-ThalitaMultilingualNeural` e `pt-BR-AntonioNeural`) sem custo e sem chave de API, reproduzidas no Android via `MediaPlayer` com gerenciamento de foco de áudio (`AudioFocus` `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`). A chave **Voz humana natural** fica disponível em **Ajustes**, com fallback automático para a síntese local se o servidor estiver offline.
- **Figuras e vídeos educativos criados pelo modelo de IA, sempre com descrição para cegos (`POST /api/image/generate` e `POST /api/video/generate`):**
  - Não há desenho pronto, tema fixo nem palavra-chave: o servidor pede ao modelo (Gemini; se falhar, Codex) a figura **e** a descrição, a partir do conteúdo real da aula, da série, da matéria e do perfil visual. O modelo devolve a figura como formas simples (retângulos, círculos, linhas, polígonos, texto) e `server/generate_lesson_image.py` só as desenha em PNG `1200x675`. A resposta traz `altText` (curto, até 160 caracteres) e `audioDescription` (longa, do todo para as partes, de cima para baixo e da esquerda para a direita, com eixos, pontos, medidas e a conclusão). Baixa visão recebe fundo preto, amarelo e branco, traço grosso e texto grande. Se a resposta do modelo vier incompleta, ele é consultado de novo uma vez; se falhar, o app mostra o erro em vez de inventar um desenho.
  - `server/youtube_clipper.py` busca trechos curtos do YouTube via `yt-dlp` com filtro rigoroso de tema, duração e série escolar; quando não há trecho adequado, `server/generate_lesson_video.py` gera vídeo MP4 animado (`1280x720`, H.264/AAC) ilustrado em lousa com narração em voz neural do professor e audiodescrição integrada para perfis **Cego** e **Baixa visão**, exibido no player acessível (`Screen.VIDEO_PLAYER`) com transcrição completa em texto puro.
- **Minhas conversas (`ConversationStore.java`):** cada conversa com um professor é salva por período escolar (até 40 conversas, 60 mensagens cada). Em **Aula > Minhas conversas** ou **Ajustes > Minhas conversas** o estudante vê título, professor, quantidade de mensagens e horário, toca em **Continuar** para retomar de onde parou (inclusive para voltar à conversa ao vivo) ou em **Apagar** (com confirmação). Em **Ajustes** há também **Apagar todas as conversas** (com confirmação em dois toques).
- **Botão Pesquisar (aulas passadas e conversa livre fora da trilha, `LessonHistoryStore.java`):** disponível na aba **Trilha** e em **Mais ações da aula**, permite buscar por voz ou texto aulas passadas ou iniciar dúvidas livres em qualquer matéria do ano escolar atual sem alterar a ordem da trilha.
- **Adaptação automática ao perfil visual (`UiAccessibilityHelper.java`) e ritmo (`LearnerProfileEngine.java`):** nas boas-vindas e no topo de **Ajustes > Perfil de acessibilidade**, o estudante escolhe entre **Sou cego**, **Tenho baixa visão** ou **Enxergo normalmente**. O app calibra leitura automática, alto contraste escuro com fonte Extra grande (`1,4x`), geração de esquemas e audiodescrição.
- **Envio de apostila ou foto direto no app + atualização contínua invisível nos bastidores:** acessível em **Aula > Mais ações da aula > Minha apostila da escola** e em **Ajustes > Apostila da minha escola > Enviar ou gerenciar apostila**, o estudante pode anexar PDF, DOCX, TXT, imagem ou tirar foto da página impressa da apostila da escola (`MediaStore.ACTION_IMAGE_CAPTURE` via `ApostilaPhotoProvider`). O servidor realiza **OCR nativo em português** (`server/ocr_windows.ps1` + `Windows.Media.Ocr`), sintetiza o material e o guarda isolado em `server/skills/apostilas/alunos/<studentId>/<periodo>/<materia>.md`, enquanto a renovação periódica por fontes oficiais (`POST /api/skills/refresh` e rotina automática com TTL de 14 dias) ocorre silenciosamente nos bastidores para que o aluno foque 100% no aprendizado sem ver etapas técnicas.
- **Explicações completas sem cortes, skills específicas e pesquisa silenciosa:** todas as 15 skills de matérias e 8 skills de períodos trazem roteiros didáticos específicos da BNCC (método próprio de cada disciplina, prevenção de erros típicos e zero respostas genéricas), tanto o áudio neural (`POST /api/tts` até 6.000 caracteres) quanto os prompts (`trimAtSentenceBoundary`) preservam frases inteiras e material da escola sem truncar raciocínios, e `server/tutor-policy.toml` / `buildAgyCombinedPrompt` mantêm a busca web silenciosa nos bastidores (sem menções técnicas na conversa).

## Estrutura do projeto

- `app/src/main/java/br/com/professorai/`: aplicativo Android nativo em Java (`MainActivity.java`, `SchoolCurriculum.java`, `StudyTrailEngine.java`, `LessonSessionEngine.java`, `LearnerProfileEngine.java`, `LessonHistoryStore.java`, `TeacherFaculty.java`, `TutorClient.java`, `UiAccessibilityHelper.java`, `ConversationStore.java`, `GenerousVoiceSession.java` (ditado por voz nos campos de texto), `AgenteVoz.java` (conversa ao vivo por voz rápida) e `ApostilaPhotoProvider.java`).
- `server/`: servidor ponte local Node.js e módulos Python (`index.js`, `agente-voz.js`, `curriculum.js`, `teachers.js`, `skill-loader.js`, `ingest-apostila.js`, `knowledge-updater.js`, `extract_apostila.py`, `ocr_windows.ps1`, `lesson_illustrator.py`, `generate_lesson_image.py`, `generate_lesson_video.py`, `synthesize_speech.py`, `youtube_clipper.py`, `tutor-policy.toml`, `start.ps1`, `atualizar-skill-apostila.ps1`, `atualizar-conhecimento.ps1`).
- `server/skills/`: 26 skills modulares base (`core/`, `modos/`, `periodos/`, `materias/`) + camada de atualização contínua (`atualizacoes/`) + apostilas oficiais (`apostilas/`) e apostilas isoladas por estudante (`apostilas/alunos/<studentId>/`).
- `server/apostilas/`: guia de fontes oficiais (`FONTES_OFICIAIS.md`) e pasta de downloads temporários (`downloads/`).
- `tests/`: suítes automatizadas do aplicativo Android (`tests/app/java/br/com/professorai/`) e do servidor (`tests/server/`), executadas via `tests/run-all.ps1`.

## Pré-requisitos no computador

1. **Node.js 20+** instalado.
2. **Gemini CLI** instalado e autenticado com sua conta Google / assinatura do Gemini:
   ```powershell
   npm install -g @google/gemini-cli
   gemini
   ```
   Na primeira execução do comando `gemini`, escolha **Login with Google** e conclua o login no navegador (ou inicie o login pelo botão **Entrar com conta Google** dentro do app com o servidor ativo).
3. **Codex CLI** (opcional, motor reserva ou principal):
   ```powershell
   npm install -g @openai/codex
   codex login
   ```
4. **Python 3** com os pacotes do servidor de mídia e voz:
   - `edge-tts`, `Pillow` e `imageio-ffmpeg` (ou `ffmpeg` no `PATH`) para vozes neurais, ilustrações temáticas e vídeos MP4 locais;
   - `yt-dlp` (opcional, para clipes educativos curtos validados pelo filtro em `youtube_clipper.py`);
   - `pymupdf` (ou `pypdf`) e `python-docx` (opcionais, para importar apostilas oficiais via `server/extract_apostila.py`).

## Iniciar o servidor ponte local

Na pasta do projeto, execute:

```powershell
.\server\start.ps1
```

Ou diretamente com Node.js:

```powershell
node .\server\index.js
```

O servidor inicia na porta `8787` (configurável com `PORT`) e mostra no terminal os endereços locais (USB via `adb reverse` e Wi-Fi). Também é possível definir `GEMINI_MODEL` para fixar um modelo específico do Gemini CLI.

### Motores de IA (Gemini e Codex)

O servidor escolhe o motor assim:

1. **Padrão:** usa o Gemini CLI (ou o Antigravity CLI `agy`, se instalado).
2. **Reserva automática:** se o Gemini responder com erro de cota ou limite e o Codex CLI estiver instalado e logado, o servidor usa o Codex na mesma requisição e **lembra do bloqueio** (o erro informa quando a cota volta; o horário fica em `server/runtime/.gemini-quota.json`), sem tentar o Gemini de novo até lá.
3. **Codex como principal:** inicie o servidor com `PROFESSOR_AI_CLI=codex`.

Variáveis de ambiente opcionais:

| Variável | Efeito |
|---|---|
| `PORT` | Porta do servidor (padrão `8787`). |
| `GEMINI_MODEL` | Fixa o modelo do Gemini CLI. |
| `GEMINI_TIMEOUT_MS` | Tempo máximo de uma resposta do Gemini (padrão `90000`). |
| `PROFESSOR_AI_CLI` | `gemini` (ignora o `agy`) ou `codex` (Codex como motor principal). |
| `PROFESSOR_AI_CODEX` | `off` desliga o Codex, inclusive como reserva. |
| `CODEX_MODEL` | Modelo do Codex (padrão: o padrão do Codex CLI). |
| `CODEX_REASONING` | Esforço de raciocínio do Codex (padrão `low`). |
| `CODEX_TIMEOUT_MS` | Tempo máximo de uma resposta do Codex (padrão `120000`). |

O Codex é chamado com `--ignore-user-config` e sem ferramenta de shell: isso evita carregar plugins e serviços da configuração pessoal do usuário (nas medições feitas aqui, a chamada caiu de cerca de `11,8s` para `4,1s` num prompt mínimo) e garante que o professor só gere texto.

### Endpoints do servidor local

- `GET /health`: status do servidor, Gemini CLI, autenticação Google, contagem de skills (`26` base + apostilas), engine de voz neural para leitura em voz alta e vídeos (`edge-tts-neural`), disponibilidade da voz rápida da conversa ao vivo (`voiceFast`) e endereço Wi-Fi.
- `GET /api/voz/status`, `POST /api/voz/abrir`, `POST /api/voz/{id}/audio`, `GET /api/voz/{id}/eventos?depois=N` (espera longa), `POST /api/voz/{id}/texto`, `POST /api/voz/{id}/contexto` e `POST /api/voz/{id}/fechar`: ponte da **voz rápida** da conversa ao vivo (veja a seção própria abaixo). Não existe mais `POST /api/stt`.
- `GET /api/auth/status`: verifica se a conta Google já está conectada ao Gemini CLI.
- `POST /api/auth/start`: inicia o login oficial do `gemini` CLI no computador quando ainda não autenticado.
- `GET /api/curriculum`: retorna os 8 períodos e suas matérias/aulas (ou filtra por `?grade=...`).
- `GET /api/skills`: lista status das skills base (`26`), apostilas oficiais, atualizações contínuas (`updates`) e, quando informados `?studentId=...&grade=...&subject=...`, as apostilas isoladas do estudante e o status de atualização da matéria.
- `GET /api/apostilas`: lista as apostilas do estudante (`studentId`), apostilas oficiais da rede e o frescor de conhecimento (`knowledgeFreshness`) para `(grade, subject)`.
- `POST /api/apostilas/upload`: recebe PDF, DOCX, TXT, MD ou imagem/foto da apostila em Base64 (até 10 MB), aplica **OCR em português** quando necessário (`extract_apostila.py` + `ocr_windows.ps1`), sintetiza com a IA e salva isolado para aquele `studentId`.
- `POST /api/apostilas/delete`: remove uma apostila específica do estudante (`studentId`, `entryId`).
- `POST /api/skills/refresh`: pesquisa na web, com o modelo, o que vale hoje para `(grade, subject)` e reescreve `server/skills/atualizacoes/<periodo>/<materia>.md` com 4 seções: referências oficiais (com códigos da BNCC), conteúdo exato por tópico da grade, acessibilidade por tópico para cegos e baixa visão, e fatos atuais. Revisa a versão anterior em vez de começar do zero e só grava se a resposta vier completa. Isso também roda sozinho: o **curador** (`knowledge-updater.js`) percorre as 85 combinações de série e matéria, uma por vez, 45 s depois de o servidor abrir e a cada 2 h, renovando as que faltam ou passaram de 70% da validade de 7 dias (`KNOWLEDGE_TTL_DAYS`); ele para enquanto há aula em andamento. `GET /health` mostra a cobertura em `knowledge` (`total`, `fresh`, `due`, `missing`).
- `POST /api/ask`: valida `(grade, subject)`, aplica bloqueio absoluto contra pedidos fora da série, detecta automaticamente troca de matéria ou participação de especialista (`guestSpecialist` + `hostReturnMessage`) e responde via Gemini CLI (ou Codex CLI como reserva) adaptado ao `visionMode` (`cego`, `baixa_visao`, `vidente`).
- `POST /api/trail/generate`: valida série e matérias do período e envia progresso, dificuldades, perfil do aluno, tempo diário e objetivo para o Gemini CLI montar as etapas da trilha dentro da série atual.
- `GET /api/teachers`: lista o corpo docente virtual com perfis, áreas e configurações de voz por disciplina.
- `POST /api/tts`: sintetiza fala neural humana em `pt-BR` (`edge-tts`) na voz e ritmo do professor da matéria.
- `POST /api/image/generate` e `GET /api/images/:id.png`: figura PNG `1200x675` feita pelo modelo, com `altText` e `audioDescription` (veja a seção de figuras).
- `POST /api/video/generate` e `GET /api/videos/:id.mp4`: buscam trecho curto validado do YouTube ou geram vídeo MP4 animado (`1280x720`, H.264/AAC) em lousa ilustrada com voz neural do professor e audiodescrição integrada, transmitido com suporte HTTP `Range` (`206 Partial Content`) para o `VideoView`.

## Conectar o aplicativo Android ao servidor

Na aba **Ajustes** (ou pelo botão **Configurar servidor** na tela de login Google), escolha uma das opções:

- **Cabo USB (com ADB):** com a depuração USB ativa, execute no computador:
  ```powershell
  adb reverse tcp:8787 tcp:8787
  ```
  E mantenha `http://127.0.0.1:8787` no app.
- **Mesma rede Wi-Fi:** informe o endereço IPv4 exibido pelo servidor ao iniciar (exemplo: `http://192.168.0.15:8787`).
- **Emulador Android:** use `http://10.0.2.2:8787` ou `http://127.0.0.1:8787` com `adb reverse tcp:8787 tcp:8787`.

Use **Salvar e testar conexão** para confirmar a comunicação com o servidor e com o Gemini CLI.

## Compilar e instalar

Abra esta pasta no Android Studio (SDK 35) ou compile pela linha de comando com `ANDROID_HOME` configurado:

```powershell
.\gradlew.bat assembleDebug
```

O APK gerado fica em `app/build/outputs/apk/debug/app-debug.apk`. O aplicativo suporta Android 6.0 (`minSdk 23`, `targetSdk 35`) ou posterior.

## Interface inclusiva, WCAG 2.2 e TalkBack

O aplicativo foi validado com padrões **WCAG 2.2 AA/AAA**, **Design Universal (UDL)** e execução ao vivo no **TalkBack (`pt-BR`)**:

- **Boas-vindas diretas e obrigatórias:** exibe logo acima da dobra o aviso claro de **reforço escolar que não substitui a escola**, os 3 perfis visuais selecionáveis e o botão **Permitir microfone e continuar** (exigindo permissão de microfone e conta Google conectada, com atalho **Abrir permissões do aplicativo** caso o acesso seja bloqueado).
- **Navegação adaptativa (`Aula`, `Trilha`, `Matérias`, `Ajustes`):**
  - Em celulares na vertical (`< 600 dp`), exibe uma **barra inferior horizontal** devolvendo 100% da largura da tela para leitura (essencial no modo Baixa visão `1,4x`).
  - Em tablets ou telas largas (`>= 600 dp`), usa uma **barra lateral direita** (`96 dp`).
  - Todas as abas informam `CollectionInfo` / `CollectionItemInfo`, `contentDescription` (`Aba X de 4`) e `stateDescription` limpo em português (`Selecionada` / `Não selecionada` no Android 11+, sem fala duplicada em inglês).
- **Aba `Matérias` com identidade escolar BNCC:** cada disciplina exibe faixa colorida da área (**Linguagens**, **Matemática**, **Ciências da Natureza**, **Ciências Humanas**), professor titular e indicação visual/semântica em um único foco limpo no TalkBack.
- **Aba `Aula` otimizada:**
  - Cabeçalho fixo compacto (oculta a linha extra de orientação assim que a conversa começa), balões distintos entre **Você** e **Professor(a)** e rolagem automática para o **início** da nova resposta.
  - Botões **Ouvir resposta** e **Parar leitura** com mesma altura, cartão visível com botões **Voltar** e **Próximo** logo abaixo, **Lousa acessível** (**Abrir resumo da lousa** para cegos ou **Ver lousa e esquema da aula**, navegável ponto a ponto no TalkBack via `CollectionInfo` / `CollectionItemInfo` sem símbolo `•`, com foco automático ao abrir, leitura sem duplicação no esquema e botões **Ouvir resumo da lousa** com voz neural e **Copiar resumo da lousa**) e **Mais ações da aula** com rolagem automática e estado falado (`Recolhido` / `Expandido`).
  - Rodapé fixo com **Iniciar conversa ao vivo** pela **voz rápida** (`AgenteVoz.java` + `server/agente-voz.js`, no mesmo esquema do Blind AI): o microfone fica aberto (`AudioRecord` com cancelamento de eco), o áudio vai ao servidor ponte e dele a um agente de voz da ElevenLabs, que ouve, pensa e fala em fluxo; a voz do professor volta como PCM de 16 kHz e toca na hora no alto-falante (ou no fone, se houver). O mesmo botão alterna entre **Pausar conversa ao vivo** e **Retomar conversa ao vivo**, e ao lado fica **Parar**. O que o estudante disse aparece na linha "Você disse…", sem preencher o campo de texto.
  - **Quem decide a hora de responder é o agente de voz:** ele espera o estudante terminar de falar (sem tempos configurados no app) e **falar por cima corta a fala do professor na hora**. A fala que o professor deu e o estudante cortou não entra no histórico como ouvida inteira. Quando o app não consegue abrir a voz rápida (sem chave, sem internet ou servidor antigo), ele avisa e a conversa ao vivo não abre: não há modo antigo de reserva. O ditado por voz dos campos de texto (Pesquisar por voz, Perguntar por voz fora da trilha) continua usando o reconhecimento do próprio aparelho com a **Paciência na escuta de voz**.
  - **O próprio agente dá a aula, com as skills no prompt:** ao abrir a conversa, o servidor coloca no prompt do agente as skills da série e da matéria (núcleo, modo, período, matéria, atualizações e apostilas do aluno), o perfil visual e o tema, e usa um modelo rápido (`claude-haiku-4-5`, ajustável em `PROFESSOR_AI_VOZ_LLM`). Por isso explicações e dúvidas começam a ser faladas em cerca de 1 s, sem esperar o Gemini CLI. Respostas de até 3 frases curtas, terminando em pergunta. Quando o estudante pede para mostrar, desenhar, ver o quadro, um exercício na tela ou um vídeo, o agente chama a ferramenta `mostrar_na_tela`, que volta na hora; em segundo plano o servidor consulta `POST /api/ask` (Gemini CLI) e a lousa, o exercício, o esquema e o vídeo chegam à tela pelo evento `resposta`, sem mexer no histórico nem ler nada de novo.
  - **Privacidade (importante):** com a voz rápida ligada, **o áudio do estudante sai do computador e vai para a ElevenLabs**. Para desligar: `PROFESSOR_AI_VOZ_NUVEM=0` no servidor (a conversa ao vivo então não abre). A chave da ElevenLabs nunca fica no projeto: vem de `ELEVENLABS_API_KEY` ou do cofre do Blind AI (item `elevenlabs-voz`, protegido pelo DPAPI do Windows da mesma conta). O agente é criado uma vez na conta e o id fica em `server/runtime/agente_voz.json` (fora do git).
  - **Respostas curtas ao vivo:** nas buscas da voz rápida o servidor pede o tamanho `ao-vivo` (no máximo 3 frases curtas, sem listas, terminando com uma pergunta curta); fora da conversa ao vivo vale o tamanho escolhido em **Ajustes**. Pedido por botão ou por texto no meio da conversa ao vivo encerra a voz rápida e responde pelo caminho comum.
  - Trava rígida que impede o professor de falar por cima do aluno enquanto o microfone ou a transcrição estiverem ativos, pedido de confirmação/esclarecimento apenas quando a fala vier realmente incompleta ou como som incompreensível (`UtteranceClarity`), botão **Terminei de falar (enviar agora)** e campo de texto compatível com `Enter`/`IME_ACTION_SEND`.
- **Aba `Ajustes` com perfil no topo:** **Perfil de acessibilidade** com 3 botões diretos logo no início, seguido de *Estilo de ensino*, *Voz e leitura* (incluindo *Voz humana natural*), *Visual e conforto* (`Switch` estilizados em alto contraste amarelo/preto, texto até `1,4x`) e *Conta, servidor e dados*.
- **Contraste e foco verificados:** bordas de controles e inputs `>= 3,0:1` (`inputBorder` e `controlBorder`), textos primários `>= 7,0:1`, único `accessibilityPaneTitle` por tela, foco automático no título (`ACTION_ACCESSIBILITY_FOCUS`) sem capturar a página inteira, sem leitura de símbolos decorativos (`✓`, `•`, `...`) e sem fala simultânea entre TTS do app e TalkBack.

## Validar o fluxo com TalkBack

1. Ative o TalkBack (`pt-BR`) e abra o aplicativo. Na tela de boas-vindas, selecione seu perfil (**Sou cego**, **Tenho baixa visão** ou **Enxergo normalmente**), toque em **Permitir microfone e continuar** e conceda o microfone.
2. Confira o login automático com sua conta Google conectada ao Gemini CLI (ou faça login via **Entrar com conta Google**).
3. Explore a barra inferior (**Aula**, **Trilha**, **Matérias**, **Ajustes**), ouvindo posição e estado em português (`Selecionada` / `Não selecionada`).
4. Em **Matérias**, escolha uma série (de **5ª série EF** até **3º ano EM**) e verifique o isolamento das disciplinas e a leitura única por cartão escolar.
5. Em **Trilha**, monte uma trilha com a IA, toque em **Estudar agora** e navegue pelos momentos da aula (**Explicação** → **Prática guiada** → **Exercício** → **Resumo final**) usando os botões **Voltar** e **Próximo** sempre visíveis logo abaixo da conversa até avançar para a próxima etapa da trilha.
6. Em **Aula**, faça uma pergunta de outra matéria dentro da mesma disciplina para testar a **participação especial automática** do especialista e o retorno ao professor titular, além de **Ver lousa e esquema da aula** e **Gerar e assistir vídeo da aula**.
7. Em **Ajustes**, teste os perfis no topo, **Alto contraste escuro** (com `Switch` em alto contraste), **Voz humana natural** e **Salvar e testar conexão**.

## Testes automatizados

Os testes do projeto ficam organizados em `tests/`:

- `tests/app/java/br/com/professorai/`: **10 classes de testes JUnit** do aplicativo Android (`SchoolCurriculumTest.java`, `StudyTrailEngineTest.java`, `LessonSessionEngineTest.java`, `LearnerProfileEngineTest.java`, `LessonHistoryStoreTest.java`, `ConversationStoreTest.java`, `TeacherFacultyTest.java`, `TutorClientTest.java`, `UiAccessibilityHelperTest.java`, e `GenerousVoiceSessionTest.java`).
- `tests/server/`: **8 suítes Node.js (35 testes)** cobrindo currículo BNCC, trava de série, corpo docente, imagens PNG temáticas, vídeo MP4, filtro do YouTube, 26 skills modulares, alinhamento à Lei nº 14.945/2024, sanitização de texto puro, OCR em português (imagem PNG e PDF escaneado), isolamento por `studentId`, atualização contínua com TTL, pedidos de esclarecimento para mensagens incompletas/ruído e endpoints HTTP (`curriculum.test.js`, `skills.test.js`, `apostila.test.js`, `knowledge-updater.test.js`, `teachers-and-video.test.js` e `http-api.test.js`).

Para rodar toda a suíte (servidor + Android):

```powershell
.\tests\run-all.ps1
```

## Atualizar skills com apostilas e aprendizado contínuo

O estudante pode enviar a própria apostila da escola ou tirar foto da página diretamente dentro do app (**Aula > Mais ações da aula > Minha apostila da escola** ou **Ajustes > Apostila da minha escola**), e também é possível atualizar pelo computador com apostilas oficiais do MEC, EFAPE (*Currículo em Ação*, *Aprender Sempre*), INEP/ENEM e secretarias estaduais em PDF, DOCX, TXT, MD ou imagem (inclusive PDFs escaneados via OCR em português). Veja a lista de repositórios em [server/apostilas/FONTES_OFICIAIS.md](server/apostilas/FONTES_OFICIAIS.md).

Exemplo de importação oficial para uma série e matéria específicas:

```powershell
.\server\atualizar-skill-apostila.ps1 `
  -File "C:\caminho\para\apostila-5ano-matematica.pdf" `
  -Grade "5ª série do Ensino Fundamental" `
  -Subject "Matemática" `
  -Source "EFAPE - Aprender Sempre" `
  -Pages "1-20"
```

Para forçar a atualização contínua do conhecimento de uma matéria (ou de todas as matérias com prazo vencido) usando pesquisa web em fontes oficiais:

```powershell
.\server\atualizar-conhecimento.ps1 -Grade "1º ano do Ensino Médio" -Subject "Biologia" -Force
.\server\atualizar-conhecimento.ps1 -AllStale
```

Cada apostila oficial é isolada em `server/skills/apostilas/<periodo>/<materia>.md`, cada apostila enviada pelo estudante no app fica isolada em `server/skills/apostilas/alunos/<studentId>/<periodo>/<materia>.md`, e as atualizações contínuas ficam em `server/skills/atualizacoes/<periodo>/<materia>.md` — sempre em texto puro e carregadas somente quando aquela série e matéria estão selecionadas.

## Privacidade e dados locais

- Nenhuma chave de API, token ou credencial faz parte do APK ou deste repositório. O login do Gemini (`~/.gemini`) e do Codex (`~/.codex`) fica apenas no computador do usuário.
- Conversas, histórico, trilhas e preferências ficam no próprio aparelho (`SharedPreferences`). Cada aparelho usa um `studentId` próprio, então estudantes diferentes no mesmo servidor não misturam apostilas nem trilhas.
- Apostilas enviadas, imagens, vídeos, áudios e uploads gerados pelo servidor ficam em `server/runtime/` e `server/skills/apostilas/alunos/`, que **não são versionados** (`.gitignore`). Não publique essas pastas.
- O servidor foi pensado para a rede local (USB ou Wi-Fi da casa) e **não tem autenticação própria**: não o exponha à internet sem uma camada de proteção. Antes de qualquer distribuição pública para menores, revise a política de privacidade e o consentimento dos responsáveis.

## Limites conhecidos

- **A voz rápida foi validada com fala sintetizada, não com crianças reais em aparelho.** O servidor foi testado de ponta a ponta com a ElevenLabs (fala em português entra, é transcrita e a voz volta em PCM de 16 kHz; em texto, a ferramenta `pedir_ao_professor` chega ao `/api/ask`). Falta validar no aparelho: eco com o alto-falante, corte ao falar por cima e uso com TalkBack. Sem fone, o eco do alto-falante pode atrapalhar; o app usa o cancelamento de eco do Android.
- **Latência da resposta:** com a voz rápida, o professor começa a falar cerca de 0,8 a 1,6 s depois do fim da fala do estudante, tanto em conversa solta quanto em explicação de conteúdo (medido no servidor com fala sintetizada; a resposta de conteúdo de 3 a 5 frases dura ~20 s de áudio). A lousa e o exercício na tela levam ~15 a 20 s, porque ainda vêm do Gemini CLI, mas chegam enquanto o professor já está falando. Leitura em voz alta e vídeos continuam usando a voz neural local (`edge-tts`).
- **Teste com voz no emulador:** `tests/voice-rig/inject_voice.py` injeta um WAV no microfone do emulador via gRPC (`emulator -grpc 8554`). É experimental: numa execução o app transcreveu a fala corretamente, mas em outras o emulador fechou durante a injeção, então não é confiável. A calibração final precisa de voz real em aparelho.
- O servidor usa recursos do Windows (OCR nativo, scripts `.ps1`); em outros sistemas parte dos recursos de apostila precisa de adaptação.
