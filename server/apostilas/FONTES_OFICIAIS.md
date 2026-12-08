# Fontes Oficiais de Apostilas para o Professor AI

Este guia lista fontes públicas oficiais brasileiras onde você pode baixar apostilas, cadernos do aluno e materiais de apoio gratuitos em PDF para alimentar as skills do **Professor AI** (**5º, 6º, 7º, 8º e 9º ano do Ensino Fundamental** e **1ª, 2ª e 3ª série do Ensino Médio**).

## 1. Repositórios públicos recomendados

1. **BNCC — Ministério da Educação (MEC)**
   - Documento oficial de referência curricular para todas as etapas e componentes do Ensino Fundamental e Ensino Médio.
   - Portal: `https://basenacionalcomum.mec.gov.br/`

2. **EFAPE / Currículo Paulista (SEDUC-SP)**
   - **Currículo em Ação** (Caderno do Aluno e Caderno do Professor para 6º ao 9º ano EF e Ensino Médio, com todas as áreas do conhecimento) e **EMA** / materiais dos Anos Iniciais para o **5º ano EF**.
   - **Aprender Sempre** (Língua Portuguesa e Matemática do 5º ao 9º ano EF e Ensino Médio para recuperação e aprofundamento).
   - Busca recomendada: `site:efape.educacao.sp.gov.br "Currículo em Ação" PDF` ou `site:efape.educacao.sp.gov.br "Aprender Sempre" PDF`

3. **INEP / ENEM (MEC)**
   - Matrizes de referência do ENEM, Cartilha de Redação do Participante e cadernos de provas/gabaritos oficiais (ótimos para a 3ª série do Ensino Médio e Redação).
   - Portal: `https://www.gov.br/inep/pt-br/areas-de-atuacao/avaliacao-e-exames-educacionais/enem`

4. **Plataforma MEC RED (Recursos Educacionais Digitais)**
   - Acervo gratuito de planos de aula, apostilas e objetos educacionais validados para o Fundamental e o Médio.
   - Portal: `https://plataformaintegrada.mec.gov.br/`

5. **Secretarias Estaduais e Municipais de Educação**
   - Cadernos pedagógicos estaduais e municipais alinhados à BNCC (ex.: SEDUC-SP, SEED-PR, SEE-MG, SEEDUC-RJ, SEC-BA).
   - Busca recomendada: `filetype:pdf "caderno do aluno" ("5º ano" OR "6º ano" OR "7º ano" OR "8º ano" OR "9º ano" OR "ensino médio") site:gov.br`

## 2. Como transformar uma apostila oficial em Skill do Professor AI

Depois de baixar o arquivo (PDF, DOCX, TXT ou MD) ou copiando a URL direta de um PDF oficial:

### Exemplos com arquivo PDF local
```powershell
.\server\atualizar-skill-apostila.ps1 `
  -File "C:\caminho\para\aprender-sempre-5ano-matematica.pdf" `
  -Grade "5º ano do Ensino Fundamental" `
  -Subject "Matemática" `
  -Source "EFAPE - Aprender Sempre" `
  -Pages "1-20"
```

```powershell
.\server\atualizar-skill-apostila.ps1 `
  -File "C:\caminho\para\curriculo-em-acao-8ano-ciencias.pdf" `
  -Grade "8º ano do Ensino Fundamental" `
  -Subject "Ciências" `
  -Source "EFAPE - Currículo em Ação" `
  -Pages "1-25"
```

### Exemplo com URL oficial direta de PDF
```powershell
.\server\atualizar-skill-apostila.ps1 `
  -Url "https://exemplo.gov.br/apostila-enem-redacao.pdf" `
  -Grade "3ª série do Ensino Médio" `
  -Subject "Redação" `
  -Source "INEP - Cartilha da Redação ENEM"
```

### Observações importantes
- **Envio direto pelo aplicativo Android:** o próprio estudante também pode enviar PDFs, DOCX, TXT ou **tirar fotos de páginas impressas da apostila da escola** dentro do app (**Aula > Mais ações da aula > Minha apostila da escola** ou **Ajustes > Apostila da minha escola > Enviar ou gerenciar apostila**). Os materiais do aluno são processados com **OCR em português (`Windows.Media.Ocr`)** quando forem fotos ou PDFs escaneados e ficam salvos separadamente em `server/skills/apostilas/alunos/<studentId>/<periodo>/<materia>.md`.
- Cada apostila oficial importada pelo computador é gravada em `server/skills/apostilas/<periodo>/<materia>.md` e passa a valer **exclusivamente** para aquele período e matéria (nunca vaza conteúdo para outro ano escolar).
- Para manter as matérias atualizadas nos bastidores com fontes oficiais brasileiras (BNCC, MEC, Lei nº 14.945/2024, INEP/ENEM e IBGE) sem expor etapas técnicas no aplicativo, o servidor executa renovação automática periódica (`TTL` de 14 dias), também acionável manualmente no computador via `.\server\atualizar-conhecimento.ps1 -AllStale`.
- Os nomes aceitos para `-Grade` são exatamente os 8 períodos do currículo: `5º ano do Ensino Fundamental`, `6º ano do Ensino Fundamental`, `7º ano do Ensino Fundamental`, `8º ano do Ensino Fundamental`, `9º ano do Ensino Fundamental`, `1ª série do Ensino Médio`, `2ª série do Ensino Médio` e `3ª série do Ensino Médio`.
- No modo padrão (`ai`), o **Gemini CLI** autenticado com sua conta Google sintetiza conceitos, exemplos resolvidos, cuidados pedagógicos e exercícios em texto puro (sem `**`, Markdown ou LaTeX). Para testes sem IA, use `-Mode extract`.
- Use `-Pages "1-20"` em apostilas grandes para processar por capítulos ou bimestres sem estourar o limite de contexto.
- Consulte as apostilas já registradas no servidor em `GET /api/skills` ou `GET /api/apostilas` (ou em `server/skills/apostilas/index.json`).
