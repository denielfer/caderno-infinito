# Formato dos cadernos e sincronização

Decisão tomada no começo da fase 1 (dezembro de 2026), antes de existir qualquer caderno salvo.

## O que o formato precisa aguentar

1. **Tablet e PC editando o mesmo caderno sem perder nada**, inclusive quando os dois editam sem estar conectados.
2. **Mover e renomear** cadernos e pastas sem quebrar links entre documentos.
3. **Desempenho:** milhares de traços, imagens e PDFs grandes; abrir rápido e gravar cada traço sem reescrever o arquivo inteiro.
4. **Ler no PC**, de preferência sem depender do Android.

## O que foi comparado

| Opção | Conflito entre aparelhos | Desempenho | Ler no PC | Veredito |
|---|---|---|---|---|
| **Um arquivo por caderno** (como Xournal++ `.xopp`, Rnote `.rnote`, Saber `.sbn2`, Excalidraw no Obsidian) | Ruim. Os dois lados reescrevem o mesmo arquivo. O sincronizador escolhe um e descarta o outro (Saber decide pelo horário, sem aviso) ou cria uma cópia de conflito que ninguém mescla. | Reescreve tudo a cada gravação. O JSON é lento para abrir: no benchmark do Rnote, 0,82 s contra 0,02 s em binário. | Bom se for JSON/XML | Descartado |
| **SQLite por caderno** | Ruim. Copiar o banco separado do `-wal` ou no meio de uma transação corrompe (documentação do SQLite), e há relatos de conflito constante com o Syncthing. | Ótimo | Precisa de ferramenta | Descartado para dados sincronizados. Serve como índice local, que dá para reconstruir. |
| **CRDT pronto** (Automerge, Yjs, Loro) | Ótimo | Bom | Precisa da biblioteca | Desproporcional. O automerge-java ainda é 0.0.x (wrapper JNI). Yjs e Loro não têm binding Kotlin. Para traços que quase não mudam, um registrador LWW por elemento já é um CRDT. |
| **Proto do Jetpack Ink** (`ink-storage`) para os pontos | — | Bom | Exige o código nativo do Ink, que não tem versão para Windows nem para JVM na 1.0 | Não usado. Os pontos ficam num formato próprio e documentado. |
| **Log por aparelho com mescla por elemento** (o modelo de reconciliação do Excalidraw, aplicado a arquivos) | Ótimo. Cada arquivo tem um único escritor, então nunca há conflito de arquivo. A mescla é determinística e não depende da ordem. | Bom. Cada traço é um acréscimo pequeno e a compactação é rara. | Formato binário simples e especificado abaixo. O PC lê com ~150 linhas de código. | **Escolhido** |

## O que foi escolhido

### Ideia

- Cada **elemento** (traço, imagem ou link) tem um id estável: *aparelho que criou + contador*.
- O que nunca muda (pontos, pincel, espessura, altura de desenho) é gravado **uma vez**, no registro `Cria`.
- O que muda (posição/escala/rotação, cor, apagado) é gravado num registro `Altera` pequeno, sem repetir os pontos.
- Cada registro tem uma **versão**: relógio de Lamport mais o id do aparelho. Em cada elemento vale o registro de maior versão (*last-writer-wins por elemento*). Aplicar os registros é idempotente e não depende da ordem. Por isso juntar os logs de todos os aparelhos sempre dá o mesmo caderno.
- **Apagar nunca remove nada.** Vira `Altera` com `apagado = true` (*tombstone*), senão um aparelho que ainda tem o traço o "ressuscitaria".
- **Desfazer** também é só uma `Altera` nova. Por isso funciona mesmo com edições de outro aparelho no meio.
- **Borracha parcial** = o traço original marcado como apagado + traços novos com os pedaços. Os pedaços herdam a altura de desenho do original.
- **Cada aparelho só escreve nos próprios arquivos.** Nenhum arquivo tem dois escritores, então qualquer forma de copiar arquivos entre os aparelhos funciona sem conflito.

### Limitação conhecida

Se os dois aparelhos mudarem **o mesmo traço** ao mesmo tempo, sem sincronizar (por exemplo, um move e o outro recolore), só a mudança de versão maior fica. Para traços isso é raro. Se incomodar, dá para separar as propriedades em registradores independentes (posição, cor, apagado) sem mudar o resto do formato.

