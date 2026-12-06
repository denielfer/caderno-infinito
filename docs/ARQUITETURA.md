# Arquitetura

[← Voltar ao README](../README.md)

## Pacotes e módulos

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
  - `TextoRico`: conteúdo de uma caixa de texto (texto, trechos de formatação e itens de lista).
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
  - `DesenhoTexto` (spans e `StaticLayout` das caixas de texto, com cache por elemento) e `EdicaoTexto` (o `EditText` posto sobre a caixa enquanto ela é editada: listas, estilos pendentes e escrita à mão delegada pela caneta no Android 14+).
  - `NivelImagem` e `CacheImagens`: carregamento em dois níveis (`BitmapRegionDecoder` e `PdfRenderer`).
- `ui/` — interface em Jetpack Compose:
  - `BarraFerramentas` (4 posições: topo, flutuante, coluna esquerda ou direita) e `DialogoAjustes`.
  - `AnelDeCoresView`, `GeometriaAnel`, `GeometriaSubCores` e `TonsDeCor`.
  - `EstadoApp`, `PainelCamadas`, `GavetaArvore` e `SecaoCopiaPc`.
  - `BarraFormatoTexto`: barra de negrito, cor, tamanho e listas da caixa em edição.
  - `HistoricoVisitas`, `FaixaEscolherLugar`, `DialogosLink`, `DialogoExibicaoLink`, `EspiadaLink` e `DialogoPagina`.

## Renderização e desempenho

- O canvas é uma `View` direta na janela (sem `AndroidView` do Compose) para entregar eventos da caneta sem atraso, com o traço em andamento desenhado em *front-buffer* pelo `InProgressStrokesView`.
- Os blocos de 1024×1024 unidades mantêm um `RenderNode` por camada, e camadas translúcidas são compostas com `saveLayerAlpha` no canvas já escalado (mudar a opacidade não regrava nenhum nó).
- Após um zoom grande, os blocos são regravados aos poucos (orçamento de 4 ms por quadro, do centro para fora). Abaixo de ~0,5 px por unidade, passam a usar imagens desenhadas em segundo plano com o traço simplificado (`modelo/Esboco`, `tela/DesenhoEsboco`); as miniaturas das camadas usam o mesmo esboço.
- Marcas `caderno:*` no Perfetto/systrace expõem gravação de blocos, esboços, miniaturas e gravações em disco.
- A especificação completa do formato binário e das regras de reconciliação está em [FORMATO.md](FORMATO.md).
