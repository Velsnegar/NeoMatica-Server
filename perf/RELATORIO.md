# NeoMatica-Server 1.1.0: relatório de desempenho

Versão antiga: 1.0.0 (`21fb4c0`). Versão nova: branch `perf/otimizacao`. O `main` não foi alterado.

Cenário: `Montanha.litematic`, 301 × 145 × 286 = 12.482.470 posições, 6.650.236 blocos, 348 blocos com dados e 174 entidades. Sem Create e AE2, 72.565 blocos dela não existem e viram ar, nas duas versões.

## 1. Resumo

| Meta | Resultado | Situação |
|---|---|---|
| FPS médio e 1% pior ≥ 30, distância 8 | pior situação: 340 de média, 117 no 1% pior | cumprida |
| Idem, distância 16 | 164 e 72 | cumprida |
| Idem, com Sodium, distância 8 | 713 e 259 | cumprida |
| Idem, com Sodium, Iris e shader, distância 8 | 158 e 88 | cumprida |
| Nenhum quadro > 100 ms ao carregar, mover, girar, espelhar, mudar camada ou trocar bloco | maior: 44 ms (antes: 1759 ms) | cumprida |
| MSPT p95 ≤ 45 ms imprimindo | 50 centrais a 64/s: 3,4 ms. Montanha sem jogador perto: 4 a 8 ms | cumprida |
| Mod ≤ 10 ms por tick somando as centrais | 50 centrais: p95 1,3 ms | cumprida |
| Nenhum bloqueio > 50 ms na thread principal ao carregar, salvar ou enviar | jogo: até 44 ms; servidor ao salvar: até 7,3 ms | cumprida |
| Memória não cresce após 10 ciclos de carregar e descarregar | 615 → 618 MB (distância 8), 609 → 610 MB (distância 16) | cumprida |

Ressalvas:

- **Impressão criativa:** ao terminar a montanha há um tick de 574 a 701 ms, uma vez (seção 6).
- O servidor medido era dedicado, mas no mesmo PC e quase sempre sem jogadores.
- Os FPS deste resumo são da última medição, feita com o PC mais lento: até sem esquema o jogo rendeu cerca de 30% menos que nas outras. Havia um papel de parede animado rodando, mas não confirmei que era a causa. A comparação da seção 3 usa medições em condições iguais.

## 2. Ambiente e como reproduzir

Ryzen 7 5700X (8 núcleos, 16 threads), RTX 4060, 31,9 GB de RAM, Windows 11, plano de energia Equilibrado. Minecraft 1.21.1, NeoForge 21.1.268, Java 21, `-Xmx4G`, janela de 1920 × 1061, distância de renderização 12, V-Sync desligado. O "1% pior" é a média do 1% de quadros mais lentos.

1. Copiar `Montanha.litematic` (não publicada) para a pasta de esquemas do jogo ou servidor de teste, em `perf/raw/client` ou `perf/raw/server`. O jogo precisa de um mundo plano chamado `T`.
2. Servidor: variável de ambiente `QB` e `./gradlew -I perf/bench/bench.init.gradle runServer`. Valores: `load`, `many`, `cables` (com `NC=8000`), `slice`, `mont` (com `KEEP=1`), `tail`, `soak`, `old1` e `old2`.
3. Jogo: variável `QA` e `./gradlew -I perf/bench/bench.init.gradle runClient`. Valores: `AF8` e `AF16` (FPS e ações), `AF9` (arquivos ruins, telas, envio, salvar), `AF7` (graveto e armações), `AF5` (30 minutos), `AF4` (entrar e sair), `AF2` (impressão criativa), `AF1` (transparência e troca de dimensão).
4. Os números saem no log com `QB>` e `QA PERF`. Os cronômetros do mod só ligam com `-Dneomatica.perf=true`.

`perf/bench` não entra no .jar. As suítes funcionais dessa pasta dependem de mundos e arquivos de teste não publicados. Foram usados cronômetros próprios e JFR. O spark foi baixado, mas não chegou a ser usado, e o JMH também não: os testes acima cobriram o mesmo.

## 3. Antes → depois

### FPS da prévia (média / 1% pior)