### Pastas

```
cadernos/
  <uuid do caderno>/
    caderno.json                          {"formato": 1, "id": "<uuid>"} (escrito uma vez, ao criar)
    registros/
      <aparelho em 16 hex>-<segmento>.log   ex.: 9f3c0a11d2e4b5f6-000001.log
```

- As pastas têm o **nome do uuid**, não do título. O fundo é um valor `Meta` dentro dos logs do caderno, e o título e a pasta-mãe ficam na árvore (abaixo). Assim, renomear e mover não mexem em arquivo nenhum, e links por uuid (fase 4) nunca quebram.
- Imagens e PDFs vão em `anexos/<sha-256>.<ext>` (ext em minúsculas, até 5 letras ou dígitos). São imutáveis e endereçados pelo conteúdo: dois aparelhos que importam o mesmo arquivo geram o mesmo nome, e sincronizar é só copiar o que falta. Nomes fora desse formato são ignorados. JPEG, PNG e WebP entram como vieram; outros formatos (HEIC, GIF) e fotos giradas pelo EXIF são regravados em JPEG (ou PNG, se tiverem transparência) já na orientação certa, com no máximo 8192 px no lado maior.
- No tablet, os cadernos ficam na **pasta privada do app** (`filesDir/cadernos`): é rápida, não precisa de permissão especial e o FUSE do armazenamento compartilhado não deixa lento.

### Arquivo de log (`.log`)

Inteiros em big-endian.

```
cabeçalho (8 bytes):  "MCAD"  versão u8 (=1)  3 bytes reservados (0)
quadros, um atrás do outro:
  tamanho   u32           bytes do registro
  registro  [tamanho]     ver abaixo
  crc32     u32           CRC-32 (zlib) do registro
```

Na leitura, um quadro com tamanho impossível, um CRC errado ou um fim cortado encerra o arquivo. O que veio antes vale. O app corta esse resto estragado nos seus próprios logs, e o dos outros aparelhos ele só ignora até a próxima sincronização.

Um log só cresce: novos registros vão para o fim do segmento atual. Quando ele passa de 8 MB, abre-se o segmento seguinte. A **compactação** grava num segmento novo só os registros deste aparelho que ainda vencem a mescla e, depois de gravado, apaga os segmentos antigos deste aparelho. Ela roda ao abrir o caderno se o log tiver mais de 2000 registros e mais que o dobro do necessário.

### Registro

Notação: `var` = varint LEB128 sem sinal. `zz` = varint zigzag (com sinal). `f32` = IEEE-754.

```
tipo u8            1 = Cria, 2 = Altera, 3 = Meta, 4 = CriaImagem, 5 = CriaLink, 6 = CriaVisor, 7 = NaPagina,
                   8 = NaCamada, 9 = CriaTexto, 10 = AlteraTexto
versão             lamport var, aparelho i64

Cria:   id (aparelho i64, n var)  z zz  estilo  props  entradas
Altera: id (aparelho i64, n var)  props
Meta:   chave texto  valor texto              (texto = tamanho var + UTF-8)
CriaImagem: id (aparelho i64, n var)  z zz  anexo texto  página zz  largura f32  altura f32  props
CriaLink:   id (aparelho i64, n var)  z zz  destino texto  largura f32  altura f32  props
CriaVisor:  id (aparelho i64, n var)  z zz  anexo texto  n var (1..100000)  [largura f32  altura f32] × n
            largura f32  altura f32  props
NaPagina:   id (aparelho i64, n var)  tem u8 (0 = solto, 1 = numa página)
            [visor (aparelho i64, n var)  página var, se tem = 1]
NaCamada:   id (aparelho i64, n var)  camada texto (id da camada: letras, dígitos, `:`, `_`, `-`; até 40)
CriaTexto:  id (aparelho i64, n var)  z zz  conteúdo  props
AlteraTexto: id (aparelho i64, n var)  conteúdo

estilo:   pincel u8 (1 caneta, 2 marcador, 3 marca-texto, 4 lápis, 5 lápis sem pressão)  cor i32 (ARGB)
          tamanho f32 (unidades do mundo)  pressão máxima f32 (sensibilidade)
props:    flags u8 (bit0 apagado, bit1 tem transformação)  cor i32 (ARGB)
          [a b c d e f f32 ×6, se bit1]   x' = a·x + c·y + e,  y' = b·x + d·y + f
entradas: n var  flags u8 (bit0 pressão, bit1 inclinação, bit2 orientação, bit3 unidade)
          ferramenta u8 (0 ?, 1 mouse, 2 dedo, 3 caneta)  [unidade em cm f32, se bit3]  semente i32
          n vezes:  dx zz  dy zz  dt zz  [pressão u16] [inclinação u16] [orientação u16]
conteúdo: texto  fonte f32  largura máxima f32  largura f32  altura f32
          n var  [início var  fim var  tipo u8  valor i32] × n           (trechos)
          m var  [início var  tipo u8] × m                               (itens de lista)
```

