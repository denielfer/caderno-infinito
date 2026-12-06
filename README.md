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

## Documentação

- [Guia de uso](docs/USO.md) — gestos, cadernos e pastas, ferramentas de desenho, imagens e PDFs, visualizador de PDF, links/prévias/modo vivo, camadas, ajustes e botões da caneta / Xiaomi Focus Pen.
- [Arquitetura](docs/ARQUITETURA.md) — organização dos pacotes (`modelo/`, `dados/`, `sinc/`, `tela/`, `ui/`), renderização em `RenderNode` e marcas de desempenho.
- [Formato e sincronização](docs/FORMATO.md) — formato binário dos logs, regras de reconciliação sem conflitos e protocolo HTTP `/sinc/v1`.

## Cópia no PC (opcional)

O app funciona **100% offline** sem nenhum servidor. A opção **Ajustes → Cópia no PC** é opcional e faz backup incremental dos cadernos para o computador na rede doméstica.

Originalmente ela conversa com um app companheiro de bandeja pessoal chamado **Hub** (externo a este repositório), mas o protocolo HTTP é mínimo e aberto: `POST /sinc/v1/parear` mais 5 rotas `/sinc/v1/acervo/meu-caderno/...`, todas documentadas em [docs/FORMATO.md](docs/FORMATO.md#sincronização-com-o-pc-fase-5). Qualquer servidor local que implemente essas rotas funciona como destino de cópia.

- **Funcionamento:** ao parear (endereço do PC + código de 6 dígitos), os cadernos são enviados automaticamente ao abrir o app, 5 s após editar e ao sair (além do botão **Sincronizar agora**). Fora de casa, o `JobScheduler` tenta novamente ao voltar ao Wi-Fi.
- **Restauração:** em outro tablet ou após reinstalar, basta parear novamente para baixar toda a árvore de cadernos e anexos.
- **Rede local apenas:** a sincronização usa HTTP simples na porta `8766` (com token no cabeçalho `Authorization: Bearer`) e foi pensada exclusivamente para a rede Wi-Fi de casa.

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

### Permissão opcional para Xiaomi Focus Pen (HyperOS)

No HyperOS, segurar os botões da Xiaomi Focus Pen dispara atalhos do sistema por padrão. Para permitir que o app ative o modo de jogo (`gb_boosting = 1`) enquanto está em primeiro plano e receba os apertos longos, conceda uma vez por instalação:

```powershell
adb shell pm grant br.caderno android.permission.WRITE_SECURE_SETTINGS
```

Veja os detalhes e ações configuráveis em [docs/USO.md](docs/USO.md#xiaomi-focus-pen-no-hyperos).

## Licença

Distribuído sob a licença MIT. Veja [LICENSE](LICENSE).
