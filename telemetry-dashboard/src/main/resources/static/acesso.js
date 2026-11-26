/*
 * Chave de acesso dos comandos (cabeçalho X-API-Key).
 * Ler o painel é livre; parar cabine, trocar regra, furar fila e bipar pedem a chave do perfil.
 * A chave é pedida numa janela com campo de senha (aparece como •••) e fica só nesta aba do
 * navegador (sessionStorage), nunca no código.
 */
const SGCT_CHAVE = "sgct-chave";

/** Janela que pede a chave. Devolve a chave digitada, ou null se a pessoa cancelar. */
function sgctPedirChave(erroAnterior) {
    return new Promise(resolve => {
        let d = document.getElementById("dialogo-chave");
        if (!d) {
            d = document.createElement("dialog");
            d.id = "dialogo-chave";
            d.className = "dialogo-chave";
            d.innerHTML = `
                <form method="dialog">
                    <h2>Chave de acesso</h2>
                    <p class="ajuda">Este comando pede a chave do gestor ou do operador.</p>
                    <p class="retorno erro" id="chave-erro"></p>
                    <label for="chave-campo">Chave</label>
                    <input id="chave-campo" type="password" autocomplete="off" spellcheck="false" required>
                    <label class="check"><input type="checkbox" id="chave-mostrar"> Mostrar a chave</label>
                    <div class="linha">
                        <button type="button" id="chave-cancelar">Cancelar</button>
                        <button type="submit" class="primario" value="ok">Entrar</button>
                    </div>
                </form>`;
            document.body.append(d);
            d.querySelector("#chave-mostrar").onchange = (e) => {
                d.querySelector("#chave-campo").type = e.target.checked ? "text" : "password";
            };
            d.querySelector("#chave-cancelar").onclick = () => d.close("");
        }
        const campo = d.querySelector("#chave-campo");
        campo.value = "";
        campo.type = "password";
        d.querySelector("#chave-mostrar").checked = false;
        d.querySelector("#chave-erro").textContent = erroAnterior ? "Chave não aceita. Confira e digite de novo." : "";
        d.returnValue = "";
        d.onclose = () => resolve(d.returnValue === "ok" && campo.value.trim() ? campo.value.trim() : null);
        d.showModal();
        campo.focus();
    });
}

async function sgctFetch(url, opcoes = {}) {
    const tentar = () => {
        const headers = { ...(opcoes.headers || {}) };
        const chave = sessionStorage.getItem(SGCT_CHAVE);
        if (chave) headers["X-API-Key"] = chave;
        return fetch(url, { ...opcoes, headers });
    };
    let r = await tentar();
    let tentativas = 0;
    while (r.status === 401 && tentativas < 3) {
        const nova = await sgctPedirChave(tentativas > 0 || !!sessionStorage.getItem(SGCT_CHAVE));
        if (!nova) break;
        sessionStorage.setItem(SGCT_CHAVE, nova);
        r = await tentar();
        tentativas++;
    }
    return r;
}