| Situação | Distância 8 | Distância 16 |
|---|---|---|
| Parado fora | 366 / 81 → 612 / 220 | 119 / 35 → 218 / 88 |
| Parado dentro | 325 / 147 → 562 / 195 | 237 / 77 → 340 / 140 |
| Girando | 331 / 173 → 619 / 274 | 232 / 119 → 427 / 144 |
| Voando a 20 blocos/s | 348 / 75 → 597 / 204 | 282 / 73 → 424 / 130 |
| Volta completa montada em | 7,2 → 5,2 s | 9,2 → 5,4 s |

Com shader, distância 8: parado fora 105 / 39 → 198 / 95; girando 105 / 66 → 161 / 88. Memória alocada por quadro: cerca de 500 → 140 KB. As imagens da prévia antiga e da nova diferem de forma visível em no máximo 0,07% dos pixels com blocos opacos e 0,5% com transparência.

### Quadro mais longo de cada ação, em ms

| Ação | Antes (dist. 8) | Depois (dist. 8) | Depois (dist. 16) |
|---|---|---|---|
| Carregar | 40 | 22 a 44 | 32 a 39 |
| Posicionar | 18 | 22 a 30 | 18 a 20 |
| Mover 1 bloco | 21 | 12 a 14 | 18 |
| Girar | 308 | 22 a 28 | 23 a 30 |
| Espelhar em X | 283 | 16 a 20 | 15 a 19 |
| Virar de cabeça para baixo | 1759 | 23 a 28 | 31 a 35 |
| Desvirar | 965 | 22 a 28 | 24 a 28 |
| Trocar a pedra | 1380 | 22 a 34 | 28 a 33 |
| Desfazer a troca | 1104 | 22 a 30 | 29 a 35 |
| Mudar camada | 9 a 14 | 2 a 20 | 7 a 15 |
| Abrir a lista de materiais | 80 | 34 a 92 | 52 |
| Listar 600 arquivos (tempo) | 73 | 4 a 5 | |

Faixas: menor e maior valor entre as medições. Posicionar ficou igual ou um pouco mais lento, dentro da meta.

### Servidor

| Medida | Antes | Depois |
|---|---|---|
| 8000 cabos parados: mod por tick (média / máx.) | 0,90 / 27,9 ms | 0,09 / 8,0 ms |
| 8000 cabos e 1000 baús, item no último espaço, 64/s: mod por tick (média) | 4,51 ms | 1,10 ms |
| Buscar o item nesse caso | 462 µs | 4 a 15 µs |
| 1000 cabos e 200 baús, mesmo caso: mod por tick (média) | 2,99 ms | 0,51 ms |
| Cabo distante mudando a cada tick, 11 centrais: mod por tick (média) | 17,0 ms | 0,13 ms |
| 50 centrais a 64/s: mod por tick (média / p95) | 0,62 / 0,92 ms | 0,84 / 1,29 ms |
| Montanha inteira: tempo somado da central | 32,6 s | 23,1 s |
| Colocar um bloco (média) | 4,7 µs | 3,3 µs |
| Salvar 200 × 111 × 186: thread do servidor parada | a cópia toda | 1,4 a 7,3 ms de 48 a 105 ms |

50 centrais simples ficaram 0,2 ms por tick **mais caras**, longe do limite de 10 ms. A cópia antiga ao salvar não foi cronometrada separadamente.

### Velocidade de impressão

Igual: 63,8 a 64,2 blocos/s por central com 1, 5, 10 e 50 centrais, nas duas versões. Se as centrais juntas passarem de 8 ms num tick, elas esperam e depois recuperam até 1 segundo de atraso.

### Resultado impresso

- Recorte de 80 × 145 × 80 (502.269 blocos): idêntico.
- Montanha inteira, quatro impressões: antiga × antiga difere em 2 de 12.482.470 posições, nova × nova em 7, antiga × nova em 7 a 14. São sempre água ou lava correndo e cascalho caindo, que variam a cada impressão.

## 4. Problemas encontrados

