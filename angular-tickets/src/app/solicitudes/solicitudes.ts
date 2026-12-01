import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Solicitud, SolicitudesRest } from '../servicios/solicitudes-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { ESTADOS_SOLICITUD, TIPOS_SOLICITUD, clase } from '../servicios/etiquetas';

// Flujo 1 · Lista de solicitudes -> GET /requests?status=
// ADMIN: bandeja de aprobaciones (por defecto, las pendientes). Los demás: "Mis solicitudes".
@Component({
  selector: 'app-solicitudes',
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './solicitudes.html',
  styleUrl: './solicitudes.css',
})
export class Solicitudes implements OnInit {

  private solicitudesService = inject(SolicitudesRest);
  auth = inject(AuthRest);

  readonly tipos = TIPOS_SOLICITUD;
  readonly estados = ESTADOS_SOLICITUD;
  readonly clase = clase;

  solicitudes = signal<Solicitud[]>([]);
  error = signal('');
  status = '';

  ngOnInit() {
    this.status = this.auth.esAdmin() ? 'PENDING' : '';
    this.cargar();
  }

  cargar() {
    this.solicitudesService.getSolicitudes(this.status).subscribe({
      next: (data) => {
        this.solicitudes.set(data);
        this.error.set('');
      },
      error: (err) => this.error.set(mensajeError(err)),
    });
  }
}
