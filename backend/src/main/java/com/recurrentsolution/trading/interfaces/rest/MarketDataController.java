package com.recurrentsolution.trading.interfaces.rest;

import com.recurrentsolution.trading.application.dto.NearestExpiryResponse;
import com.recurrentsolution.trading.application.usecase.GetNearestExpiryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/market-data")
public class MarketDataController {

    private final GetNearestExpiryUseCase getNearestExpiryUseCase;

    public MarketDataController(GetNearestExpiryUseCase getNearestExpiryUseCase) {
        this.getNearestExpiryUseCase = getNearestExpiryUseCase;
    }

    @GetMapping("/sensex/nearest-expiry")
    public NearestExpiryResponse getNearestSensexExpiry() {
        return getNearestExpiryUseCase.getNearestSensexExpiry();
    }
}