| Gravidade | Problema | Arquivo | Correção | Commit |
|---|---|---|---|---|
| Alta | Girar, espelhar, virar e trocar blocos travavam o jogo até 1,8 s | `client/Placement.java` | Trabalho em outra thread, uma mudança por vez; esquemas pequenos continuam imediatos | `c54bd89` |
| Alta | Central sozinha podia soltar o próprio chunk e parar | `station/StationBlockEntity.java` | Nunca solta o próprio chunk nem os da rede | `1a47a5b` |
| Alta | Malhas montadas na thread de desenho, 6 ms por quadro | `client/render/SchematicRenderer.java`, `client/render/MeshBuild.java`, `client/render/MeshView.java` | Outras threads montam a partir de uma cópia; a de desenho só envia, até 3 ms | `c54bd89` |
| Média | 5 ms de limite para cada central | `station/Stations.java` | 8 ms para todas juntas, divididos entre elas | `b4dcdc2` |
| Média | Qualquer cabo mudado refazia a rede de todas as centrais | `station/CableNetwork.java` | Só a rede tocada, em partes quando é grande | `b4dcdc2` |
| Média | Cada bloco procurava em todos os baús | `station/CableNetwork.java` | Começa onde achou da última vez | `b4dcdc2` |
| Média | Lista de seções filtrada e ordenada a cada quadro | `client/render/SchematicRenderer.java` | Só quando a câmera anda o suficiente | `c54bd89` |
| Média | Salvar copiava bloco a bloco na thread do servidor | `schematic/WorldCapture.java` | Copia seções inteiras; o resto em outra thread | `1133f3b` |
| Média | Sair do mundo com a prévia sendo montada segurava o mundo antigo na memória. Defeito introduzido e corrigido neste branch | `client/render/SchematicRenderer.java` | Descarta o que termina depois da saída | `2ebc33d` |
| Baixa | Primeira impressão após ligar o servidor perdia cerca de 50 ms criando o jogador falso | `station/StationContent.java` | Criado ao ligar | `1a47a5b` |
| Baixa | Lista de arquivos lia cada arquivo três vezes; busca de blocos recalculava semelhança | `client/gui/LoadScreen.java`, `client/gui/BlockPickerScreen.java` | Uma leitura; um cálculo por bloco | `059fc18` |

Tentado e desfeito por não dar ganho: pedir 24 chunks antes da hora (64,0 contra 63,7 blocos/s).

## 5. Matriz

A = aprovado, C = corrigido, NT = não testado, NA = não se aplica. Onde está "por leitura", o código foi lido, não medido.

### 5.1 Carregar, converter e salvar

| Item | Resultado |
|---|---|
| Leitura, descompressão e NBT fora da thread principal | A: 0,8 a 2,2 s em outra thread; quadro mais longo 22 a 44 ms |
| DataFixer por estado da paleta | A, por leitura |
| `.litematic`: bits, tamanho negativo, várias regiões | A: testes unitários dos formatos |
| Blocos desconhecidos e tela de trocas | A: 72.565 blocos viram ar com aviso; tela com quadro mais longo de 50 a 59 ms. Testado com 338 estados, não 485 |
| Passos na thread principal após carregar | A: incluídos no quadro mais longo |
| Cópias e pico de memória | A: 1083 MB alocados na leitura, 141 MB mantidos |
| Lista com centenas de arquivos | C: 73 → 4 a 5 ms com 600 arquivos |
| Salvar: captura, blocos com dados, entidades, escrita | C: servidor parado até 7,3 ms; 0 blocos errados, 9 de 9 blocos com dados |
| Arquivo cortado, com lixo ou com tamanho falso | A: recusado com erro; quadro mais longo 6 a 55 ms |
| Trocar de arquivo no meio; sair do mundo no meio | A / C: troca funciona; a saída segurava memória, corrigido |
| Limite de 3.000.000 de blocos ao salvar | Só relatado: a Montanha não pode ser salva. Não alterei o limite |

### 5.2 Prévia

