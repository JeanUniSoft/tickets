package pe.edu.utp.tickets.model;

// Los roles que la API acepta al crear un usuario
public enum RoleName {
    ADMIN,   // mesa de ayuda: asigna tickets
    AGENT,   // técnico: atiende y resuelve los tickets que tiene asignados
    USER;    // solicitante: registra tickets y da su conformidad

    // Nombre con que el rol se guarda en la tabla roles y lo entiende Spring Security
    public String authority() {
        return "ROLE_" + name();
    }
}
