package com.pet.platform.dto.service;

import lombok.Data;

@Data
public class NearbyPlaceDto {
    private String id;
    private String name;
    private String address;
    private String type;
    private String category;
    private String location;
    private Double lng;
    private Double lat;
    private Integer distance;
}

