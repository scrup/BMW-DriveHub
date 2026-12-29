package tn.esprit.eventservice.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.PageSize;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.repository.TicketRepository;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketPdfServiceTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private ITicketService ticketService;

    private TicketPdfService ticketPdfService;

    @BeforeEach
    void setUp() {
        ticketPdfService = new TicketPdfService(ticketRepository, ticketService);
    }

    private byte[] sampleQrPng(String code) throws Exception {
        BitMatrix matrix = new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 250, 250);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return out.toByteArray();
    }

    private Ticket buildTicket(UUID ticketId, String userId, RegistrationStatus regStatus, String code, boolean used) {
        Event event = Event.builder()
                .id(UUID.randomUUID())
                .title("BMW Neue Klasse Winter Pavilion")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2027, 2, 14))
                .timeRange("17:00 – 21:30")
                .location("BMW Welt Main Atrium")
                .city("Munich")
                .capacity(120)
                .featuredModels(List.of("BMW i7 xDrive60", "BMW i5 M60 xDrive"))
                .imageUrl("/images/expo.jpg")
                .description("Private architectural evening showcasing BMW electric vehicles.")
                .build();
        Registration registration = Registration.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId(userId)
                .status(regStatus)
                .build();
        return Ticket.builder()
                .id(ticketId)
                .registration(registration)
                .ticketCode(code)
                .issuedAt(Instant.parse("2026-12-25T12:00:00Z"))
                .checkInDate(used ? Instant.parse("2027-02-14T16:15:00Z") : null)
                .used(used)
                .build();
    }

    @Test
    void shouldGenerateSinglePageA4PdfForValidTicketWithExpectedContent() throws Exception {
        UUID ticketId = UUID.randomUUID();
        Ticket ticket = buildTicket(ticketId, "usr-cust-01", RegistrationStatus.CONFIRMED, "TKT-ABC123DEF", false);
        when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(ticket));
        when(ticketService.generateQrCode(ticketId, "usr-cust-01")).thenReturn(sampleQrPng("TKT-ABC123DEF"));

        TicketPdfService.TicketPdfDocument doc = ticketPdfService.generateTicketPdf(ticketId, "usr-cust-01");
        byte[] bytes = doc.content();

        assertThat(doc.filename()).endsWith(".pdf").contains("TKT-ABC123DEF");
        assertThat(new String(bytes, 0, 5)).isEqualTo("%PDF-");

        try (PdfReader reader = new PdfReader(bytes)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            Rectangle size = reader.getPageSize(1);
            assertThat(size.getWidth()).isCloseTo(PageSize.A4.getWidth(), org.assertj.core.data.Offset.offset(1f));
            assertThat(size.getHeight()).isCloseTo(PageSize.A4.getHeight(), org.assertj.core.data.Offset.offset(1f));

            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("BMW DriveHub");
            assertThat(text).contains("Official Event Ticket");
            assertThat(text).contains("BMW Neue Klasse Winter Pavilion");
            assertThat(text).contains("EXHIBITION");
            assertThat(text).contains("2027-02-14");
            assertThat(text).contains("BMW Welt Main Atrium");
            assertThat(text).contains("Munich");
            assertThat(text).contains("TKT-ABC123DEF");
            assertThat(text).contains("CONFIRMED");
            assertThat(text).contains("VALID");
            assertThat(text).contains("Single-use electronic ticket");
        }
    }

    @Test
    void shouldDisplayUsedBannerAndStatusWhenTicketIsAlreadyCheckedIn() throws Exception {
        UUID ticketId = UUID.randomUUID();
        Ticket ticket = buildTicket(ticketId, "usr-cust-01", RegistrationStatus.CONFIRMED, "TKT-USED-999", true);
        when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(ticket));
        when(ticketService.generateQrCode(ticketId, "usr-cust-01")).thenReturn(sampleQrPng("TKT-USED-999"));

        TicketPdfService.TicketPdfDocument doc = ticketPdfService.generateTicketPdf(ticketId, "usr-cust-01");
        try (PdfReader reader = new PdfReader(doc.content())) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("USED");
            assertThat(text).contains("TKT-USED-999");
            assertThat(text).contains("2027-02-14 17:15"); // 16:15 UTC = 17:15 Africa/Tunis
        }
    }

    @Test
    void shouldRejectMissingTicketWrongOwnerAndCancelledRegistration() {
        UUID missingId = UUID.randomUUID();
        when(ticketRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> ticketPdfService.generateTicketPdf(missingId, "usr-cust-01"))
                .isInstanceOf(ResourceNotFoundException.class);

        UUID ticketId = UUID.randomUUID();
        Ticket cancelledTicket = buildTicket(ticketId, "usr-owner", RegistrationStatus.CANCELLED, "TKT-CANCEL-1", false);
        when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(cancelledTicket));

        assertThatThrownBy(() -> ticketPdfService.generateTicketPdf(ticketId, "usr-other"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("does not belong");

        assertThatThrownBy(() -> ticketPdfService.generateTicketPdf(ticketId, "usr-owner"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cancelled");
    }
}
