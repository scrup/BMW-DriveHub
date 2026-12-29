package tn.esprit.eventservice.service;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.repository.TicketRepository;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TicketPdfService {

    private static final Color BMW_BLACK = new Color(11, 13, 18);        // #0B0D12
    private static final Color BMW_BLUE = new Color(28, 105, 212);       // #1C69D4
    private static final Color BMW_DARK_BLUE = new Color(0, 45, 114);    // #002D72
    private static final Color BMW_RED = new Color(220, 38, 38);         // #DC2626
    private static final Color TEXT_PRIMARY = new Color(17, 24, 39);     // #111827
    private static final Color TEXT_MUTED = new Color(107, 114, 128);    // #6B7280
    private static final Color BORDER_LIGHT = new Color(229, 231, 235);  // #E5E7EB
    private static final Color SURFACE_SOFT = new Color(248, 250, 252);  // #F8FAFC
    private static final Color VALID_GREEN = new Color(5, 150, 105);     // #059669
    private static final Color VALID_BG = new Color(236, 253, 245);      // #ECFDF5
    private static final Color USED_BG = new Color(254, 242, 242);       // #FEF2F2

    private static final int MAX_USER_ID_LENGTH = 64;
    private static final DateTimeFormatter INSTANT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TicketRepository ticketRepository;
    private final ITicketService ticketService;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    /**
     * Dynamically generates a single-page A4 PDF ticket in memory.
     * No personal data (first name, last name, email) is invented or fetched from external services,
     * and no PDF file is persisted in MariaDB or on disk.
     */
    @Transactional(readOnly = true)
    public TicketPdfDocument generateTicketPdf(UUID ticketId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("TICKET_NOT_FOUND", "Ticket not found: " + ticketId));

        Registration registration = ticket.getRegistration();
        if (registration == null || !Objects.equals(registration.getUserId(), normalizedUserId)) {
            throw new ConflictException(
                    "TICKET_OWNERSHIP_MISMATCH",
                    "This ticket does not belong to the specified user."
            );
        }
        if (registration.getStatus() != RegistrationStatus.CONFIRMED) {
            throw new ConflictException(
                    "REGISTRATION_CANCELLED",
                    "Ticket PDF download is unavailable for a cancelled registration."
            );
        }

        Event event = registration.getEvent();
        if (event == null) {
            throw new ResourceNotFoundException("EVENT_NOT_FOUND", "Associated event not found for ticket: " + ticketId);
        }

        // Reuse the existing ZXing QR code generator (encodes only the opaque ticketCode).
        byte[] qrPng = ticketService.generateQrCode(ticketId, normalizedUserId);
        byte[] pdfBytes = renderPdf(ticket, registration, event, qrPng);
        String filename = buildSafeFilename(ticket.getTicketCode());

        return new TicketPdfDocument(pdfBytes, filename);
    }

    private byte[] renderPdf(Ticket ticket, Registration registration, Event event, byte[] qrPng) {
        ZoneId zoneId = resolveZoneId();
        boolean isUsed = Boolean.TRUE.equals(ticket.getUsed());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 30, 30, 24, 24);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.addTitle("BMW DriveHub - Official Event Ticket");
            document.addSubject(event.getTitle());
            document.addCreator("BMW DriveHub Event Service");
            document.open();

            addHeaderBanner(document, writer, event, isUsed);
            addAccentBar(document);
            addSpacer(document, 8);

            if (event.getStatus() == EventStatus.POSTPONED) {
                addStatusNoticeBanner(
                        document,
                        "POSTPONED - Check-in is suspended until a new date is announced.",
                        new Color(180, 83, 9),
                        new Color(255, 251, 235)
                );
                addSpacer(document, 8);
            } else if (isUsed) {
                addUsedBanner(document, ticket.getCheckInDate(), zoneId);
                addSpacer(document, 8);
            }

            addEventSection(document, event);
            addSpacer(document, 8);

            addTicketAndQrSection(document, ticket, registration, qrPng, zoneId, isUsed,
                    event.getStatus() == EventStatus.POSTPONED);
            addSpacer(document, 8);

            addInstructionsSection(document, zoneId);
            addSpacer(document, 10);

            addFooter(document);
            document.close();
            return out.toByteArray();
        } catch (DocumentException | IOException ex) {
            throw new IllegalStateException("Failed to generate ticket PDF.", ex);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
        }
    }

    private void addHeaderBanner(Document document, PdfWriter writer, Event event, boolean isUsed)
            throws DocumentException {
        PdfPTable header = new PdfPTable(3);
        header.setWidthPercentage(100);
        header.setWidths(new float[]{12f, 64f, 24f});

        // Vector BMW Roundel logo cell (no external image/URL required)
        PdfPCell logoCell = new PdfPCell(createBmwRoundelImage(writer, 38f));
        logoCell.setBackgroundColor(BMW_BLACK);
        logoCell.setBorder(Rectangle.NO_BORDER);
        logoCell.setPaddingLeft(14);
        logoCell.setPaddingTop(14);
        logoCell.setPaddingBottom(14);
        logoCell.setPaddingRight(4);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logoCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        header.addCell(logoCell);

        Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 23f, Color.WHITE);
        Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, new Color(194, 205, 220));

        Paragraph title = new Paragraph("BMW DriveHub", titleFont);
        title.setLeading(26);
        Paragraph subtitle = new Paragraph("Official Event Ticket", subtitleFont);
        subtitle.setSpacingBefore(3);

        PdfPCell leftCell = new PdfPCell();
        leftCell.setBackgroundColor(BMW_BLACK);
        leftCell.setBorder(Rectangle.NO_BORDER);
        leftCell.setPaddingTop(14);
        leftCell.setPaddingBottom(14);
        leftCell.setPaddingLeft(6);
        leftCell.setPaddingRight(8);
        leftCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        leftCell.addElement(title);
        leftCell.addElement(subtitle);
        header.addCell(leftCell);

        boolean isPostponed = event.getStatus() == EventStatus.POSTPONED;
        Font badgeFont = FontFactory.getFont(
                FontFactory.HELVETICA_BOLD,
                10.5f,
                isUsed ? Color.WHITE : new Color(209, 250, 229)
        );
        String badgeLabel = isPostponed ? "POSTPONED" : (isUsed ? "USED" : "VALID");
        Paragraph badgeText = new Paragraph(badgeLabel, badgeFont);
        badgeText.setAlignment(Element.ALIGN_CENTER);

        PdfPCell badgeBox = new PdfPCell(badgeText);
        badgeBox.setBackgroundColor(isPostponed ? new Color(180, 83, 9) : (isUsed ? BMW_RED : BMW_BLUE));
        badgeBox.setBorder(Rectangle.NO_BORDER);
        badgeBox.setPaddingTop(7);
        badgeBox.setPaddingBottom(7);
        badgeBox.setPaddingLeft(10);
        badgeBox.setPaddingRight(10);

        PdfPTable badgeWrapper = new PdfPTable(1);
        badgeWrapper.setWidthPercentage(90);
        badgeWrapper.addCell(badgeBox);

        PdfPCell rightCell = new PdfPCell();
        rightCell.setBackgroundColor(BMW_BLACK);
        rightCell.setBorder(Rectangle.NO_BORDER);
        rightCell.setPadding(14);
        rightCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        rightCell.addElement(badgeWrapper);
        header.addCell(rightCell);

        document.add(header);
    }

    private Image createBmwRoundelImage(PdfWriter writer, float size) throws DocumentException {
        PdfContentByte cb = writer.getDirectContent();
        PdfTemplate template = cb.createTemplate(size, size);
        float cx = size / 2f;
        float cy = size / 2f;
        float outerR = (size / 2f) - 1f;
        float innerR = outerR * 0.62f;

        // Outer metallic ring
        template.setColorFill(new Color(209, 213, 219));
        template.circle(cx, cy, outerR);
        template.fill();

        // Black ring
        template.setColorFill(BMW_BLACK);
        template.circle(cx, cy, outerR - 1.4f);
        template.fill();

        // Inner white circle
        template.setColorFill(Color.WHITE);
        template.circle(cx, cy, innerR);
        template.fill();

        // Top-left & bottom-right BMW blue quadrants
        drawQuarter(template, cx, cy, innerR - 0.5f, 90f, 90f, BMW_BLUE);
        drawQuarter(template, cx, cy, innerR - 0.5f, 270f, 90f, BMW_BLUE);

        // Inner ring stroke
        template.setColorStroke(new Color(156, 163, 175));
        template.setLineWidth(0.7f);
        template.circle(cx, cy, innerR);
        template.stroke();

        return Image.getInstance(template);
    }

    private void drawQuarter(PdfContentByte cb, float cx, float cy, float r, float startAngle, float sweep, Color color) {
        cb.saveState();
        cb.setColorFill(color);
        cb.moveTo(cx, cy);
        cb.arc(cx - r, cy - r, cx + r, cy + r, startAngle, sweep);
        cb.lineTo(cx, cy);
        cb.closePath();
        cb.fill();
        cb.restoreState();
    }

    private void addAccentBar(Document document) throws DocumentException {
        PdfPTable stripe = new PdfPTable(3);
        stripe.setWidthPercentage(100);
        stripe.setWidths(new float[]{60f, 25f, 15f});
        stripe.addCell(solidCell(BMW_BLUE, 4));
        stripe.addCell(solidCell(BMW_DARK_BLUE, 4));
        stripe.addCell(solidCell(BMW_RED, 4));
        document.add(stripe);
    }

    private void addStatusNoticeBanner(Document document, String message, Color borderColor, Color bgColor)
            throws DocumentException {
        PdfPTable banner = new PdfPTable(1);
        banner.setWidthPercentage(100);
        Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10f, borderColor);
        Paragraph p = new Paragraph(message, font);
        p.setAlignment(Element.ALIGN_CENTER);
        PdfPCell cell = new PdfPCell(p);
        cell.setBackgroundColor(bgColor);
        cell.setBorderColor(borderColor);
        cell.setBorderWidth(1.2f);
        cell.setPadding(9);
        banner.addCell(cell);
        document.add(banner);
    }

    private void addUsedBanner(Document document, Instant checkInDate, ZoneId zoneId) throws DocumentException {
        PdfPTable banner = new PdfPTable(1);
        banner.setWidthPercentage(100);

        String message = checkInDate != null
                ? "USED - This ticket was already checked in on " + formatInstant(checkInDate, zoneId)
                : "USED - This ticket has already been validated and cannot be reused.";

        Font font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10.5f, BMW_RED);
        Paragraph p = new Paragraph(message, font);
        p.setAlignment(Element.ALIGN_CENTER);

        PdfPCell cell = new PdfPCell(p);
        cell.setBackgroundColor(USED_BG);
        cell.setBorderColor(BMW_RED);
        cell.setBorderWidth(1.2f);
        cell.setPadding(10);
        banner.addCell(cell);
        document.add(banner);
    }

    private void addEventSection(Document document, Event event) throws DocumentException {
        Image localBanner = resolveLocalEventImage(event);
        PdfPTable card = new PdfPTable(localBanner != null ? 2 : 1);
        card.setWidthPercentage(100);
        if (localBanner != null) {
            card.setWidths(new float[]{68f, 32f});
        }

        PdfPCell outer = new PdfPCell();
        outer.setBackgroundColor(Color.WHITE);
        outer.setBorderColor(BORDER_LIGHT);
        outer.setBorderWidth(1f);
        outer.setPadding(13);

        Font eyebrowFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, BMW_BLUE);
        Font eventTitleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 21, TEXT_PRIMARY);

        Paragraph eyebrow = new Paragraph(formatEnumLabel(event.getCategory().name()).toUpperCase(), eyebrowFont);
        Paragraph eventTitle = new Paragraph(event.getTitle(), eventTitleFont);
        eventTitle.setSpacingBefore(3);
        eventTitle.setLeading(24);

        PdfPCell headingCell = new PdfPCell();
        headingCell.setColspan(localBanner != null ? 2 : 1);
        headingCell.setBackgroundColor(SURFACE_SOFT);
        headingCell.setBorderColor(BORDER_LIGHT);
        headingCell.setPadding(13);
        headingCell.addElement(eyebrow);
        headingCell.addElement(eventTitle);
        card.addCell(headingCell);

        PdfPTable meta = new PdfPTable(2);
        meta.setWidthPercentage(100);
        meta.setWidths(new float[]{50f, 50f});
        meta.addCell(metaCell("DATE", event.getDate() != null ? event.getDate().toString() : "-"));
        String hours = event.getTimeRange();
        meta.addCell(metaCell("HOURS (" + timezone + ")", hours == null ? null : hours.replace('–', '-')));
        meta.addCell(metaCell("VENUE", event.getLocation()));
        meta.addCell(metaCell("CITY", event.getCity()));
        outer.addElement(meta);

        List<String> models = event.getFeaturedModels();
        if (models != null && !models.isEmpty()) {
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, TEXT_MUTED);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 9f, TEXT_PRIMARY);
            Paragraph featured = new Paragraph();
            featured.setSpacingBefore(7);
            featured.add(new Chunk("FEATURED MODELS:  ", labelFont));
            List<String> visibleModels = models.stream().limit(3).toList();
            String remainingModels = models.size() > 3 ? " (+" + (models.size() - 3) + " more)" : "";
            featured.add(new Chunk(String.join(", ", visibleModels) + remainingModels, valueFont));
            outer.addElement(featured);
        }

        card.addCell(outer);

        if (localBanner != null) {
            localBanner.scaleToFit(155f, 118f);
            localBanner.setAlignment(Element.ALIGN_CENTER);
            PdfPCell imageCell = new PdfPCell(localBanner);
            imageCell.setBackgroundColor(BMW_BLACK);
            imageCell.setBorderColor(BORDER_LIGHT);
            imageCell.setBorderWidth(1f);
            imageCell.setPadding(6);
            imageCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            imageCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            card.addCell(imageCell);
        }

        document.add(card);
    }

    /**
     * Resolves an optional local event image from workspace assets without any external HTTP calls.
     * Returns null gracefully if no matching local file exists on disk.
     */
    private Image resolveLocalEventImage(Event event) {
        try {
            String candidateName = switch (event.getCategory()) {
                case TRACK_EXPERIENCE -> "bmw_track_experience_1796240057205.jpg";
                case EXHIBITION -> "bmw_event_welt_expo_1796240055740.jpg";
                case OPEN_DAY -> "bmw_neue_klasse_pavilion_1796241367004.jpg";
                case AUTOMOTIVE_MEETUP -> "bmw_coupe_m4_1795771472948.jpg";
            };
            Path[] candidates = new Path[]{
                    Paths.get("front/src/assets/images", candidateName),
                    Paths.get("../front/src/assets/images", candidateName),
                    Paths.get("../../front/src/assets/images", candidateName)
            };
            for (Path path : candidates) {
                if (Files.isRegularFile(path)) {
                    return Image.getInstance(path.toAbsolutePath().toString());
                }
            }
        } catch (Exception ignored) {
            // Never fail ticket PDF generation if local visual asset is unavailable.
        }
        return null;
    }

    private void addTicketAndQrSection(
            Document document,
            Ticket ticket,
            Registration registration,
            byte[] qrPng,
            ZoneId zoneId,
            boolean isUsed,
            boolean postponed
    ) throws DocumentException, IOException {
        PdfPTable grid = new PdfPTable(2);
        grid.setWidthPercentage(100);
        grid.setWidths(new float[]{55f, 45f});
        grid.setKeepTogether(true);

        // Left cell: Ticket & Registration details
        PdfPCell infoCell = new PdfPCell();
        infoCell.setBackgroundColor(SURFACE_SOFT);
        infoCell.setBorderColor(BORDER_LIGHT);
        infoCell.setBorderWidth(1f);
        infoCell.setPadding(14);
        infoCell.setVerticalAlignment(Element.ALIGN_TOP);

        Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, BMW_BLUE);
        Paragraph section = new Paragraph("ADMISSION", sectionFont);
        section.setSpacingAfter(12);
        infoCell.addElement(section);

        infoCell.addElement(detailLine("Ticket code for manual entry", ticket.getTicketCode(), true));
        infoCell.addElement(detailLine("Issued", formatInstant(ticket.getIssuedAt(), zoneId), false));
        infoCell.addElement(detailLine("Registration", registration.getStatus().name(), false));

        Font statusLabelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, TEXT_MUTED);
        Font statusValueFont = FontFactory.getFont(
                FontFactory.HELVETICA_BOLD,
                10.5f,
                postponed ? new Color(180, 83, 9) : isUsed ? BMW_RED : VALID_GREEN
        );
        Paragraph ticketStatusLabel = new Paragraph("TICKET STATUS", statusLabelFont);
        ticketStatusLabel.setSpacingBefore(6);
        infoCell.addElement(ticketStatusLabel);

        PdfPTable statusPill = new PdfPTable(1);
        statusPill.setWidthPercentage(55);
        statusPill.setHorizontalAlignment(Element.ALIGN_LEFT);
        statusPill.setSpacingBefore(3);
        PdfPCell pillCell = new PdfPCell(new Phrase(postponed ? "POSTPONED" : isUsed ? "USED" : "VALID", statusValueFont));
        pillCell.setBackgroundColor(postponed ? new Color(255, 251, 235) : isUsed ? USED_BG : VALID_BG);
        pillCell.setBorderColor(postponed ? new Color(180, 83, 9) : isUsed ? BMW_RED : VALID_GREEN);
        pillCell.setBorderWidth(0.8f);
        pillCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        pillCell.setPaddingTop(5);
        pillCell.setPaddingBottom(5);
        statusPill.addCell(pillCell);
        infoCell.addElement(statusPill);

        if (isUsed && ticket.getCheckInDate() != null) {
            infoCell.addElement(detailLine("Check-in Date", formatInstant(ticket.getCheckInDate(), zoneId), false));
        }

        grid.addCell(infoCell);

        // Right cell: ZXing QR Code
        PdfPCell qrCell = new PdfPCell();
        qrCell.setBackgroundColor(Color.WHITE);
        qrCell.setBorderColor(BORDER_LIGHT);
        qrCell.setBorderWidth(1f);
        qrCell.setPadding(12);
        qrCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        qrCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

        Image qrImage = Image.getInstance(qrPng);
        qrImage.scaleToFit(180, 180);
        qrImage.setAlignment(Element.ALIGN_CENTER);
        qrCell.addElement(qrImage);

        Font qrCaptionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8f, TEXT_MUTED);
        Paragraph qrCaption = new Paragraph("SCAN WITH BMW DRIVEHUB", qrCaptionFont);
        qrCaption.setAlignment(Element.ALIGN_CENTER);
        qrCaption.setSpacingBefore(8);
        qrCell.addElement(qrCaption);

        Font qrNoteFont = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, TEXT_MUTED);
        Paragraph qrNote = new Paragraph("Use the staff scanner at the welcome desk.", qrNoteFont);
        qrNote.setAlignment(Element.ALIGN_CENTER);
        qrNote.setSpacingBefore(2);
        qrCell.addElement(qrNote);

        grid.addCell(qrCell);
        document.add(grid);
    }

    private void addInstructionsSection(Document document, ZoneId zoneId) throws DocumentException {
        PdfPTable box = new PdfPTable(1);
        box.setWidthPercentage(100);

        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(Color.WHITE);
        cell.setBorderColor(BMW_BLUE);
        cell.setBorderWidthTop(0f);
        cell.setBorderWidthRight(0f);
        cell.setBorderWidthBottom(0f);
        cell.setBorderWidthLeft(3f);
        cell.setPaddingLeft(14);
        cell.setPaddingTop(6);
        cell.setPaddingBottom(6);
        cell.setPaddingRight(8);

        Font headingFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, TEXT_PRIMARY);
        Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9f, TEXT_MUTED);

        Paragraph heading = new Paragraph("Check-in Instructions", headingFont);
        heading.setSpacingAfter(4);
        cell.addElement(heading);

        String[] instructions = {
                "Present this page on screen or print it at actual size. Keep the QR code fully visible.",
                "Check-in is available during the event hours (" + zoneId + "). Staff can enter the code manually.",
                "Keep the ticket code private. If your registration is renewed, download the latest ticket."
        };
        for (String line : instructions) {
            Paragraph p = new Paragraph(line, bodyFont);
            p.setLeading(13);
            p.setSpacingAfter(2);
            cell.addElement(p);
        }

        box.addCell(cell);
        document.add(box);
    }

    private void addFooter(Document document) throws DocumentException {
        PdfPTable line = new PdfPTable(1);
        line.setWidthPercentage(100);
        line.addCell(solidCell(BORDER_LIGHT, 1));
        document.add(line);

        Font boldFooter = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, TEXT_PRIMARY);
        Font mutedFooter = FontFactory.getFont(FontFactory.HELVETICA, 8f, TEXT_MUTED);

        Paragraph footer = new Paragraph();
        footer.setSpacingBefore(10);
        footer.setAlignment(Element.ALIGN_CENTER);
        footer.add(new Chunk("Single-use electronic ticket", boldFooter));
        footer.add(new Chunk("  |  BMW DriveHub", mutedFooter));
        document.add(footer);
    }

    private PdfPCell metaCell(String label, String value) {
        Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, TEXT_MUTED);
        Font valueFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10.5f, TEXT_PRIMARY);

        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(4);
        cell.setPaddingBottom(8);
        cell.setPaddingLeft(0);
        cell.setPaddingRight(10);

        cell.addElement(new Paragraph(label, labelFont));
        Paragraph val = new Paragraph(value != null ? value : "-", valueFont);
        val.setSpacingBefore(2);
        cell.addElement(val);
        return cell;
    }

    private Paragraph detailLine(String label, String value, boolean monospace) {
        Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, TEXT_MUTED);
        Font valueFont = FontFactory.getFont(
                monospace ? FontFactory.COURIER_BOLD : FontFactory.HELVETICA_BOLD,
                monospace ? 9f : 10f,
                TEXT_PRIMARY
        );
        Paragraph p = new Paragraph();
        p.setSpacingAfter(7);
        p.add(new Chunk(label.toUpperCase() + "\n", labelFont));
        p.add(new Chunk(value != null ? value : "-", valueFont));
        return p;
    }

    private PdfPCell solidCell(Color color, float height) {
        PdfPCell cell = new PdfPCell();
        cell.setBackgroundColor(color);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setFixedHeight(height);
        return cell;
    }

    private void addSpacer(Document document, float points) throws DocumentException {
        Paragraph spacer = new Paragraph(" ");
        spacer.setFont(FontFactory.getFont(FontFactory.HELVETICA, 1));
        spacer.setLeading(points);
        spacer.setSpacingBefore(0);
        spacer.setSpacingAfter(0);
        document.add(spacer);
    }

    private String formatInstant(Instant instant, ZoneId zoneId) {
        if (instant == null) {
            return "-";
        }
        return INSTANT_FORMATTER.format(instant.atZone(zoneId)) + " (" + zoneId + ")";
    }

    private String formatEnumLabel(String value) {
        String[] parts = value.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(parts[i].charAt(0)).append(parts[i].substring(1).toLowerCase());
        }
        return sb.toString();
    }

    private String buildSafeFilename(String ticketCode) {
        String sanitized = (ticketCode == null ? "ticket" : ticketCode.replaceAll("[^A-Za-z0-9_-]", ""));
        if (sanitized.length() > 24) {
            sanitized = sanitized.substring(0, 24);
        }
        return "bmw-drivehub-ticket-" + sanitized + ".pdf";
    }

    private ZoneId resolveZoneId() {
        return ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Africa/Tunis");
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new BusinessException("INVALID_USER_ID", "User identifier is required.");
        }
        String trimmed = userId.trim();
        if (trimmed.length() > MAX_USER_ID_LENGTH) {
            throw new BusinessException(
                    "INVALID_USER_ID",
                    "User identifier must not exceed " + MAX_USER_ID_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    public record TicketPdfDocument(byte[] content, String filename) {
    }
}
