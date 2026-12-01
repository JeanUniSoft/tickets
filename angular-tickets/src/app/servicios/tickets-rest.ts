import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuthRest, URL_API } from './auth-rest';

export interface Ticket {
  id: number;
  title: string;
  description: string;
  status: string;
  priority: string;
  category: string;
  creator: string;
  version: number;
  createdAt: string;
  updatedAt: string;
  // Procesos de negocio
  assignee: string | null;
  dueAt: string;
  slaStatus: string;
  resolution: string | null;
  resolvedAt: string | null;
  closedAt: string | null;
  reopenCount: number;
}

export interface PaginaTickets {
  content: Ticket[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface NuevoTicket {
  title: string;
  description: string;
  priority: string;
  categoryId: number;
}

export interface Comentario {
  id: number;
  content: string;
  author: string;
  ticketId: number;
  createdAt: string;
}

export interface PasoHistorial {
  id: number;
  action: string;
  fromStatus: string | null;
  toStatus: string;
  actor: string;
  note: string | null;
  createdAt: string;
}

@Injectable({
  providedIn: 'root',
})
export class TicketsRest {

  private http = inject(HttpClient);
  private auth = inject(AuthRest);

  private urlTickets = URL_API + '/tickets';

  // GET /tickets?status=&mine=&page=&size=  (TicketController). mine=true -> bandeja del técnico
  getTickets(status: string, page: number, size: number, mine = false): Observable<PaginaTickets> {
    let url = this.urlTickets + '?page=' + page + '&size=' + size;
    if (status) {
      url += '&status=' + status;
    }
    if (mine) {
      url += '&mine=true';
    }
    return this.http.get<PaginaTickets>(url, { headers: this.auth.cabeceras() });
  }

  // GET /tickets/{id}  (TicketController)
  getTicket(id: number): Observable<Ticket> {
    return this.http.get<Ticket>(this.urlTickets + '/' + id, { headers: this.auth.cabeceras() });
  }

  // Flujo 2 (registro) · POST /tickets  (TicketController)
  crearTicket(nuevo: NuevoTicket): Observable<Ticket> {
    return this.http.post<Ticket>(this.urlTickets, nuevo, { headers: this.auth.cabeceras() });
  }

  // Flujo 2 (asignación) · PUT /tickets/{id}/assignment  (solo ADMIN)
  asignar(id: number, assigneeId: number, version: number): Observable<Ticket> {
    return this.http.put<Ticket>(this.urlTickets + '/' + id + '/assignment',
      { assigneeId: assigneeId, version: version }, { headers: this.auth.cabeceras() });
  }

  // Flujo 2 (resolución) · PUT /tickets/{id}/resolution  (técnico asignado)
  resolver(id: number, resolution: string, version: number): Observable<Ticket> {
    return this.http.put<Ticket>(this.urlTickets + '/' + id + '/resolution',
      { resolution: resolution, version: version }, { headers: this.auth.cabeceras() });
  }

  // Flujo 2 (resolución) · PUT /tickets/{id}/confirmation  (solicitante)
  confirmar(id: number, accepted: boolean, comment: string, version: number): Observable<Ticket> {
    return this.http.put<Ticket>(this.urlTickets + '/' + id + '/confirmation',
      { accepted: accepted, comment: comment, version: version }, { headers: this.auth.cabeceras() });
  }

  // GET /tickets/{id}/history  (trazabilidad de los procesos)
  getHistorial(id: number): Observable<PasoHistorial[]> {
    return this.http.get<PasoHistorial[]>(this.urlTickets + '/' + id + '/history',
      { headers: this.auth.cabeceras() });
  }

  // GET /tickets/{id}/comments  (CommentController)
  getComentarios(ticketId: number): Observable<Comentario[]> {
    return this.http.get<Comentario[]>(this.urlTickets + '/' + ticketId + '/comments',
      { headers: this.auth.cabeceras() });
  }

  // POST /tickets/{id}/comments  (CommentController)
  crearComentario(ticketId: number, content: string): Observable<Comentario> {
    return this.http.post<Comentario>(this.urlTickets + '/' + ticketId + '/comments', { content: content },
      { headers: this.auth.cabeceras() });
  }
}
