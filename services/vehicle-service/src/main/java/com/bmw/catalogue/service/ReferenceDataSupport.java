package com.bmw.catalogue.service;

import com.bmw.catalogue.exception.InvalidFieldException;
import com.bmw.catalogue.exception.BusinessConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

final class ReferenceDataSupport {
    private ReferenceDataSupport() {}

    static PageRequest page(int page, int size, Sort sort, Map<String, String> fields) {
        Sort translated = Sort.by(sort.stream().map(order -> {
            String field = fields.get(order.getProperty());
            if (field == null) {
                throw new InvalidFieldException("sort", "Champ de tri inconnu.");
            }
            return new Sort.Order(order.getDirection(), field);
        }).toList());
        if (translated.isUnsorted()) {
            translated = Sort.by("nom");
        }
        if (translated.getOrderFor("id") == null) {
            translated = translated.and(Sort.by("id"));
        }
        return PageRequest.of(page - 1, size, translated);
    }

    static <T> void delete(JpaRepository<T, UUID> repository, T entity, String code, String message) {
        try {
            repository.delete(entity);
            // Déclenche le contrôle des clés étrangères avant la sortie du service.
            repository.flush();
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql && "23503".equals(sql.getSQLState())) {
                throw new BusinessConflictException(code, message, ex);
            }
            throw ex;
        }
    }
}
