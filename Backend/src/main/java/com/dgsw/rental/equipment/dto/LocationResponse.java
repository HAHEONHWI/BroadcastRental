package com.dgsw.rental.equipment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LocationResponse(Long id, String name, @Schema(nullable = true) String building, @Schema(nullable = true) String managerName) {
}
