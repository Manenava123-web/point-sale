let clientesPage = 0;
let clientesTotalPages = 0;
let clientesCache = [];
let estadoClienteId = null;
let clienteBuscarTimer = null;

const cliMoney = v => "$" + Number(v || 0).toLocaleString("es-MX",
    { minimumFractionDigits: 2, maximumFractionDigits: 2 });

function cliEsc(s) {
    return String(s ?? "").replace(/[&<>"']/g, c => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    }[c]));
}

function cliFecha(f) {
    if (!f) return "";
    let d;
    if (Array.isArray(f)) {
        d = new Date(f[0], (f[1] || 1) - 1, f[2] || 1, f[3] || 0, f[4] || 0, f[5] || 0);
    } else {
        d = new Date(f);
    }
    if (isNaN(d.getTime())) return "";
    return d.toLocaleString("es-MX", {
        day: "2-digit", month: "short", year: "numeric",
        hour: "2-digit", minute: "2-digit"
    });
}

function initClientes() {
    const admin = (localStorage.getItem("role") || "") === "ADMIN";
    const form = document.getElementById("cliente-admin");
    const lista = document.getElementById("cliente-lista-col");
    if (form) form.style.display = admin ? "" : "none";
    if (lista) lista.className = admin ? "col-md-8" : "col-12";
    cargarResumenClientes();
    loadClientes(0);
}

function cargarResumenClientes() {
    apiGet("/clients/resumen", function (d) {
        const cartera = document.getElementById("cli-cartera");
        const n = document.getElementById("cli-con-saldo");
        if (cartera) cartera.textContent = cliMoney(d.cartera);
        if (n) n.textContent = d.clientesConSaldo ?? 0;
    });
}

function buscarClientes() {
    clearTimeout(clienteBuscarTimer);
    clienteBuscarTimer = setTimeout(() => loadClientes(0), 280);
}

function loadClientes(page) {
    if (page !== undefined) clientesPage = page;
    const q = document.getElementById("cliente-buscar")?.value.trim() || "";
    const conSaldo = document.getElementById("cliente-solo-saldo")?.checked ? "true" : "false";
    document.getElementById("clientes-loading").style.display = "block";
    document.getElementById("clientes-table-wrap").style.display = "none";
    document.getElementById("clientes-empty").style.display = "none";
    document.getElementById("clientes-pag").style.display = "none";

    apiGet("/clients?page=" + clientesPage + "&size=15&search=" + encodeURIComponent(q) + "&conSaldo=" + conSaldo,
        function (data) {
            document.getElementById("clientes-loading").style.display = "none";
            clientesCache = data.content || [];
            clientesTotalPages = data.totalPages || 0;
            const total = data.totalElements || 0;
            document.getElementById("clientes-count").textContent =
                total ? total + " cliente" + (total !== 1 ? "s" : "") : "";
            if (clientesCache.length === 0) {
                document.getElementById("clientes-empty").style.display = "block";
                return;
            }
            const admin = (localStorage.getItem("role") || "") === "ADMIN";
            document.getElementById("clientes-list").innerHTML = clientesCache.map((c, i) => {
                const limite = c.limiteCredito > 0 ? cliMoney(c.limiteCredito) : "Sin límite";
                const estado = c.activo
                    ? '<span class="badge" style="background:rgba(34,197,94,.15);color:var(--accent);font-size:.7rem;">Activo</span>'
                    : '<span class="badge" style="background:rgba(239,68,68,.15);color:var(--danger);font-size:.7rem;">Inactivo</span>';
                const adminBtns = admin
                    ? `<button class="btn btn-outline-secondary btn-sm" style="font-size:.72rem;" onclick="editarCliente(${i})">Editar</button>
                       <button class="btn btn-outline-secondary btn-sm" style="font-size:.72rem;" onclick="toggleCliente(${i})">${c.activo ? "Desactivar" : "Activar"}</button>`
                    : "";
                return `<tr>
                  <td>
                    <div style="font-weight:600;">${cliEsc(c.nombre)}</div>
                    <div style="font-size:.75rem;color:var(--text-subtle);">${cliEsc(c.telefono || "")}</div>
                  </td>
                  <td class="text-end" style="font-weight:600;${c.saldo > 0 ? "color:var(--warning);" : ""}">${cliMoney(c.saldo)}</td>
                  <td class="text-end" style="font-size:.82rem;">${limite}</td>
                  <td class="text-center">${estado}</td>
                  <td class="text-center" style="white-space:nowrap;">
                    <button class="btn btn-outline-primary btn-sm" style="font-size:.72rem;" onclick="verEstadoCliente('${c.id}')">Cuenta</button>
                    ${adminBtns}
                  </td>
                </tr>`;
            }).join("");
            const desde = clientesPage * 15 + 1;
            const hasta = Math.min((clientesPage + 1) * 15, total);
            document.getElementById("clientes-pag-info").textContent = desde + "–" + hasta + " de " + total;
            document.getElementById("clientes-prev").disabled = clientesPage === 0;
            document.getElementById("clientes-next").disabled = clientesPage >= clientesTotalPages - 1;
            document.getElementById("clientes-pag").style.display = "flex";
            document.getElementById("clientes-table-wrap").style.display = "block";
        });
}

function clientesPaginar(dir) {
    const next = clientesPage + dir;
    if (next < 0 || next >= clientesTotalPages) return;
    loadClientes(next);
}

function limpiarCliente() {
    document.getElementById("cliente-id").value = "";
    document.getElementById("cliente-nombre").value = "";
    document.getElementById("cliente-tel").value = "";
    document.getElementById("cliente-dir").value = "";
    document.getElementById("cliente-rfc").value = "";
    document.getElementById("cliente-limite").value = "";
    document.getElementById("cliente-notas").value = "";
    document.getElementById("cliente-form-title").textContent = "Nuevo cliente";
    document.getElementById("cliente-cancel-edit").style.display = "none";
}

function editarCliente(i) {
    const c = clientesCache[i];
    if (!c) return;
    document.getElementById("cliente-id").value = c.id;
    document.getElementById("cliente-nombre").value = c.nombre || "";
    document.getElementById("cliente-tel").value = c.telefono || "";
    document.getElementById("cliente-dir").value = c.direccion || "";
    document.getElementById("cliente-rfc").value = c.rfc || "";
    document.getElementById("cliente-limite").value = c.limiteCredito || 0;
    document.getElementById("cliente-notas").value = c.notas || "";
    document.getElementById("cliente-form-title").textContent = "Editar cliente";
    document.getElementById("cliente-cancel-edit").style.display = "block";
    document.getElementById("cliente-nombre").focus();
}

function guardarCliente() {
    const id = document.getElementById("cliente-id").value;
    const body = {
        nombre: document.getElementById("cliente-nombre").value.trim(),
        telefono: document.getElementById("cliente-tel").value.trim(),
        direccion: document.getElementById("cliente-dir").value.trim(),
        rfc: document.getElementById("cliente-rfc").value.trim(),
        limiteCredito: parseFloat(document.getElementById("cliente-limite").value) || 0,
        notas: document.getElementById("cliente-notas").value.trim()
    };
    if (!body.nombre) {
        if (window.showToast) showToast("El nombre es obligatorio", "error");
        return;
    }
    const ok = function () {
        limpiarCliente();
        cargarResumenClientes();
        loadClientes(id ? clientesPage : 0);
        if (window.showToast) showToast(id ? "Cliente actualizado" : "Cliente registrado");
    };
    if (id) apiPut("/clients/" + id, body, ok);
    else apiPost("/clients", body, ok);
}

function toggleCliente(i) {
    const c = clientesCache[i];
    if (!c) return;
    confirmar(
        c.activo ? "Desactivar cliente" : "Activar cliente",
        c.activo
            ? "No se le podrán hacer ventas a crédito nuevas. El saldo pendiente se conserva."
            : "El cliente podrá volver a comprar a crédito.",
        function () {
            apiPatch("/clients/" + c.id + "/activo", {}, function () {
                loadClientes();
                if (window.showToast) showToast(c.activo ? "Cliente desactivado" : "Cliente activado");
            });
        },
        c.activo
    );
}

function verEstadoCliente(id) {
    estadoClienteId = id;
    document.getElementById("abono-monto").value = "";
    document.getElementById("abono-nota").value = "";
    apiGet("/clients/" + id + "/estado", function (d) {
        const c = d.cliente || {};
        document.getElementById("estado-nombre").textContent = c.nombre || "Cliente";
        const disp = d.disponible == null ? "sin límite" : cliMoney(d.disponible) + " disponible";
        document.getElementById("estado-resumen").textContent =
            "Saldo " + cliMoney(d.saldo) + "  ·  Límite " + (c.limiteCredito > 0 ? cliMoney(c.limiteCredito) : "sin límite") + "  ·  " + disp;
        const creditos = d.creditos || [];
        const filaCuenta = (v, accion) => {
            const folio = v.id ? v.id.substring(0, 8).toUpperCase() : "—";
            const cuando = cliFecha(v.fecha);
            return `<div class="cuenta-row">
              <div>
                <div class="abono-nota"><code>${folio}</code></div>
                <div class="abono-meta">${[cuando, "Total " + cliMoney(v.total)].filter(Boolean).join(" · ")}</div>
              </div>
              <div class="cuenta-lado">
                <div class="cuenta-monto">${cliMoney(v.saldoPendiente)}</div>
                ${accion}
              </div>
            </div>`;
        };
        const abiertas = d.abiertas || [];
        const sumaAbiertas = abiertas.reduce((s, v) => s + (Number(v.saldoPendiente) || 0), 0);
        const abiertasTotal = document.getElementById("estado-abiertas-total");
        if (abiertasTotal) {
            abiertasTotal.textContent = abiertas.length
                ? abiertas.length + (abiertas.length === 1 ? " abierta · " : " abiertas · ") + cliMoney(sumaAbiertas)
                : "Sin ventas abiertas";
        }
        document.getElementById("estado-abiertas").innerHTML = abiertas.length
            ? abiertas.map(v => filaCuenta(v,
                '<button class="btn btn-outline-secondary btn-sm" style="font-size:.7rem;" onclick="liquidarDesdeCliente(\'' + v.id + '\',' + v.total + ')">Liquidar</button>'
            )).join("")
            : '<div class="abono-vacio">Sin ventas abiertas</div>';
        const apartados = d.apartados || [];
        const sumaApartados = apartados.reduce((s, v) => s + (Number(v.saldoPendiente) || 0), 0);
        const apartadosTotal = document.getElementById("estado-apartados-total");
        if (apartadosTotal) {
            apartadosTotal.textContent = apartados.length
                ? apartados.length + (apartados.length === 1 ? " apartado · saldo " : " apartados · saldo ") + cliMoney(sumaApartados)
                : "Sin apartados";
        }
        document.getElementById("estado-apartados").innerHTML = apartados.length
            ? apartados.map(v => filaCuenta(v,
                '<button class="btn btn-outline-secondary btn-sm" style="font-size:.7rem;" onclick="abonarApartadoCliente(\'' + v.id + '\',' + (v.saldoPendiente || 0) + ')">Abonar</button>'
            )).join("")
            : '<div class="abono-vacio">Sin apartados</div>';
        const saldoCreditos = creditos
            .filter(v => !v.cancelada && (v.saldoPendiente || 0) > 0.009)
            .reduce((s, v) => s + (Number(v.saldoPendiente) || 0), 0);
        const creditosTotal = document.getElementById("estado-creditos-total");
        if (creditosTotal) {
            creditosTotal.textContent = creditos.length
                ? creditos.length + (creditos.length === 1 ? " crédito · saldo " : " créditos · saldo ") + cliMoney(saldoCreditos)
                : "Sin créditos";
        }
        document.getElementById("estado-creditos").innerHTML = creditos.length
            ? creditos.map(v => {
                const folio = v.id ? v.id.substring(0, 8).toUpperCase() : "—";
                const pendiente = !v.cancelada && (v.saldoPendiente || 0) > 0.009;
                const estado = v.cancelada ? "Cancelada" : (pendiente ? "Pendiente" : "Pagada");
                const cuando = cliFecha(v.fecha);
                return `<div class="credito-row${pendiente ? " credito-pendiente" : ""}">
                  <div>
                    <div class="abono-nota"><code>${folio}</code> ${estado}</div>
                    <div class="abono-meta">${[cuando, "Total " + cliMoney(v.total)].filter(Boolean).join(" · ")}</div>
                  </div>
                  <div class="credito-saldo">${cliMoney(v.saldoPendiente)}</div>
                </div>`;
            }).join("")
            : '<div class="abono-vacio">Sin ventas a crédito</div>';
        const abonos = d.abonos || [];
        const totalAbonos = abonos.reduce((s, a) => s + (Number(a.monto) || 0), 0);
        const totalEl = document.getElementById("estado-abonos-total");
        if (totalEl) {
            totalEl.textContent = abonos.length
                ? abonos.length + (abonos.length === 1 ? " abono · " : " abonos · ") + cliMoney(totalAbonos)
                : "Sin abonos";
        }
        document.getElementById("estado-abonos").innerHTML = abonos.length
            ? abonos.map(a => {
                const cuando = cliFecha(a.fecha);
                const quien = a.usuario ? cliEsc(a.usuario) : "";
                const meta = [cuando, quien].filter(Boolean).join(" · ");
                return `<div class="abono-row">
                  <div>
                    <div class="abono-nota">${cliEsc(a.nota || "Abono")}</div>
                    ${meta ? `<div class="abono-meta">${meta}</div>` : ""}
                  </div>
                  <div class="abono-monto">${cliMoney(a.monto)}</div>
                </div>`;
            }).join("")
            : '<div class="abono-vacio">Todavía no hay abonos de este cliente</div>';
        document.getElementById("modal-cliente").style.display = "block";
    });
}

function cerrarEstadoCliente() {
    document.getElementById("modal-cliente").style.display = "none";
    estadoClienteId = null;
}

function liquidarDesdeCliente(id, total) {
    const recibido = parseFloat(window.prompt("Monto recibido para liquidar en efectivo", String(total)));
    if (!recibido && recibido !== 0) return;
    apiPost("/sales/" + id + "/liquidar", { tipoPago: "EFECTIVO", montoPagado: recibido }, function () {
        if (window.showToast) showToast("Venta abierta liquidada");
        verEstadoCliente(estadoClienteId);
        cargarResumenClientes();
    });
}

function abonarApartadoCliente(ventaId, saldo) {
    if (!estadoClienteId) return;
    const monto = parseFloat(window.prompt("Abono al apartado. Saldo $" + saldo));
    if (!monto || monto <= 0) return;
    apiPost("/clients/" + estadoClienteId + "/abonos", { monto, ventaId, nota: "Abono de apartado" }, function () {
        if (window.showToast) showToast("Abono de apartado registrado");
        verEstadoCliente(estadoClienteId);
        cargarResumenClientes();
        loadClientes();
    });
}

function registrarAbono() {
    if (!estadoClienteId) return;
    const monto = parseFloat(document.getElementById("abono-monto").value);
    if (!monto || monto <= 0) {
        if (window.showToast) showToast("Indica el monto del abono", "error");
        return;
    }
    apiPost("/clients/" + estadoClienteId + "/abonos", {
        monto,
        nota: document.getElementById("abono-nota").value.trim()
    }, function () {
        if (window.showToast) showToast("Abono registrado");
        verEstadoCliente(estadoClienteId);
        cargarResumenClientes();
        loadClientes();
    });
}
