import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuthRest, URL_API } from './auth-rest';

// Flujo 3 · Encuesta de satisfacción y seguimiento
export interface Encuesta {
  id: number;
  ticketId: number;
  ticketTitle: string;
  respondent: string;
  agent: string;
  rating: number;
  comment: string | null;
  followUpRequired: boolean;
  followUpPending: boolean;
  followUpNote: string | null;
  followUpBy: string | null;
  followUpAt: string | null;
  createdAt: string;
}

export interface ResultadoTecnico {
  agent: string;
  agentName: string;
  surveys: number;
  average: number;
  lowRatings: number;
}

@Injectable({
  providedIn: 'root',
})
export class EncuestasRest {

  private http = inject(HttpClient);
  private auth = inject(AuthRest);

  // Paso 1 · POST /tickets/{id}/survey  (solicitante, ticket cerrado)
  calificar(ticketId: number, rating: number, comment: string): Observable<Encuesta> {
    return this.http.post<Encuesta>(URL_API + '/tickets/' + ticketId + '/survey',
      { rating: rating, comment: comment }, { headers: this.auth.cabeceras() });
  }

  // GET /tickets/{id}/survey -> la encuesta, o null (204) si aún no se califica
  getEncuestaDeTicket(ticketId: number): Observable<Encuesta | null> {
    return this.http.get<Encuesta | null>(URL_API + '/tickets/' + ticketId + '/survey',
      { headers: this.auth.cabeceras() });
  }

  // GET /surveys?pending=  (ADMIN todas, técnico las suyas)
  getEncuestas(soloPendientes: boolean): Observable<Encuesta[]> {
    return this.http.get<Encuesta[]>(URL_API + '/surveys?pending=' + soloPendientes,
      { headers: this.auth.cabeceras() });
  }

  // GET /surveys/summary  (promedio por técnico)
  getResumen(): Observable<ResultadoTecnico[]> {
    return this.http.get<ResultadoTecnico[]>(URL_API + '/surveys/summary', { headers: this.auth.cabeceras() });
  }

  // Paso 2 · PUT /surveys/{id}/follow-up  (solo ADMIN)
  registrarSeguimiento(id: number, note: string): Observable<Encuesta> {
    return this.http.put<Encuesta>(URL_API + '/surveys/' + id + '/follow-up', { note: note },
      { headers: this.auth.cabeceras() });
  }
}
