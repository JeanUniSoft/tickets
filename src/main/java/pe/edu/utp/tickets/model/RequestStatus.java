package pe.edu.utp.tickets.model;

// Flujo 1: ciclo de vida de una solicitud de requerimiento
//   PENDING -> APPROVED   (la mesa de ayuda aprueba: se genera un ticket)
//   PENDING -> REJECTED   (la mesa de ayuda rechaza con motivo)
//   PENDING -> CANCELLED  (el solicitante la retira)
// Los tres últimos son finales: una solicitud solo se decide una vez.
public enum RequestStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED;

    public boolean isFinal() {
        return this != PENDING;
    }
}
