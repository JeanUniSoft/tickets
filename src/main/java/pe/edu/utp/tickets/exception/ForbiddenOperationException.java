package pe.edu.utp.tickets.exception;

// El usuario tiene sesión, pero no le corresponde este paso del proceso
// (por ejemplo, un técnico intenta resolver un ticket asignado a otro). Se responde 403.
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
