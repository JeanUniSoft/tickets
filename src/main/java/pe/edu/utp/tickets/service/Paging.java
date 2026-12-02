package pe.edu.utp.tickets.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import pe.edu.utp.tickets.exception.InvalidRequestException;

// Listados cuyo orden lo fija la regla de negocio (no el cliente):
//   - aprobaciones: las más antiguas primero (orden de llegada)
//   - encuestas: las más recientes primero
// El cliente solo elige página y tamaño; si manda ?sort= se responde 400 en vez de ignorarlo.
final class Paging {

    private Paging() {
    }

    static Pageable withFixedOrder(Pageable pageable) {
        if (pageable.getSort().isSorted()) {
            throw new InvalidRequestException("Este listado tiene un orden fijo; no acepta el parámetro sort");
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }
}
