package com.olderadmin.dto.facility;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class VenueBlockCancelRequest {

    @Size(max = 500, message = "失效原因长度不能超过 500")
    private String reason;
}
