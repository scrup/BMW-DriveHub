package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.UpdateStockThresholdRequest;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.dto.response.StockResponse;
import com.bmw.catalogue.entity.Stock;
import com.bmw.catalogue.enums.StatutVehicule;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.StockMapper;
import com.bmw.catalogue.repository.ConcessionRepository;
import com.bmw.catalogue.repository.ExemplaireVehiculeRepository;
import com.bmw.catalogue.repository.ModeleVehiculeRepository;
import com.bmw.catalogue.repository.StockRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Map;
import java.util.UUID;

@Service
@Profile("!bootstrap")
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockService {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id", "modelId", "modele.id", "dealershipId", "concession.id",
            "stockQuantity", "quantiteDisponible", "alertThreshold", "seuilAlerte",
            "updatedAt", "dateMiseAJour");

    private final StockRepository stocks;
    private final ExemplaireVehiculeRepository instances;
    private final ModeleVehiculeRepository models;
    private final ConcessionRepository dealerships;
    private final StockMapper mapper;

    public StockResponse getById(@NotNull UUID id) {
        return mapper.toResponse(stocks.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Stock", id)));
    }

    public PaginatedResponse<StockResponse> list(@Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        return PaginatedResponse.from(stocks.findAll(pageRequest(page, pageSize, sort)).map(mapper::toResponse));
    }

    public PaginatedResponse<StockResponse> listByDealership(
            @NotNull UUID dealershipId, @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        requireDealership(dealershipId);
        var result = stocks.findByConcession_Id(dealershipId, pageRequest(page, pageSize, sort));
        return PaginatedResponse.from(result.map(mapper::toResponse));
    }

    public PaginatedResponse<StockResponse> listByModel(
            @NotNull UUID modelId, @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        requireModel(modelId);
        var result = stocks.findByModele_Id(modelId, pageRequest(page, pageSize, sort));
        return PaginatedResponse.from(result.map(mapper::toResponse));
    }

    public PaginatedResponse<StockResponse> listLowStocks(
            @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        var result = stocks.findLowStocks(pageRequest(page, pageSize, sort));
        return PaginatedResponse.from(result.map(mapper::toResponse));
    }

    @Transactional
    public StockResponse updateThreshold(@NotNull UUID id, @NotNull @Valid UpdateStockThresholdRequest request) {
        Stock stock = stocks.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Stock", id));
        mapper.updateThreshold(request, stock);
        stocks.flush();
        return mapper.toResponse(stock);
    }

    @Transactional
    public StockResponse synchronize(@NotNull UUID modelId, @NotNull UUID dealershipId) {
        Stock stock = stocks.findForUpdate(modelId, dealershipId).orElseGet(() -> {
            requireModel(modelId);
            requireDealership(dealershipId);
            stocks.createIfAbsent(modelId, dealershipId);
            return stocks.findForUpdate(modelId, dealershipId).orElseThrow();
        });

        // Le comptage doit suivre la prise du verrou, y compris lors du premier ajout concurrent.
        long available = instances.countByModele_IdAndConcession_IdAndStatut(
                modelId, dealershipId, StatutVehicule.DISPONIBLE);
        stock.setQuantiteDisponible(Math.toIntExact(available));
        stocks.flush();
        return mapper.toResponse(stock);
    }

    private void requireModel(UUID id) {
        if (!models.existsById(id)) {
            throw new ResourceNotFoundException("Modèle", id);
        }
    }

    private void requireDealership(UUID id) {
        if (!dealerships.existsById(id)) {
            throw new ResourceNotFoundException("Concession", id);
        }
    }

    private PageRequest pageRequest(int page, int size, Sort sort) {
        return ReferenceDataSupport.page(page, size, sort.isSorted() ? sort : Sort.by("id"), SORT_FIELDS);
    }
}
