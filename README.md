# Caderno Infinito

App Android (**Meu caderno**) de anotações à mão livre com caneta, em Kotlin, **Jetpack Ink** e **Jetpack Compose**. Funciona **100% offline** em tablets Android 10+ (`minSdk 29`), tendo como alvo principal o **Xiaomi Pad 7** com a **Xiaomi Focus Pen** e compatibilidade com canetas padrão do Android.

## Destaques

- **Canvas infinito de baixa latência:** desenho em *front-buffer* (`InProgressStrokesView`) direto na View, com predição de movimento e renderização em blocos com `RenderNode` + esboços em segundo plano no zoom afastado.
- **Rejeição de palma:** dedo encostado junto com a caneta, ou até 0,4 s após a caneta ser vista (encostada ou pairando), é ignorado automaticamente.
- **Pincéis e cores:** Caneta (com pressão ou variante *marcador*), Marca-texto e Lápis (com pressão ou variante *sem pressão*), 3 atalhos de espessura por pincel, anel de 8 cores rápidas, roda completa e 7 sub-tons por cor.
- **Borracha e seleção em laço:** borracha parcial ou traço inteiro (com opção de tamanho pela pressão); seleção em laço para mover, redimensionar (proporcional ou só largura/altura), girar, apagar, duplicar, recolorir e trocar de camada.
- **Imagens e PDFs em dois níveis:** inserção de imagens, câmera, PDFs (como caderno novo, páginas empilhadas ou visualizador página a página com recorte na borda) e carregamento progressivo (`BitmapRegionDecoder` e `PdfRenderer`).
- **Camadas:** painel flutuante com miniaturas ao vivo, ordenação por arraste, visibilidade, cadeado e opacidade composta por camada inteira (`saveLayerAlpha`).
- **Links, prévias e modo vivo:** cartões para cadernos, pontos específicos com zoom, pastas e sites — com extração de prévia/oEmbed, miniaturas de destino, espiada ao pairar a caneta e player embutido (*Vivo*).
- **Formato próprio sem conflitos:** logs binários *append-only* por aparelho com mescla determinística (*Lamport + LWW*), pastas e lixeira em [docs/FORMATO.md](docs/FORMATO.md).
- **Cópia no PC opcional:** sincronização incremental em rede local via HTTP simples, sem depender de nuvem.

## Capturas de tela

![Barra de ferramentas e canvas com cartão de link](docs/prints/01-barra-e-canvas.png)

| | |
|---|---|
| ![Anel de cores](docs/prints/02-anel-de-cores.png)<br>Anel de 8 cores rápidas com acesso à roda e sub-cores | ![Painel de espessura](docs/prints/03-painel-espessura.png)<br>Atalhos de espessura, prévia do traço e deslizador |
| ![Menu Inserir](docs/prints/04-menu-inserir.png)<br>Inserir imagem, câmera, PDF, colar ou link | ![Menu Fundo e papel](docs/prints/05-menu-fundo-e-papel.png)<br>Padrões de papel (liso, pontos, linhas, quadriculado) e cores |
| ![Gaveta de cadernos](docs/prints/06-gaveta-cadernos.png)<br>Árvore de pastas, cadernos, busca e lixeira | ![Ajustes no tema escuro](docs/prints/07-ajustes-escuro.png)<br>Estilos visuais (Estúdio, Material You, Técnico) e tema escuro |

![Modo foco com barra recolhida](docs/prints/08-modo-foco.png)

## Sumário

