# Requisitos, user stories e fluxos de negócio

## Usuários

| Perfil | Onde usa | O que precisa |
|---|---|---|
| **Sequenciador** | Tablet na entrada da pintura | Saber para qual cabine levar cada motor que chega |
| **Operador de cabine** | TV do setor, a 3–8 m | Saber o que pintar agora, o próximo motor e quando trocar a tinta |
| **Preparador de tinta** | TV do setor | Saber qual tinta preparar, para qual cabine e quando |
| **Gestor / PCP** | TV do setor (Comandos) e API | Priorizar motores, parar cabines, escolher a regra, acompanhar indicadores |

## Requisitos funcionais

| ID | Requisito | Onde está |
|---|---|---|
| RF01 | Registrar a chegada do motor pela leitura da etiqueta da OP (leitor USB, câmera ou digitação) | `BipagemController`, `bipagem.html` |
| RF02 | Consultar a ordem no ERP e extrair só as camadas de pintura ainda não confirmadas (zinco, intermediário, acabamento), a cor e o fim da ordem | `InterpretadorOrdem`, `ConsultaErp` |
| RF03 | Recusar OP repetida, desconhecida ou mal formatada, com mensagem que diz o que fazer | `ValidadorMotor`, `ServicoBipagem` |
| RF04 | Guardar a bipagem quando o ERP estiver fora do ar e reenviá-la sozinha quando ele voltar, com o horário original | `ServicoBipagem`, `ReenvioPendentes` |
| RF05 | Encaminhar cada camada à fila da cabine do grupo certo (1–2 acabamento; 3–4 zinco e intermediário) | `Sequenciador`, `MotorSequenciamento` |
| RF06 | Ordenar cada fila pela prioridade P<sub>j</sub> (atraso, tempo de pintura e custo de troca) ou por outra regra escolhida (ATCS, EDD, SPT, FIFO, Manual) | `IndicePrioridadePj`, `regras/` |
| RF07 | Antes de trocar a tinta, comparar as próximas pinturas com e sem a troca e escolher a de menor custo | `AnaliseTroca` |
| RF08 | Respeitar a cura de 2 h entre camadas do mesmo motor | `MotorSequenciamento.liberarCuras` |
| RF09 | Mover motores para a cabine irmã quando uma cabine estiver sobrecarregada ou parada (transbordo) | `BalanceadorCarga`, `load-balancer-worker` |
| RF10 | Permitir que uma cabine livre ajude a outra dupla só quando o atraso evitado compensar as duas trocas | `AnaliseTroca.ganhoDaAjuda` |
| RF11 | Permitir ao gestor passar um motor na frente de todos (urgente) e desfazer | `PUT /api/motores/{op}/urgente/{ligado}` |
| RF12 | Permitir ao gestor parar e liberar cabines | `POST /api/postos/{id}/parar` · `/liberar` |
| RF13 | Respeitar as pausas do turno (nenhuma camada nova começa durante a pausa) | `CalendarioTurnos` |
| RF14 | Mostrar em tempo real, numa TV, o que cada cabine pinta, o próximo motor, as próximas trocas, o pulmão e os atrasados | `telemetry-dashboard`, `app.js` |
| RF15 | Mostrar cada decisão do sistema em linguagem simples | Eventos `TROCA_VANTAJOSA`, `TRANSBORDO_APLICADO`… |
| RF16 | Registrar o histórico de camadas e transbordos e recuperar o estado após reinício | `historico_etapa`, `recuperarEstado` |
| RF17 | Comparar as regras numa simulação com teste estatístico | `ValidacaoComparativa`, `GET /api/validacao/tabela` |
| RF18 | Listar os motores que estão no pulmão, com hora de entrada, onde está cada um (fila, pintando, cura) e camadas feitas, com busca pela OP | `MotorSequenciamento.montarPulmao`, `pulmao.js` |

## Requisitos não funcionais

