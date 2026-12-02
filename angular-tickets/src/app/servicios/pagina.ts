// Forma de una página tal como la devuelve el backend (PageResponse<T> en Spring)
// La usan todos los listados que crecen: tickets, solicitudes y encuestas
export interface Pagina<T> {
  content: T[];
  page: number;          // número de página, empieza en 0
  size: number;          // elementos por página
  totalElements: number;
  totalPages: number;
}