- **Coordenadas:** 1 unidade do mundo = 1 dp com zoom de 100%. Os pontos ficam nas coordenadas locais do traço. A posição na tela é a transformação de `props` aplicada a eles.
- **Quantização:** x e y são inteiros em 1/64 de unidade, gravados como diferença do ponto anterior (1 a 2 bytes cada). O tempo é a diferença em ms. A pressão vai de 0 a 1 em 1/65535. Os ângulos são frações de volta em 1/65535. O app quantiza ao criar o traço, então o que relê é exatamente o que gravou. Na prática, cada amostra ocupa uns 8 a 10 bytes.
- **Imagens e páginas de PDF:** `anexo` é o nome do arquivo em `anexos/`. `página` é -1 para imagem comum ou o índice (a partir de 0) da página do PDF. A imagem ocupa o retângulo local (0, 0)–(largura, altura), em unidades do mundo, e a posição, escala e rotação vêm da transformação de `props`, como nos traços. A `cor` de props não é usada. Uma página de PDF entra com 1 ponto = 96/72 unidade (A4 = 793 × 1123), e as páginas de um PDF ficam uma embaixo da outra, 24 unidades entre elas. A borracha não apaga imagens; para tirar uma, seleciona-se e apaga.
- **Links:** o cartão ocupa o retângulo local (0, 0)–(largura, altura), com posição, escala e rotação na transformação de `props`, como as imagens. A `cor` de props não é usada. O `destino` é um texto:
  - `caderno:<id>`: o caderno inteiro (abre onde parou);
  - `caderno:<id>@<x>,<y>,<escala>`: um lugar dentro do caderno. (x, y) é o centro da tela em unidades do mundo e `escala` é o zoom (1 = 100%). Os números usam ponto decimal;
  - `pasta:<id>`: uma pasta (abre a gaveta nela);
  - `web:<url>`: endereço http ou https.

  O cartão não guarda o nome do destino: o app mostra o nome atual da árvore, então renomear o caderno ou a pasta atualiza o cartão. Destino na Lixeira, apagado ou de um tipo que o app não conhece aparece como cartão cinza e não abre. Os ids são os mesmos da árvore (letras, dígitos, `-` e `_`). A borracha não apaga links; como nas imagens, seleciona-se e apaga.

  **Prévia de um link da web:** o título, a descrição e a imagem da página são `Meta` do caderno, uma chave por campo, `web.<h>.<campo>`, onde `<h>` são os 16 primeiros dígitos hexadecimais (minúsculos) do SHA-256 do endereço como está no `destino` (sem o `web:`). Os cartões do mesmo endereço, e as cópias deles, usam a mesma prévia.

  | Campo | Valor |
  |---|---|
  | `titulo` | Título da página (`og:title`, senão `<title>`); pode ser vazio. É gravado por último: sem ele, não há prévia. |
  | `descricao` | `og:description` (ou a descrição comum), até 500 caracteres. |
  | `site` | `og:site_name`. |
  | `imagem` | Anexo com a imagem da página (`og:image`; no YouTube, a miniatura do vídeo). Vazio = sem imagem. |
  | `icone` | Anexo com o ícone do site. Vazio = sem ícone. |

  A imagem e o ícone ficam em `anexos/` como vieram (JPEG, PNG, WebP, GIF, ICO, BMP ou AVIF, reconhecidos pelos primeiros bytes), então o cartão aparece sem internet e vai junto para a cópia no PC. O tablet busca a prévia ao inserir o link (ou ao receber um endereço pelo Compartilhar) e, para os links que ainda não têm, ao abrir o caderno. Em alguns sites (YouTube, Vimeo, Spotify, TikTok, SoundCloud, X, Flickr, Dailymotion) ela vem do oEmbed do site, e uma página sem `og:image` pode ter a miniatura tirada do oEmbed que anuncia.

  **Como o cartão mostra o destino:** `Meta` `link.<id>.exibicao` (`<id>` é o id do elemento, `<aparelho em hex>:<n>`), com `ambos` (imagem e dados), `imagem` (só a imagem), `dados` (só título, descrição e site) ou `vivo` (como `ambos`; num link da web, tocar no cartão abre o player do site por cima dele, sem gravar nada). Vazia ou ausente: o padrão do aparelho (Ajustes). Um valor desconhecido também vale como ausente. Duplicar um link copia a dele.

  As fotos dos destinos dos links internos (como o caderno ou o lugar estava) **não fazem parte do formato**: ficam só no tablet, em `filesDir/miniaturas/<h>.jpg` (`<h>` = 16 dígitos hexadecimais do SHA-256 do destino codificado), e são refeitas com o uso. Um cartão com prévia e mais alto que largo/2,2 (o "cartão grande", 320 × 290 ao inserir) mostra a imagem em cima; os outros, na caixa da esquerda.
