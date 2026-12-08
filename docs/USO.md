# Guia de uso

[← Voltar ao README](../README.md)

## Sumário

- [Navegação e gestos](#navegação-e-gestos)
- [Recursos](#recursos)
  - [Cadernos e pastas](#cadernos-e-pastas)
  - [Ferramentas de desenho](#ferramentas-de-desenho)
  - [Imagens e PDFs](#imagens-e-pdfs)
  - [Visualizador de PDF](#visualizador-de-pdf)
  - [Links, prévias e modo vivo](#links-prévias-e-modo-vivo)
  - [Camadas](#camadas)
  - [Interface, estilos e ajustes](#interface-estilos-e-ajustes)
- [Botões da caneta e Xiaomi Focus Pen](#botões-da-caneta-e-xiaomi-focus-pen)
  - [Xiaomi Focus Pen no HyperOS](#xiaomi-focus-pen-no-hyperos)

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
| Borracha | Apaga traços e caixas de texto na camada ativa. Tocar de novo abre a escolha entre **parcial** (o padrão; em textos os caracteres tocados ficam destacados e riscados enquanto você arrasta — sem o texto correr para debaixo da borracha — e somem ao soltar a caneta, removendo a caixa quando fica vazia) e **traço inteiro** (apaga a caixa inteira), e o tamanho. O tamanho é na tela, então não muda com o zoom. Com **Tamanho pela pressão** ligado, o tamanho escolhido é o máximo, alcançado com a mesma pressão que dá a espessura máxima da caneta (Sensível/Normal/Firme); encostando de leve, a borracha fica com 1/4 dele. Pairando, o círculo mostra o tamanho máximo. |
| Selecionar | Circule com a caneta: entra o traço, a imagem, o link ou a caixa de texto que tiver pelo menos metade dentro da volta. Arraste dentro da caixa para mover, os cantos para redimensionar (mantém a proporção), as alças no meio dos lados para esticar só na largura ou só na altura (ao longo da caixa, mesmo girada; um lado curto na tela esconde a sua, e um visualizador de PDF só tem os cantos) e a alça ↻ para girar. O cartão de link esticado não deforma: ganha a largura ou a altura e refaz o texto. Só entra o que está na camada ativa. O menu tem **Apagar**, **Duplicar**, **Cor** (muda os traços e o texto), **Camada** (leva a seleção para outra camada) e, com um link, **Exibir**. Com a seleção aberta, o dedo também arrasta a caixa e as alças e toca no menu. Tocar fora encerra e volta para a caneta. |
| Texto | Escreva com a caneta em qualquer lugar: nasce uma caixa ali e o teclado do tablet (Gboard) converte a letra em texto. Um toque com o dedo também cria uma caixa e abre o teclado. Com a caneta (ou o dedo) numa caixa que já existe, ela volta a ser editada. A caixa cresce até a largura máxima e depois quebra a linha. Enquanto edita, a barra em cima da caixa tem **B**, *I*, sublinhado e riscado, a cor (abre o anel), **A−/A+** e as listas com marcador e numerada, e ✓ para concluir. Com um trecho selecionado, os botões mudam só ele; sem seleção, B/I/U/S valem para o que vier digitado depois, e A−/A+ mudam a letra da caixa inteira (o tamanho fica guardado em dp na tela e acompanha o zoom ao criar novas caixas). Numa lista, Enter continua no próximo item, Enter num item vazio sai da lista e apagar no começo do item tira o marcador. Concluir com a caixa vazia apaga a caixa. Trocar de ferramenta, desfazer ou sair do app também conclui. Fora do modo Texto, a caixa é como uma imagem: o Selecionar move, gira e redimensiona (os cantos aumentam a letra junto), e as alças do meio dos lados mudam a largura em que o texto quebra. |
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

- **De baixo (primário):** clique liga e desliga a borracha; segurado, entra e sai do modo Texto.
- **De cima (secundário):** clique passa ao próximo dos 3 tamanhos da ponta do pincel atual (uma bolinha na ponta mostra o novo tamanho); segurado com a caneta pairando, abre o anel de cores em volta da ponta. Leve a ponta até a cor e solte o botão. Parando 0,5 s na cor, abrem as sub-cores: leve a ponta ao tom e solte o botão, ou passe a ponta no ✕ para voltar ao anel.
- **Curto (botão 3):** um clique rápido entra e sai do Selecionar. Segurado, subir ou descer a ponta muda o tamanho da ferramenta atual (pincel ou borracha). Cerca de 40 dp de movimento dobra ou divide o tamanho por 2. Enquanto ele está segurado, a caneta não escreve. Um mini menu parado mostra o deslizador e o valor, e uma bolinha na ponta mostra o tamanho do traço na cor atual.

Em **Ajustes → Caneta**, cada botão aceita ações independentes para clique e segurar: nada, borracha, próximo pincel, pincel anterior, próximo tamanho, Selecionar, Texto, desfazer ou refazer (e, ao segurar, também anel de cores e tamanho subindo/descendo a ponta). **Restaurar o padrão** volta à configuração acima.

Em outros aparelhos, os códigos padrão do Android (`KEYCODE_STYLUS_BUTTON_PRIMARY`/`SECONDARY`, API 34+) e teclas de canetas Bluetooth cujo nome contenha `"pen"` ou `"stylus"` funcionam automaticamente (`tela/BotoesCaneta`).

### Xiaomi Focus Pen no HyperOS

Os botões da Xiaomi Focus Pen chegam como teclado Bluetooth (`"Xiaomi Focus Pen Keyboard"`): o de cima manda `Page Up`, o de baixo `Page Down` e o curto `F19` (`KEYCODE_BUTTON_6`). O HyperOS segura a tecla até 0,38 s e, se o botão continuar apertado, dispara os atalhos do sistema (`Page Up` = print parcial, `Page Down` = nota rápida, `F19` = laser) em vez de entregar ao app.

Como não há ajuste na interface do sistema para desligar isso, o app ativa o modo de jogo do HyperOS (`gb_boosting = 1`) enquanto está em primeiro plano e restaura o valor anterior ao sair (`dados/ModoJogo`). Para isso, conceda a permissão uma vez por instalação via `adb` (atualizações por cima mantêm; reinstalar do zero pede de novo):

```powershell
adb shell pm grant br.caderno android.permission.WRITE_SECURE_SETTINGS
```

Sem essa permissão, o app funciona normalmente, mas segurar os botões aciona os atalhos do HyperOS (o clique rápido continua chegando ao app).
