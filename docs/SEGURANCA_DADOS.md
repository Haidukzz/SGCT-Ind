# Segurança de dados — o que é mostrado e o que fica de fora

O SGCT-Ind foi pensado para um ambiente industrial real, mas **este repositório e a
demonstração usam dados sintéticos**. A lógica é a mesma; os dados não. Os únicos valores do processo
real são parâmetros gerais e aproximados, liberados para o protótipo (tabela abaixo).

## O que é sintético

| Item | Como é gerado | Onde |
|---|---|---|
| Cabines e regras | 4 cabines; 1–2 acabamento, 3–4 zinco/intermediário; ociosas, ajudam a outra dupla | `ConfiguracaoFabrica.demonstracao()` |
| Catálogo de tintas | acabamento com códigos no padrão RAL (público) + "ZN-01", "INT-CINZA", "INT-BEGE" inventados; pesos inventados | idem |
| Parâmetros do processo (**aproximados, liberados**) | zinco 7 min, intermediário 7 min, acabamento 10 min; troca 20 min; cura 2 h; pulmão de 40 motores; ~50 motores/dia em 2 turnos | `ConfiguracaoFabrica.demonstracao()`, `ValidacaoComparativa.Parametros` |
| Horário dos turnos | 06:00–22:00 (fictício) | `ConfiguracaoFabrica` |
| Roteiros | 40% / 30% / 10% / 20% (inventados) | idem |
| Ordens do ERP | números `OP-ddHHmm-001`; operações com textos genéricos (USINAGEM, MONTAGEM, PINTAR ACABAMENTO...); cor como característica `COR_ACABAMENTO` | `ErpSimulado` |
| ERP | `ErpSimulado` (mock em memória) atrás da interface `ConsultaErp` | `ingestion-gateway/.../erp` |
| Fim da ordem (prazo) | 20% já atrasados (1 a 3 dias); demais no dia, no dia seguinte ou em 2 dias | `GeradorDadosSinteticos` |

Nenhum número de ordem, código de material, centro de trabalho, centro (planta), código de operação,
cliente, catálogo real de tintas, formato real da etiqueta / QR code, endereço do ERP, indicador real ou nome
de colaborador da empresa está no código, nos testes ou nos documentos. Telas do ERP real usadas para
entender o processo **não** entram no repositório.

## Como o sistema usaria dados reais (sem colocá-los aqui)

1. **ERP real** → uma classe `ErpCorporativoClient implements ConsultaErp`, ativada por perfil
   Spring, mantida fora deste repositório (endereço e credenciais por variável de ambiente).
2. **Layout real** (cabines, catálogo de tintas, setups, cura) → um perfil Spring separado (`application-real.yml`) fora do
   repositório, carregado por variável de ambiente. Já está no `.gitignore`.
3. **Ordens reais** → são lidas do ERP na hora da bipagem (`ConsultaErp`),
   em ambiente interno. Nunca são exportadas para arquivo no repositório.
4. **Arquivos de exportação** → se for preciso, pasta `dados-reais/` (no `.gitignore`).
5. **Anonimização para apresentações** → trocar códigos por pseudônimos com hash
   (ex.: `PRD-` + 4 primeiros caracteres de SHA-256 com segredo), arredondar tempos e
   deslocar datas. Os indicadores relativos (Δ%) continuam válidos.
6. **Credenciais** → variáveis de ambiente / Secret do Kubernetes; as do
   `docker-compose.yml` são apenas de demonstração local.

## Controle de acesso e contingência

| Item | Como funciona |
|---|---|
| Quem pode mandar comandos | Ler o painel é livre. Comandos (POST/PUT) exigem o cabeçalho `X-API-Key`. Operador: só bipagem. Gestor: bipagem, parar cabine, trocar regra, furar fila, parâmetros do balanceador. (`RegrasAcesso`, `FiltroChaveApi`) |
| Onde ficam as chaves | Variáveis de ambiente `SGCT_CHAVE_GESTOR` / `SGCT_CHAVE_OPERADOR` (no Docker, um `.env` fora do Git; no Kubernetes, o Secret `sgct-chaves`). Nunca no código. Os valores `demo-*` são só para a apresentação. |
| Comparação da chave | `MessageDigest.isEqual`: tempo igual para qualquer chave errada. |
| ERP fora do ar | A bipagem **não se perde**: a OP fica pendente com o horário real da bipagem e é reenviada sozinha quando o ERP volta (`ServicoBipagem.reprocessarPendentes`, a cada 10 s). O operador vê um aviso âmbar. |
| Limite assumido | Chave fixa por perfil (sem usuário individual nem expiração). Para produção: login corporativo (OIDC/AD) com Spring Security e HTTPS. |

## Frase para a banca
> "A lógica de sequenciamento e balanceamento é exatamente a que roda com dados reais.
> Para esta apresentação, substituí a fonte de dados por um gerador sintético com
> distribuições parecidas, porque os dados da fábrica são confidenciais. O ERP entra por
> uma interface (`ConsultaErp`): hoje a implementação é um simulador; na fábrica seria a
> integração real, sem mudar nada no resto do sistema."
