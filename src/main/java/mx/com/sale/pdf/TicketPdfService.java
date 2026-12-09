package mx.com.sale.pdf;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;
import com.itextpdf.text.pdf.draw.LineSeparator;
import lombok.RequiredArgsConstructor;
import mx.com.sale.model.Abono;
import mx.com.sale.model.Cliente;
import mx.com.sale.model.CorteCaja;
import mx.com.sale.model.NegocioConfig;
import mx.com.sale.model.Producto;
import mx.com.sale.model.Venta;
import mx.com.sale.service.CreditoService;
import mx.com.sale.service.NegocioConfigService;
import mx.com.sale.service.UsuarioService;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketPdfService {

    final NegocioConfigService configSvc;
    final UsuarioService        userSvc;

    /* BaseFont con CP1252 para renderizar correctamente caracteres acentuados */
    private static final BaseFont BF_COURIER;
    private static final BaseFont BF_HELVETICA;

    static {
        try {
            BF_COURIER   = BaseFont.createFont(BaseFont.COURIER,   BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            BF_HELVETICA = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /* Ticket (térmica 80mm) – fuentes fijas, sin mutación */
    private static final Font TK_TITLE  = new Font(BF_COURIER, 13, Font.BOLD);
    private static final Font TK_NORMAL = new Font(BF_COURIER,  9);
    private static final Font TK_SMALL  = new Font(BF_COURIER,  8);
    private static final Font TK_TOTAL  = new Font(BF_COURIER, 11, Font.BOLD);

    /* Reportes A4 – factory methods: cada llamada produce una nueva instancia */
    private static Font fTitle()   { return new Font(BF_HELVETICA, 15, Font.BOLD); }
    private static Font fSection() { return new Font(BF_HELVETICA, 10, Font.BOLD); }
    private static Font fNormal()  { return new Font(BF_HELVETICA, 10); }
    private static Font fSmall()   { return new Font(BF_HELVETICA,  9); }
    private static Font fTotal()   { return new Font(BF_HELVETICA, 11, Font.BOLD); }
    private static Font fHeader()  { return new Font(BF_HELVETICA, 10, Font.BOLD, BaseColor.WHITE); }

    private static final DateTimeFormatter FMT      = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter FMT_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FMT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // ── Ticket de venta ───────────────────────────────────────────────────────
    public byte[] generar(Venta v) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(new Rectangle(216f, 800f), 12, 12, 14, 14);
        PdfWriter.getInstance(doc, out);
        doc.open();

        NegocioConfig cfg = configSvc.get();
        if (ok(cfg.getLogo())) {
            try {
                Image img = Image.getInstance(decodeLogo(cfg.getLogo()));
                img.scaleToFit(120f, 60f);
                img.setAlignment(Element.ALIGN_CENTER);
                doc.add(img);
                doc.add(gap(3f));
            } catch (Exception ignored) {}
        }
        doc.add(pCenter(cfg.getNombre(), TK_TITLE));
        if (ok(cfg.getDireccion())) doc.add(pCenter(cfg.getDireccion(), TK_SMALL));
        if (ok(cfg.getTelefono()))  doc.add(pCenter("Tel. " + cfg.getTelefono(), TK_SMALL));
        doc.add(tkLine());
        doc.add(gap(2f));

        doc.add(new Paragraph("Folio : " + folio(v.getId()), TK_SMALL));
        if (v.getFecha()   != null) doc.add(new Paragraph("Fecha : " + v.getFecha().format(FMT), TK_SMALL));
        if (v.getUsuario() != null) doc.add(new Paragraph("Cajero: " + userSvc.resolveNombre(v.getUsuario()), TK_SMALL));
        doc.add(tkLine());

        for (Producto p : v.getItems())
            doc.add(new Paragraph(
                    String.format("%-20s %7.2f", cut(p.getName(), 20), p.getPrice()), TK_NORMAL));

        doc.add(tkLine());
        doc.add(new Paragraph(String.format("TOTAL:         $%8.2f", v.getTotal()), TK_TOTAL));
        if (ok(v.getClienteNombre())) {
            doc.add(new Paragraph("Cliente: " + cut(v.getClienteNombre(), 24), TK_SMALL));
        }
        if (esCredito(v) || esCuenta(v)) {
            if (!"ABIERTA".equals(v.getEstado())) {
                doc.add(new Paragraph(String.format("Anticipo:      $%8.2f", anticipo(v)), TK_SMALL));
            }
            doc.add(new Paragraph(String.format("SALDO:         $%8.2f", saldo(v)), TK_TOTAL));
            doc.add(new Paragraph(leyenda(v), TK_SMALL));
        }
        doc.add(tkLine());
        doc.add(gap(4f));
        doc.add(pCenter("Gracias por su compra", TK_SMALL));
        doc.add(pCenter("Vuelva pronto", TK_SMALL));

        doc.close();
        return out.toByteArray();
    }

    // ── Corte diario ─────────────────────────────────────────────────────────
    public byte[] generarCorte(CorteCaja corte, List<Venta> ventas, List<Abono> abonos) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = a4();
        PdfWriter.getInstance(doc, out);
        doc.open();

        header(doc, "CORTE DIARIO DE CAJA",
                "Fecha: " + corte.getFecha().format(FMT_DATE));

        PdfPTable tabla = tabla(new float[]{2f, 1.5f, 2f, 2f});
        for (String h : new String[]{"Folio", "Hora", "Cajero", "Total"}) tabla.addCell(th(h));
        for (Venta v : ventas) {
            td(tabla, folio(v.getId()));
            td(tabla, v.getFecha()   != null ? v.getFecha().format(FMT_HORA) : "-");
            td(tabla, userSvc.resolveNombre(v.getUsuario()));
            td(tabla, String.format("$%.2f", v.getTotal()));
        }
        doc.add(tabla);
        doc.add(hr());

        double creditoOtorgado = ventas.stream().filter(this::esCredito)
                .mapToDouble(v -> v.getTotal() - anticipo(v)).sum();
        double efectivoVentas = ventas.stream().mapToDouble(v -> {
            if ("ABIERTA".equals(v.getEstado())) return 0;
            if (esCredito(v) || "APARTADO".equals(v.getTipoPago())) return anticipo(v);
            return v.getTotal();
        }).sum();
        double abiertas = ventas.stream().filter(v -> "ABIERTA".equals(v.getEstado()))
                .mapToDouble(Venta::getTotal).sum();
        double apartados = ventas.stream()
                .filter(v -> "APARTADO".equals(v.getEstado()))
                .mapToDouble(this::saldo).sum();
        double abonosCaja = abonos == null ? 0 : abonos.stream().mapToDouble(Abono::getMonto).sum();

        PdfPTable res = resTable();
        row(res, "Total ventas:",      String.valueOf(corte.getVentas()));
        double importeCerrado = corte.getTotal() - abiertas - ventas.stream()
                .filter(v -> "APARTADO".equals(v.getEstado())).mapToDouble(Venta::getTotal).sum();
        row(res, "Importe vendido:",   String.format("$%.2f", importeCerrado));
        row(res, "Crédito otorgado:",  String.format("$%.2f", creditoOtorgado));
        row(res, "Ventas abiertas:",   String.format("$%.2f", abiertas));
        row(res, "Apartado pendiente:", String.format("$%.2f", apartados));
        row(res, "Efectivo de ventas:", String.format("$%.2f", efectivoVentas));
        row(res, "Abonos cobrados:",   String.format("$%.2f", abonosCaja));
        row(res, "Efectivo en caja:",  String.format("$%.2f", efectivoVentas + abonosCaja));
        doc.add(res);
        doc.add(footer());

        doc.close();
        return out.toByteArray();
    }

    // ── Reporte semanal / mensual ─────────────────────────────────────────────
    public byte[] generarReporteVentas(String titulo, List<Venta> ventas,
                                        LocalDate inicio, LocalDate fin) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = a4();
        PdfWriter.getInstance(doc, out);
        doc.open();

        header(doc, titulo,
                "Período: " + inicio.format(FMT_DATE) + " al " + fin.format(FMT_DATE));

        PdfPTable tabla = tabla(new float[]{1.5f, 1.5f, 1f, 1.8f, 2.2f, 1.6f});
        for (String h : new String[]{"Folio", "Fecha", "Hora", "Cajero", "Cliente", "Total"}) tabla.addCell(th(h));
        for (Venta v : ventas) {
            td(tabla, folio(v.getId()));
            td(tabla, v.getFecha() != null ? v.getFecha().format(FMT_DATE) : "-");
            td(tabla, v.getFecha() != null ? v.getFecha().format(FMT_HORA) : "-");
            td(tabla, userSvc.resolveNombre(v.getUsuario()));
            td(tabla, ok(v.getClienteNombre()) ? v.getClienteNombre() : "-");
            td(tabla, String.format("$%.2f", v.getTotal()));
        }
        doc.add(tabla);
        doc.add(hr());

        double total   = ventas.stream().mapToDouble(Venta::getTotal).sum();
        double prom    = ventas.isEmpty() ? 0 : total / ventas.size();
        double credito = ventas.stream().filter(this::esCredito).mapToDouble(v -> v.getTotal() - anticipo(v)).sum();

        PdfPTable res = resTable();
        row(res, "Total ventas:",    String.valueOf(ventas.size()));
        row(res, "Importe total:",   String.format("$%.2f", total));
        row(res, "Crédito otorgado:", String.format("$%.2f", credito));
        row(res, "Promedio/venta:",  String.format("$%.2f", prom));
        doc.add(res);
        doc.add(footer());

        doc.close();
        return out.toByteArray();
    }

    // ── Reporte bajo stock ───────────────────────────────────────────────────
    public byte[] generarBajoStock(List<Producto> productos) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = a4();
        PdfWriter.getInstance(doc, out);
        doc.open();

        header(doc, "ALERTA DE BAJO STOCK",
                "Productos con 10 o menos unidades  ·  " + LocalDate.now().format(FMT_DATE));

        PdfPTable tabla = tabla(new float[]{3.5f, 1.5f, 1f, 1.8f});
        for (String h : new String[]{"Nombre", "Código", "Stock", "Precio"}) tabla.addCell(th(h));

        for (Producto p : productos) {
            td(tabla, p.getName());
            td(tabla, ok(p.getCode()) ? p.getCode() : "-");

            Font sf = p.getStock() <= 5
                    ? new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, new BaseColor(200, 50, 50))
                    : new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, new BaseColor(160, 110, 0));
            PdfPCell sc = new PdfPCell(new Phrase(String.valueOf(p.getStock()), sf));
            sc.setPadding(5);
            sc.setHorizontalAlignment(Element.ALIGN_CENTER);
            sc.setBorderColor(new BaseColor(210, 210, 210));
            tabla.addCell(sc);

            td(tabla, String.format("$%.2f", p.getPrice()));
        }
        doc.add(tabla);
        doc.add(footer());

        doc.close();
        return out.toByteArray();
    }

    public byte[] generarCartera(List<Cliente> clientes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = a4();
        PdfWriter.getInstance(doc, out);
        doc.open();

        header(doc, "CARTERA DE CREDITO",
                "Clientes con saldo pendiente  ·  " + LocalDate.now().format(FMT_DATE));

        PdfPTable tabla = tabla(new float[]{3f, 1.6f, 1.6f, 1.6f});
        for (String h : new String[]{"Cliente", "Teléfono", "Límite", "Saldo"}) tabla.addCell(th(h));
        for (Cliente c : clientes) {
            td(tabla, c.getNombre());
            td(tabla, ok(c.getTelefono()) ? c.getTelefono() : "-");
            td(tabla, c.getLimiteCredito() > 0 ? String.format("$%.2f", c.getLimiteCredito()) : "Sin límite");
            td(tabla, String.format("$%.2f", c.getSaldo()));
        }
        doc.add(tabla);
        doc.add(hr());

        double total = clientes.stream().mapToDouble(Cliente::getSaldo).sum();
        PdfPTable res = resTable();
        row(res, "Clientes:", String.valueOf(clientes.size()));
        row(res, "Cartera:",  String.format("$%.2f", total));
        doc.add(res);
        doc.add(footer());
        doc.close();
        return out.toByteArray();
    }

    public byte[] generarEstadoCuenta(Cliente cliente, List<Venta> creditos, List<Abono> abonos) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = a4();
        PdfWriter.getInstance(doc, out);
        doc.open();

        String sub = cliente.getNombre();
        if (ok(cliente.getTelefono())) sub += "  ·  Tel. " + cliente.getTelefono();
        header(doc, "ESTADO DE CUENTA", sub);

        PdfPTable ficha = resTable();
        row(ficha, "Saldo:", cliente.getSaldo() > 0 ? String.format("$%.2f", cliente.getSaldo()) : "$0.00");
        row(ficha, "Límite:", cliente.getLimiteCredito() > 0
                ? String.format("$%.2f", cliente.getLimiteCredito()) : "Sin límite");
        Double disponible = CreditoService.disponible(cliente);
        if (disponible != null) row(ficha, "Disponible:", String.format("$%.2f", disponible));
        doc.add(ficha);

        Paragraph tit = new Paragraph("Ventas a crédito", fSection());
        tit.setSpacingBefore(12f);
        doc.add(tit);
        PdfPTable ventas = tabla(new float[]{1.4f, 1.8f, 1.5f, 1.5f, 1.5f, 1.4f});
        for (String h : new String[]{"Folio", "Fecha", "Total", "Anticipo", "Saldo", "Estado"}) ventas.addCell(th(h));
        for (Venta v : creditos) {
            td(ventas, folio(v.getId()));
            td(ventas, v.getFecha() != null ? v.getFecha().format(FMT_DATE) : "-");
            td(ventas, String.format("$%.2f", v.getTotal()));
            td(ventas, String.format("$%.2f", anticipo(v)));
            td(ventas, String.format("$%.2f", saldo(v)));
            td(ventas, v.isCancelada() ? "Cancelada" : (saldo(v) <= 0.009 ? "Pagada" : "Pendiente"));
        }
        doc.add(ventas);

        Paragraph titAb = new Paragraph("Abonos", fSection());
        titAb.setSpacingBefore(12f);
        doc.add(titAb);
        PdfPTable pagos = tabla(new float[]{2f, 1.5f, 2f, 3f});
        for (String h : new String[]{"Fecha", "Monto", "Registró", "Nota"}) pagos.addCell(th(h));
        if (abonos == null || abonos.isEmpty()) {
            td(pagos, "-");
            td(pagos, "-");
            td(pagos, "-");
            td(pagos, "Sin abonos");
        } else {
            for (Abono a : abonos) {
                td(pagos, a.getFecha() != null ? a.getFecha().format(FMT) : "-");
                td(pagos, String.format("$%.2f", a.getMonto()));
                td(pagos, ok(a.getUsuario()) ? a.getUsuario() : "-");
                td(pagos, ok(a.getNota()) ? a.getNota() : "-");
            }
        }
        doc.add(pagos);
        doc.add(footer());
        doc.close();
        return out.toByteArray();
    }

    private boolean esCredito(Venta v) {
        return v != null && "CREDITO".equals(v.getTipoPago());
    }

    private boolean esCuenta(Venta v) {
        if (v == null) return false;
        return "ABIERTA".equals(v.getEstado()) || "ABIERTA".equals(v.getTipoPago())
                || "APARTADO".equals(v.getTipoPago());
    }

    private String leyenda(Venta v) {
        if ("ABIERTA".equals(v.getEstado())) return "VENTA ABIERTA";
        if ("APARTADO".equals(v.getTipoPago())) return "APARTADO";
        return "VENTA A CREDITO";
    }

    private double anticipo(Venta v) {
        return v.getMontoPagado() == null ? 0 : v.getMontoPagado();
    }

    private double saldo(Venta v) {
        return v.getSaldoPendiente() == null ? 0 : v.getSaldoPendiente();
    }

    // ── Helpers de layout ────────────────────────────────────────────────────

    private void header(Document doc, String titulo, String sub) throws DocumentException {
        NegocioConfig cfg = configSvc.get();

        if (ok(cfg.getLogo())) {
            try {
                Image img = Image.getInstance(decodeLogo(cfg.getLogo()));
                img.scaleToFit(110f, 55f);
                img.setAlignment(Element.ALIGN_CENTER);
                doc.add(img);
                doc.add(new Paragraph(" ") {{ setSpacingAfter(3f); }});
            } catch (Exception ignored) {}
        }

        Paragraph nom = new Paragraph(cfg.getNombre(), fTitle());
        nom.setAlignment(Element.ALIGN_CENTER);
        nom.setSpacingAfter(2f);
        doc.add(nom);

        String info = ok(cfg.getDireccion()) ? cfg.getDireccion() : "";
        if (ok(cfg.getTelefono())) info += (info.isEmpty() ? "" : "  ·  Tel. ") + cfg.getTelefono();
        if (!info.isEmpty()) {
            Paragraph pi = new Paragraph(info, fSmall());
            pi.setAlignment(Element.ALIGN_CENTER);
            pi.setSpacingAfter(4f);
            doc.add(pi);
        }

        doc.add(hr());

        Paragraph pt = new Paragraph(titulo, fSection());
        pt.setAlignment(Element.ALIGN_CENTER);
        pt.setSpacingBefore(6f);
        pt.setSpacingAfter(3f);
        doc.add(pt);

        Paragraph ps = new Paragraph(sub, fNormal());
        ps.setAlignment(Element.ALIGN_CENTER);
        ps.setSpacingAfter(6f);
        doc.add(ps);

        doc.add(hr());
    }

    private Document a4() {
        return new Document(PageSize.A4, 45, 45, 50, 50);
    }

    private PdfPTable tabla(float[] widths) throws DocumentException {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        t.setSpacingBefore(8f);
        return t;
    }

    private PdfPCell th(String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto, fHeader()));
        c.setBackgroundColor(new BaseColor(40, 44, 52));
        c.setPadding(6f);
        c.setBorderColor(new BaseColor(60, 64, 72));
        return c;
    }

    private void td(PdfPTable t, String texto) {
        PdfPCell c = new PdfPCell(new Phrase(texto != null ? texto : "", fNormal()));
        c.setPadding(5f);
        c.setBorderColor(new BaseColor(210, 210, 210));
        t.addCell(c);
    }

    private PdfPTable resTable() throws DocumentException {
        PdfPTable t = new PdfPTable(new float[]{3f, 2f});
        t.setWidthPercentage(45);
        t.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.setSpacingBefore(8f);
        return t;
    }

    private void row(PdfPTable t, String label, String valor) {
        PdfPCell l = new PdfPCell(new Phrase(label, fSection()));
        l.setBorder(Rectangle.NO_BORDER);
        l.setPadding(4f);
        t.addCell(l);

        PdfPCell v = new PdfPCell(new Phrase(valor, fTotal()));
        v.setBorder(Rectangle.NO_BORDER);
        v.setPadding(4f);
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(v);
    }

    private Paragraph hr() {
        Paragraph p = new Paragraph(new Chunk(
                new LineSeparator(0.5f, 100f, new BaseColor(180, 180, 180), Element.ALIGN_CENTER, -2f)));
        p.setSpacingBefore(4f);
        p.setSpacingAfter(4f);
        return p;
    }

    private Paragraph tkLine() {
        return new Paragraph("--------------------------------", TK_SMALL);
    }

    private Paragraph footer() {
        Paragraph p = new Paragraph("Generado el " + LocalDateTime.now().format(FMT), fSmall());
        p.setAlignment(Element.ALIGN_RIGHT);
        p.setSpacingBefore(10f);
        return p;
    }

    private Paragraph pCenter(String text, Font font) {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        return p;
    }

    private Paragraph gap(float pts) {
        Paragraph p = new Paragraph(" ");
        p.setSpacingAfter(pts);
        return p;
    }

    private String folio(String id) {
        if (id == null || id.length() < 8) return id != null ? id.toUpperCase() : "-";
        return id.substring(0, 8).toUpperCase();
    }

    private String cut(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    private boolean ok(String s) {
        return s != null && !s.isBlank();
    }

    private byte[] decodeLogo(String dataUrl) {
        int comma = dataUrl.indexOf(',');
        String b64 = comma >= 0 ? dataUrl.substring(comma + 1) : dataUrl;
        return java.util.Base64.getDecoder().decode(b64);
    }
}
