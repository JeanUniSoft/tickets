package pe.edu.utp.tickets.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import pe.edu.utp.tickets.model.RequestType;

// Flujo 1, paso 1: lo que envía el solicitante. El estado y el solicitante NO vienen del cliente.
public record ServiceRequestCreate(
        @NotNull RequestType type,
        @NotBlank @Size(max = 150) String title,
        @NotBlank @Size(min = 20, max = 1000) String justification,
        @NotNull @DecimalMin("0.00") @DecimalMax("99999999.99") @Digits(integer = 8, fraction = 2)
        BigDecimal estimatedCost) {
}
