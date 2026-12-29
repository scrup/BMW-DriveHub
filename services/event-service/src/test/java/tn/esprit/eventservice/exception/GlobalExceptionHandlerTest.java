package tn.esprit.eventservice.exception;

import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tn.esprit.eventservice.dto.ErrorResponse;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void shouldMapDomainExceptionsToExpectedHttpStatuses() {
        ResponseEntity<ErrorResponse> notFound = handler.handleNotFound(
                new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found")
        );
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody()).isNotNull();
        assertThat(notFound.getBody().getCode()).isEqualTo("EVENT_NOT_FOUND");

        ResponseEntity<ErrorResponse> business = handler.handleBusiness(
                new BusinessException("EVENT_IN_PAST", "Event date cannot be in the past.")
        );
        assertThat(business.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(business.getBody()).isNotNull();
        assertThat(business.getBody().getCode()).isEqualTo("EVENT_IN_PAST");

        ResponseEntity<ErrorResponse> conflict = handler.handleConflict(
                new ConflictException("EVENT_HAS_REGISTRATIONS", "Cannot delete event.")
        );
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).isNotNull();
        assertThat(conflict.getBody().getCode()).isEqualTo("EVENT_HAS_REGISTRATIONS");
    }

    @Test
    void shouldHandleValidationMalformedTypeMismatchIntegrityAndUnexpectedErrorsSafely() throws Exception {
        Method dummyMethod = GlobalExceptionHandlerTest.class.getDeclaredMethod("dummyParam", UUID.class);
        MethodParameter parameter = new MethodParameter(dummyMethod, 0);

        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "eventRequest");
        bindingResult.addError(new FieldError("eventRequest", "title", "Event title is required"));
        MethodArgumentNotValidException validationEx = new MethodArgumentNotValidException(parameter, bindingResult);

        ResponseEntity<ErrorResponse> validResp = handler.handleMethodArgumentNotValid(validationEx);
        assertThat(validResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(validResp.getBody()).isNotNull();
        assertThat(validResp.getBody().getCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(validResp.getBody().getDetails()).containsKey("title");

        ResponseEntity<ErrorResponse> constraintResp = handler.handleConstraintViolation(
                new ConstraintViolationException("Invalid constraint", Set.of())
        );
        assertThat(constraintResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(constraintResp.getBody()).isNotNull();
        assertThat(constraintResp.getBody().getCode()).isEqualTo("VALIDATION_ERROR");

        ResponseEntity<ErrorResponse> unreadableResp = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException(
                        "JSON parse error: secret internal detail",
                        new MockHttpInputMessage("{}".getBytes(StandardCharsets.UTF_8))
                )
        );
        assertThat(unreadableResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(unreadableResp.getBody()).isNotNull();
        assertThat(unreadableResp.getBody().getMessage()).doesNotContain("secret internal detail");

        ResponseEntity<ErrorResponse> mismatchResp = handler.handleTypeMismatch(
                new MethodArgumentTypeMismatchException("abc", UUID.class, "id", parameter, new IllegalArgumentException())
        );
        assertThat(mismatchResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(mismatchResp.getBody()).isNotNull();
        assertThat(mismatchResp.getBody().getMessage()).contains("id");

        ResponseEntity<ErrorResponse> integrityResp = handler.handleDataIntegrity(
                new DataIntegrityViolationException("SQL [insert into events] duplicate key")
        );
        assertThat(integrityResp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(integrityResp.getBody()).isNotNull();
        assertThat(integrityResp.getBody().getMessage()).doesNotContain("SQL");

        ResponseEntity<ErrorResponse> unexpectedResp = handler.handleUnexpected(
                new RuntimeException("NullPointerException stack trace secret")
        );
        assertThat(unexpectedResp.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(unexpectedResp.getBody()).isNotNull();
        assertThat(unexpectedResp.getBody().getMessage()).doesNotContain("secret");
    }

    @SuppressWarnings("unused")
    private void dummyParam(UUID id) {
    }
}
