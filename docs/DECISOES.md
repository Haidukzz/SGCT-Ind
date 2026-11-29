# Decisões técnicas

Registro das principais decisões de arquitetura (formato ADR resumido): o contexto, a escolha e o que se aceitou em troca.

| # | Decisão | Por quê | Custo aceito |
|---|---|---|---|
| D01 | **Microsserviços** (Gateway, Engine, Load Balancer, Dashboard) | Ritmos e riscos diferentes: a bipagem precisa continuar com o sequenciamento fora; o balanceamento pode ser desligado sem parar a fábrica; a TV pode ter várias instâncias | Mais infraestrutura (Kafka, 4 imagens). Para uma única linha, um monólito modular também serviria |
| D02 | **Apache Kafka** entre os serviços | Desacopla quem recebe a bipagem de quem decide a fila; a OP fica gravada e o Engine lê quando voltar | Entrega "pelo menos uma vez": o Engine precisa ser idempotente (ignora OP já conhecida) |
| D03 | Chave da mensagem = **OP** | Mensagens da mesma OP caem na mesma partição e chegam em ordem | — |
| D04 | **Algoritmo em Java puro** (`scheduling-core`), sem Spring | O mesmo código roda no Engine e na simulação; testes rápidos, sem banco nem Kafka | — |
| D05 | Prioridade **P<sub>j</sub>** + **análise de troca** com horizonte 4 e λ = 2 | Troca de 20 min é maior que a pintura de 10 min; o Pj sozinho não enxerga a troca de volta. Parâmetros calibrados em sementes separadas das de teste | Heurística: fica a 2,7–7,0% do ótimo exato em instâncias pequenas |
| D06 | **Ajuda entre duplas só quando compensa** | A ajuda sempre ligada custava duas trocas e derrubava o ganho para ~5% | Algumas cabines ficam ociosas de propósito |
| D07 | **Estado das filas em memória** no Engine, com **uma réplica** | Recalcula a cada evento em microssegundos; um único dono evita decisões conflitantes | Ponto único: se o Engine cair, a TV para de atualizar até ele voltar e recuperar o estado do banco |
| D08 | O **Load Balancer só decide**; quem aplica é o Engine | Um único serviço altera as filas, dentro do mesmo lock; comandos atrasados são revalidados e ignorados | Uma ida e volta pelo Kafka |
| D09 | **`ReentrantLock`** em vez de `synchronized` | O Engine usa virtual threads do Java 21; `synchronized` prende a virtual thread à thread do sistema | — |
| D10 | **PostgreSQL + Flyway**, `ddl-auto: validate` | Esquema versionado junto com o código; restrição `CHECK` no status; nada de alteração automática do Hibernate | Toda mudança de tabela exige uma migração nova |
| D11 | **WebSocket** para a TV | O servidor empurra cada mudança; a TV recebe o último estado ao conectar e reconecta sozinha | Precisa limitar sessões lentas (`ConcurrentWebSocketSessionDecorator`) |
| D12 | **HTML/CSS/JS puros** nas telas | Duas telas de função única (TV e tablet): sem etapa de build nem dependências; fontes embutidas para funcionar sem internet | Se o sistema crescer para muitas telas, um framework passa a valer a pena |
| D13 | **Chave de API** por perfil (gestor, operador) | Proporcional a um protótipo em rede interna; comparação em tempo constante (`MessageDigest.isEqual`) | Sem identidade individual; em produção: HTTPS + OAuth2/OIDC |
| D14 | **Horário de Brasília** fixo (America/Sao_Paulo), modo real por padrão e modo acelerado para demonstração | O chão de fábrica trabalha no horário local; o servidor pode estar em UTC | Em tempo real, a demonstração mostra pouca mudança; por isso existe o modo acelerado |
| D15 | **Dados sintéticos** e **ERP simulado** | O sistema real roda internamente na empresa parceira e seus dados não podem ser publicados | A validação é por simulação; o "Manual" é modelado |
| D16 | **Produção numa EC2 com Docker Compose** (antes: só execução local) | O sistema real é interno à empresa; a versão com dados sintéticos pode ser pública. Compose reaproveita a mesma definição do ambiente local | Uma instância só, sem alta disponibilidade. Ver [DEPLOY.md](DEPLOY.md) |
| D17 | **Prometheus + Grafana** para monitoramento | Ferramentas abertas, preferidas no Playbook; mostram o processo (pulmão, atrasados, trocas) e a saúde dos serviços | Mais dois contêineres |
| D18 | **SonarCloud + JaCoCo** na CI | Análise estática e cobertura a cada push, visíveis para qualquer avaliador | Depende do segredo `SONAR_TOKEN` no GitHub |
| D19 | **CORS só para o painel** (lista em `SGCT_CORS_ORIGENS`, nunca `*`) | Com `*`, qualquer site aberto no navegador da fábrica poderia chamar a API; apontado pelo SonarCloud | Abrir o painel por outro endereço (ex.: IP da TV) exige incluí-lo na lista |
| D20 | **CD por GitHub Actions + AWS Systems Manager**, imagens no GHCR | Sem SSH (vetado no Playbook) e sem porta 22 aberta; a imagem testada é a mesma que vai para produção. O GitHub entra com um usuário IAM que só pode mandar comando para a instância do SGCT, porque esta conta AWS não permite criar provedor OIDC | Chave de acesso de longa duração guardada como segredo no GitHub; o ideal seria OIDC (o workflow já aceita, basta definir `AWS_ROLE_ARN`) |
