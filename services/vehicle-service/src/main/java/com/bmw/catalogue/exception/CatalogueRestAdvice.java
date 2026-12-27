package com.bmw.catalogue.exception;

import com.bmw.catalogue.dto.response.ApiErrorResponse;
import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class CatalogueRestAdvice extends ResponseEntityExceptionHandler {
    private static final String INTERNAL = "Une erreur interne est survenue.";

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> missing(ResourceNotFoundException ex) {
        return error(404, "NOT_FOUND", ex.getMessage(), Map.of());
    }

    @ExceptionHandler(BusinessConflictException.class)
    public ResponseEntity<ApiErrorResponse> conflict(BusinessConflictException ex) {
        String field = switch (ex.getCode()) {
            case "VIN_ALREADY_EXISTS" -> "vin";
            case "CATEGORY_NAME_EXISTS", "CHARACTERISTIC_NAME_EXISTS" -> "name";
            case "STOCK_QUANTITY_MISMATCH" -> "stockQuantity";
            case "INVALID_STATUS_TRANSITION", "INVALID_TRANSFER_STATUS" -> "status";
            case "TRANSFER_REQUIRED", "AMBIGUOUS_DEALERSHIP" -> "locationCenter";
            case "AMBIGUOUS_CATEGORY" -> "bodyStyle";
            case "INVALID_TRANSFER_ORIGIN" -> "originId";
            default -> null;
        };
        return error(409, ex.getCode(), ex.getMessage(),
                field == null ? Map.of() : Map.of(field, List.of(ex.getMessage())));
    }

    @ExceptionHandler(InvalidFieldException.class)
    public ResponseEntity<ApiErrorResponse> invalidField(InvalidFieldException ex) {
        return error(400, "VALIDATION_ERROR", ex.getMessage(), Map.of(ex.getField(), List.of(ex.getMessage())));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> violations(ConstraintViolationException ex) {
        Map<String, List<String>> details = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(violation -> {
            String path = violation.getPropertyPath().toString();
            String[] parts = path.split("\\.", 3);
            add(details, parts.length == 3 ? parts[2] : parts[parts.length - 1], violation.getMessage());
        });
        return error(400, "VALIDATION_ERROR", "Données invalides.", details);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(ex, mvcError(ex, status), responseHeaders, status, request);
    }

    private ApiErrorResponse mvcError(Exception ex, HttpStatusCode status) {
        Map<String, List<String>> details = new LinkedHashMap<>();
        if (ex instanceof MethodArgumentNotValidException invalid) {
            var errors = invalid.getBindingResult();
            errors.getFieldErrors().forEach(field -> add(details, field.getField(),
                    field.isBindingFailure() ? "Format invalide." : field.getDefaultMessage()));
            errors.getGlobalErrors().forEach(global -> add(details, "_global", global.getDefaultMessage()));
            return new ApiErrorResponse(400, "VALIDATION_ERROR", "Données invalides.", details);
        }
        if (ex instanceof HttpMessageNotReadableException) {
            if (ex.getCause() instanceof JsonMappingException mapping) {
                StringBuilder path = new StringBuilder();
                for (var ref : mapping.getPath()) {
                    if (ref.getFieldName() != null) {
                        if (!path.isEmpty()) path.append('.');
                        path.append(ref.getFieldName());
                    } else if (ref.getIndex() >= 0) {
                        path.append('[').append(ref.getIndex()).append(']');
                    }
                }
                if (!path.isEmpty()) add(details, path.toString(), "Format ou valeur invalide.");
            }
            return new ApiErrorResponse(400, "BAD_REQUEST", "Corps JSON absent ou invalide.", details);
        }
        if (ex instanceof MethodArgumentTypeMismatchException mismatch) {
            add(details, mismatch.getName(), "Format invalide.");
        } else if (ex instanceof MissingServletRequestParameterException missing) {
            add(details, missing.getParameterName(), "Paramètre obligatoire.");
        }
        if (status.is5xxServerError()) logger.error("Erreur de traitement HTTP", ex);
        String message = switch (status.value()) {
            case 400 -> "Paramètres de requête invalides.";
            case 404 -> "Ressource introuvable.";
            case 405 -> "Méthode HTTP non autorisée.";
            case 406 -> "Format de réponse indisponible.";
            case 413 -> "Requête trop volumineuse.";
            case 415 -> "Format de contenu non pris en charge.";
            default -> status.is5xxServerError() ? INTERNAL : "Requête refusée.";
        };
        var http = HttpStatus.resolve(status.value());
        return new ApiErrorResponse(status.value(), http == null ? "HTTP_ERROR" : http.name(), message, details);
    }

    private static void add(Map<String, List<String>> details, String field, String message) {
        String key = field == null ? "_global" : switch (field) {
            case "priceRangeValid" -> "maxPrice";
            case "powerRangeValid" -> "maxPower";
            case "routeValid" -> "destinationId";
            case "distinct" -> "ids";
            case "nonEmpty" -> "_global";
            default -> field;
        };
        details.computeIfAbsent(key, ignored -> new ArrayList<>()).add(message == null ? "Valeur invalide." : message);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> integrity(DataIntegrityViolationException ex) {
        if (ex.getMostSpecificCause() instanceof SQLException sql) {
            if ("23505".equals(sql.getSQLState())) {
                return error(409, "DUPLICATE_RESOURCE", "Cette ressource existe déjà.", Map.of());
            }
            if ("23503".equals(sql.getSQLState())) {
                return error(409, "REFERENCE_CONFLICT", "La relation entre les ressources est invalide.", Map.of());
            }
        }
        return unexpected(ex);
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<ApiErrorResponse> concurrentChange() {
        return error(409, "CONCURRENT_UPDATE", "Modification concurrente. Actualisez les données.", Map.of());
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ApiErrorResponse> unavailable(Exception ex) {
        logger.error("Accès au catalogue indisponible", ex);
        return error(503, "SERVICE_UNAVAILABLE", "Catalogue temporairement indisponible.", Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> unexpected(Exception ex) {
        logger.error("Erreur inattendue du catalogue", ex);
        return error(500, "INTERNAL_SERVER_ERROR", INTERNAL, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> error(int status, String code, String message,
                                                    Map<String, List<String>> details) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .body(new ApiErrorResponse(status, code, message, details));
    }
}
