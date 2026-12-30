package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.service.ITicketService;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TicketControllerIntegrationTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private ITicketService ticketService;

    private String currentActiveWindow() {
        LocalTime now = LocalTime.now(TUNIS_ZONE);
        LocalTime start = now.isBefore(LocalTime.of(0, 15)) ? LocalTime.of(0, 0) : now.minusMinutes(15);
        LocalTime end = now.isAfter(LocalTime.of(23, 44)) ? LocalTime.of(23, 59) : now.plusMinutes(15);
        if (!end.isAfter(start)) {
            start = LocalTime.of(0, 0);
            end = LocalTime.of(23, 59);
        }
        return start.format(TIME_FMT) + " – " + end.format(TIME_FMT);
    }

    private String decodeQrPng(byte[] pngBytes) throws Exception {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(pngBytes));
        assertThat(image).isNotNull();
        return new MultiFormatReader()
                .decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image))))
                .getText();
    }

    @Test
    @Transactional
    void shouldAutoIssueTicketRenewOnReactivationGenerateQrAndRefuseCancelledQr() throws Exception {
        Event event = eventRepository.saveAndFlush(Event.builder()
                .title("BMW Ticket Lifecycle Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now(TUNIS_ZONE).plusDays(10))
                .timeRange("10:00 – 18:00")
                .location("BMW Welt")
                .city("Munich")
                .capacity(20)
                .featuredModels(new ArrayList<>(List.of("BMW i7 xDrive60")))
                .imageUrl("/images/expo.jpg")
                .description("Integration test verifying automatic ticket issuance and QR renewal.")
                .build());
        UUID eventId = event.getId();

        // Register auto-issues ticket
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-tkt-01"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-tkt-01"))))
                .andExpect(status().isOk());

        MvcResult ticketResult = mockMvc.perform(get("/api/v1/events/{eventId}/tickets/me", eventId).with(customer("usr-tkt-01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.used").value(false))
                .andExpect(jsonPath("$.checkInDate").doesNotExist())
                .andReturn();

        JsonNode initialTicket = objectMapper.readTree(ticketResult.getResponse().getContentAsString());
        UUID ticketId = UUID.fromString(initialTicket.get("id").asText());
        String initialCode = initialTicket.get("ticketCode").asText();

        // Active tickets endpoint
        mockMvc.perform(get("/api/v1/tickets/me").with(customer("usr-tkt-01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticketCode").value(initialCode));

        // QR code endpoint returns valid PNG containing only ticketCode
        MvcResult qrResult = mockMvc.perform(get("/api/v1/tickets/{ticketId}/qr-code", ticketId).with(customer("usr-tkt-01")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn();
        assertThat(decodeQrPng(qrResult.getResponse().getContentAsByteArray())).isEqualTo(initialCode);

        // Ownership enforced
        mockMvc.perform(get("/api/v1/tickets/{ticketId}/qr-code", ticketId).with(customer("usr-other")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_OWNERSHIP_MISMATCH"));

        // Make initial issuedAt older to verify renewal updates issuedAt
        Ticket storedTicket = ticketRepository.findById(ticketId).orElseThrow();
        Instant olderIssuedAt = Instant.parse("2026-01-01T00:00:00Z");
        storedTicket.setIssuedAt(olderIssuedAt);
        ticketRepository.saveAndFlush(storedTicket);

        // Cancel invalidates ticket retrieval & QR code & PDF
        mockMvc.perform(post("/api/v1/events/{id}/unregister", eventId)
                        .with(customer("usr-tkt-01"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-tkt-01"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/events/{eventId}/tickets/me", eventId).with(customer("usr-tkt-01")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CANCELLED"));

        mockMvc.perform(get("/api/v1/tickets/{ticketId}/qr-code", ticketId).with(customer("usr-tkt-01")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_NOT_ACTIVE"));

        mockMvc.perform(get("/api/v1/tickets/{ticketId}/pdf", ticketId).with(customer("usr-tkt-01")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CANCELLED"));

        // Reactivate renews ticketCode and issuedAt on same ticket row
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("usr-tkt-01"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-tkt-01"))))
                .andExpect(status().isOk());

        MvcResult renewedResult = mockMvc.perform(get("/api/v1/events/{eventId}/tickets/me", eventId).with(customer("usr-tkt-01")))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode renewedTicket = objectMapper.readTree(renewedResult.getResponse().getContentAsString());
        String renewedCode = renewedTicket.get("ticketCode").asText();
        assertThat(UUID.fromString(renewedTicket.get("id").asText())).isEqualTo(ticketId);
        assertThat(renewedCode).isNotEqualTo(initialCode);
        assertThat(Instant.parse(renewedTicket.get("issuedAt").asText())).isAfter(olderIssuedAt);

        // PDF download uses renewed ticketCode and is a single-page A4 document
        MvcResult pdfResult = mockMvc.perform(get("/api/v1/tickets/{ticketId}/pdf", ticketId).with(customer("usr-tkt-01")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn();
        try (PdfReader reader = new PdfReader(pdfResult.getResponse().getContentAsByteArray())) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String pdfText = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(pdfText).contains(renewedCode);
            assertThat(pdfText).doesNotContain(initialCode);
            assertThat(pdfText).contains("Single-use electronic ticket");
        }

        // Old QR code is rejected on check-in
        mockMvc.perform(post("/api/v1/events/{eventId}/check-in", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CheckInRequest(initialCode))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TICKET_NOT_FOUND"));
    }

    @Test
    void concurrentCheckInShouldAllowOnlyOneScan() throws Exception {
        Event event = eventRepository.saveAndFlush(Event.builder()
                .title("Concurrent Check-in Event")
                .category(EventCategory.OPEN_DAY)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.now(TUNIS_ZONE))
                .timeRange(currentActiveWindow())
                .location("Tunis Showroom")
                .city("Tunis")
                .capacity(10)
                .featuredModels(new ArrayList<>(List.of("BMW M4")))
                .imageUrl("/images/open.jpg")
                .description("Event active right now for concurrent check-in verification.")
                .build());
        UUID eventId = event.getId();

        Registration registration = registrationRepository.saveAndFlush(Registration.builder()
                .event(event)
                .userId("usr-checkin-01")
                .status(RegistrationStatus.CONFIRMED)
                .build());
        Ticket ticket = ticketService.issueOrRenewTicket(registration, Instant.now());
        String code = ticket.getTicketCode();

        int threadCount = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);

        try {
            List<? extends Future<?>> futures = java.util.stream.IntStream.range(0, threadCount)
                    .mapToObj(i -> executor.submit(() -> {
                        ready.countDown();
                        try {
                            start.await();
                            ticketService.checkIn(eventId, new CheckInRequest(code));
                            succeeded.incrementAndGet();
                        } catch (ConflictException ex) {
                            conflicts.incrementAndGet();
                        } catch (Exception ex) {
                            throw new RuntimeException("Unexpected exception during concurrent check-in", ex);
                        }
                    }))
                    .toList();

            ready.await();
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }

            assertThat(succeeded.get()).isEqualTo(1);
            assertThat(conflicts.get()).isEqualTo(threadCount - 1);

            Ticket reloaded = ticketRepository.findById(ticket.getId()).orElseThrow();
            assertThat(reloaded.getUsed()).isTrue();
            assertThat(reloaded.getCheckInDate()).isNotNull();
        } finally {
            executor.shutdownNow();
            ticketRepository.deleteAll(ticketRepository.findByRegistrationEventId(eventId));
            registrationRepository.deleteAll(registrationRepository.findByEventId(eventId));
            eventRepository.deleteById(eventId);
        }
    }

    @Test
    void openApiDocsShouldExposeAllFourTicketEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.get("/api/v1/events/{eventId}/tickets/me").has("get")).isTrue();
        assertThat(paths.get("/api/v1/tickets/me").has("get")).isTrue();
        assertThat(paths.get("/api/v1/tickets/{ticketId}/qr-code").has("get")).isTrue();
        assertThat(paths.get("/api/v1/tickets/{ticketId}/pdf").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/check-in").has("post")).isTrue();
    }
}
