let cart       = [];
let searchTimer = null;
let ddProducts  = [];

/* ── Agregar por código (scanner / Enter) ─────────────────────── */
function addProduct() {
    const code = $("#code").val().trim();
    if (!code) return;
    hideDropdown();

    apiGet("/products/" + code,
        function(p) {
            addToCart(p);
            $("#code").val("").focus();
            showFeedback(p.name, "success");
        },
        function() {
            showFeedback("Producto no encontrado: " + code, "error");
            $("#code").select();
        }
    );
}

/* ── Agregar producto al carrito (lógica compartida) ──────────── */
function addToCart(p) {
    const existing = cart.find(i => i.id === p.id);
    if (existing) {
        existing.qty += 1;
    } else {
        cart.push({ ...p, qty: 1 });
    }
    render();
}

/* ── Búsqueda en tiempo real ──────────────────────────────────── */
function onPosInput(val) {
    clearTimeout(searchTimer);
    val = val.trim();
    if (val.length === 0) { hideDropdown(); return; }
    searchTimer = setTimeout(function() { posSearch(val); }, 260);
}

function handlePosKey(e) {
    if (e.key === "Enter") {
        const dd = document.getElementById("pos-dropdown");
        if (ddProducts.length > 0 && dd.style.display !== "none") {
            selectProduct(ddProducts[0]);
        } else {
            addProduct();
        }
    } else if (e.key === "Escape") {
        hideDropdown();
        document.getElementById("code").focus();
    } else if (e.key === "ArrowDown") {
        e.preventDefault();
        const first = document.querySelector(".pos-dd-row");
        if (first) first.focus();
    }
}

function posSearch(q) {
    apiGet("/products?search=" + encodeURIComponent(q) + "&page=0&size=7",
        function(data) {
            const list = data.content || [];
            if (list.length === 0) { hideDropdown(); return; }
            ddProducts = list;
            renderDropdown(list);
        },
        function(msg) {
            hideDropdown();
            if (window.showToast) showToast("Error al buscar: " + msg, "error");
        }
    );
}

function renderDropdown(list) {
    const dd = document.getElementById("pos-dropdown");
    dd.innerHTML = list.map(function(p, i) {
        const stockStyle = p.stock <= 5
            ? "color:#f85149;"
            : p.stock <= 15
                ? "color:var(--warning);"
                : "color:var(--success);";
        const codeHtml = p.code
            ? '<span style="font-size:.7rem;color:var(--text-subtle);margin-left:.35rem;">' + p.code + '</span>'
            : "";
        return '<div class="pos-dd-row" tabindex="0"'
            + ' onclick="selectProduct(ddProducts[' + i + '])"'
            + ' onkeydown="ddRowKey(event,' + i + ')">'
            + '<div style="flex:1;min-width:0;">'
            + '<span style="font-weight:500;">' + p.name + '</span>'
            + codeHtml
            + '</div>'
            + '<div style="text-align:right;flex-shrink:0;margin-left:.75rem;">'
            + '<div style="font-weight:600;font-size:.85rem;">$' + parseFloat(p.price).toFixed(2) + '</div>'
            + '<div style="font-size:.7rem;' + stockStyle + '">stock: ' + p.stock + '</div>'
            + '</div>'
            + '</div>';
    }).join("");
    dd.style.display = "block";
}

function ddRowKey(e, idx) {
    if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        selectProduct(ddProducts[idx]);
    } else if (e.key === "ArrowDown") {
        e.preventDefault();
        const rows = document.querySelectorAll(".pos-dd-row");
        if (rows[idx + 1]) rows[idx + 1].focus();
    } else if (e.key === "ArrowUp") {
        e.preventDefault();
        const rows = document.querySelectorAll(".pos-dd-row");
        if (idx === 0) document.getElementById("code").focus();
        else if (rows[idx - 1]) rows[idx - 1].focus();
    } else if (e.key === "Escape") {
        hideDropdown();
        document.getElementById("code").focus();
    }
}