- **Visualizador de PDF** (`CriaVisor`): mostra uma página do anexo por vez. O quadro ocupa (0, 0)–(largura, altura) nas coordenadas locais e tem o tamanho da 1ª página (1 ponto = 96/72 unidade). Cada página é encaixada nele sem distorcer e centrada. Logo abaixo, a 10 unidades, fica a faixa de navegação, com 56 de altura. O retângulo do elemento inclui a faixa. A lista guarda o tamanho de cada página em pontos, para o app (e o PC) saber onde cada página cai sem abrir o PDF. A página aberta é o `Meta` `visor.<id>.pagina` (a partir de 0; `<id>` como `<aparelho em hex>:<n>`). Fora do intervalo vale a mais próxima.
- **Páginas donas** (`NaPagina`): diz a que página de visualizador um elemento pertence. É um registrador LWW por elemento, separado das props, então mover um elemento para dentro ou para fora de uma página grava um `NaPagina` novo. O elemento só aparece enquanto o visualizador existe, não está apagado e está naquela página, e o desenho dele é cortado na borda da página. Mover o visualizador grava um `Altera` para ele e para tudo o que é das páginas dele (também das fechadas). Apagar o visualizador não apaga os filhos: eles só deixam de aparecer. Como `Altera`, um `NaPagina` pode chegar antes do `Cria` do elemento ou do visualizador; a cena guarda e aplica quando ele chegar.
- **Camadas** (`NaCamada`): diz em que camada um elemento está. É um registrador LWW por elemento, como o `NaPagina`, então levar uma seleção para outra camada grava um `NaCamada` novo para cada elemento. Quem não tem `NaCamada` está na camada **base** (id `base`), e é assim que os cadernos de antes das camadas continuam abrindo iguais. Como os outros, um `NaCamada` pode chegar antes do `Cria`; a cena guarda e aplica quando ele chegar.

  As propriedades de cada camada são `Meta`, uma chave por propriedade, `camada.<id>.<campo>` (o `<id>` novo é `<aparelho em hex>:<n>`):

  | Campo | Valor |
  |---|---|
  | `nome` | Nome no painel. A base sem nome é "Camada 1". |
  | `ordem` | Número decimal (ponto). Menor fica embaixo. A base sem ordem vale 0; uma camada sem ordem vai para o topo. Ao reordenar, a camada recebe um valor entre as vizinhas; quando os valores ficam próximos demais, o app renumera todas. |
  | `oculta` | `1` = não aparece (nem os elementos das páginas de um visualizador que está nela). |
  | `travada` | `1` = aparece, mas não dá para desenhar, apagar nem selecionar nela. |
  | `opacidade` | De 0 a 1 (ponto decimal); sem ela, 1. A camada é composta inteira com essa opacidade, então traços que se cruzam não escurecem no cruzamento. |
  | `apagada` | `1` = a camada sumiu. Apagar uma camada grava isso e um `Altera` apagando cada elemento dela; desfazer grava `0` e os traz de volta. |

  Uma camada existe se tem `nome` ou algum elemento, e não está `apagada`. A base sempre existe enquanto não for apagada. Oculta, travada e opacidade valem para o caderno, em todos os aparelhos; qual é a camada ativa fica só no aparelho.
