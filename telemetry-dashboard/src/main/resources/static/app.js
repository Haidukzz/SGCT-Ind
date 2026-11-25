/*
 * TV do plano de pintura do SGCT-Ind (JavaScript puro, sem bibliotecas: funciona offline).
 *
 * Fluxo:
 *  1. busca /api/config para saber os endereços do Gateway, Engine e Balancer;
 *  2. abre um WebSocket em /ws/telemetria e recebe envelopes {tipo, dados};
 *  3. redesenha a tela a cada ESTADO e mostra no rodapé a última decisão do sistema.
 *
 * Quem lê e o quê:
 *  - gestor passando: só a faixa do topo ("Tudo em ordem" ou o problema, em palavras);
 *  - operador da cabine: a SUA coluna — tinta na pistola, o que vem a seguir, se precisa trocar;
 *  - sequenciador: o pulmão (vagas) e os atrasados, no trilho da direita;
 *  - preparador de tinta: "Próximas trocas de tinta" (o que preparar e para quando), no trilho da direita.
 */
(() => {
    let urls = {};
    let estado = null;          // última fotografia do Engine
    let pausado = false;        // usado pela reprodução (replay)
    let conectado = false;
    const decisoes = [];        // últimas decisões do sistema

    const $ = (id) => document.getElementById(id);
    const REPLAY = window.__REPLAY === true;

    // Eventos que viram "decisão" no rodapé (o resto é detalhe demais para a TV)
    const DECISOES = ["TROCA_VANTAJOSA", "TROCA_ANALISADA", "AJUDA", "TRANSBORDO_APLICADO", "URGENTE", "PULMAO_CHEIO",
                      "POSTO_PARADO", "POSTO_LIBERADO", "REGRA_ALTERADA"];
    const NOMES_REGRA = { PJ: "Pj", ATCS: "ATCS", EDD: "EDD", MANUAL: "Manual", FIFO: "FIFO", SPT: "SPT" };

    // ------------------------------------------------------------------ conexão
    function conectar() {
        const protocolo = location.protocol === "https:" ? "wss" : "ws";
        const ws = new WebSocket(`${protocolo}://${location.host}/ws/telemetria`);
        ws.onopen = () => { conectado = true; $("conexao").className = "conexao on"; desenhar(); };
        ws.onclose = () => {
            conectado = false;
            $("conexao").className = "conexao off";
            desenharFaixa();
            setTimeout(conectar, 2000);
        };
        ws.onmessage = (e) => tratar(JSON.parse(e.data));
    }

    /** Fuso da fábrica: a TV mostra o horário de Brasília mesmo se o computador estiver em outro fuso. */
    const FUSO = "America/Sao_Paulo";

    function tratar(msg) {
        if (msg.tipo === "ESTADO") { estado = msg.dados; desenhar(); }
        else if (msg.tipo === "EVENTO" && DECISOES.includes(msg.dados.tipo)) registrarDecisao(msg.dados);
    }

    // ------------------------------------------------------------------ desenho
    function desenhar() {
        if (!estado || pausado) return;
        desenharRelogio();
        $("regra").textContent = `Regra ${NOMES_REGRA[estado.regra] || estado.regra}` +
            (estado.analiseTroca ? " com análise de troca" : "");
        if (!REPLAY && document.activeElement !== $("sel-regra")) $("sel-regra").value = estado.regra;
        if (!REPLAY) $("chk-troca").checked = estado.analiseTroca;

        desenharFaixa();
        $("cabines").replaceChildren(...estado.postos.map(colunaCabine));
        desenharPulmao();
        desenharTrocas();
        desenharAtrasados();
        desenharResumo();
        desenharBotoesParada();
    }

    /**
     * Faixa do topo: lista de exceções em palavras, da mais grave para a mais leve.
     * Vermelho se houver problema, amarelo se só atenção, verde se tudo certo.
     */
    function desenharFaixa() {
        const faixa = $("faixa"), msg = $("faixa-msg");
        if (!estado) { faixa.className = "faixa neutra"; msg.textContent = "Conectando ao sistema…"; return; }
        if (!conectado && !REPLAY) {
            faixa.className = "faixa problema";
            msg.replaceChildren(item("Sem conexão com o sistema. A tela pode estar desatualizada."));
            return;
        }
        const problemas = [], atencao = [];
        const paradas = estado.postos.filter(p => p.parado).map(p => nomeCabine(p.id));
        if (paradas.length) problemas.push(`${juntar(paradas)} ${paradas.length > 1 ? "paradas" : "parada"}`);
        const ocup = estado.indicadores.wip, cap = estado.capacidadePulmao || 0;
        if (cap && ocup >= cap) problemas.push(`Pulmão cheio: ${ocup} de ${cap}`);
        else if (cap && ocup >= 0.8 * cap) atencao.push(`Pulmão quase cheio: ${ocup} de ${cap}`);
        if (estado.pausa) atencao.push(`${estado.pausa}: ninguém começa camada nova`);
        estado.postos.forEach(p => {
            if (p.emExecucao && p.emExecucao.urgente) atencao.push(`Urgente na ${nomeCabine(p.id)}`);
        });

        if (problemas.length) faixa.className = "faixa problema";
        else if (atencao.length) faixa.className = "faixa atencao";
        else faixa.className = "faixa";
        const itens = [...problemas, ...atencao];
        msg.replaceChildren(...(itens.length ? itens : ["Tudo em ordem"]).map(item));
    }

    function situacao(p) {
        if (p.parado) return ["parada", "Parada"];
        if (!p.emExecucao && estado.pausa) return ["pausa", "Pausa do turno"];
        if (!p.emExecucao) return ["livre", p.fila.length ? "Aguardando cura" : "Livre"];
        if (p.emExecucao.ajuda) return ["ajuda", p.grupo === "ACABAMENTO" ? "Ajudando no fundo" : "Ajudando no acabamento"];
        if (p.emSetup) return ["troca", "Trocando a tinta"];
        return ["pintando", "Pintando"];
    }

    function colunaCabine(p) {
        const [classe, texto] = situacao(p);
        const c = el("article", "cabine " + classe);
        const topo = el("header", "cab-topo");
        topo.append(el("div", "nome", nomeCabine(p.id)),
                    el("div", "papel", p.grupo === "ACABAMENTO" ? "Acabamento" : "Zinco e intermediário"),
                    el("div", "estado", texto));
        const corpo = el("div", "cab-corpo");
        corpo.append(blocoAgora(p, classe), blocoProximo(p), blocoDepois(p));
        const rod = el("footer", "cab-rodape");
        rod.innerHTML = p.fila.length
            ? `Fila <b>${p.fila.length}</b> · <b>${duracao(p.carga)}</b> de trabalho`
            : "Fila vazia";
        c.append(topo, corpo, rod);
        return c;
    }

    /** Agora: a tinta na pistola como amostra grande; parada e pausa viram faixas de segurança. */
    function blocoAgora(p, classe) {
        const b = el("section", "agora");
        const e = p.emExecucao;
        if (p.parado) { b.append(el("div", "faixas-seguranca", "Cabine parada")); return b; }
        if (!e) {
            if (classe === "pausa") { b.append(el("div", "faixas-seguranca pausa", "Pausa")); return b; }
            const vazia = el("div", "amostra vazia");
            vazia.append(el("div", "cor", p.tintaAtual ? `Livre · última tinta ${p.tintaAtual}` : "Livre"));
            b.append(vazia);
            return b;
        }
        b.append(sgctAmostra(e.tinta));
        const m = el("div", "motor");
        const op = el("div", "op", curto(e.op));
        const s = seloMotor(e);
        if (s) op.append(s);
        m.append(op, el("div", "detalhe", `${SGCT_CAMADAS[e.camada]}${e.ajuda ? " (ajudando a outra dupla)" : ""}`));
        const total = Math.max(1, e.fimPrevistoMin - e.inicioPrevistoMin);
        const feito = Math.min(1, Math.max(0, (estado.minutoFabrica - e.inicioPrevistoMin) / total));
        const barra = el("div", "barra"), preench = el("div");
        preench.style.width = Math.round(feito * 100) + "%";
        barra.append(preench);
        m.append(barra, el("div", "falta", p.emSetup
            ? `Troca de tinta · pronto em ${duracao(p.restanteExecucaoMin)}`
            : `Pronto em ${duracao(p.restanteExecucaoMin)}`));
        b.append(m);
        return b;
    }

    /** Próximo: o que o operador prepara agora. Se pedir troca, diz para qual tinta. */
    function blocoProximo(p) {
        const b = el("section", "proximo");
        b.append(el("div", "rotulo", "Próximo"));
        const i = p.fila[0];
        if (!i) { b.append(el("div", "vazio-fila", "Nada na fila desta cabine")); return b; }
        const linha = el("div", "proximo-linha");
        const info = el("div");
        const op = el("div", "op", curto(i.op));
        const s = seloMotor(i);
        if (s) op.append(s);
        info.append(op, el("div", "detalhe", SGCT_CAMADAS[i.camada]));
        linha.append(sgctAmostra(i.tinta), info);
        b.append(linha);
        b.append(i.setupMin > 0
            ? el("div", "trocar", `Trocar para ${i.tinta} · ${i.setupMin} min`)
            : el("div", "mesma", "Mesma tinta, sem troca"));
        return b;
    }

    /**
     * Depois: só a sequência de cores. Motores seguidos com a mesma tinta viram um bloco "7003 ×3":
     * o operador vê de relance quanto tempo vai pintar sem trocar.
     */
    function blocoDepois(p) {
        const b = el("section", "depois-bloco");
        const resto = p.fila.slice(1);
        if (!resto.length) return b;
        b.append(el("div", "rotulo", "Depois"));
        const blocos = [];
        resto.forEach(i => {
            const ult = blocos[blocos.length - 1];
            if (ult && ult.tinta === i.tinta) ult.itens.push(i);
            else blocos.push({ tinta: i.tinta, itens: [i] });
        });
        const lista = el("div", "depois");
        blocos.slice(0, 3).forEach(bl => {
            const urgente = bl.itens.some(i => i.urgente), atrasado = bl.itens.some(i => i.diasAtrasoMotor > 0);
            const it = el("div", "item" + (urgente ? " urgente" : atrasado ? " atrasado" : ""));
            it.title = bl.itens.map(i => `${curto(i.op)} · ${SGCT_CAMADAS[i.camada]}`).join("\n");
            it.append(sgctAmostra(bl.tinta, "mini"), el("span", null, bl.tinta));
            if (bl.itens.length > 1) it.append(el("span", "vezes", `×${bl.itens.length}`));
            lista.append(it);
        });
        const restantes = blocos.slice(3).reduce((n, bl) => n + bl.itens.length, 0);
        if (restantes) lista.append(el("span", "mais", `+${restantes}`));
        b.append(lista);
        return b;
    }

    /** Só quem pede atenção ganha selo: urgente, atrasado ou vence hoje. Em dia = sem selo. */
    function seloMotor(item) {
        if (item.urgente) return el("span", "selo urgente", "Urgente");
        const dias = item.diasAtrasoMotor;
        if (dias > 0) return el("span", "selo atrasado", `+${sgctDias(dias)} d`);
        const mesmoDia = Math.floor(item.entregaMotorMin / 1440) === Math.floor(estado.minutoFabrica / 1440);
        if (mesmoDia) return el("span", "selo hoje", "Hoje");
        return null;
    }

    /** Pulmão: uma vaga por motor, para o tamanho do problema ser visível sem ler o número. */
    function desenharPulmao() {
        const ocup = estado.indicadores.wip, cap = estado.capacidadePulmao || 40;
        $("pulmao-ocup").textContent = ocup;
        $("pulmao-cap").textContent = cap;
        const bloco = $("pulmao");
        bloco.className = "bloco pulmao" + (ocup >= cap ? " cheio" : ocup >= 0.8 * cap ? " atencao" : "");
        const vagas = $("vagas");
        if (vagas.childElementCount !== cap) vagas.replaceChildren(...Array.from({ length: cap }, () => el("i")));
        [...vagas.children].forEach((v, k) => v.classList.toggle("ocupada", k < ocup));
        $("pulmao-txt").textContent = ocup >= cap
            ? "Lotado. Segure a vinda de motores da prensagem."
            : ocup >= 0.8 * cap
                ? `Restam ${cap - ocup} vagas.`
                : `${cap - ocup} vagas livres.`;
    }

    /**
     * Próximas trocas de tinta, da mais próxima para a mais distante: o preparador mistura a tinta
     * enquanto a cabine ainda pinta, e a troca na cabine fica só com a limpeza e o engate.
     * O horário vem do plano do Engine (inicioPrevistoMin = início da troca).
     */
    function proximasTrocas() {
        const lista = [];
        estado.postos.forEach(p => {
            if (p.parado) return;
            const e = p.emExecucao;
            if (e && p.emSetup) { lista.push({ cabine: p.id, tinta: e.tinta, emMin: 0, agora: true }); return; }
            let tinta = e ? e.tinta : p.tintaAtual;
            for (const i of p.fila) {
                if (i.tinta !== tinta) {
                    lista.push({ cabine: p.id, tinta: i.tinta, emMin: Math.max(0, i.inicioPrevistoMin - estado.minutoFabrica) });
                    return;
                }
                tinta = i.tinta;
            }
        });
        return lista.sort((a, b) => a.emMin - b.emMin);
    }

    function desenharTrocas() {
        const lista = proximasTrocas();
        if (!lista.length) {
            $("trocas").replaceChildren(el("li", "nada", "Nenhuma troca na fila"));
            return;
        }
        $("trocas").replaceChildren(...lista.slice(0, 4).map(t => {
            const li = el("li", t.agora ? "trocando" : t.emMin <= 15 ? "preparar" : "");
            const info = el("div");
            info.append(el("div", "tinta", t.tinta), el("div", "onde", nomeCabine(t.cabine)));
            li.append(sgctAmostra(t.tinta, "mini"), info,
                el("span", "quando", t.agora ? "Trocando" : t.emMin <= 15 ? `Preparar · ${duracao(t.emMin)}` : `em ${duracao(t.emMin)}`));
            return li;
        }));
    }

    function desenharAtrasados() {
        const n = estado.indicadores.atrasadosAgora;
        $("atrasados-num").textContent = n;
        $("atrasados").closest(".bloco").classList.toggle("tem", n > 0);
        if (!estado.atrasados.length) {
            $("atrasados").replaceChildren(el("li", "nada", "Nenhum motor atrasado no setor"));
            return;
        }
        $("atrasados").replaceChildren(...estado.atrasados.slice(0, 3).map(a => {
            const li = el("li");
            const info = el("div");
            info.append(el("div", "op", curto(a.op)), el("div", "onde", `${SGCT_CAMADAS[a.camada]} · ${onde(a.local)}`));
            li.append(el("span", "dias", `+${sgctDias(a.diasAtraso)} d`), info);
            return li;
        }));
    }

    function desenharResumo() {
        const ind = estado.indicadores;
        $("otd").textContent = ind.concluidos ? Math.round(ind.otd * 100) + "%" : "—";
        $("pintados").textContent = ind.concluidosHoje;
        $("cura").textContent = ind.emCura;
        const prox = estado.emCura.reduce((m, c) => Math.min(m, c.liberaNoMinuto), Infinity);
        $("cura-txt").textContent = "em cura";
        $("cura-txt").title = isFinite(prox) ? `o próximo libera em ${duracao(Math.max(0, prox - estado.minutoFabrica))}` : "";
    }

    function registrarDecisao(ev) {
        decisoes.unshift(ev);
        decisoes.length = Math.min(decisoes.length, 6);
        const d = decisoes[0];
        const txt = $("decisao");
        txt.replaceChildren();
        txt.append(el("b", null, hora(d.instanteFabrica) + "  "), document.createTextNode(textoDecisao(d)));
    }

    function textoDecisao(d) {
        const cab = d.postoId ? nomeCabine(d.postoId) : "";
        switch (d.tipo) {
            case "TROCA_VANTAJOSA": {
                const m = /pintar (\S+) \(([^,)]+).*?antes de (\S+) \(([^,)]+).*?evita (\d+) min/.exec(d.descricao || "");
                return m ? `${cab} pintou ${curto(m[1])} (mesma tinta, ${m[2]}) antes de ${curto(m[3])} (${m[4]}) e evitou ${m[5]} min de troca.`
                         : `${cab} aproveitou a tinta e evitou uma troca.`;
            }
            case "TROCA_ANALISADA": return `${cab} manteve ${curto(d.op)} primeiro: o atraso dele pesa mais que a troca.`;
            case "AJUDA": return `${cab} estava livre e adiantou ${curto(d.op)} (${(d.descricao || "").replace(/^Cabine ociosa ajudando(?: no fundo)?: /, "")}).`;
            case "TRANSBORDO_APLICADO": {
                const m = /(CABINE-\d+) → (CABINE-\d+) \((\w+)\)/.exec(d.descricao || "");
                if (!m) return `Fila rebalanceada: ${curto(d.op)} mudou de cabine.`;
                const motivo = { SOBRECARGA: `a fila da ${nomeCabine(m[1])} estava longa`,
                                 SUBCARGA: `a ${nomeCabine(m[2])} estava com pouco trabalho`,
                                 POSTO_PARADO: `a ${nomeCabine(m[1])} parou` }[m[3]] || "para equilibrar as filas";
                return `${curto(d.op)} passou da ${nomeCabine(m[1])} para a ${nomeCabine(m[2])}: ${motivo}.`;
            }
            case "POSTO_PARADO": return `${cab} parou. A fila dela foi redistribuída.`;
            case "POSTO_LIBERADO": return `${cab} voltou a operar.`;
            case "URGENTE": return `${curto(d.op)}: ${d.descricao}.`;
            case "PULMAO_CHEIO": return d.descricao;
            default: return d.descricao;
        }
    }

    // ------------------------------------------------------------------ comandos do gestor
    function desenharBotoesParada() {
        const box = $("botoes-parada");
        if (box.childElementCount !== estado.postos.length) {
            box.replaceChildren(...estado.postos.map(p => {
                const b = el("button");
                b.dataset.id = p.id;
                b.disabled = REPLAY;
                b.onclick = () => {
                    const atual = estado.postos.find(x => x.id === p.id);
                    chamar(`${urls.engine}/api/postos/${p.id}/${atual.parado ? "liberar" : "parar"}`, "POST");
                };
                return b;
            }));
        }
        estado.postos.forEach((p, i) => {
            const b = box.children[i];
            b.className = p.parado ? "parada" : "";
            b.setAttribute("aria-label", `${nomeCabine(p.id)}: ${p.parado ? "parada. Liberar" : "operando. Parar"}`);
            b.replaceChildren(el("span", "cab-nome", nomeCabine(p.id)),
                el("span", "cab-estado", p.parado ? "Parada" : "Operando"),
                el("span", "cab-acao", p.parado ? "Liberar" : "Parar"));
        });
    }

    function alternarControles(abrir) {
        const g = $("controles");
        g.hidden = abrir === undefined ? !g.hidden : !abrir;
        $("abrir-controles").setAttribute("aria-expanded", String(!g.hidden));
        if (!g.hidden) $("op-urgente").focus();
    }
    $("abrir-controles").onclick = () => alternarControles();
    $("fechar-controles").onclick = () => alternarControles(false);
    document.addEventListener("keydown", e => {
        if (e.key === "Escape") alternarControles(false);
        if (e.key === "c" && !["INPUT", "SELECT"].includes(e.target.tagName)) alternarControles();
    });

    if (REPLAY) {
        conectado = true;
        $("conexao").className = "conexao on";
        document.querySelectorAll(".gaveta button:not(.fechar), .gaveta select, .gaveta input").forEach(e => {
            e.disabled = true; e.title = "Na reprodução os comandos já fazem parte do roteiro";
        });
    } else {
        document.querySelectorAll("[data-chegada]").forEach(b => b.onclick = () => {
            const ref = estado ? `&referencia=${encodeURIComponent(estado.instanteFabrica)}` : "";
            chamar(`${urls.gateway}/api/erp-simulado/chegada?quantidade=${b.dataset.chegada}${ref}`, "POST");
        });
        const urgente = (ligado) => {
            const digitado = $("op-urgente").value.trim();
            if (!digitado) { $("op-urgente").focus(); return; }
            const r = resolverOp(digitado);
            if (r.erro) { retornoUrgente(r.erro, true); $("op-urgente").focus(); return; }
            chamar(`${urls.engine}/api/motores/${encodeURIComponent(r.op)}/urgente/${ligado}`, "PUT")
                .then(ok => {
                    if (!ok) return;
                    $("op-urgente").value = "";
                    retornoUrgente(ligado ? `${curto(r.op)} vai para a frente da fila.` : `${curto(r.op)} voltou à ordem normal.`, false);
                });
        };
        let erpFora = false;
        $("queda-erp").onclick = async () => {
            const r = await sgctFetch(`${urls.gateway}/api/erp-simulado/queda/${!erpFora}`, { method: "POST" });
            if (!r.ok) return;
            erpFora = !erpFora;
            $("queda-erp").textContent = erpFora ? "Religar o ERP (reenvia o que ficou guardado)" : "Simular ERP fora do ar";
        };
        $("marcar-urgente").onclick = () => urgente(true);
        $("op-urgente").onkeydown = (e) => { if (e.key === "Enter") urgente(true); };
        $("desmarcar-urgente").onclick = () => urgente(false);
        $("sel-regra").onchange = (e) => chamar(`${urls.engine}/api/regra/${e.target.value}`, "PUT");
        $("chk-troca").onchange = (e) => chamar(`${urls.engine}/api/analise-troca/${e.target.checked}`, "PUT");
        $("aplicar-k").onclick = async () => {
            const atual = await fetch(`${urls.balancer}/api/parametros`).then(r => r.json());
            atual.k = parseFloat($("k").value);
            chamar(`${urls.balancer}/api/parametros`, "PUT", atual);
        };
        $("validar").onclick = async () => {
            $("resultado-validacao").textContent = "Simulando 1.200 motores em cada regra. Leva alguns segundos…";
            $("dialogo-validacao").showModal();
            $("resultado-validacao").textContent = await fetch(`${urls.engine}/api/validacao/tabela`).then(r => r.text());
        };
        fetch("/api/config").then(r => r.json()).then(cfg => { urls = cfg; conectar(); });
    }

    /**
     * O gestor lê "OP 051" na TV: aceita o número curto e acha a OP completa entre os motores do setor.
     * Código completo é usado como veio.
     */
    function resolverOp(texto) {
        const t = texto.toUpperCase().replace(/\s+/g, "");
        if (/^OP-\d+-\d+$/.test(t)) return { op: t };
        const num = t.replace(/^OP-?/, "");
        if (!/^\d+$/.test(num)) return { erro: "Digite só o número da OP, como aparece na TV." };
        const ops = new Set();
        if (estado) {
            estado.postos.forEach(p => {
                if (p.emExecucao) ops.add(p.emExecucao.op);
                p.fila.forEach(i => ops.add(i.op));
            });
            (estado.emCura || []).forEach(c => c.op && ops.add(c.op));
        }
        const achados = [...ops].filter(op => op.endsWith("-" + num.padStart(3, "0")) || op.endsWith("-" + num));
        if (achados.length === 1) return { op: achados[0] };
        if (achados.length > 1) return { erro: `Há ${achados.length} OPs terminando em ${num}. Digite o número completo.` };
        return { erro: `Nenhum motor com OP ${num} está no setor agora.` };
    }

    function retornoUrgente(texto, erro) {
        const r = $("urgente-retorno");
        r.textContent = texto;
        r.className = "retorno" + (erro ? " erro" : " ok");
    }

    /** Chama a API; em erro, mostra a mensagem do servidor. Devolve true se deu certo. */
    function chamar(url, metodo, corpo) {
        return sgctFetch(url, {
            method: metodo,
            headers: corpo ? { "Content-Type": "application/json" } : {},
            body: corpo ? JSON.stringify(corpo) : undefined
        }).then(async r => {
            if (r.ok) return true;
            let detalhe = await r.text();
            try { detalhe = JSON.parse(detalhe).detail || detalhe; } catch (_) { /* texto puro */ }
            alert(r.status === 404 ? "Não encontrado: confira o número e tente de novo." : `Não foi possível: ${detalhe}`);
            return false;
        });
    }

    // ------------------------------------------------------------------ utilitários
    function el(tag, classe, texto) {
        const e = document.createElement(tag);
        if (classe) e.className = classe;
        if (texto !== undefined) e.textContent = texto;
        return e;
    }
    const item = (t) => el("span", "item", t);
    const nomeCabine = (id) => id.replace(/^CABINE-0?/, "Cabine ");
    const onde = (local) => local.replace(/CABINE-0?(\d)/g, "Cabine $1");
    const juntar = (xs) => xs.length < 2 ? xs.join("") : xs.slice(0, -1).join(", ") + " e " + xs[xs.length - 1];
    const curto = (op) => op.replace(/^OP-\d{6}-/, "OP ").replace(/^OP-/, "OP ");
    function duracao(min) {
        const h = Math.floor(min / 60), m = Math.round(min % 60);
        return h ? `${h} h ${String(m).padStart(2, "0")}` : `${m} min`;
    }
    /**
     * Relógio da TV, sempre no horário de Brasília. Se o Engine está em tempo real (o horário dele
     * bate com o do navegador), o relógio anda sozinho a cada segundo e vira o minuto na hora certa.
     * Se está no modo acelerado da demonstração, mostra o horário da fábrica e avisa.
     */
    function relogioReal() {
        return !REPLAY && estado && Math.abs(Date.parse(estado.instanteFabrica) - Date.now()) < 3 * 60000;
    }
    function desenharRelogio() {
        if (!estado) return;
        const real = relogioReal();
        const agora = real ? new Date() : new Date(estado.instanteFabrica);
        const data = agora.toLocaleDateString("pt-BR", { timeZone: FUSO, weekday: "long", day: "2-digit", month: "2-digit" });
        $("relogio").replaceChildren(document.createTextNode(hora(agora.toISOString())),
            el("small", null, REPLAY || real ? `${data} · Brasília` : `${data} · relógio acelerado (demonstração)`));
        $("relogio").dateTime = agora.toISOString();
    }
    setInterval(() => { if (!pausado && relogioReal()) desenharRelogio(); }, 1000);

    function hora(iso, comDia) {
        const d = new Date(iso);
        const opcoes = comDia ? { weekday: "short", hour: "2-digit", minute: "2-digit" } : { hour: "2-digit", minute: "2-digit" };
        return d.toLocaleString("pt-BR", { timeZone: FUSO, ...opcoes });
    }

    // Ganchos para a página de reprodução (replay) da demonstração
    window.SGCT = {
        tratar,
        desenhar,
        pausar: (v) => { pausado = v; },
        reset: () => { estado = null; decisoes.length = 0; $("decisao").textContent = "O sistema ainda não tomou nenhuma decisão neste turno."; }
    };
})();
