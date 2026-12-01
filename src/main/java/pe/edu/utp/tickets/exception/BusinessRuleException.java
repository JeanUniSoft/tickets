package pe.edu.utp.tickets.exception;

// Se viola una regla del proceso de negocio (por ejemplo, resolver un ticket que no está en atención).
// El GlobalExceptionHandler la convierte en 409 Conflict.
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
