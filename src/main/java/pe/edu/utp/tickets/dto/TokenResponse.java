package pe.edu.utp.tickets.dto;

import java.util.List;

// Además del token, el frontend recibe quién inició sesión y sus roles para mostrar solo las acciones
// que le corresponden. La seguridad real sigue en el backend (@PreAuthorize y reglas del servicio).
public record TokenResponse(
        String token,
        String username,
        String fullName,
        List<String> roles) {
}