| ID | Requisito | Como é atendido |
|---|---|---|
| RNF01 | A bipagem não pode depender do Engine estar no ar | Kafka entre Gateway e Engine; consumidor idempotente |
| RNF02 | A TV deve atualizar em até 5 s e reconectar sozinha | WebSocket com reenvio do último estado; reconexão a cada 2 s |
| RNF03 | Legível de 3 a 8 m; contraste mínimo 4,5:1 (WCAG 2.1 AA) | Fontes condensadas grandes, cores do padrão de sinalização |
| RNF04 | Horário de Brasília, qualquer que seja o fuso do servidor | `RelogioFabrica` (America/Sao_Paulo) |
| RNF05 | Comandos protegidos por chave; leitura livre; a chave é digitada em campo de senha (escondida) | `FiltroChaveApi`, `acesso.js` |
| RNF06 | Nenhum dado real da empresa no repositório | Dados sintéticos — ver [SEGURANCA_DADOS.md](SEGURANCA_DADOS.md) |
| RNF07 | Esquema do banco versionado | Flyway, `ddl-auto: validate` |
| RNF08 | Monitoramento do processo e dos serviços | Prometheus + Grafana — ver [OBSERVABILIDADE.md](OBSERVABILIDADE.md) |

## User stories

- **US01 — Sequenciador:** como sequenciador, quero bipar a etiqueta do motor e ver em letras grandes para qual cabine levá-lo, para não precisar consultar ninguém. *Aceite:* a tela mostra cabine, posição na fila, atraso e camadas; emite bipe de sucesso. (RF01, RF02, RF05)
- **US02 — Sequenciador:** como sequenciador, quero saber na hora quando bipei um motor repetido e onde ele já está, para não colocá-lo duas vezes na fila. *Aceite:* resposta 409 com a cabine e a posição. (RF03)
- **US03 — Sequenciador:** como sequenciador, quero continuar bipando mesmo com o ERP fora do ar, para não parar a linha. *Aceite:* a bipagem fica "guardada" e entra na fila sozinha quando o ERP volta. (RF04)
- **US04 — Operador:** como operador de cabine, quero ver o que pintar agora e o próximo motor, para não perder tempo entre uma peça e outra. (RF14)
- **US05 — Preparador:** como preparador de tinta, quero ver as próximas trocas de cada cabine e quanto falta, para deixar a tinta pronta antes. *Aceite:* "Preparar" aparece com 15 min ou menos. (RF14)
- **US06 — Gestor:** como gestor, quero passar um motor urgente na frente usando o número curto da TV, para atender um pedido do cliente. (RF11)
- **US07 — Gestor:** como gestor, quero parar uma cabine e ver a fila dela passar para a irmã, para manter a produção durante uma manutenção. (RF09, RF12)
- **US08 — Gestor:** como gestor, quero entender por que o sistema mudou a ordem da fila, para confiar na decisão. (RF07, RF15)
- **US09 — PCP:** como PCP, quero comparar a regra do sistema com o sequenciamento manual, para decidir se vale adotá-la. (RF17)
- **US10 — Sequenciador e gestor:** como sequenciador, quero ver quais motores estão no pulmão e onde está cada um, para saber se a OP 005, por exemplo, já entrou e em que cabine vai ser pintada. *Aceite:* a lista mostra entrada, situação, camada e progresso, e acha a OP pelo número curto. (RF18)

## Fluxos de negócio completos

O Playbook pede ao menos três; o sistema tem quatro, todos demonstráveis pela interface.

1. **Chegada e sequenciamento do motor:** bipagem → consulta ao ERP → camadas → fila da cabine → pintura → cura → próxima camada → motor concluído.
2. **Intervenção do gestor:** marcar urgente ou parar cabine → filas recalculadas → transbordo para a cabine irmã → TV atualizada → decisão explicada no rodapé.
3. **Contingência do ERP:** ERP fora do ar → bipagem guardada → ERP volta → reenvio automático com o horário original → motor entra na fila.
4. **Balanceamento de carga:** cabine sobrecarregada (L<sub>i</sub> > μ + kσ) → Load Balancer decide → Engine valida e aplica → histórico registrado.
