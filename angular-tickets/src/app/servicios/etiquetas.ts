// Textos y estilos comunes: todas las páginas muestran estados, prioridades y SLA de la misma forma

export const ESTADOS: Record<string, string> = {
  OPEN: 'Abierto',
  IN_PROGRESS: 'En atención',
  RESOLVED: 'Resuelto',
  CLOSED: 'Cerrado',
};

export const PRIORIDADES: Record<string, string> = {
  LOW: 'Baja · 72 h',
  MEDIUM: 'Media · 24 h',
  HIGH: 'Alta · 4 h',
};

export const SLA: Record<string, string> = {
  ON_TIME: 'En plazo',
  OVERDUE: 'Vencido',
  MET: 'Cumplido',
  BREACHED: 'Fuera de plazo',
};

export const ACCIONES: Record<string, string> = {
  CREATED: 'Registró el ticket',
  ASSIGNED: 'Asignó un técnico',
  REASSIGNED: 'Reasignó el técnico',
  RESOLVED: 'Registró la solución',
  CLOSED: 'Aceptó la solución y cerró',
  REOPENED: 'Rechazó la solución y reabrió',
  STATUS_CHANGED: 'Cambió el estado',
  RATED: 'Calificó la atención',
  FOLLOWED_UP: 'Registró el seguimiento',
};

// Flujo 1 · Solicitud de requerimiento
export const TIPOS_SOLICITUD: Record<string, string> = {
  EQUIPMENT: 'Equipo',
  SOFTWARE: 'Software / licencia',
  ACCESS: 'Acceso a sistema',
};

export const ESTADOS_SOLICITUD: Record<string, string> = {
  PENDING: 'Pendiente de aprobación',
  APPROVED: 'Aprobada',
  REJECTED: 'Rechazada',
  CANCELLED: 'Cancelada',
};

// Flujo 3 · Encuesta de satisfacción
export const NOTAS: Record<number, string> = {
  1: 'Muy mala',
  2: 'Mala',
  3: 'Regular',
  4: 'Buena',
  5: 'Excelente',
};

// '★★★☆☆' para una nota de 3
export function estrellas(nota: number): string {
  const n = Math.round(nota);
  return '★'.repeat(n) + '☆'.repeat(5 - n);
}

// Clase CSS del color: estado-open, sla-overdue, prioridad-high, ...
export function clase(prefijo: string, valor: string | null | undefined): string {
  return prefijo + '-' + (valor ?? '').toLowerCase().replace(/_/g, '-');
}