- **Caixas de texto** (`CriaTexto`): o texto ocupa (0, 0)–(largura, altura) nas coordenadas locais, com posição, escala e rotação na transformação de `props`, como as imagens. `fonte` é o tamanho da letra em unidades do mundo. O texto quebra linha em `largura máxima`; `largura` e `altura` são o tamanho que ele ocupou (o app mede ao gravar), para saber onde a caixa cai sem montar o texto. A `cor` de props é a cor do texto todo.
  - **Trechos:** formatação de um pedaço do texto, de `início` (incluído) a `fim` (excluído), contados em unidades UTF-16. Tipos: 1 negrito, 2 itálico, 3 sublinhado, 4 riscado, 5 cor (`valor` = ARGB, por cima da cor de props), 6 tamanho (`valor` = % da `fonte`, 10 a 1000). O `valor` dos tipos 1 a 4 é 0. Trechos podem se sobrepor.
  - **Itens de lista:** o parágrafo que começa em `início` é um item: 1 marcador (•), 2 numerado (1., 2., … contando os itens numerados seguidos). Quem lê ignora trecho ou item de tipo desconhecido, para versões futuras poderem acrescentar tipos.
  - **Edição** (`AlteraTexto`): troca o conteúdo inteiro. É um registrador LWW por elemento, separado das props (mover a caixa grava `Altera`, mudar o texto grava `AlteraTexto`), e pode chegar antes do `CriaTexto`; a cena guarda e aplica quando ele chegar. Mudar a largura pelo lado da seleção também grava um `AlteraTexto` (largura máxima nova), e mais um `Altera` se a caixa andou.
  - Recolorir uma caixa muda a `cor` de props e tira os trechos de cor. A borracha não apaga texto; seleciona-se e apaga.
- **Ordem de desenho:** primeiro a `ordem` da camada; dentro dela, quem tem `z` maior fica por cima, seja traço, marca-texto, imagem, página de PDF, link ou texto. Cada elemento novo recebe um `z` acima de todos os que já existem, então o que entra depois fica por cima na camada dele. Empates se resolvem pelo id.

### Árvore de pastas e cadernos (fase 2)

A árvore usa **o mesmo formato de log** dos cadernos, numa pasta à parte, só com registros `Meta`:

```
arvore/
  arvore.json                             {"formato": 1, "id": "arvore"}
  registros/
    <aparelho em 16 hex>-<segmento>.log
```

Cada propriedade de cada nó é uma chave própria, `no.<id>.<campo>`:

| Campo | Valor |
|---|---|
| `tipo` | `pasta` ou `caderno`. Sem ele, o nó não aparece. |
| `nome` | Título. Vazio vira "Sem título". |
| `mae` | Id da pasta-mãe; vazio = raiz. |
| `lixeira` | Momento em que foi para a Lixeira (ms desde 1970); vazio = fora dela. |
| `apagado` | `1` = apagado de vez (*tombstone*, nunca volta). |

O id de um caderno é o uuid da pasta dele em `cadernos/`. Como cada campo é um registrador LWW independente, renomear num aparelho e mover no outro mantém as duas mudanças.

A posição efetiva de cada nó é calculada ao ler, para a árvore nunca ficar inválida depois de mesclar logs de aparelhos diferentes:

