/*
 * Chave de acesso dos comandos (cabeçalho X-API-Key).
 * Ler o painel é livre; parar cabine, trocar regra, furar fila e bipar pedem a chave do perfil.
 * A chave é pedida na primeira vez e fica só nesta aba do navegador (sessionStorage), nunca no código.
 */
const SGCT_CHAVE = "sgct-chave";

async function sgctFetch(url, opcoes = {}) {
    const tentar = () => {
        const headers = { ...(opcoes.headers || {}) };
        const chave = sessionStorage.getItem(SGCT_CHAVE);
        if (chave) headers["X-API-Key"] = chave;
        return fetch(url, { ...opcoes, headers });
    };
    let r = await tentar();
    if (r.status === 401) {
        const nova = prompt("Este comando pede a chave de acesso (gestor ou operador):");
        if (nova) {
            sessionStorage.setItem(SGCT_CHAVE, nova.trim());
            r = await tentar();
        }
    }
    return r;
}