- [Navegação e gestos](#navegação-e-gestos)
- [Recursos](#recursos)
- [Botões da caneta e Xiaomi Focus Pen](#botões-da-caneta-e-xiaomi-focus-pen)
- [Cópia no PC (opcional)](#cópia-no-pc-opcional)
- [Arquitetura](#arquitetura)
- [Compilar e instalar](#compilar-e-instalar)
- [Licença](#licença)

## Navegação e gestos

- **Caneta** desenha. **Dedo** arrasta a tela (1 dedo) e dá zoom (pinça com 2 dedos).
- Um dedo que encosta com a caneta encostada, ou até 0,4 s depois de a caneta ser vista (encostada ou pairando), conta como palma e é ignorado.
- No emulador, o mouse desenha como se fosse caneta e a roda do mouse dá zoom.

## Recursos

### Cadernos e pastas

O botão ☰ na barra, ou um dedo puxado da borda esquerda da tela, abre a gaveta com a árvore de pastas e cadernos. Cada caderno é salvo traço a traço e reaberto onde parou (cada um guarda a própria posição e zoom).

- **+ Caderno** cria "Sem título" com a data e já abre. **+ Pasta** pede o nome.
- Pastas vêm antes, depois os cadernos, por nome. Cada caderno mostra a data da última edição.
- **Mover:** segure e arraste até uma pasta (ou até o título "Cadernos", para a raiz), ou use ⋮ → **Mover para…**.
- ⋮ também tem **Renomear**, **Mover para a Lixeira** e, nas pastas, **Novo caderno aqui** e **Nova pasta aqui**.
- **Lixeira:** uma pasta vai com tudo o que tem dentro. Dá para **Restaurar** (volta para a pasta de origem, ou para a raiz se ela não existir mais), **Apagar de vez** um item ou **Esvaziar** tudo. Se o caderno aberto for para a Lixeira, abre o editado mais recentemente (ou um novo).
- O botão Voltar fecha a Lixeira e depois a gaveta.

### Ferramentas de desenho

| Ferramenta | Como funciona |
|---|---|
| Caneta, Marca-texto, Lápis | **Caneta:** pressão na espessura (Sensível/Normal/Firme). Variante **marcador**: espessura fixa. **Marca-texto:** translúcido. **Lápis:** fino, com a pressão na opacidade. Variante **sem pressão** (o padrão do Lápis): o lápis sempre como se estivesse a 90% da pressão máxima. A Caneta começa com pressão. Tocar de novo na Caneta ou no Lápis abre a escolha da variante, que aparece embaixo do nome; cada variante guarda as próprias espessuras. |
| Espessura | Três atalhos por pincel. Tocar no atalho já escolhido abre o deslizador, e na caneta e no lápis também a sensibilidade. |
| Cor | Abre o anel com 8 cores rápidas. O botãozinho de arco-íris (ou descer a ponta abaixo do anel) abre a roda de cores. Arrastar uma cor da roda até um espaço do anel substitui aquela cor. **Sub-cores:** parar 0,5 s numa cor do anel (com a ponta pairando ou o dedo encostado) escurece o resto e mostra 7 tons dela num arco, do mais claro ao mais escuro, com um ✕ embaixo. O tom escolhido substitui aquela cor no anel. Pelo toque: toque no tom, ou arraste o dedo até ele e solte; o ✕ (ou tocar fora) volta ao anel. |
| Borracha | Tocar de novo abre a escolha entre **parcial** (o padrão) e **traço inteiro**, e o tamanho. O tamanho é na tela, então não muda com o zoom. Com **Tamanho pela pressão** ligado, o tamanho escolhido é o máximo, alcançado com a mesma pressão que dá a espessura máxima da caneta (Sensível/Normal/Firme); encostando de leve, a borracha fica com 1/4 dele. Pairando, o círculo mostra o tamanho máximo. |
| Selecionar | Circule com a caneta: entra o traço, a imagem ou o link que tiver pelo menos metade dentro da volta. Arraste dentro da caixa para mover, os cantos para redimensionar (mantém a proporção), as alças no meio dos lados para esticar só na largura ou só na altura (ao longo da caixa, mesmo girada; um lado curto na tela esconde a sua, e um visualizador de PDF só tem os cantos) e a alça ↻ para girar. O cartão de link esticado não deforma: ganha a largura ou a altura e refaz o texto. Só entra o que está na camada ativa. O menu tem **Apagar**, **Duplicar**, **Cor** (a cor só muda os traços), **Camada** (leva a seleção para outra camada) e, com um link, **Exibir**. Com a seleção aberta, o dedo também arrasta a caixa e as alças e toca no menu. Tocar fora encerra e volta para a caneta. |
| Inserir | **Imagem…** (uma ou várias, da galeria ou dos arquivos), **Foto da câmera**, **PDF…** e **Colar** (imagem copiada de outro app), e **Link…** (veja [Links, prévias e modo vivo](#links-prévias-e-modo-vivo)). Também dá para usar **Compartilhar → Meu caderno** na galeria, no navegador ou no gerenciador de arquivos. A imagem entra no meio da tela, no tamanho natural ou reduzida para caber, e já selecionada. Um PDF pergunta se vira um **caderno novo** (com o nome do arquivo, na mesma pasta do caderno aberto), se entra **aqui**, no caderno aberto, com as páginas uma embaixo da outra, ou se entra **como visualizador** (veja [Visualizador de PDF](#visualizador-de-pdf)). |
| Desfazer / Refazer | Botões na barra. O histórico vale enquanto o app está aberto. |
| ⋮ | Fundo do caderno (liso, o padrão; pontos, linhas ou quadriculado), Centralizar, **Limpar caderno…** (apaga todos os traços e imagens depois de confirmar; o Desfazer traz de volta), Ajustes. |

### Imagens e PDFs

- **Segurar o dedo parado 0,5 s** sobre uma imagem ou página de PDF seleciona ela (o tablet vibra) e o mesmo dedo já arrasta. Daí em diante funciona como o Selecionar.
- Dentro de uma camada, tudo é desenhado na ordem em que entrou: **o que vem depois fica por cima**, seja traço, marca-texto, imagem ou PDF. Para escrever sobre uma imagem, basta escrever depois de inseri-la (ou numa camada acima da dela).
- A borracha não apaga imagens. Para tirar uma, selecione e use **Apagar**.
- Fotos grandes e PDFs carregam em dois níveis: uma versão leve da imagem inteira e, ao parar o zoom, só a parte visível na resolução da tela. Por isso o PDF fica nítido em qualquer zoom.

### Visualizador de PDF

- Mostra **uma página por vez**, com a faixa **‹ n / N ›** embaixo dela. Os botões da faixa funcionam com a caneta ou o dedo. **Tocar no número** abre "Ir para a página" (digitar ou deslizar).
- **Tocar com o dedo** perto da borda esquerda ou direita da página (15% de cada lado) também vira a página.
- **Cada página guarda o que é dela:** o traço que começa na página, e a imagem ou o link cujo centro cai nela, pertencem à página aberta. Ao trocar de página, eles somem e aparecem os da outra. O que começa fora da página é do caderno e fica sempre à vista.
- O que é da página fica **cortado na borda dela**, como em papel. A borracha também só apaga a parte que aparece.
- Mover algo para fora da página o solta no caderno. Mover algo solto para dentro da página o prende à página aberta. O Desfazer desfaz as duas coisas.
- Segurar o dedo 0,5 s no visualizador o seleciona com o que está na página aberta. **Mover, redimensionar e girar levam junto o que é de todas as páginas.** **Duplicar** copia o visualizador com o que está em todas as páginas. **Apagar** esconde tudo o que é das páginas, e o Desfazer traz de volta.
- O caderno lembra a página aberta de cada visualizador. Trocar de página não entra no Desfazer.

### Links, prévias e modo vivo

- **Inserir → Link…** mostra a árvore de pastas e cadernos e, no topo, **Endereço da web…**. O cartão entra no meio da tela, já selecionado.
- **Destinos:**
  - **Caderno inteiro:** abre onde o caderno parou.
  - **Lugar dentro de um caderno:** depois de escolher o caderno, escolha **Um lugar dentro dele…**. Aparece uma faixa embaixo; vá até o lugar (pode trocar de caderno pela gaveta) e toque em **Ligar aqui**. O app volta para onde você estava e põe o cartão lá. O link abre naquele ponto, com aquele zoom.
  - **Pasta:** abre a gaveta com a pasta aberta.
  - **Endereço da web:** abre no navegador. Se a área de transferência tiver um endereço, ele já vem preenchido.
- **Prévia da página:** ao inserir um endereço da web, o app lê o título, a descrição e a imagem da página (e o ícone do site) antes de pôr o cartão. Se a página tem imagem, o cartão entra **grande**, com a imagem em cima; senão, entra compacto, com o título da página e o ícone do site. Vídeos do YouTube mostram a miniatura e o título do vídeo; Vimeo, Spotify, TikTok, SoundCloud, X, Flickr e Dailymotion usam o oEmbed deles (miniatura, título e autor, ou o texto do post), e uma página sem imagem própria usa a miniatura do oEmbed que ela anunciar. Tocar no cartão abre o app ou o navegador, a não ser no modo **Vivo** (abaixo). **Inserir sem esperar** põe o cartão já, e ele ganha a prévia quando ela chegar. Sem internet, o cartão fica com o endereço, e o app tenta de novo na próxima vez que abrir o caderno. A imagem fica guardada no caderno: aparece sem internet e vai para a cópia no PC.
- **Tocar com o dedo** no cartão abre o link. A caneta escreve por cima dele normalmente.
- **Como o cartão mostra o link:** *Imagem e dados*, *Só imagem* (a imagem ocupa o cartão, com um selo do tipo no canto), *Só dados* (título, descrição e site, sem imagem) ou *Vivo*. O padrão fica em **Ajustes → Cartões de link**; cada link pode ter o seu em **Exibir**, no menu da seleção (só aparece quando a seleção tem um link), com desfazer. Um cartão sem imagem mostra sempre os dados.
- **Vivo:** um link da web nesse modo ganha um selo ▶; tocar nele põe o player do site por cima do cartão (YouTube, Vimeo, Spotify, SoundCloud, Dailymotion) ou, nos outros sites, a própria página. O player anda e cresce com o caderno, vai para a tela cheia quando o vídeo pede, e tem dois botões no canto: abrir no navegador e fechar. Um de cada vez; fecha com Voltar, ao sair da tela, ao trocar de caderno ou se o link for apagado. Precisa de internet e não fica guardado no caderno.
- **Compartilhar → Meu caderno** no navegador (ou em qualquer app que compartilhe um texto com endereço) põe o cartão do link no caderno aberto, com a prévia.
- **Foto do destino:** o cartão de um caderno ou de um lugar mostra, na caixa da esquerda, como o destino estava (com um selinho do tipo no canto). A foto do caderno é tirada ao sair dele (é onde o link abre); a de um lugar, ao fazer o link (**Ligar aqui**) e ao sair dele depois de chegar por um link, se a tela ainda estiver lá. As fotos ficam só no tablet (`filesDir/miniaturas`), não vão para o PC, e são refeitas conforme o uso; até a primeira, o cartão mostra o ícone.
- **Espiar:** com a caneta **pairando 0,5 s** sobre um cartão, abre ao lado dele uma janelinha com o destino: a foto do caderno ou do lugar, o que tem dentro da pasta (até 8 itens), ou a imagem, o título e a descrição da página. Encostar a caneta ou tirá-la do cartão fecha.
- O **Voltar** do Android volta ao caderno e ao lugar de onde o link foi seguido, um passo por vez.
- O cartão mostra o nome atual do destino; renomear o caderno ou a pasta atualiza o cartão. Se o destino for para a Lixeira ou for apagado, o cartão fica cinza e não abre.
- Como as imagens: segurar o dedo 0,5 s seleciona o cartão (mover, redimensionar, girar, apagar, duplicar), a borracha não apaga e o que vier depois fica por cima. Uma imagem por cima tapa o link; traços por cima não.

### Camadas

- O painel de camadas é um cartão flutuante no canto de cima à direita, por cima do canvas (à esquerda da barra, quando ela é a coluna da direita). **Arrastado para a direita**, ele recua e deixa só uma alcinha na borda; **tocar na alcinha** ou **puxar o dedo da borda direita**, perto dela, traz de volta. Fica como foi deixado.
- Tudo está numa camada: traços, imagens, PDFs, visualizadores e links. A camada de cima no painel é desenhada por cima. Um caderno de antes das camadas abre com tudo na **Camada 1**.
- Cada camada tem a miniatura do que aparece na tela nela, o **olho** e o **cadeado**. O cartão tracejado com **+**, embaixo das camadas, cria uma camada logo acima da ativa, que já fica ativa.
- **Tocar no cartão** torna a camada ativa (fica destacada). O que se desenha, insere ou cola entra nela.
- **Dedo segurando o cartão** o arrasta para mudar a ordem.
- **Caneta segurando o cartão** abre o menu da camada (**Apagar camada**). Sem tirar a caneta da tela, dá para arrastar até **Apagar camada** (o item acende) e soltar ali para apagar. Soltando fora, o menu fica aberto e dá para tocar nele normalmente.
- **Olho:** tocar (dedo ou caneta) oculta e mostra. **Caneta segurando no olho** ajusta a **opacidade**: sem tirar a ponta, subir aumenta e descer diminui, de 5 em 5% (cerca de 8 dp por passo), com um mini indicador ao lado mostrando o valor, como o tamanho da ponta com o botão 3. A pupila do olho fica mais clara conforme a opacidade. A camada é composta inteira, então traços que se cruzam não escurecem no cruzamento.
- **Cadeado:** trava a camada; ela continua visível, mas não aceita desenho, borracha nem seleção (tentar avisa).
- A **borracha**, o **Selecionar** e o segurar o dedo numa imagem só pegam o que está na camada ativa.
- **Apagar camada** pergunta antes, se ela tiver algo, e leva tudo o que está nela. O Desfazer traz a camada e o conteúdo de volta. A última camada não se apaga.
- Criar e apagar camadas e levar a seleção para outra camada entram no Desfazer; reordenar, ocultar, travar e a opacidade não (como o fundo do caderno). Tudo isso fica gravado no caderno e vai para a cópia no PC; qual é a camada ativa fica só no tablet, por caderno.
- Um visualizador de PDF leva as páginas com ele: ocultar a camada dele esconde também o que está nas páginas, mesmo que esteja em outra camada.
- Enquanto se escreve, o traço em andamento aparece por cima de tudo e sem a opacidade da camada; ao soltar, vai para o lugar dele.

### Interface, estilos e ajustes

Em **Ajustes**, é possível configurar:

- **Estilo da interface e aparência:** 3 estilos visuais (**Estúdio**, **Material You** e **Técnico**) com aparência **Sistema**, **Claro** ou **Escuro**, além de **Modo foco** para recolher a barra.
- **Posição da barra:** topo, flutuante (arrastável pela alça ⠿), coluna à esquerda ou coluna à direita.
- **Cartões de link:** modo de exibição padrão (*Imagem e dados*, *Só imagem*, *Só dados* ou *Vivo*).
- **Caneta:** ações personalizadas para clique e aperto longo de cada botão.
- **Modo diagnóstico:** exibe na barra pressão, amostras por segundo, toques de palma ignorados, zoom, quantidade de traços (total e na tela), tempo de desenho do quadro, estado dos botões da caneta e última tecla recebida. Inclui o botão **Gerar 2000 traços de teste** para medir fluidez (desfazível em um toque).

## Botões da caneta e Xiaomi Focus Pen

Clique = soltar em menos de 0,35 s. Padrão configurado no app:

- **De baixo (primário):** clique liga e desliga a borracha; segurado, passa ao próximo pincel (Caneta → Marca-texto → Lápis → Caneta), cada um na variante usada por último (ex.: Caneta como marcador).
- **De cima (secundário):** clique passa ao próximo dos 3 tamanhos da ponta do pincel atual (uma bolinha na ponta mostra o novo tamanho); segurado com a caneta pairando, abre o anel de cores em volta da ponta. Leve a ponta até a cor e solte o botão. Parando 0,5 s na cor, abrem as sub-cores: leve a ponta ao tom e solte o botão, ou passe a ponta no ✕ para voltar ao anel.
- **Curto (botão 3):** um clique rápido entra e sai do Selecionar. Segurado, subir ou descer a ponta muda o tamanho da ferramenta atual (pincel ou borracha). Cerca de 40 dp de movimento dobra ou divide o tamanho por 2. Enquanto ele está segurado, a caneta não escreve. Um mini menu parado mostra o deslizador e o valor, e uma bolinha na ponta mostra o tamanho do traço na cor atual.

Em **Ajustes → Caneta**, cada botão aceita ações independentes para clique e segurar: nada, borracha, próximo pincel, pincel anterior, próximo tamanho, Selecionar, desfazer ou refazer (e, ao segurar, também anel de cores e tamanho subindo/descendo a ponta). **Restaurar o padrão** volta à configuração acima.

Em outros aparelhos, os códigos padrão do Android (`KEYCODE_STYLUS_BUTTON_PRIMARY`/`SECONDARY`, API 34+) e teclas de canetas Bluetooth cujo nome contenha `"pen"` ou `"stylus"` funcionam automaticamente (`tela/BotoesCaneta`).

### Xiaomi Focus Pen no HyperOS

Os botões da Xiaomi Focus Pen chegam como teclado Bluetooth (`"Xiaomi Focus Pen Keyboard"`): o de cima manda `Page Up`, o de baixo `Page Down` e o curto `F19` (`KEYCODE_BUTTON_6`). O HyperOS segura a tecla até 0,38 s e, se o botão continuar apertado, dispara os atalhos do sistema (`Page Up` = print parcial, `Page Down` = nota rápida, `F19` = laser) em vez de entregar ao app.

Como não há ajuste na interface do sistema para desligar isso, o app ativa o modo de jogo do HyperOS (`gb_boosting = 1`) enquanto está em primeiro plano e restaura o valor anterior ao sair (`dados/ModoJogo`). Para isso, conceda a permissão uma vez por instalação via `adb` (atualizações por cima mantêm; reinstalar do zero pede de novo):

```powershell
adb shell pm grant br.caderno android.permission.WRITE_SECURE_SETTINGS
```

Sem essa permissão, o app funciona normalmente, mas segurar os botões aciona os atalhos do HyperOS (o clique rápido continua chegando ao app).

## Cópia no PC (opcional)

O app funciona **100% offline** sem nenhum servidor. A opção **Ajustes → Cópia no PC** é opcional e faz backup incremental dos cadernos para o computador na rede doméstica.

Originalmente ela conversa com um app companheiro de bandeja pessoal chamado **Hub** (externo a este repositório), mas o protocolo HTTP é mínimo e aberto: `POST /sinc/v1/parear` mais 5 rotas `/sinc/v1/acervo/meu-caderno/...`, todas documentadas em [docs/FORMATO.md](docs/FORMATO.md#sincronização-com-o-pc-fase-5). Qualquer servidor local que implemente essas rotas funciona como destino de cópia.

- **Funcionamento:** ao parear (endereço do PC + código de 6 dígitos), os cadernos são enviados automaticamente ao abrir o app, 5 s após editar e ao sair (além do botão **Sincronizar agora**). Fora de casa, o `JobScheduler` tenta novamente ao voltar ao Wi-Fi.
- **Restauração:** em outro tablet ou após reinstalar, basta parear novamente para baixar toda a árvore de cadernos e anexos.
- **Rede local apenas:** a sincronização usa HTTP simples na porta `8766` (com token no cabeçalho `Authorization: Bearer`) e foi pensada exclusivamente para a rede Wi-Fi de casa.

## Arquitetura

- `modelo/` — Kotlin puro, testado na JVM:
  - `Geometria`: retângulos, transformação afim e distâncias.
  - `IndiceEspacial`: grade de células (256 unidades).
  - `Cena`: mescla dos registros por elemento.
  - `Camadas`: camada montada dos registros `Meta` e ordem de desenho (`ChaveDesenho`).
  - `Editor`: edições e desfazer.
  - `Borracha` e `Laco`.
  - `Selecao`: caixa e alças de movimento, escala, estiramento e rotação.
  - `Posicionamento`: onde e com que tamanho entram imagens, páginas de PDF e cartões de link.
  - `Destino`: texto do destino de um link e `CartaoLink`.
  - `ExibicaoLink` e `EmbedVivo`: modos de exibição e player de cada site para o modo vivo.
  - `PreviaWeb` e `ExtratorPrevia`: prévia gravada em `Meta`, parser de HTML/oEmbed e provedores conhecidos.
  - `Arvore` e `EdicaoArvore`: pastas, cadernos, mãe efetiva, ciclos e lixeira.
- `dados/` — persistência em disco, testada na JVM:
  - `Codec`: serialização binária de registros.
  - `Repositorio`: logs *append-only*, rotação de segmentos e compactação.
  - `SessaoCaderno` e `SessaoArvore`: carga e gravação em segundo plano.
  - `Anexos`: imagens e PDFs endereçados por SHA-256.
  - `Importador`: seletor de arquivos, câmera, área de transferência e compartilhamento.
  - `BuscadorPrevia` (testado contra servidor local): busca página/oEmbed e salva imagem e ícone como anexos.
  - `MiniaturasDestino`: fotos locais dos destinos internos.
  - `ModoJogo` e `Diagnostico`: integração opcional com `gb_boosting` e log de tempos.
- `sinc/` — sincronização incremental com o PC:
  - `PlanoSinc` e `Sincronizador`: decisão por arquivo, envio em blocos de 4 MB, acréscimo de logs, download com retomada e conferência SHA-256.
  - `ClienteAcervo`: cliente HTTP do protocolo `/sinc/v1`. `ConfigSinc`: endereço, token e estado *visto*.
  - `MotorSinc`, `ControleSinc` e `TarefaSinc`: fila única no processo, gatilhos de UI e reagendamento via `JobScheduler`.
- `tela/` — Views do Android e renderização:
  - `CanvasCaderno`: entrada de caneta/dedo, ferramentas e seleção.
  - `CamadaTracos`: blocos de 1024 unidades com `RenderNode`, *culling*, composição por camada e miniaturas.
  - `Tinta`: conversão de traços para o Jetpack Ink.
  - `DesenhoLink`, `CacheMiniaturas`, `Fotografo`, `DesenhoVisor` e `VivoNoCartao`.
  - `NivelImagem` e `CacheImagens`: carregamento em dois níveis (`BitmapRegionDecoder` e `PdfRenderer`).
- `ui/` — interface em Jetpack Compose:
  - `BarraFerramentas` (4 posições: topo, flutuante, coluna esquerda ou direita) e `DialogoAjustes`.
  - `AnelDeCoresView`, `GeometriaAnel`, `GeometriaSubCores` e `TonsDeCor`.
  - `EstadoApp`, `PainelCamadas`, `GavetaArvore` e `SecaoCopiaPc`.
  - `HistoricoVisitas`, `FaixaEscolherLugar`, `DialogosLink`, `DialogoExibicaoLink`, `EspiadaLink` e `DialogoPagina`.

### Renderização e desempenho

- O canvas é uma `View` direta na janela (sem `AndroidView` do Compose) para entregar eventos da caneta sem atraso, com o traço em andamento desenhado em *front-buffer* pelo `InProgressStrokesView`.
- Os blocos de 1024×1024 unidades mantêm um `RenderNode` por camada, e camadas translúcidas são compostas com `saveLayerAlpha` no canvas já escalado (mudar a opacidade não regrava nenhum nó).
- Após um zoom grande, os blocos são regravados aos poucos (orçamento de 4 ms por quadro, do centro para fora). Abaixo de ~0,5 px por unidade, passam a usar imagens desenhadas em segundo plano com o traço simplificado (`modelo/Esboco`, `tela/DesenhoEsboco`); as miniaturas das camadas usam o mesmo esboço.
- Marcas `caderno:*` no Perfetto/systrace expõem gravação de blocos, esboços, miniaturas e gravações em disco.
- A especificação completa do formato binário e das regras de reconciliação está em [docs/FORMATO.md](docs/FORMATO.md).

## Compilar e instalar

### Requisitos

- Android 10 ou superior (`minSdk 29`) no aparelho/emulador
- JDK 17
- Android SDK com `compileSdk 36`

### Testes unitários e build debug

No Windows (PowerShell):

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

No Linux/macOS:

```bash
./gradlew testDebugUnitTest assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`.

### Build release (para uso diário no tablet)

A build `debug` roda interpretada e é bem mais lenta; para usar no tablet, compile a **release** (R8 + *Baseline Profile*). Ela é assinada com a chave padrão de `debug` intencionalmente para permitir instalação local por cima da `debug` sem perder os cadernos:

```powershell
.\gradlew.bat assembleRelease
adb install -r app\build\outputs\apk\release\app-release.apk
adb shell cmd package compile -m speed -f br.caderno
```

O último comando força a compilação AOT imediata (sem ele, o sistema aplica o perfil quando o tablet fica ocioso). Na build release, `adb shell run-as br.caderno` fica desabilitado.

## Licença

Distribuído sob a licença MIT. Veja [LICENSE](LICENSE).
