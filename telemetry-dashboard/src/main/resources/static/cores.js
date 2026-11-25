/*
 * Cores das tintas para o painel (catálogo FICTÍCIO da demonstração).
 * Os códigos de acabamento seguem a numeração RAL, que é um padrão público de cores;
 * os tons são aproximados, só para o operador reconhecer de longe.
 */
const SGCT_TINTAS = {
    "5001": "#1f4764", "5009": "#2e5978", "7003": "#6c7059", "7032": "#b8b799",
    "7035": "#cbd0cc", "6011": "#587246", "9005": "#0e0e10",
    "ZN-01": "#a9acb0", "INT-CINZA": "#7d8183", "INT-BEGE": "#c8b88a"
};

/** Cor de fundo da tinta e cor de texto legível por cima dela. */
function sgctCorTinta(codigo) {
    const fundo = SGCT_TINTAS[codigo] || "#5b6770";
    const r = parseInt(fundo.substr(1, 2), 16), g = parseInt(fundo.substr(3, 2), 16), b = parseInt(fundo.substr(5, 2), 16);
    const luz = (0.299 * r + 0.587 * g + 0.114 * b) / 255;
    return { fundo, texto: luz > 0.6 ? "#111" : "#fff" };
}

const SGCT_CAMADAS = { ZINCO: "Zinco", INTERMEDIARIO: "Intermediário", ACABAMENTO: "Acabamento" };

/**
 * Amostra de tinta como num catálogo de cores: a cor em cima e o código numa faixa branca embaixo,
 * para o código ser legível em qualquer cor (inclusive preto 9005 e cinza claro 7035).
 */
function sgctAmostra(codigo, classe) {
    const a = document.createElement("div");
    a.className = "amostra" + (classe ? " " + classe : "");
    a.title = `Tinta ${codigo}`;
    const cor = document.createElement("div");
    cor.className = "cor";
    cor.style.background = sgctCorTinta(codigo).fundo;
    const txt = document.createElement("div");
    txt.className = "codigo";
    txt.textContent = codigo;
    a.append(cor, txt);
    return a;
}

/** "+1,5 d" no padrão brasileiro. */
function sgctDias(d) {
    return d.toFixed(1).replace(".", ",");
}
