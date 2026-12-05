# Meu caderno

App Android de anotações à mão com caneta, em Kotlin + Jetpack Ink. Alvo: Xiaomi Pad 7 com a caneta da Xiaomi.

- **Caneta** desenha. **Dedo** arrasta a tela (1 dedo) e dá zoom (pinça com 2).
- Um dedo que encosta com a caneta encostada, ou até 0,4 s depois de a caneta ser vista (encostada ou pairando), conta como palma e é ignorado.
- No emulador, o mouse desenha como se fosse caneta e a roda do mouse dá zoom.

O formato dos arquivos e a sincronização com o PC estão em [docs/FORMATO.md](docs/FORMATO.md).

## Fase 1: canvas infinito

Por enquanto há um caderno só (a árvore de arquivos é a fase 2). Ele é salvo traço a traço e reaberto onde parou.

### Ferramentas

| Ferramenta | Como funciona |
|---|---|
| Caneta, Marcador, Marca-texto, Lápis | **Caneta:** pressão na espessura (Sensível/Normal/Firme). **Marcador:** espessura fixa. **Marca-texto:** translúcido e sempre por baixo da tinta. **Lápis:** fino, com a pressão na opacidade. |
| Espessura | Três atalhos por pincel. Tocar no atalho já escolhido abre o deslizador, e na caneta e no lápis também a sensibilidade. |
| Cor | Abre o anel com 8 cores rápidas. O botãozinho de arco-íris (ou descer a ponta abaixo do anel) abre a roda de cores. Arrastar uma cor da roda até um espaço do anel substitui aquela cor. **Sub-cores:** parar 0,5 s numa cor do anel (com a ponta pairando ou o dedo encostado) escurece o resto e mostra 7 tons dela num arco, do mais claro ao mais escuro, com um ✕ embaixo. O tom escolhido substitui aquela cor no anel. Pelo toque: toque no tom, ou arraste o dedo até ele e solte; o ✕ (ou tocar fora) volta ao anel. |
| Borracha | Tocar de novo abre a escolha entre **traço inteiro** e **parcial**, e o tamanho. O tamanho é na tela, então não muda com o zoom. |
| Selecionar | Circule traços com a caneta: entra quem tem pelo menos metade do traço dentro da volta. Arraste dentro da caixa para mover, os cantos para redimensionar (mantém a proporção) e a alça ↻ para girar. O menu tem **Apagar**, **Duplicar** e **Cor**. Tocar fora encerra e volta para a caneta. |
| Desfazer / Refazer | Botões na barra. O histórico vale enquanto o app está aberto. |
| ⋮ | Fundo do caderno (pontos, linhas, quadriculado, liso), Centralizar, Ajustes. |

**Botões da caneta:**
- **De baixo:** liga e desliga a borracha.
- **De cima:** segurado com a caneta pairando, abre o anel de cores em volta da ponta. Leve a ponta até a cor e solte o botão. Parando 0,5 s na cor, abrem as sub-cores: leve a ponta ao tom e solte o botão, ou passe a ponta no ✕ para voltar ao anel.
- **Curto (botão 3):** um clique rápido entra e sai do Selecionar. Segurado, subir ou descer a ponta muda o tamanho da ferramenta atual (pincel ou borracha). Cerca de 40 dp de movimento dobra ou divide o tamanho por 2. Enquanto ele está segurado, a caneta não escreve. Um mini menu parado mostra o deslizador e o valor, e uma bolinha na ponta mostra o tamanho do traço na cor atual.
- Em **Ajustes** dá para inverter os botões de cima e de baixo.

**Xiaomi Focus Pen no HyperOS:** os botões chegam como teclado Bluetooth ("Xiaomi Focus Pen Keyboard"): o de cima manda Page Up, o de baixo Page Down e o curto F19 (laser, que o sistema sempre consome). O HyperOS segura a tecla até 0,38 s e, se o botão continuar apertado, dispara os atalhos dele (Page Up = print parcial, Page Down = nota rápida) em vez de entregar ao app. Não há ajuste na interface para desligar isso; os atalhos só param com o modo de jogo ativo (`gb_boosting=1`). Por isso o app liga o modo de jogo enquanto está na frente e devolve o valor anterior ao sair (`dados/ModoJogo`). Para isso ele precisa de uma permissão que só o adb concede, uma vez por instalação (vale para as atualizações; reinstalar do zero pede de novo):

```powershell
adb shell pm grant br.caderno android.permission.WRITE_SECURE_SETTINGS
```

Sem a permissão o app funciona igual, mas segurar os botões vira print parcial e nota rápida; clique rápido chega ao app de qualquer jeito.

**Ajustes:** posição da barra (topo, flutuante arrastável pela alça ⠿, coluna à esquerda ou à direita), inverter os botões da caneta e modo diagnóstico.

**Modo diagnóstico:** mostra na barra:
- a pressão;
- as amostras por segundo;
- os toques de palma ignorados;
- o zoom;
- os traços (no total e na tela);
- o tempo de desenho do quadro;
- o estado dos botões da caneta e a última tecla recebida.

Tem também o botão **Gerar 2000 traços de teste**, para medir a fluidez. Esses traços se apagam com um Desfazer.

### Como o código está dividido

- `modelo/`: Kotlin puro, testado na JVM.
  - `Geometria`: retângulos, transformação afim e distâncias.
  - `IndiceEspacial`: grade de células.
  - `Cena`: mescla dos registros por elemento.
  - `Editor`: edições e desfazer.
  - `Borracha` e `Laco`.
  - `Selecao`: as alças.
- `dados/`: o formato em disco, também testado na JVM.
  - `Codec`: um registro em bytes.
  - `Repositorio`: logs, segmentos e compactação.
  - `SessaoCaderno`: carrega e grava em segundo plano.
- `tela/`: Views do Android.
  - `CanvasCaderno`: entrada da caneta, ferramentas e seleção.
  - `CamadaTracos`: desenho por blocos com `RenderNode` e culling.
  - `Tinta`: conversão para o Jetpack Ink.
- `ui/`:
  - Barra em Compose, nas 3 posições (`BarraFerramentas`), e diálogo de ajustes.
  - Anel e roda de cores (`AnelDeCoresView`, com a geometria em `GeometriaAnel`).
  - `EstadoApp`: ferramentas e preferências.
- O canvas é uma View comum direto na janela, sem `AndroidView` do Compose, para a caneta chegar sem atraso. O traço em andamento é desenhado em front-buffer pelo `InProgressStrokesView`.

## Compilar e testar

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`.
