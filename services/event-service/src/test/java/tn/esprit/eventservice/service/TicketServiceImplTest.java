package tn.esprit.eventservice.service;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.CheckInResponse;
import tn.esprit.eventservice.dto.TicketResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.TicketMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // Fixed instant: 2026-12-25 14:30:00 Africa/Tunis (UTC+1)
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-25T13:30:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;

    @Mock
    private RegistrationRepository registrationRepository;

    @Mock
    private TicketRepository ticketRepository;

    private TicketServiceImpl ticketService;

    @BeforeEach
    void setUp() {
        ticketService = new TicketServiceImpl(
                eventRepository,
                registrationRepository,
                ticketRepository,
                new TicketMapper()
        );
        ticketService.setClock(FIXED_CLOCK);
    }

    private Event buildEvent(UUID id, EventStatus status, LocalDate date, String timeRange) {
        return Event.builder()
                .id(id)
                .title("BMW Welt Night")
                .category(EventCategory.EXHIBITION)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .location("BMW Welt")
                .city("Munich")
                .capacity(50)
                .featuredModels(List.of("BMW i7"))
                .imageUrl("/img.jpg")
                .description("Evening exhibition.")
                .build();
    }

    private String decodeQrPng(byte[] pngBytes) throws Exception {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(pngBytes));
        assertThat(image).isNotNull();
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        Result result = new MultiFormatReader().decode(bitmap);
        return result.getText();
    }

    @Test
    void issueOrRenewTicketShouldCreateUniqueCodeRenewUnusedAndRejectUsedTicket() {
        UUID regId = UUID.randomUUID();
        Registration registration = Registration.builder()
                .id(regId)
                .userId("usr-01")
                .status(RegistrationStatus.CONFIRMED)
                .build();

        when(ticketRepository.existsByTicketCode(anyString())).thenReturn(false);
        when(ticketRepository.findByRegistrationId(regId)).thenReturn(Optional.empty());
        when(ticketRepository.saveAndFlush(any(Ticket.class))).thenAnswer(inv -> {
            Ticket t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            return t;
        });

        Ticket created = ticketService.issueOrRenewTicket(registration, Instant.parse("2026-12-20T10:00:00Z"));
        assertThat(created.getTicketCode()).startsWith("TKT-");
        assertThat(created.getTicketCode()).doesNotContain("usr-01");
        assertThat(created.getUsed()).isFalse();
        assertThat(created.getCheckInDate()).isNull();

        String originalCode = created.getTicketCode();
        Instant renewTime = Instant.parse("2026-12-25T13:30:00Z");
        when(ticketRepository.findByRegistrationId(regId)).thenReturn(Optional.of(created));

        Ticket renewed = ticketService.issueOrRenewTicket(registration, renewTime);
        assertThat(renewed.getId()).isEqualTo(created.getId());
        assertThat(renewed.getTicketCode()).isNotEqualTo(originalCode);
        assertThat(renewed.getIssuedAt()).isEqualTo(renewTime);
        assertThat(renewed.getUsed()).isFalse();

        created.setUsed(true);
        assertThatThrownBy(() -> ticketService.issueOrRenewTicket(registration, renewTime))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("used ticket");
    }

    @Test
    void generateQrCodeShouldReturnValidDecodablePngContainingOnlyTicketCodeAndEnforceOwnership() throws Exception {
        UUID ticketId = UUID.randomUUID();
        Registration reg = Registration.builder()
                .id(UUID.randomUUID())
                .userId("usr-owner")
                .status(RegistrationStatus.CONFIRMED)
                .build();
        Ticket ticket = Ticket.builder()
                .id(ticketId)
                .registration(reg)
                .ticketCode("TKT-OPAQUE-CODE-XYZ123")
                .issuedAt(Instant.now(FIXED_CLOCK))
                .used(false)
                .build();

        when(ticketRepository.findById(ticketId)).thenReturn(Optional.of(ticket));

        byte[] png = ticketService.generateQrCode(ticketId, "usr-owner");
        assertThat(png.length).isGreaterThan(100);
        // PNG magic header: 89 50 4E 47
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 0x50);
        assertThat(png[2]).isEqualTo((byte) 0x4E);
        assertThat(png[3]).isEqualTo((byte) 0x47);
        assertThat(decodeQrPng(png)).isEqualTo("TKT-OPAQUE-CODE-XYZ123");

        assertThatThrownBy(() -> ticketService.generateQrCode(ticketId, "usr-other"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("does not belong");

        reg.setStatus(RegistrationStatus.CANCELLED);
        assertThatThrownBy(() -> ticketService.generateQrCode(ticketId, "usr-owner"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cancelled");
    }

    @Test
    void checkInShouldValidateEventWindowMatchStatusAndMarkTicketUsed() {
        UUID eventId = UUID.randomUUID();
        UUID otherEventId = UUID.randomUUID();
        // Current Tunis time is 2026-12-25 14:30
        Event activeEvent = buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 25), "14:00 – 16:00");
        Registration reg = Registration.builder()
                .id(UUID.randomUUID())
                .event(activeEvent)
                .userId("usr-01")
                .status(RegistrationStatus.CONFIRMED)
                .build();
        Ticket ticket = Ticket.builder()
                .id(UUID.randomUUID())
                .registration(reg)
                .ticketCode("TKT-VALID-01")
                .issuedAt(Instant.parse("2026-12-24T10:00:00Z"))
                .used(false)
                .build();

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(activeEvent));
        when(ticketRepository.findByTicketCodeForUpdate("TKT-VALID-01")).thenReturn(Optional.of(ticket));
        when(ticketRepository.saveAndFlush(ticket)).thenReturn(ticket);

        CheckInResponse result = ticketService.checkIn(eventId, new CheckInRequest("TKT-VALID-01"));
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTicket().getUsed()).isTrue();
        assertThat(result.getTicket().getCheckInDate()).isEqualTo(Instant.now(FIXED_CLOCK));

        // Second check-in refused
        assertThatThrownBy(() -> ticketService.checkIn(eventId, new CheckInRequest("TKT-VALID-01")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already been checked in");

        // Wrong event refused
        when(eventRepository.findByIdForUpdate(otherEventId))
                .thenReturn(Optional.of(buildEvent(otherEventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 25), "14:00 – 16:00")));
        assertThatThrownBy(() -> ticketService.checkIn(otherEventId, new CheckInRequest("TKT-VALID-01")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("does not belong");

        // Unknown ticket code refused
        when(ticketRepository.findByTicketCodeForUpdate("TKT-UNKNOWN")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> ticketService.checkIn(eventId, new CheckInRequest("TKT-UNKNOWN")))
                .isInstanceOf(ResourceNotFoundException.class);

        // Cancelled registration refused
        ticket.setUsed(false);
        reg.setStatus(RegistrationStatus.CANCELLED);
        assertThatThrownBy(() -> ticketService.checkIn(eventId, new CheckInRequest("TKT-VALID-01")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cancelled");

        // Before start window refused
        reg.setStatus(RegistrationStatus.CONFIRMED);
        activeEvent.setTimeRange("15:00 – 17:00");
        assertThatThrownBy(() -> ticketService.checkIn(eventId, new CheckInRequest("TKT-VALID-01")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("event hours");

        // After end window refused
        activeEvent.setTimeRange("12:00 – 14:00");
        assertThatThrownBy(() -> ticketService.checkIn(eventId, new CheckInRequest("TKT-VALID-01")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already ended");
    }

    @Test
    void getMyTicketAndActiveTicketsShouldReturnConfirmedTicketsOnly() {
        UUID eventId = UUID.randomUUID();
        Registration confirmed = Registration.builder()
                .id(UUID.randomUUID())
                .event(buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 30), "10:00 – 12:00"))
                .userId("usr-01")
                .status(RegistrationStatus.CONFIRMED)
                .build();
        Registration cancelled = Registration.builder()
                .id(UUID.randomUUID())
                .event(buildEvent(UUID.randomUUID(), EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 31), "10:00 – 12:00"))
                .userId("usr-01")
                .status(RegistrationStatus.CANCELLED)
                .build();
        Ticket activeTicket = Ticket.builder()
                .id(UUID.randomUUID())
                .registration(confirmed)
                .ticketCode("TKT-ACTIVE-1")
                .issuedAt(Instant.now(FIXED_CLOCK))
                .used(false)
                .build();

        when(eventRepository.existsById(eventId)).thenReturn(true);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-01")).thenReturn(Optional.of(confirmed));
        when(ticketRepository.findByRegistrationId(confirmed.getId())).thenReturn(Optional.of(activeTicket));

        TicketResponse ticketResponse = ticketService.getMyTicketForEvent(eventId, "usr-01");
        assertThat(ticketResponse.getTicketCode()).isEqualTo("TKT-ACTIVE-1");

        when(registrationRepository.findByUserId("usr-01")).thenReturn(List.of(confirmed, cancelled));
        List<TicketResponse> activeList = ticketService.getMyActiveTickets("usr-01");
        assertThat(activeList).hasSize(1);
        assertThat(activeList.get(0).getTicketCode()).isEqualTo("TKT-ACTIVE-1");
    }
}