- `mae` que não existe, foi apagada de vez ou não é pasta → o nó fica na **raiz**.
- **Ciclo** (um aparelho pôs A dentro de B e o outro, B dentro de A): o nó de menor id do ciclo vai para a raiz.
- Um nó está na Lixeira se ele **ou qualquer pasta acima dele** tem `lixeira`. A Lixeira lista só o de cima; o resto vai junto.
- Restaurar limpa `lixeira`. Se a pasta-mãe não estiver mais ativa, o nó volta na raiz.
- Apagar de vez marca `apagado` no nó e em tudo abaixo dele, e o app apaga as pastas dos cadernos em `cadernos/`.

Ordem na tela: pastas antes, depois por nome (pt-BR, sem diferenciar maiúsculas e acentos). Pastas de caderno que existem no disco sem nó na árvore são adotadas na raiz ao abrir o app.

### Desempenho em memória

- Os elementos visíveis entram num **índice espacial** (grade de 256 unidades). Borracha, laço e o desenho só olham as células que tocam.
- O desenho é feito por **blocos de 1024×1024 unidades**. Cada bloco vira uma lista de desenho (`RenderNode`) gravada uma vez e reaproveitada no pan e no zoom. Só se regrava um bloco quando um traço dele muda, ou quando o zoom muda mais de 1,6× desde a última gravação. Blocos fora da tela nem são desenhados.
- A malha de cada traço (Jetpack Ink) é montada em segundo plano ao abrir o caderno. Recolorir reaproveita a malha.
- **Imagens em dois níveis.** Cada imagem perto da tela tem uma **base**: ela inteira com o lado maior até 1024 px (nunca acima da resolução do arquivo). Quando o zoom pede mais de 1,25× o que a base tem, carrega-se um **detalhe**: só a parte visível, mais uma margem para o pan, na resolução da tela, até 8 milhões de pixels. Fotos são lidas com `BitmapRegionDecoder` (só o pedaço, já reduzido), e páginas de PDF são renderizadas com `PdfRenderer`, sempre nítidas em qualquer zoom. O detalhe só é pedido quando o pan ou zoom para. Tudo é carregado numa thread à parte e fica num cache de até 256 MB, que descarta o que está mais longe da tela.

## Sincronização com o PC (fase 5)

Como nenhum arquivo tem dois escritores, sincronizar é só **copiar os arquivos que faltam ou cresceram** e apagar os que sumiram. A mescla acontece ao abrir o caderno, como sempre.

### O que foi decidido

- **Sincronização opcional (100% offline por padrão):** o tablet funciona sem nenhum servidor; a cópia no PC só entra em ação se o usuário parear manualmente em **Ajustes → Cópia no PC**.
- **O PC é uma cópia de segurança.** Só o tablet escreve; o PC guarda. Um tablet novo (ou o app reinstalado) pareia de novo e baixa tudo.
- **Só na rede de casa**, originalmente feita para o **Hub do PC** (app pessoal de bandeja externo a este repositório), mas qualquer servidor local que implemente o protocolo mínimo abaixo é compatível. Usa HTTP simples na porta `8766` (pensado exclusivamente para LAN doméstica confiável); a chave do pareamento vai no cabeçalho `Authorization: Bearer <token>`.
- **Automática:** ao abrir o app (depois de carregar a árvore), 5 s depois da última edição, ao sair do app e pelo botão **Sincronizar agora**. Se o PC não responde, uma tarefa do Android (`JobScheduler`) tenta de novo quando houver Wi-Fi, com espera crescente, mesmo com o app fechado.
- **Plano B: Syncthing.** O formato funciona com ele sem mudar nada. Só que o app oficial para Android foi descontinuado em dezembro de 2024 (o fork da comunidade continua vivo), ele não alcança a pasta privada de outro app (os cadernos teriam de ir para o armazenamento compartilhado, com a permissão de acesso a todos os arquivos) e é lento com muitos arquivos pequenos nesse armazenamento.
- **Ler no PC:** a cópia no PC tem os mesmos arquivos, no formato acima; um visualizador ou exportador de PDF/SVG no PC só precisa desse formato, sem o Jetpack Ink.

### O que vai

Tudo de `arvore/` e `cadernos/` dentro da pasta privada do app, com o caminho relativo como nome (`cadernos/<uuid>/registros/<aparelho>-000001.log`). Ficam de fora os `*.tmp` (arquivos pela metade) e nomes que o Hub recusaria.

