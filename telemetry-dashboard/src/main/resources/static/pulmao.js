/*
 * Lista dos motores que estão no pulmão (TV e tela do sequenciador).
 *
 * O Engine manda, no estado, a lista "pulmao": cada motor bipado e ainda não concluído, com a hora
 * de entrada, onde está agora (fila de uma cabine, pintando ou em cura) e quantas camadas já fez.
 * Esta janela mostra essa lista em ordem de entrada e permite procurar uma OP pelo número.
 */
(function () {
    const FUSO = "America/Sao_Paulo";
    let estadoAtual = null;
    let dialogo = null;

    const el = (tag, classe, texto) => {
        const e = document.createElement(tag);
        if (classe) e.className = classe;
        if (texto !== undefined) e.textContent = texto;
        return e;
    };
    const curto = (op) => op.replace(/^OP-\d{6}-/, "OP ").replace(/^OP-/, "OP ");
    const nomeCabine = (id) => id ? id.replace(/^CABINE-0?/, "Cabine ") : "";

    /** Minuto da fábrica → "14:35", no horário de Brasília. */
    function horaDoMinuto(min) {
        const ms = Date.parse(estadoAtual.instanteFabrica) - (estadoAtual.minutoFabrica - min) * 60000;
        return new Date(ms).toLocaleTimeString("pt-BR", { timeZone: FUSO, hour: "2-digit", minute: "2-digit" });
    }
    const horaIso = (iso) => new Date(iso).toLocaleTimeString("pt-BR", { timeZone: FUSO, hour: "2-digit", minute: "2-digit" });

    function situacao(m) {
        switch (m.situacao) {
            case "PINTANDO": return [`Pintando na ${nomeCabine(m.cabine)}`, "pintando"];
            case "NA_FILA": return [`${m.posicao}º na fila da ${nomeCabine(m.cabine)}`, "fila"];
            case "EM_CURA": return [`Em cura até ${horaDoMinuto(m.liberaNoMinuto)}`, "cura"];
            default: return ["Esperando cabine livre", "espera"];
        }
    }

    /**
     * "005", "05" ou "5" acham a OP 005 (o número curto da TV); textos maiores procuram em qualquer
     * parte do código completo, ex.: "192322-005".
     */
    function combina(op, termo) {
        const t = termo.toLowerCase();
        const numero = op.split("-").pop();
        if (/^\d{1,3}$/.test(t)) return Number(numero) === Number(t);
        return op.toLowerCase().includes(t);
    }

    function criarDialogo() {
        dialogo = el("dialog", "dialogo-pulmao");
        dialogo.id = "dialogo-pulmao";
        dialogo.setAttribute("aria-labelledby", "pulmao-titulo");
        const topo = el("div", "pulmao-topo");
        const titulo = el("h2", null, "Motores no pulmão");
        titulo.id = "pulmao-titulo";
        const resumo = el("p", "pulmao-resumo");
        resumo.id = "pulmao-resumo";
        topo.append(titulo, resumo);

        const busca = el("input", "pulmao-busca");
        busca.id = "pulmao-busca";
        busca.type = "search";
        busca.placeholder = "Procurar OP (ex.: 005)";
        busca.setAttribute("aria-label", "Procurar OP no pulmão");
        busca.autocomplete = "off";
        busca.oninput = desenhar;

        const area = el("div", "pulmao-area");
        area.id = "pulmao-area";

        const form = el("form");
        form.method = "dialog";
        form.append(el("button", "primario", "Fechar"));

        dialogo.append(topo, busca, area, form);
        document.body.append(dialogo);
    }

    function desenhar() {
        if (!dialogo || !estadoAtual) return;
        const lista = estadoAtual.pulmao || [];
        const cap = estadoAtual.capacidadePulmao || 40;
        const conta = (s) => lista.filter(m => m.situacao === s).length;
        document.getElementById("pulmao-resumo").textContent =
            `${lista.length} de ${cap} vagas ocupadas · ${conta("NA_FILA")} na fila · ` +
            `${conta("PINTANDO")} pintando · ${conta("EM_CURA")} em cura`;

        const termo = document.getElementById("pulmao-busca").value.trim().replace(/^op[-\s]*/i, "");
        const visiveis = termo ? lista.filter(m => combina(m.op, termo)) : lista;
        const area = document.getElementById("pulmao-area");

        if (!lista.length) { area.replaceChildren(el("p", "pulmao-vazio", "O pulmão está vazio.")); return; }
        if (!visiveis.length) {
            area.replaceChildren(el("p", "pulmao-vazio", `Nenhum motor com "${termo}" no pulmão.`));
            return;
        }

        const tabela = el("table", "pulmao-tabela");
        const cab = el("tr");
        ["Entrada", "OP", "Onde está", "Camada atual", "Camadas feitas", ""].forEach(t => cab.append(el("th", null, t)));
        const thead = el("thead"); thead.append(cab);
        const tbody = el("tbody");
        visiveis.forEach(m => {
            const tr = el("tr");
            const [texto, classe] = situacao(m);
            const onde = el("td"); onde.append(el("span", "pulmao-sit " + classe, texto));
            const camada = el("td", "pulmao-camada");
            if (m.tinta) camada.append(sgctAmostra(m.tinta, "mini"));
            camada.append(el("span", null, m.camada ? `${SGCT_CAMADAS[m.camada] || m.camada}${m.tinta ? " · " + m.tinta : ""}` : "—"));
            const selo = el("td");
            if (m.urgente) selo.append(el("span", "selo urgente", "Urgente"));
            else if (m.diasAtraso > 0) selo.append(el("span", "selo atrasado", `Atrasado ${sgctDias(m.diasAtraso)} d`));
            tr.append(el("td", "pulmao-hora", horaIso(m.entrada)), el("td", "pulmao-op", curto(m.op)),
                onde, camada, el("td", null, `${m.camadasFeitas} de ${m.camadasTotal}`), selo);
            tbody.append(tr);
        });
        tabela.append(thead, tbody);
        area.replaceChildren(tabela);
    }

    /** Abre a janela com a lista do estado informado. */
    window.sgctMostrarPulmao = function (estado) {
        if (!dialogo) criarDialogo();
        estadoAtual = estado;
        document.getElementById("pulmao-busca").value = "";
        desenhar();
        if (!dialogo.open) dialogo.showModal();
    };

    /** Chamado a cada novo estado: se a janela estiver aberta, ela se atualiza sozinha. */
    window.sgctAtualizarPulmao = function (estado) {
        estadoAtual = estado;
        if (dialogo && dialogo.open) desenhar();
    };
})();
