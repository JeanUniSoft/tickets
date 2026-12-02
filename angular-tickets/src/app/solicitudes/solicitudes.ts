import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Paginador } from '../paginador/paginador';
import { Pagina } from '../servicios/pagina';
import { Solicitud, SolicitudesRest } from '../servicios/solicitudes-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { ESTADOS_SOLICITUD, TIPOS_SOLICITUD, clase } from '../servicios/etiquetas';

// Flujo 1 · Lista de solicitudes -> GET /requests?status=&page=&size=  (paginada, en orden de llegada)
// ADMIN: bandeja de aprobaciones (por defecto, las pendientes). Los demás: "Mis solicitudes".
@Component({
  selector: 'app-solicitudes',
  imports: [CommonModule, FormsModule, RouterLink, Paginador],
  templateUrl: './solicitudes.html',
  styleUrl: './solicitudes.css',
})
export class Solicitudes implements OnInit {

  private solicitudesService = inject(SolicitudesRest);
  auth = inject(AuthRest);

  readonly tipos = TIPOS_SOLICITUD;
  readonly estados = ESTADOS_SOLICITUD;
  readonly clase = clase;

  pagina = signal<Pagina<Solicitud> | null>(null);
  error = signal('');
  status = '';
  private readonly size = 10;

  ngOnInit() {
    this.status = this.auth.esAdmin() ? 'PENDING' : '';
    this.cargar(0);
  }

  // Buscar vuelve a la página 0; Anterior / Siguiente (app-paginador) piden otra página con el mismo filtro
  cargar(page: number) {
    this.solicitudesService.getSolicitudes(this.status, page, this.size).subscribe({
      next: (data) => {
        this.pagina.set(data);
        this.error.set('');
      },
      error: (err) => this.error.set(mensajeError(err)),
    });
  }
}