### Protocolo (pareamento em `/sinc/v1/parear` e acervo em `/sinc/v1/acervo/meu-caderno/...`)

Todas as rotas do acervo exigem o cabeçalho `Authorization: Bearer <token>` obtido no pareamento:

| Pedido | Faz |
|---|---|
| `POST /sinc/v1/parear` | recebe JSON `{"codigo", "aparelho", "nome"}` e devolve `{"token": "..."}` |
| `GET .../` | lista `{caminho, tamanho, sha256}` de todos os arquivos |
| `GET .../<caminho>?desde=N` | os bytes de N até o fim, com `X-Tamanho` e `X-Sha256` do arquivo inteiro |
| `PUT .../<caminho>?desde=0` | troca o arquivo pelo corpo |
| `PUT .../<caminho>?desde=N` | acrescenta o corpo se o PC tem exatamente N bytes (e, com `X-Sha256-Anterior`, se o hash deles bater); senão 409 com o que ele tem |
| `DELETE .../<caminho>` | apaga |

Cada `PUT` leva no máximo 4 MB; arquivos maiores vão em pedaços (o Hub aceita até 16 MB por pedido). O Hub guarda o estado do SHA-256 de cada arquivo, então acrescentar não relê o arquivo inteiro.

### Como o tablet decide (`sinc/PlanoSinc`, Kotlin puro)

O tablet guarda, por arquivo, como ele estava da última vez que os dois concordaram (**visto**: tamanho, data de modificação, SHA-256), em `noBackupFilesDir/sinc.json` (fora do backup do Android, com a chave).

| Aqui | No PC | Visto | Ação |
|---|---|---|---|
| existe | não existe | — | manda inteiro |
| igual ao visto | igual ao visto | sim | nada |
| maior | menor | — | manda só o fim (logs conferem o começo pelo hash; anexos não, porque nunca mudam) |
| mesmo tamanho | mesmo tamanho | diferente ou não | compara o SHA-256; se diferente, manda inteiro (o tablet vale) |
| menor | maior | — | manda inteiro (fim estragado cortado aqui) |
| não existe | existe | sim | apaga no PC (compactação, Lixeira esvaziada) |
| não existe | existe | não | baixa (é a cópia voltando) |
| não existe | log deste aparelho | — | apaga no PC (um log próprio que sumiu nunca volta) |

- Os envios vêm antes dos downloads, e `arvore/` antes de `cadernos/`: se a conexão cai no meio de uma restauração, a árvore já conhece os cadernos que chegaram.
- Os vistos são salvos a cada 25 arquivos e no fim, também quando dá erro. Sem isso, um arquivo enviado e depois apagado aqui voltaria do PC.
- Os arquivos podem estar sendo escritos durante a sincronização: cada envio lê só até o tamanho visto na listagem (o resto vai na próxima). Um arquivo que some no meio é pulado.
- Download: num `.tmp` ao lado, que continua de onde parou se a conexão cair; conferido pelo SHA-256 e só então renomeado. Depois disso o app relê a árvore (e o caderno aberto, se algo dele chegou).
- **Desligar** esquece a chave, mas mantém os vistos: num novo pareamento, o que foi apagado aqui enquanto isso também some do PC.

## Fontes consultadas

- Excalidraw, reconciliação por `version`/`versionNonce` e tombstones: plus.excalidraw.com/blog/building-excalidraw-p2p-collaboration-feature
- Saber, sincronização decidida só pelo horário de modificação: github.com/saber-notes/saber (`saber_syncer.dart`)
- Rnote, JSON contra binário e gravação atômica: github.com/flxzt/rnote/pull/1177
- Xournal++, formato `.xopp`: github.com/xournalpp/xournalpp/discussions/5098
- SQLite, como corromper um banco: sqlite.org/howtocorrupt.html
- Syncthing, conflitos: docs.syncthing.net/users/syncing.html. App Android arquivado: github.com/syncthing/syncthing-android
- Android, acesso a todos os arquivos e SAF: developer.android.com/training/data-storage
- Jetpack Ink, notas de versão e `ink-storage`: developer.android.com/jetpack/androidx/releases/ink
