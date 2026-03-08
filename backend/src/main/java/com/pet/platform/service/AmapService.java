package com.pet.platform.service;

import com.pet.platform.dto.service.NearbyPlaceDto;

import java.util.List;

public interface AmapService {
    List<NearbyPlaceDto> searchNearby(double lng, double lat, int radius, String category, String coordType);
}