| Item | Resultado |
|---|---|
| Tempo de montagem por seção | A: 1 a 3 ms de média, p95 até 5,4 ms, máx. 16 ms, em outra thread |
| Montagem em outra thread, envio na de desenho | C: envio p95 de 0,03 a 0,4 ms |
| Faces internas removidas | A, por leitura |
| Chamadas de desenho e agrupamento | A: desenho médio de 0,5 a 1 ms por quadro. Sem oclusão entre seções: não foi necessária para a meta |
| Recorte, distância e ordenação | C: só quando a câmera anda |
| Transparência desligada (padrão) | A: todas as outras medições de FPS foram assim |
| Transparência ligada, 50% | C: distância 8, parado fora 263 / 54 → 522 / 147; girando 230 / 88 → 357 / 117 |
| Destaques refeitos só na seção mudada | A: seção e vizinhas |
| Muitas mudanças de bloco seguidas | A: impressão criativa da montanha com a prévia ligada; ainda há 1 a 2 quadros acima de 100 ms (máx. 114), fora das ações da meta |
| Voo rápido | A: 20 blocos/s |
| Mover, girar, espelhar | C: mover reaproveita as malhas; girar e espelhar remontam em outra thread |
| Troca rápida de camadas | A |
| Blocos com dados (348) e entidades (174) | A: incluídos nas medições; custo não isolado. A prévia não desenha entidades |
| Água (79 mil) e modelos pesados de mods | A para água; NT para mods |
| Memória nativa e de vídeo liberada | A / C: nenhum objeto do mod sobra ao sair do mundo. Ir ao Nether e voltar: a prévia é descartada e montada de novo, sem erro |
| Alocação por quadro | C: cerca de 500 → 140 KB |
| Várias armações de impressão | A: 1, 10 e 50 na tela dão 1333, 688 e 188 FPS |
| Graveto, seleção de face e HUD | A: 640 a 656 FPS com o graveto, 670 sem |

### 5.3 Central

| Item | Resultado |
|---|---|
| 1, 5, 10 e 50 centrais | A: mod p95 de 0,6 a 1,3 ms |
| Parada, pausada, sem combustível, sem material, obstruída (50) | A: servidor p95 de 1,6 a 2,4 ms, quase igual ao servidor vazio (2,0 ms) |
| Ordem de impressão e de limpeza, 12,5 M posições | A: 0,1 a 0,3 s em outra thread, 26 MB |
| Custo por bloco | C: 4,7 → 3,3 µs |
| Modos de substituição, limpeza e pular | A: suítes funcionais. Milhões de blocos já prontos para pular: NT |
| Luz, vizinhos, fluidos e gravidade | A: ver resultado impresso |
| Salvamento automático e reinício no meio | A: mundo da 1.0.0 com impressão pausada abre igual na 1.1.0 e termina; 1728 blocos no baú, 1728 no mundo |
| Chunks forçados soltos | A: suítes funcionais; em 30 min, 66 chunks, estável |
| Combustível, fornalhas e Blaze Burner | A: suítes, 13 tipos de fornalha |
| Engate do Create parado, variando, sobrecarregado | A: suítes HITCH1 e HITCH2 |

### 5.4 Cabos e baús

| Item | Resultado |
|---|---|
| 16, 1.024 e 8.192 cabos | C para 1.000 e 8.000; 3 e 4 cabos nas suítes |
| 1, 200 e 1.000 baús | C |
| Baús duplos | A: suítes |
| Material em falta | C: 0,85 → 0,08 ms por tick com 1000 baús |
| Inventários grandes de mods e redes de armazenamento | NT: depende do modpack |
| Chunk descarregado na rede | A, por leitura: baú descarregado é ignorado |
| Cabos mudando sem parar | C: 17,0 → 0,13 ms |
| Consultas da tela limitadas | A, por leitura |

### 5.5 Rede

| Item | Resultado |
|---|---|
| Tamanho e quantidade de pacotes | A: Montanha = 860 KB em 29 partes; limite de 32 MiB, folga de 39 vezes |
| Leitura fora da thread principal | A: envio até a impressão começar, 1,8 a 2,1 s, sem quadro acima de 19 ms |
| Vários jogadores enviando juntos | NT com dois jogos. Por leitura: um envio por jogador, preparo em fila |
| Desconectar no meio e envio abandonado | A, por leitura: some quando o jogador sai. Até lá ocupa no máximo 32 MiB por jogador |
| Estado e armação só para quem precisa | A, por leitura |
| Pacotes maliciosos ou repetidos | A, por leitura: menu, distância, tamanho, volume e permissão são verificados |
| Compatibilidade entre versões | A: jogo 1.1.0 em servidor 1.0.0 funciona; os pacotes não mudaram |

