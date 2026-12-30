package com.bmw.catalogue.controller;

import com.bmw.catalogue.service.StockHoldService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StockHoldControllerTest {
    @Test void disabledAndUnauthorizedCallsNeverTouchStock() {
        var service = mock(StockHoldService.class);
        var id = UUID.randomUUID();
        var disabled = new StockHoldController(service, "");
        assertEquals(404, disabled.apply("", id, id, StockHoldService.Action.HOLD).getStatusCode().value());
        String key = UUID.randomUUID().toString();
        var controller = new StockHoldController(service,key);
        assertEquals(401, controller.apply("wrong",id,id,StockHoldService.Action.CONFIRM).getStatusCode().value());
        assertEquals(401, controller.available("",id,id).getStatusCode().value());
        verifyNoInteractions(service);
        assertEquals(200, controller.apply(key,id,id,StockHoldService.Action.HOLD).getStatusCode().value());
        verify(service).apply(id,id,StockHoldService.Action.HOLD);
    }
}