function selectProduct(p) {
    hideDropdown();
    document.getElementById("code").value = "";
    addToCart(p);
    document.getElementById("code").focus();
    showFeedback(p.name, "success");
}

function hideDropdown() {
    ddProducts = [];
    const dd = document.getElementById("pos-dropdown");
    if (dd) dd.style.display = "none";
}

/* ── Quitar item del carrito ──────────────────────────────────── */
function removeItem(idx) {
    const item = cart[idx];
    confirmar(
        "Quitar producto",
        '¿Deseas quitar "' + item.name + '" del carrito?',
        function() {
            cart.splice(idx, 1);
            render();
            if (window.showToast) showToast('"' + item.name + '" eliminado del carrito', 'warning');
        },
        true
    );
}

/* ── Vaciar carrito ───────────────────────────────────────────── */
function clearCart() {
    if (cart.length === 0) return;
    confirmar(
        "Vaciar carrito",
        "Se eliminarán todos los productos del carrito. ¿Continuar?",
        function() {
            cart = [];
            render();
            if (window.showToast) showToast("Carrito vaciado", "warning");
        },
        true
    );
}

function fmt(n) {
    return parseFloat(n).toLocaleString("es-MX",
        { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/* ── Render del carrito ───────────────────────────────────────── */
function render() {
    const tbody = $("#cart");
    const empty = document.getElementById("cart-empty");
    const table = document.getElementById("cart-table");
    const btn   = document.getElementById("checkout-btn");

    tbody.empty();
    let total    = 0;
    let totalQty = 0;

    cart.forEach((p, i) => {
        const sub = p.price * p.qty;
        total    += sub;
        totalQty += p.qty;
        tbody.append(`
          <tr>
            <td>
              <div style="font-weight:500;">${p.name}</div>
              <div style="font-size:.75rem;color:var(--text-subtle);">$${fmt(p.price)} c/u</div>
            </td>
            <td class="text-center">
              <span style="background:var(--surface-2);border:1px solid var(--border);border-radius:4px;
                           padding:.1rem .5rem;font-size:.85rem;color:var(--text);">${p.qty}</span>
            </td>
            <td class="text-end" style="font-weight:600;">$${fmt(sub)}</td>
            <td>
              <button onclick="removeItem(${i})" class="btn btn-sm p-0"
                      style="color:var(--text-subtle);background:none;border:none;width:28px;height:28px;"
                      title="Quitar">
                <i class="bi bi-x-lg" style="font-size:.75rem;"></i>
              </button>
            </td>
          </tr>`);
    });

    const hasItems = cart.length > 0;
    if (empty) empty.style.display = hasItems ? "none"  : "block";
    if (table) table.style.display = hasItems ? "table" : "none";
    if (btn)   btn.disabled        = !hasItems;
    ["credito-btn", "abierta-btn", "apartado-btn"].forEach(id => {
        const b = document.getElementById(id);
        if (b) b.disabled = !hasItems;
    });

    $("#total").text(fmt(total));
    $("#stat-items").text(totalQty);
    $("#stat-sub").text("$" + fmt(total));
}

function showFeedback(text, type) {
    const fb = document.getElementById("product-feedback");
    if (!fb) return;
    fb.innerHTML = type === "success"
        ? `<div class="pos-alert pos-alert-success"><i class="bi bi-check-circle me-1"></i>${text} agregado</div>`
        : `<div class="pos-alert pos-alert-error"><i class="bi bi-x-circle me-1"></i>${text}</div>`;
    fb.style.display = "block";
    clearTimeout(fb._t);
    fb._t = setTimeout(() => { fb.style.display = "none"; }, 2500);
}

const HTML_CONTADO = '<i class="bi bi-cash-coin me-1"></i> Venta al contado';

/* ── Venta al contado y las demás cuentas ─────────────────────── */
function checkout() {
    abrirCuenta("EFECTIVO");
}

window.setBillete = function(monto) {
    document.getElementById("cobro-input").value = monto;
    actualizarCambio();
};

function totalCarrito() {
    return cart.reduce((s, p) => s + p.price * p.qty, 0);
}

function anticipoCapturado() {
    return parseFloat(document.getElementById("credito-anticipo").value) || 0;
}

/** Lo que se cobra en efectivo en este momento. */
function montoACubrir() {
    if (cuentaModo === "EFECTIVO") return totalCarrito();
    if (cuentaModo === "ABIERTA") return 0;
    return anticipoCapturado();
}

function puedeConfirmarCuenta() {
    if (!creditoCliente) return false;
    const total = totalCarrito();
    if (cuentaModo === "ABIERTA") return true;
    const recibido = parseFloat(document.getElementById("cobro-input").value) || 0;
    if (cuentaModo === "EFECTIVO") return recibido + 0.001 >= total;
    const anticipo = anticipoCapturado();
    if (anticipo < 0 || anticipo + 0.001 >= total) return false;
    if (cuentaModo === "APARTADO" && anticipo <= 0.009) return false;
    if (anticipo <= 0.009) return true;
    return recibido + 0.001 >= anticipo;
}

window.actualizarCambio = function() {
    const debido   = montoACubrir();
    const recibido = parseFloat(document.getElementById("cobro-input").value) || 0;
    const cambio   = recibido - debido;
    const wrap     = document.getElementById("cobro-cambio-wrap");
    const cambioEl = document.getElementById("cobro-cambio");
    const label    = document.getElementById("cobro-cambio-label");
    const btn      = document.getElementById("credito-ok");

    if (cuentaModo !== "EFECTIVO" && debido <= 0.009) {
        wrap.style.display = "none";
        if (btn) btn.disabled = !puedeConfirmarCuenta();
        return;
    }
    wrap.style.display = "block";
    if (cambio >= -0.001) {
        wrap.style.background  = "rgba(34,197,94,.12)";
        wrap.style.border      = "1px solid rgba(34,197,94,.25)";
        cambioEl.style.color   = "var(--accent)";
        cambioEl.textContent   = "$" + fmt(Math.max(0, cambio));
        label.textContent      = "Cambio";
    } else {
        wrap.style.background  = "rgba(239,68,68,.1)";
        wrap.style.border      = "1px solid rgba(239,68,68,.25)";
        cambioEl.style.color   = "var(--danger)";
        cambioEl.textContent   = "Faltan $" + fmt(Math.abs(cambio));
        label.textContent      = "Monto insuficiente";
    }
    if (btn) btn.disabled = !puedeConfirmarCuenta();
};

let creditoCliente = null;
let creditoBuscarTimer = null;
let creditoResultados = [];
let cuentaModo = "CREDITO";

function abrirCuenta(modo) {
    if (cart.length === 0) return;
    cuentaModo = modo || "CREDITO";
    creditoCliente = null;
    creditoResultados = [];
    const total = totalCarrito();
    const titulos = {
        EFECTIVO: ["Venta al contado", "bi-cash-coin", "Registrar venta", "var(--accent)"],
        ABIERTA: ["Venta abierta", "bi-folder2-open", "Abrir venta", "var(--info)"],
        APARTADO: ["Apartar mercancía", "bi-box-seam", "Registrar apartado", "var(--info)"],
        CREDITO: ["Venta a crédito", "bi-journal-text", "Registrar crédito", "var(--warning)"]
    };
    const cfg = titulos[cuentaModo] || titulos.CREDITO;
    document.getElementById("cuenta-titulo").textContent = cfg[0];
    document.getElementById("cuenta-icono").className = "bi " + cfg[1];
    document.getElementById("cuenta-icono").style.color = cfg[3];
    document.getElementById("credito-total").style.color = cfg[3];
    document.getElementById("credito-ok").innerHTML = '<i class="bi bi-check2-circle me-1"></i>' + cfg[2];
    const anticipo = document.getElementById("cuenta-anticipo-wrap");
    const efectivo = document.getElementById("cuenta-efectivo-wrap");
    const label = document.getElementById("cuenta-anticipo-label");
    document.getElementById("cobro-input").value = "";
    document.getElementById("cobro-cambio-wrap").style.display = "none";
    if (cuentaModo === "EFECTIVO") {
        anticipo.style.display = "none";
        efectivo.style.display = "block";
    } else if (cuentaModo === "ABIERTA") {
        anticipo.style.display = "none";
        efectivo.style.display = "none";
    } else {
        anticipo.style.display = "block";
        efectivo.style.display = "block";
        label.textContent = cuentaModo === "APARTADO"
            ? "Anticipo que se abona (obligatorio)"
            : "Anticipo que se abona (opcional)";
    }
    document.getElementById("credito-total").textContent = "$" + fmt(total);
    document.getElementById("credito-buscar").value = "";
    document.getElementById("credito-anticipo").value = "";
    document.getElementById("credito-dropdown").style.display = "none";
    document.getElementById("credito-seleccion").style.display = "none";
    document.getElementById("credito-ok").disabled = true;
    document.getElementById("modal-credito").style.display = "block";
    setTimeout(() => document.getElementById("credito-buscar").focus(), 80);
}

window.cerrarCredito = function() {
    document.getElementById("modal-credito").style.display = "none";
};

window.buscarClienteCredito = function(q) {
    clearTimeout(creditoBuscarTimer);
    q = (q || "").trim();
    const dd = document.getElementById("credito-dropdown");
    if (q.length < 2) { dd.style.display = "none"; return; }
    creditoBuscarTimer = setTimeout(function() {
        apiGet("/clients?activos=true&search=" + encodeURIComponent(q) + "&page=0&size=8", function(data) {
            creditoResultados = data.content || [];
            if (!creditoResultados.length) { dd.style.display = "none"; return; }
            dd.innerHTML = creditoResultados.map((c, i) =>
                '<button type="button" onclick="elegirClienteCredito(' + i + ')"'
                + ' style="display:block;width:100%;text-align:left;background:transparent;border:none;'
                + 'color:var(--text);padding:.45rem .7rem;font-size:.84rem;">'
                + String(c.nombre).replace(/[&<>]/g, ch => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" }[ch]))
                + ' <span style="color:var(--text-subtle);">saldo $' + fmt(c.saldo || 0) + '</span>'
                + '</button>'
            ).join("");
            dd.style.display = "block";
        });
    }, 250);
};

window.elegirClienteCredito = function(i) {
    creditoCliente = creditoResultados[i];
    document.getElementById("credito-dropdown").style.display = "none";
    document.getElementById("credito-buscar").value = creditoCliente.nombre;
    const sel = document.getElementById("credito-seleccion");
    const limite = creditoCliente.limiteCredito > 0
        ? "$" + fmt(creditoCliente.limiteCredito)
        : "sin límite";
    const disponible = creditoCliente.limiteCredito > 0
        ? "$" + fmt(Math.max(0, creditoCliente.limiteCredito - (creditoCliente.saldo || 0)))
        : "sin límite";
    const nombre = String(creditoCliente.nombre).replace(/[&<>]/g, ch => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" }[ch]));
    sel.innerHTML = "<strong>" + nombre + "</strong>"
        + "<div>Saldo " + "$" + fmt(creditoCliente.saldo || 0)
        + " · Límite " + limite
        + " · Disponible " + disponible + "</div>";
    sel.style.display = "block";
    document.getElementById("credito-ok").disabled = !puedeConfirmarCuenta();
};

window.confirmarCredito = function() {
    if (!creditoCliente) {
        if (window.showToast) showToast("Selecciona el cliente", "error");
        return;
    }
    const total = totalCarrito();
    const recibido = parseFloat(document.getElementById("cobro-input").value) || 0;
    if (cuentaModo === "EFECTIVO") {
        if (recibido + 0.001 < total) {
            if (window.showToast) showToast("El monto no cubre el total", "error");
            return;
        }
        document.getElementById("modal-credito").style.display = "none";
        _doCheckout({
            montoPagado: recibido,
            tipoPago: "EFECTIVO",
            clienteId: creditoCliente.id
        });
        return;
    }
    const anticipo = cuentaModo === "ABIERTA" ? 0 : anticipoCapturado();
    if (cuentaModo === "APARTADO" && anticipo <= 0) {
        if (window.showToast) showToast("El apartado necesita un anticipo", "error");
        return;
    }
    if (cuentaModo !== "ABIERTA" && (anticipo < 0 || anticipo >= total)) {
        if (window.showToast) showToast("El anticipo debe ser menor al total. Si se paga todo, usa venta al contado.", "error");
        return;
    }
    if (anticipo > 0.009 && recibido + 0.001 < anticipo) {
        if (window.showToast) showToast("El monto recibido no cubre el anticipo", "error");
        return;
    }
    document.getElementById("modal-credito").style.display = "none";
    _doCheckout({
        montoPagado: anticipo,
        tipoPago: cuentaModo,
        clienteId: creditoCliente.id
    });
};

function _doCheckout(extra) {
    const btn = document.getElementById("checkout-btn");
    const extras = ["credito-btn", "abierta-btn", "apartado-btn"];
    btn.disabled = true;
    extras.forEach(id => { const b = document.getElementById(id); if (b) b.disabled = true; });
    btn.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>Procesando…';

    const ticketWin = window.open("", "_blank");

    const expanded = [];
    cart.forEach(item => {
        for (let i = 0; i < item.qty; i++) {
            expanded.push({ id: item.id, name: item.name, price: item.price,
                            code: item.code, stock: item.stock });
        }
    });

    const usuario = localStorage.getItem("nombre") || localStorage.getItem("user") || "";
    const payload = Object.assign({ items: expanded, usuario }, extra);

    apiPost("/sales", payload,
        function(r) {
            if (ticketWin) ticketWin.location = "/sales/ticket/" + r.id;
            cart = [];
            render();
            btn.innerHTML = HTML_CONTADO;
            const avisos = {
                EFECTIVO: "Venta al contado registrada",
                CREDITO: "Venta a crédito registrada",
                ABIERTA: "Venta abierta. Puedes seguir agregando productos",
                APARTADO: "Apartado registrado. La mercancía queda reservada"
            };
            if (window.showToast) showToast(avisos[extra.tipoPago] || "Venta completada exitosamente");
            cargarPendientes();
        },
        function(msg) {
            if (ticketWin) ticketWin.close();
            btn.disabled = false;
            extras.forEach(id => { const b = document.getElementById(id); if (b) b.disabled = false; });
            btn.innerHTML = HTML_CONTADO;
            if (window.showToast) showToast("Error al registrar la venta: " + msg, "error");
        }
    );
}

function cargarPendientes() {
    const box = document.getElementById("pendientes-pos");
    const lista = document.getElementById("pendientes-lista");
    if (!box || !lista) return;
    apiGet("/sales/pendientes", function (rows) {
        if (!rows || !rows.length) { box.style.display = "none"; lista.innerHTML = ""; return; }
        box.style.display = "block";
        lista.innerHTML = rows.map(v => {
            const folio = v.id.substring(0, 8).toUpperCase();
            const tipo = v.estado === "ABIERTA" ? "Abierta" : "Apartado";
            const accion = v.estado === "ABIERTA"
                ? '<button class="btn btn-outline-primary btn-sm" style="font-size:.72rem;" onclick="sumarAVenta(\'' + v.id + '\')">Sumar carrito</button>'
                  + '<button class="btn btn-outline-secondary btn-sm" style="font-size:.72rem;" onclick="liquidarAbierta(\'' + v.id + '\',' + v.total + ')">Liquidar</button>'
                : '<button class="btn btn-outline-secondary btn-sm" style="font-size:.72rem;" onclick="abonarApartado(\'' + v.clienteId + '\',\'' + v.id + '\',' + (v.saldoPendiente || 0) + ')">Abonar</button>';
            return '<div style="display:flex;justify-content:space-between;gap:.4rem;align-items:center;flex-wrap:wrap;">'
                + '<div style="font-size:.8rem;"><strong>' + folio + '</strong> ' + tipo
                + '<div style="color:var(--text-subtle);">' + (v.clienteNombre || "") + ' · saldo $' + fmt(v.saldoPendiente || 0) + '</div></div>'
                + '<div style="display:flex;gap:.3rem;">' + accion + '</div></div>';
        }).join("");
    }, function () { box.style.display = "none"; });
}

function sumarAVenta(id) {
    if (cart.length === 0) {
        if (window.showToast) showToast("El carrito está vacío", "warning");
        return;
    }
    const expanded = [];
    cart.forEach(item => {
        for (let i = 0; i < item.qty; i++) {
            expanded.push({ id: item.id, name: item.name, price: item.price, code: item.code, stock: item.stock });
        }
    });
    apiPost("/sales/" + id + "/items", { items: expanded }, function () {
        cart = [];
        render();
        cargarPendientes();
        if (window.showToast) showToast("Productos agregados a la venta abierta");
    });
}

function liquidarAbierta(id, total) {
    const modo = window.prompt("Escribe EFECTIVO o CREDITO para liquidar $" + fmt(total), "EFECTIVO");
    if (!modo) return;
    const tipo = modo.trim().toUpperCase();
    if (tipo !== "EFECTIVO" && tipo !== "CREDITO") {
        if (window.showToast) showToast("Escribe EFECTIVO o CREDITO", "error");
        return;
    }
    let recibido = 0;
    if (tipo === "EFECTIVO") {
        const captura = window.prompt("Monto recibido", String(total));
        if (captura == null) return;
        recibido = parseFloat(captura);
        if (!recibido && recibido !== 0) return;
    }
    apiPost("/sales/" + id + "/liquidar", { tipoPago: tipo, montoPagado: recibido }, function () {
        cargarPendientes();
        if (window.showToast) showToast(tipo === "CREDITO"
            ? "Venta abierta pasada a crédito" : "Venta abierta liquidada en efectivo");
    });
}

function abonarApartado(clienteId, ventaId, saldo) {
    const monto = parseFloat(window.prompt("Abono al apartado. Saldo $" + fmt(saldo)));
    if (!monto || monto <= 0) return;
    apiPost("/clients/" + clienteId + "/abonos", { monto, ventaId, nota: "Abono de apartado" }, function () {
        cargarPendientes();
        if (window.showToast) showToast("Abono de apartado registrado");
    });
}

/* Cerrar dropdown al hacer clic fuera — seguro si el elemento no existe aún */
document.addEventListener("click", function(e) {
    const dd    = document.getElementById("pos-dropdown");
    const input = document.getElementById("code");
    if (dd && !dd.contains(e.target) && e.target !== input) hideDropdown();
});

/* Init: llamado desde loadView en index.html */
function initPos() {
    clearTimeout(searchTimer);
    searchTimer = null;
    hideDropdown();
    render();
    cargarPendientes();
    const codeInput = document.getElementById("code");
    if (codeInput) {
        codeInput.value = "";
        codeInput.oninput   = function() { onPosInput(this.value); };
        codeInput.onkeydown = function(e) { handlePosKey(e); };
        codeInput.focus();
    }
}