### 5.6 Telas e entrada

| Item | Resultado |
|---|---|
| Contagem de materiais | C: em partes de 5 ms; 34 a 92 ms ao abrir pela primeira vez |
| Busca de blocos | A: 45 FPS no 1% pior no jogo sem mods. Com 100+ mods: NT |
| Trabalho por quadro nas telas | A: tela da central 284 a 367 FPS |
| Handlers sem nada carregado | A, por leitura: só verificam teclas |
| Arquivos na thread principal | A: `JsonStore` grava arquivos pequenos na thread do jogo. Não medido; não alterado |

### 5.7 Concorrência, vazamentos e ambiente

| Item | Resultado |
|---|---|
| Corridas e cancelamento | A: cinco mudanças seguidas, descarregar e sair do mundo no meio |
| Mapas estáticos limpos | A |
| 10 entradas e saídas do mundo | A: nenhum objeto do mod sobra. O jogo cresce 13 MB por entrada **sem usar o mod** (rede do Netty) e cerca de 3 MB a mais com esquema (`EncoderCache` do Minecraft, com teto) |
| Servidor dedicado sem classes do cliente | A |
| Integrado / LAN | A / NT |
| Com e sem Create | A |
| Modpack 100+ | NT: combinado para depois |
| Sodium / Iris + shader | A / A |
| Embeddium | NT |
| `-Xmx` 4 GB / 8 GB | A / A |
| 2 horas seguidas | Feito com 30 min: servidor 374 → 368 MB; jogo estável em 668 a 670 MB nas rodadas sem trocar de mundo. Um vazamento muito lento poderia escapar |

Na sessão de 30 min do jogo houve quadros de até 1064 ms enquanto outros quatro testes disputavam o PC. Sozinho, isso não se repetiu.

### Velocidade de impressão (só informação)

Com os valores padrão, a Montanha leva 28,9 h a 64 blocos/s e 38,5 dias a 2 blocos/s, e gasta cerca de 83 mil carvões. A central atinge a velocidade configurada; não há gargalo do mod até 64/s.

## 6. O que falta e depende de você

1. **Decisão: água no fim da impressão criativa.** Enquanto a impressão criativa trabalha, o tempo do mundo para. Quando volta, o Minecraft atualiza toda a água de uma vez: 574 a 701 ms, uma vez, só no modo criativo de um jogador. Espalhar isso em vários ticks pode mudar por onde a água corre, por isso não alterei.
2. **Limite de 3 milhões de blocos ao salvar.** Se quiser salvar algo como a Montanha, é preciso medir a memória antes de aumentar.
3. **Baldes vazios.** Se nenhum baú da rede aceitar o balde devolvido, ele cai no chão ao lado da central, como antes. Com um armazenamento que não aceita devolução foram 78.987 baldes na Montanha, e os itens no chão pesam no servidor.

### Roteiro para testar

1. Jogo normal, com o seu mundo: carregar a Montanha, girar, espelhar, virar e trocar um bloco. O jogo não deve travar; a mudança aparece em 1 a 3 segundos.
2. Dois jogadores no servidor, cada um com uma central, clicando em Imprimir ao mesmo tempo. As duas devem começar.
3. Durante um envio, um dos dois sai do servidor. A central dele deve continuar livre.
4. Abrir o mundo em LAN, com um amigo imprimindo.
5. Com o modpack definido: 30 minutos de uso e `/spark profiler` com a central ligada ao armazenamento do pack.

## 7. Testes

- Novo teste unitário: `WorldCaptureTest`, da cópia do mundo ao salvar.
- Novo banco de medições: `perf/bench`.
- Repetidos na versão nova, sem falhas: testes unitários e suítes funcionais ERASE 30, NEW1 28, NEW2 43, NEW3 22, STATION 58, WET 14, ATTACK1 13, HITCH1 31, HITCH2 27, IRON 117, trocas 1802 e espelhamento 468.
