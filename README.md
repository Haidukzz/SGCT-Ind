<div align="center">

# SGCT-Ind

**Sequenciamento e balanceamento de carga das cabines de pintura de motores**

Decide o que cada cabine pinta em seguida e mostra isso numa TV no chão de fábrica, em tempo real.

[![CI](https://github.com/Haidukzz/SGCT-Ind/actions/workflows/ci.yml/badge.svg)](https://github.com/Haidukzz/SGCT-Ind/actions/workflows/ci.yml)
![AWS](https://img.shields.io/badge/AWS-EC2-FF9900?logo=amazonwebservices&logoColor=white)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=Haidukzz_SGCT-Ind&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Haidukzz_SGCT-Ind)
[![Cobertura](https://sonarcloud.io/api/project_badges/measure?project=Haidukzz_SGCT-Ind&metric=coverage)](https://sonarcloud.io/summary/new_code?id=Haidukzz_SGCT-Ind)
[![Licença MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-blue)](LICENSE)
![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 3.3](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-3.8-231F20?logo=apachekafka&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Kubernetes](https://img.shields.io/badge/Kubernetes-manifests-326CE5?logo=kubernetes&logoColor=white)

TCC · Engenharia de Software · Católica SC · [📖 Wiki](https://github.com/Haidukzz/SGCT-Ind/wiki)

<img src="docs/img/demo.gif" alt="Painel de TV do setor de pintura em funcionamento (dados fictícios)" width="900">

</div>

> **Todos os dados deste repositório são sintéticos.** OPs, materiais, cores, prazos e textos de operação são fictícios.
> Só os parâmetros gerais do processo (tempos, troca, cura, pulmão e demanda) são valores aproximados, liberados para o protótipo.
> Veja [docs/SEGURANCA_DADOS.md](docs/SEGURANCA_DADOS.md).

---

## O problema

No setor de pintura, **trocar a tinta de uma cabine leva 20 minutos e pintar um acabamento leva 10**. Seguir só a data
de entrega faz a cabine trocar de tinta o tempo todo. O SGCT-Ind atende primeiro quem está atrasado, mas agrupa motores
da mesma tinta quando isso compensa, e equilibra a carga entre as cabines.

## Resultados

**Em produção.** A versão integrada ao ERP da empresa elevou as entregas no prazo de **cerca de 88%**
(sequenciamento manual) para **cerca de 93%** com o SGCT-Ind, um ganho de **5 pontos percentuais**.
Os dados reais não são publicados; este repositório usa dados sintéticos.

**Na simulação** (1 200 motores, 30 repetições, 50 motores/dia), comparada ao sequenciamento manual com o teste de Wilcoxon pareado:

| Indicador | Manual | SGCT-Ind | Diferença |
|---|---:|---:|---:|
| Trocas de tinta | 1 851 | 1 232 | **−33%** |
| Custo (atraso ponderado + trocas) | 122 | 93 | **−24%** |
| Capacidade antes de o pulmão lotar | ~80/dia | ~90/dia | **+13%** |
| Entregas no prazo (cenário sintético, folgado) | 97,0% | 97,1% | igual |

A heurística fica a 2,7%–7,0% do ótimo exato (branch and bound) em instâncias de 6 a 9 motores.
Detalhes em [docs/RESULTADOS_VALIDACAO.md](docs/RESULTADOS_VALIDACAO.md).

## Telas

<table>
<tr>
<td width="62%"><img src="docs/img/painel-tv.png" alt="Painel de TV"></td>
<td width="38%"><img src="docs/img/sequenciador.png" alt="Tela do sequenciador"></td>
</tr>
<tr>
<td><b>TV do setor</b> — uma coluna por cabine: o que pinta agora, o próximo, a sequência de cores, o pulmão,
os atrasados e as próximas trocas de tinta para o preparador.</td>
<td><b>Sequenciador</b> — bipa a etiqueta da OP e a tela diz para qual cabine levar o motor e em que posição.</td>
</tr>
</table>

## Como funciona

```mermaid
flowchart LR
    S([Sequenciador<br/>bipa a OP]) --> G[Ingestion Gateway<br/>:8081]
    G <--> E[(ERP simulado)]
    G -- ops-recebidas --> K{{Kafka}}
    K --> C[Core Scheduling Engine<br/>:8082<br/>filas das cabines]
    C <--> DB[(PostgreSQL)]
    C -- estado-fabrica --> K
    K --> L[Load Balancer Worker<br/>:8083]
    L -- transbordos --> K
    K --> T[Telemetry Dashboard<br/>:8084]
    T -- WebSocket --> TV([TV do setor])
```

1. O sequenciador **bipa a etiqueta** do motor. O Gateway consulta a ordem no ERP e extrai as camadas de pintura que faltam.
2. O Engine calcula a **prioridade** de cada camada (índice P<sub>j</sub>: atraso, tempo de pintura e custo de troca) e monta a fila de cada cabine.
3. Antes de trocar a tinta, a **análise de troca** compara as próximas 4 pinturas com e sem a troca e escolhe a de menor custo.
4. O Load Balancer **move motores entre cabines irmãs** quando uma fica sobrecarregada (L<sub>i</sub> > μ + kσ) ou para.
5. O Dashboard envia o estado à **TV por WebSocket**, no horário de Brasília.

| Módulo | Papel |
|---|---|
| `scheduling-core` | Algoritmos em **Java puro**: prioridade, análise de troca, balanceamento, simulação e ótimo exato |
| `sgct-common` | Mensagens do Kafka e controle de acesso por chave |
| `ingestion-gateway` | Bipagem, ERP simulado e contingência com o ERP fora do ar |
| `core-scheduling-engine` | Filas das cabines, cura entre camadas, persistência (Flyway) |
| `load-balancer-worker` | Transbordo entre cabines |
| `telemetry-dashboard` | WebSocket, TV do setor e tela do sequenciador |

## Acesse online

O sistema roda na AWS com dados sintéticos e é atualizado automaticamente a cada versão aprovada na CI.

| Tela | Endereço |
|---|---|
| TV do setor | http://3.18.141.82:8084 |
| Sequenciador | http://3.18.141.82:8084/bipagem.html |
| Etiquetas da prensagem (simulação dos motores chegando) | http://3.18.141.82:8084/etiquetas.html |
| Monitoramento (Grafana) | http://3.18.141.82:3000 |
| Vídeo de demonstração (1 min) | http://3.18.141.82:8084/demo.mp4 |

Como foi montado: [docs/DEPLOY.md](docs/DEPLOY.md#7-produção-na-aws).

## Como rodar

Requisito: [Docker Desktop](https://www.docker.com/products/docker-desktop/).

```bash
cp .env.example .env        # troque as chaves (o .env não vai para o Git)
docker compose up --build
```

| Tela | Endereço |
|---|---|
| TV do setor | http://localhost:8084 |
| Sequenciador | http://localhost:8084/bipagem.html |
| Etiquetas da prensagem (simulação) | http://localhost:8084/etiquetas.html |
| Monitoramento (Grafana) | http://localhost:3000 |
| Métricas e alertas (Prometheus) | http://localhost:9090 |

O sistema segue o **horário de Brasília em tempo real**. Para uma demonstração acelerada (cada 2 s = 5 min de fábrica):

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build
```

<details>
<summary><b>Roteiro de demonstração</b></summary>

1. Em **Etiquetas da prensagem**, clique **Chegar 5 motores**. No **Sequenciador**, bipe uma etiqueta (câmera no QR code ou digite a OP): a tela diz para qual cabine levar o motor, e a etiqueta passa a "já bipado".
   Também funciona com leitor USB (ele digita a OP e aperta Enter) ou com a câmera do tablet.
2. Na TV, abra **Comandos** (canto inferior direito ou tecla **C**) para parar e liberar cabines,
   ligar ou desligar a análise de troca e passar um motor na frente (basta o número curto da TV, ex.: `051`).
   Em **Demonstração**, use **Avançar 15 min / 1 h / 4 h** para adiantar o relógio e ver as cabines terminando e começando as próximas.
3. **Pulmão:** clique em **Ver motores no pulmão** (TV) ou no pulmão do topo (sequenciador) para ver cada motor
   que está no setor: hora de entrada, onde está (fila, pintando ou em cura) e quantas camadas já fez.
   Dá para procurar pelo número curto da OP (ex.: `005`).
4. **Contingência:** se o ERP estiver fora do ar, a bipagem fica guardada e entra na fila sozinha quando ele volta,
   com o horário da bipagem original (sem nenhuma ação do operador).
5. **Pausas do turno:** variável `SGCT_PAUSAS` (ex.: `10:00-10:15,12:30-13:30`).

</details>

<details>
<summary><b>Chave de acesso</b></summary>

Ler o painel é livre. Comandos exigem o cabeçalho `X-API-Key`; na tela, a chave é pedida numa janela com campo de
senha (os caracteres aparecem escondidos) e fica guardada só naquela aba. As chaves de demonstração são `demo-gestor` e
`demo-operador`. Para trocar, copie `.env.example` para `.env` (fora do Git) e altere os valores.

```bash
curl -X PUT -H "X-API-Key: demo-gestor" localhost:8082/api/regra/ATCS
```

</details>

<details>
<summary><b>Testes</b></summary>

```bash
mvn verify                                   # unitários + controladores + integração + cobertura (JaCoCo)
mvn -pl scheduling-core test                 # só os algoritmos
mvn -q -pl scheduling-core compile exec:java # validação comparativa no terminal
```

- **Unitários** (`scheduling-core`): regras, análise de troca, balanceador, ótimo exato, simulador.
- **Controladores** (`@WebMvcTest`): códigos HTTP da bipagem (202/400/404/409) e dos comandos.
- **Integração** (Testcontainers): sobe PostgreSQL e Kafka reais e confere o caminho de um motor até o banco.
- **Cobertura:** relatório em `<módulo>/target/site/jacoco/index.html`; na CI, também no SonarCloud.

</details>

<details>
<summary><b>API</b></summary>

| Método | URL | O que faz |
|---|---|---|
| POST | `:8081/api/bipagem` `{"codigo":"OP-..."}` | Bipagem: consulta o ERP e publica no Kafka |
| GET  | `:8081/api/bipagem/pendentes` | Bipagens guardadas com o ERP fora do ar |
| POST | `:8081/api/erp-simulado/motores?quantidade=5` | Cria motores fictícios |
| POST | `:8081/api/erp-simulado/queda/{true\|false}` | Derruba ou religa o ERP simulado |
| GET  | `:8082/api/estado` | Filas, cura, atrasados e indicadores |
| POST | `:8082/api/postos/{CABINE-0x}/parar` · `/liberar` | Parada de cabine |
| PUT  | `:8082/api/regra/{PJ\|ATCS\|EDD\|MANUAL\|FIFO\|SPT}` | Regra de prioridade (a tela usa só a Pj; as outras servem de comparação na simulação) |
| POST | `:8082/api/tempo/avancar?minutos=60` | Demonstração: adianta o relógio da fábrica (1 a 480 min) |
| PUT  | `:8082/api/analise-troca/{true\|false}` | Liga ou desliga a análise de troca |
| PUT  | `:8082/api/motores/{op}/urgente/{true\|false}` | Passa o motor na frente (ou desfaz) |
| GET/PUT | `:8083/api/parametros` | Parâmetros do transbordo (k, margem…) |

</details>

<details>
<summary><b>Kubernetes</b></summary>

Manifestos em [`k8s/`](k8s/): namespace, PostgreSQL, Kafka, os 4 serviços e autoescala do Gateway.

```bash
docker compose build
kind load docker-image sgct-ind/ingestion-gateway:1.0.0 sgct-ind/core-scheduling-engine:1.0.0 \
  sgct-ind/load-balancer-worker:1.0.0 sgct-ind/telemetry-dashboard:1.0.0
kubectl apply -f k8s/
```

</details>

## Documentação

A documentação completa está na **[Wiki](https://github.com/Haidukzz/SGCT-Ind/wiki)**; os mesmos textos ficam em `docs/`.

| Documento | Conteúdo |
|---|---|
| [REQUISITOS.md](docs/REQUISITOS.md) | Requisitos funcionais e não funcionais, user stories, fluxos de negócio |
| [C4.md](docs/C4.md) | Diagramas C4: contexto, contêineres e componentes |
| [ARQUITETURA.md](docs/ARQUITETURA.md) | Microsserviços, modelo de dados, padrões, concorrência |
| [DECISOES.md](docs/DECISOES.md) | Decisões técnicas e trade-offs |
| [DEPLOY.md](docs/DEPLOY.md) | Instruções de deploy, configuração e rollback |
| [OBSERVABILIDADE.md](docs/OBSERVABILIDADE.md) | Métricas, painel do Grafana e alertas |
| [FORMALIZACAO.md](docs/FORMALIZACAO.md) | Modelo matemático, classificação do problema, regras Pj e ATCS |
| [RESULTADOS_VALIDACAO.md](docs/RESULTADOS_VALIDACAO.md) | Calibração, teste estatístico, sensibilidade, distância ao ótimo |
| [AVALIACAO_USUARIOS.md](docs/AVALIACAO_USUARIOS.md) | Protocolos de avaliação com usuários |
| [SEGURANCA_DADOS.md](docs/SEGURANCA_DADOS.md) | O que é sintético, controle de acesso, contingência (LGPD) |

---

<div align="center">
<sub>Desenvolvido por <a href="https://github.com/Haidukzz">Gustavo</a> · Licença <a href="LICENSE">MIT</a></sub>
</div>
