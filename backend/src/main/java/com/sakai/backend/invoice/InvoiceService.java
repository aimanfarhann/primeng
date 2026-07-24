package com.sakai.backend.invoice;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.sakai.backend.order.AddressSnapshot;
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderItem;
import com.sakai.backend.order.OrderItemRepository;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Renders an order as a one-page PDF invoice (INV-{orderNumber}). Totals are
 * taken verbatim from the order snapshot — never recomputed — so the invoice
 * always matches what the customer paid.
 */
@Service
public class InvoiceService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneOffset.UTC);
    private static final Font H1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
    private static final Font LABEL = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font BODY = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font TH = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font TD = FontFactory.getFont(FontFactory.HELVETICA, 9);

    private final OrderItemRepository orderItemRepository;
    private final String storeName;

    public InvoiceService(OrderItemRepository orderItemRepository,
                          @Value("${app.notifications.store-name:Sakai Store}") String storeName) {
        this.orderItemRepository = orderItemRepository;
        this.storeName = storeName;
    }

    public String invoiceNumber(Order order) {
        return "INV-" + order.getOrderNumber();
    }

    @Transactional(readOnly = true)
    public byte[] render(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        Document document = new Document(PageSize.A4, 48, 48, 48, 48);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(header(order));
            document.add(billTo(order));
            document.add(lineItems(items));
            document.add(totals(order));
            document.add(footer());
            document.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to render invoice for order " + order.getOrderNumber(), e);
        }
        return out.toByteArray();
    }

    private Element header(Order order) throws DocumentException {
        PdfPTable table = fullWidth(2);
        table.setWidths(new int[] {6, 4});
        table.addCell(borderless(new Paragraph(storeName, H1), Element.ALIGN_LEFT));

        Paragraph meta = new Paragraph();
        meta.add(new Phrase("TAX INVOICE\n", LABEL));
        meta.add(new Phrase(invoiceNumber(order) + "\n", BODY));
        meta.add(new Phrase("Order: " + order.getOrderNumber() + "\n", BODY));
        meta.add(new Phrase("Date: " + DATE.format(order.getPlacedAt() != null
                ? order.getPlacedAt() : order.getCreatedAt()) + "\n", BODY));
        meta.add(new Phrase("Status: " + order.getStatus().name(), BODY));
        table.addCell(borderless(meta, Element.ALIGN_RIGHT));
        table.setSpacingAfter(16);
        return table;
    }

    private Element billTo(Order order) {
        Paragraph block = new Paragraph();
        block.add(new Phrase("Bill To\n", LABEL));
        AddressSnapshot address = order.getBillingAddress() != null
                ? order.getBillingAddress() : order.getShippingAddress();
        if (address != null) {
            appendLine(block, address.recipientName());
            appendLine(block, address.line1());
            appendLine(block, address.line2());
            appendLine(block, joinNonBlank(address.city(), address.state(), address.postcode()));
            appendLine(block, address.country());
            appendLine(block, address.phone());
        }
        appendLine(block, order.getCustomerEmail());
        block.setSpacingAfter(16);
        return block;
    }

    private Element lineItems(List<OrderItem> items) throws DocumentException {
        PdfPTable table = fullWidth(5);
        table.setWidths(new int[] {8, 4, 2, 3, 3});
        table.addCell(th("Item", Element.ALIGN_LEFT));
        table.addCell(th("SKU", Element.ALIGN_LEFT));
        table.addCell(th("Qty", Element.ALIGN_CENTER));
        table.addCell(th("Unit (RM)", Element.ALIGN_RIGHT));
        table.addCell(th("Total (RM)", Element.ALIGN_RIGHT));
        for (OrderItem item : items) {
            table.addCell(td(item.getProductNameSnapshot(), Element.ALIGN_LEFT));
            table.addCell(td(item.getSkuSnapshot(), Element.ALIGN_LEFT));
            table.addCell(td(Integer.toString(item.getQuantity()), Element.ALIGN_CENTER));
            table.addCell(td(amount(item.getUnitPrice()), Element.ALIGN_RIGHT));
            table.addCell(td(amount(item.getLineTotal()), Element.ALIGN_RIGHT));
        }
        table.setSpacingAfter(12);
        return table;
    }

    private Element totals(Order order) {
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(45);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        totalRow(table, "Subtotal", amount(order.getSubtotal()), false);
        if (order.getDiscountTotal() != null && order.getDiscountTotal().signum() > 0) {
            totalRow(table, "Discount", "-" + amount(order.getDiscountTotal()), false);
        }
        totalRow(table, "Shipping", amount(order.getShippingTotal()), false);
        totalRow(table, "Tax", amount(order.getTaxTotal()), false);
        totalRow(table, "Grand Total (" + order.getCurrency() + ")", amount(order.getGrandTotal()), true);
        table.setSpacingAfter(20);
        return table;
    }

    private Element footer() {
        Paragraph footer = new Paragraph("Thank you for shopping with " + storeName + ".", BODY);
        footer.setAlignment(Element.ALIGN_CENTER);
        return footer;
    }

    // ---- Cell / formatting helpers ----

    private void totalRow(PdfPTable table, String label, String value, boolean bold) {
        Font font = bold ? LABEL : BODY;
        PdfPCell labelCell = new PdfPCell(new Phrase(label, font));
        labelCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        labelCell.setBorder(bold ? PdfPCell.TOP : PdfPCell.NO_BORDER);
        labelCell.setPadding(4);
        PdfPCell valueCell = new PdfPCell(new Phrase(value, font));
        valueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        valueCell.setBorder(bold ? PdfPCell.TOP : PdfPCell.NO_BORDER);
        valueCell.setPadding(4);
        table.addCell(labelCell);
        table.addCell(valueCell);
    }

    private PdfPTable fullWidth(int columns) {
        PdfPTable table = new PdfPTable(columns);
        table.setWidthPercentage(100);
        return table;
    }

    private PdfPCell borderless(Element content, int alignment) {
        PdfPCell cell = new PdfPCell();
        cell.addElement(content);
        cell.setBorder(PdfPCell.NO_BORDER);
        cell.setHorizontalAlignment(alignment);
        return cell;
    }

    private PdfPCell th(String text, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, TH));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(5);
        cell.setGrayFill(0.92f);
        return cell;
    }

    private PdfPCell td(String text, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, TD));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(5);
        return cell;
    }

    private String amount(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        return safe.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private void appendLine(Paragraph block, String text) {
        if (text != null && !text.isBlank()) {
            block.add(new Phrase(text + "\n", BODY));
        }
    }

    private String joinNonBlank(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part != null && !part.isBlank()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(part);
            }
        }
        return sb.toString();
    }
}
