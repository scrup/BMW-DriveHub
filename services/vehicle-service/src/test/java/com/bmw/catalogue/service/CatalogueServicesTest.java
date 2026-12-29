package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.StockResponse;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.exception.*;
import com.bmw.catalogue.mapper.*;
import com.bmw.catalogue.repository.*;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.bmw.catalogue.enums.StatutTransfert.*;
import static com.bmw.catalogue.enums.StatutVehicule.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogueServicesTest {
    private final UUID id = UUID.randomUUID();
    private final UUID dealerId = UUID.randomUUID();

    @Nested
    class Categories {
        @Mock CategorieRepository categories;
        @Mock ModeleVehiculeRepository models;
        @Mock CategorieMapper mapper;
        @InjectMocks CategorieService service;

        @Test
        void rejectsNormalizedDuplicateBeforeMapping() {
            when(categories.existsByNom("SUV")).thenReturn(true);
            assertThatThrownBy(() -> service.create(new CategorieRequest(" SUV ", null)))
                    .isInstanceOf(BusinessConflictException.class).hasFieldOrPropertyWithValue("code", "CATEGORY_NAME_EXISTS");
            verifyNoInteractions(mapper);
            verify(categories, never()).saveAndFlush(any());
        }

        @Test
        void doesNotDeleteCategoryUsedByModel() {
            when(categories.findById(id)).thenReturn(Optional.of(new Categorie("SUV")));
            when(models.existsByCategorie_Id(id)).thenReturn(true);
            assertThatThrownBy(() -> service.delete(id)).isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "CATEGORY_IN_USE");
            verify(categories, never()).delete(any());
        }
    }

    @Nested
    class Dealerships {
        @Mock ConcessionRepository dealers;
        @Mock ConcessionMapper mapper;
        @InjectMocks ConcessionService service;

        @Test
        void convertsPageAndAddsStableSortAfterTranslatedCity() {
            var sort = Sort.by(Sort.Order.desc("ville"), Sort.Order.asc("id"));
            var page = PageRequest.of(1, 8, sort);
            when(dealers.findByVilleIgnoreCase("Tunis", page)).thenReturn(Page.empty(page));
            var result = service.list(" Tunis ", 2, 8, Sort.by("city").descending());
            assertThat(result.page()).isEqualTo(2);
            assertThat(result.pageSize()).isEqualTo(8);
        }

        @Test
        void translatesForeignKeyViolationOnFlush() {
            var dealer = new Concession("BMW", "Rue", "Tunis", "123");
            when(dealers.findById(id)).thenReturn(Optional.of(dealer));
            doThrow(new DataIntegrityViolationException("fk", new SQLException("fk", "23503")))
                    .when(dealers).flush();
            assertThatThrownBy(() -> service.delete(id)).isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "DEALERSHIP_IN_USE");
            verify(dealers).delete(dealer);
        }
    }

    @Nested
    class Models {
        @Mock ModeleVehiculeRepository models;
        @Mock CategorieRepository categories;
        @Mock ModeleVehiculeMapper mapper;
        @InjectMocks ModeleVehiculeService service;

        @Test
        void deactivatesWithoutDeleting() {
            var model = mock(ModeleVehicule.class);
            when(models.findById(id)).thenReturn(Optional.of(model));
            service.deactivate(id);
            verify(model).setActif(false);
            verify(models, never()).delete(any(ModeleVehicule.class));
        }

        @Test
        void neverFallsBackToInactiveModel() {
            assertThatThrownBy(() -> service.getActiveById(id)).isInstanceOf(ResourceNotFoundException.class);
            verify(models).findByIdAndActifTrue(id);
            verifyNoMoreInteractions(models);
            verifyNoInteractions(mapper);
        }
    }

    @Nested
    class Features {
        @Mock CaracteristiqueRepository features;
        @Mock ModeleVehiculeRepository models;
        @Mock CaracteristiqueMapper mapper;
        @InjectMocks CaracteristiqueService service;

        @ParameterizedTest
        @ValueSource(strings = {"0", "-5", "500 Nm", "2147483648"})
        void rejectsInvalidTorqueBeforePersistence(String value) {
            when(models.findById(id)).thenReturn(Optional.of(mock(ModeleVehicule.class)));
            assertThatThrownBy(() -> service.create(id, new CaracteristiqueRequest("torqueNm", value)))
                    .isInstanceOf(InvalidFieldException.class).hasFieldOrPropertyWithValue("field", "value");
            verifyNoInteractions(features, mapper);
        }

        @Test
        void checksDuplicatesWithinTheModel() {
            when(models.findById(id)).thenReturn(Optional.of(mock(ModeleVehicule.class)));
            when(features.existsByModele_IdAndNom(id, "trim")).thenReturn(true);
            assertThatThrownBy(() -> service.create(id, new CaracteristiqueRequest(" trim ", "Sport")))
                    .isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "CHARACTERISTIC_NAME_EXISTS");
            verifyNoInteractions(mapper);
        }
    }

    @Nested
    class Instances {
        @Mock ExemplaireVehiculeRepository instances;
        @Mock ModeleVehiculeRepository models;
        @Mock ConcessionRepository dealers;
        @Mock ExemplaireVehiculeMapper mapper;
        @Mock StockService stocks;
        @InjectMocks ExemplaireVehiculeService service;

        @Test
        void blocksSoldToAvailableWithoutStockMutation() {
            var car = mock(ExemplaireVehicule.class);
            when(instances.findByIdForUpdate(id)).thenReturn(Optional.of(car));
            when(car.getStatut()).thenReturn(VENDU);
            assertThatThrownBy(() -> service.updateStatus(id, new UpdateStatutVehiculeRequest(DISPONIBLE)))
                    .isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_STATUS_TRANSITION");
            verify(car, never()).setStatut(any());
            verifyNoInteractions(stocks);
        }

        @Test
        void normalizesVinAndRejectsDuplicateBeforeSynchronizing() {
            when(models.findById(id)).thenReturn(Optional.of(mock(ModeleVehicule.class)));
            when(dealers.findById(dealerId)).thenReturn(Optional.of(mock(Concession.class)));
            when(instances.existsByVin("WBA12345678901234")).thenReturn(true);
            var request = new CreateExemplaireRequest(id, dealerId, " wba12345678901234 ", "Bleu", 0);
            assertThatThrownBy(() -> service.create(request)).isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "VIN_ALREADY_EXISTS");
            verifyNoInteractions(stocks, mapper);
        }
    }

    @Nested
    class Inventory {
        @Mock StockRepository stocks;
        @Mock ExemplaireVehiculeRepository instances;
        @Mock ModeleVehiculeRepository models;
        @Mock ConcessionRepository dealers;
        @Mock StockMapper mapper;
        @InjectMocks StockService service;

        @Test
        void recountsOnlyAfterLockAndKeepsThreshold() {
            var stock = new Stock(mock(ModeleVehicule.class), mock(Concession.class), 5);
            when(stocks.findForUpdate(id, dealerId)).thenReturn(Optional.of(stock));
            when(instances.countByModele_IdAndConcession_IdAndStatut(id, dealerId, DISPONIBLE)).thenReturn(3L);
            service.synchronize(id, dealerId);
            var ordered = inOrder(stocks, instances, mapper);
            ordered.verify(stocks).findForUpdate(id, dealerId);
            ordered.verify(instances).countByModele_IdAndConcession_IdAndStatut(id, dealerId, DISPONIBLE);
            ordered.verify(stocks).flush();
            ordered.verify(mapper).toResponse(stock);
            assertThat(stock.getQuantiteDisponible()).isEqualTo(3);
            assertThat(stock.getSeuilAlerte()).isEqualTo(5);
        }

        @Test
        void missingDealerPreventsFirstStockCreation() {
            when(models.existsById(id)).thenReturn(true);
            assertThatThrownBy(() -> service.synchronize(id, dealerId)).isInstanceOf(ResourceNotFoundException.class);
            verify(stocks, never()).createIfAbsent(any(), any());
            verifyNoInteractions(instances);
        }
    }

    @Nested
    class Transfers {
        @Mock TransfertRepository transfers;
        @Mock ExemplaireVehiculeRepository instances;
        @Mock ConcessionRepository dealers;
        @Mock StockService stocks;
        @Mock TransfertMapper mapper;
        @InjectMocks TransfertService service;

        @Test
        void rejectsSecondReceptionBeforeTouchingVehicle() {
            var transfer = mock(Transfert.class);
            when(transfers.findByIdForUpdate(id)).thenReturn(Optional.of(transfer));
            when(transfer.getStatut()).thenReturn(RECEPTIONNE);
            assertThatThrownBy(() -> service.receive(id)).isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_TRANSFER_STATUS");
            verifyNoInteractions(instances, stocks);
        }

        @Test
        void rejectsShipmentWhenVehicleNoLongerInTransit() {
            var transfer = mock(Transfert.class);
            var car = mock(ExemplaireVehicule.class);
            when(transfers.findByIdForUpdate(id)).thenReturn(Optional.of(transfer));
            when(transfer.getStatut()).thenReturn(DEMANDE);
            when(transfer.getExemplaire()).thenReturn(car);
            when(car.getId()).thenReturn(id);
            when(instances.findByIdForUpdate(id)).thenReturn(Optional.of(car));
            when(car.getStatut()).thenReturn(RESERVE);
            assertThatThrownBy(() -> service.ship(id)).isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "TRANSFER_VEHICLE_MISMATCH");
            verify(car, never()).setConcession(any());
            verifyNoInteractions(stocks);
        }
    }

    @Nested
    class Vehicles {
        @Mock VehicleViewRepository views;
        @Mock CategorieRepository categories;
        @Mock ModeleVehiculeRepository models;
        @Mock CaracteristiqueRepository features;
        @Mock ExemplaireVehiculeRepository instances;
        @Mock ModeleVehiculeService modelService;
        @Mock ExemplaireVehiculeService instanceService;
        @Mock StockService stocks;
        @Mock VehicleMapper mapper;
        @Mock VehicleEnumMapper enums;
        @Mock CaracteristiqueMapper featureMapper;
        @InjectMocks VehicleService service;

        private void active() {
            var model = mock(ModeleVehicule.class);
            when(views.lockModel(id)).thenReturn(Optional.of(model));
            when(model.isActif()).thenReturn(true);
        }

        @Test
        void neverSelectsAnArbitraryInstance() {
            active();
            when(views.instanceIds(id, null)).thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));
            assertThatThrownBy(() -> service.updateAvailability(id, new UpdateAvailabilityRequest(VehicleStatus.SOLD)))
                    .isInstanceOf(BusinessConflictException.class).hasFieldOrPropertyWithValue("code", "INSTANCE_REQUIRED");
            verifyNoInteractions(instances, instanceService, stocks);
        }

        @Test
        void rejectsStockOverrideAfterReconciliation() {
            active();
            var car = mock(ExemplaireVehicule.class);
            var dealer = mock(Concession.class);
            UUID instanceId = UUID.randomUUID();
            when(views.instanceIds(id, null)).thenReturn(List.of(instanceId));
            when(instances.findByIdForUpdate(instanceId)).thenReturn(Optional.of(car));
            when(car.getStatut()).thenReturn(DISPONIBLE);
            when(car.getConcession()).thenReturn(dealer);
            when(dealer.getId()).thenReturn(dealerId);
            when(stocks.synchronize(id, dealerId)).thenReturn(new StockResponse(
                    UUID.randomUUID(), id, dealerId, 1, 0, null));
            assertThatThrownBy(() -> service.updateStock(id, new UpdateStockRequest(10)))
                    .isInstanceOf(BusinessConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "STOCK_QUANTITY_MISMATCH");
            verifyNoInteractions(instanceService, mapper);
        }
    }
}
