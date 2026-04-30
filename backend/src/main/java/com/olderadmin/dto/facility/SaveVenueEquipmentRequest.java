package com.olderadmin.dto.facility;

import jakarta.validation.Valid;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SaveVenueEquipmentRequest {
    @Valid
    private List<VenueEquipmentItemRequest> items = new ArrayList<>();
}
