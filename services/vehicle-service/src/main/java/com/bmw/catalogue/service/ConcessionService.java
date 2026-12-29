package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.ConcessionRequest;
import com.bmw.catalogue.dto.response.ConcessionResponse;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.ConcessionMapper;
import com.bmw.catalogue.repository.ConcessionRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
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
public class ConcessionService {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id", "name", "nom", "address", "adresse", "city", "ville", "phone", "telephone");

    private final ConcessionRepository dealerships;
    private final ConcessionMapper mapper;

    @Transactional
    public ConcessionResponse create(@NotNull @Valid ConcessionRequest request) {
        Concession dealer = mapper.toEntity(normalize(request));
        return mapper.toResponse(dealerships.save(dealer));
    }

    public ConcessionResponse getById(@NotNull UUID id) {
        return mapper.toResponse(requireDealership(id));
    }

    public PaginatedResponse<ConcessionResponse> list(String city, @Positive int page, @Positive int pageSize,
                                                     @NotNull Sort sort) {
        var request = ReferenceDataSupport.page(page, pageSize, sort, SORT_FIELDS);
        var result = city == null || city.isBlank()
                ? dealerships.findAll(request)
                : dealerships.findByVilleIgnoreCase(city.strip(), request);
        return PaginatedResponse.from(result.map(mapper::toResponse));
    }

    @Transactional
    public ConcessionResponse update(@NotNull UUID id, @NotNull @Valid ConcessionRequest request) {
        Concession dealer = requireDealership(id);
        mapper.update(normalize(request), dealer);
        return mapper.toResponse(dealer);
    }

    @Transactional
    public void delete(@NotNull UUID id) {
        Concession dealer = requireDealership(id);
        ReferenceDataSupport.delete(dealerships, dealer, "DEALERSHIP_IN_USE",
                "Cette concession est liée à un stock, à un exemplaire ou à un transfert.");
    }

    private Concession requireDealership(UUID id) {
        return dealerships.findById(id).orElseThrow(() -> new ResourceNotFoundException("Concession", id));
    }

    private ConcessionRequest normalize(ConcessionRequest request) {
        return new ConcessionRequest(request.name().strip(), request.address().strip(),
                request.city().strip(), request.phone().strip());
    }
}
