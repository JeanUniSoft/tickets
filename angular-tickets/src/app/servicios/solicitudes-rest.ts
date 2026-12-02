import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuthRest, URL_API } from './auth-rest';
import { Pagina } from './pagina';

// Flujo 1 · Solicitud de requerimiento con aprobación
export interface Solicitud {
  id: number;
  type: string;
  title: string;
  justification: string;
  estimatedCost: number;
  approvalCommentRequired: boolean;
  requester: string;
  requesterName: string;
  status: string;
  approver: string | null;
  decidedAt: string | null;
  decisionComment: string | null;
  ticketId: number | null;
  version: number;
  createdAt: string;
}

export interface NuevaSolicitud {
  type: string;
  title: string;
  justification: string;
  estimatedCost: number;
}

@Injectable({
  providedIn: 'root',
})
export class SolicitudesRest {

  private http = inject(HttpClient);
  private auth = inject(AuthRest);

  private urlSolicitudes = URL_API + '/requests';

  // GET /requests?status=&page=&size=  -> ADMIN: bandeja de aprobaciones; los demás: sus solicitudes
  // HttpParams arma y codifica la query string (sin concatenar a mano)
  getSolicitudes(status: string, page: number, size: number): Observable<Pagina<Solicitud>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<Pagina<Solicitud>>(this.urlSolicitudes, { headers: this.auth.cabeceras(), params });
  }

  // GET /requests/{id}
  getSolicitud(id: number): Observable<Solicitud> {
    return this.http.get<Solicitud>(this.urlSolicitudes + '/' + id, { headers: this.auth.cabeceras() });
  }

  // Paso 1 · POST /requests
  crear(nueva: NuevaSolicitud): Observable<Solicitud> {
    return this.http.post<Solicitud>(this.urlSolicitudes, nueva, { headers: this.auth.cabeceras() });
  }

  // Paso 2a · PUT /requests/{id}/approval  (solo ADMIN): genera el ticket
  aprobar(id: number, priority: string, categoryId: number, comment: string, version: number): Observable<Solicitud> {
    return this.http.put<Solicitud>(this.urlSolicitudes + '/' + id + '/approval',
      { priority: priority, categoryId: categoryId, comment: comment, version: version },
      { headers: this.auth.cabeceras() });
  }

  // Paso 2b · PUT /requests/{id}/rejection  (solo ADMIN)
  rechazar(id: number, reason: string, version: number): Observable<Solicitud> {
    return this.http.put<Solicitud>(this.urlSolicitudes + '/' + id + '/rejection',
      { reason: reason, version: version }, { headers: this.auth.cabeceras() });
  }

  // Paso 2c · PUT /requests/{id}/cancellation  (solicitante)
  cancelar(id: number, version: number): Observable<Solicitud> {
    return this.http.put<Solicitud>(this.urlSolicitudes + '/' + id + '/cancellation',
      { version: version }, { headers: this.auth.cabeceras() });
  }
}
