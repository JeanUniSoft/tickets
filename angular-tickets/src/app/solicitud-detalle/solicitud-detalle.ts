import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Solicitud, SolicitudesRest } from '../servicios/solicitudes-rest';
import { Categoria, CategoriasRest } from '../servicios/categorias-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { ESTADOS_SOLICITUD, PRIORIDADES, TIPOS_SOLICITUD, clase } from '../servicios/etiquetas';

// Flujo 1 · Detalle de una solicitud. Según el rol y el estado muestra el siguiente paso:
//   ADMIN (y no es suya):  aprobar -> PUT /requests/{id}/approval  (genera el ticket)
//                          rechazar -> PUT /requests/{id}/rejection
//   Solicitante:           cancelar -> PUT /requests/{id}/cancellation
@Component({
  selector: 'app-solicitud-detalle',
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './solicitud-detalle.html',
  styleUrl: './solicitud-detalle.css',
})
export class SolicitudDetalle implements OnInit {

  private solicitudesService = inject(SolicitudesRest);
  private categoriasService = inject(CategoriasRest);
  private route = inject(ActivatedRoute);
  private fb = inject(FormBuilder);
  auth = inject(AuthRest);

  readonly tipos = TIPOS_SOLICITUD;
  readonly estados = ESTADOS_SOLICITUD;
  readonly prioridades = PRIORIDADES;
  readonly clase = clase;

  id = 0;
  solicitud = signal<Solicitud | null>(null);
  categorias = signal<Categoria[]>([]);
  error = signal('');
  errorPaso = signal('');
  mensajePaso = signal('');
  enviando = signal(false);

  decisionForm!: FormGroup;

  // ¿Qué paso le toca a quien está mirando?
  puedeDecidir = computed(() => {
    const s = this.solicitud();
    return !!s && s.status === 'PENDING' && this.auth.esAdmin() && s.requester !== this.auth.usuario();
  });
  puedeCancelar = computed(() => {
    const s = this.solicitud();
    return !!s && s.status === 'PENDING' && s.requester === this.auth.usuario();
  });

  // Barra de avance: Registrada -> En aprobación -> Decisión -> Ticket generado
  pasos = computed(() => {
    const s = this.solicitud();
    if (!s) return [];
    const decidida = s.status !== 'PENDING';
    const decision = s.status === 'PENDING' ? 'Decisión' : ESTADOS_SOLICITUD[s.status];
    return [
      { texto: 'Registrada', hecho: true, actual: false, malo: false },
      { texto: 'En aprobación', hecho: true, actual: !decidida, malo: false },
      { texto: decision, hecho: decidida, actual: decidida && s.status !== 'APPROVED', malo: s.status === 'REJECTED' || s.status === 'CANCELLED' },
      { texto: 'Ticket generado', hecho: !!s.ticketId, actual: false, malo: false },
    ];
  });

  ngOnInit() {
    this.decisionForm = this.fb.group({
      priority: ['MEDIUM', Validators.required],
      categoryId: ['', Validators.required],
      comment: ['', Validators.maxLength(1000)],
    });
    if (this.auth.esAdmin()) {
      this.categoriasService.getCategorias().subscribe({
        next: (data) => this.categorias.set(data.filter((c) => c.active)),
      });
    }
    this.route.params.subscribe((params) => {
      this.id = Number(params['id']);
      this.cargar();
    });
  }

  cargar() {
    this.solicitudesService.getSolicitud(this.id).subscribe({
      next: (data) => {
        this.solicitud.set(data);
        this.error.set('');
      },
      error: (err) => {
        this.solicitud.set(null);
        this.error.set(mensajeError(err));
      },
    });
  }

  // Paso 2a: aprobar (el comentario es obligatorio si cuesta más de S/ 1 500)
  onAprobar() {
    const s = this.solicitud();
    if (!s) return;
    const comentario = (this.decisionForm.value.comment ?? '').trim();
    if (s.approvalCommentRequired && !comentario) {
      this.errorPaso.set('Cuesta más de S/ 1 500: escribe por qué la apruebas.');
      return;
    }
    const v = this.decisionForm.value;
    this.ejecutar(this.solicitudesService.aprobar(s.id, v.priority, Number(v.categoryId), comentario, s.version),
      (nueva) => 'Solicitud aprobada. Se generó el ticket #' + nueva.ticketId + ' para ' + nueva.requesterName + '.');
  }

  // Paso 2b: rechazar (el motivo es obligatorio)
  onRechazar() {
    const s = this.solicitud();
    if (!s) return;
    const motivo = (this.decisionForm.value.comment ?? '').trim();
    if (motivo.length < 10) {
      this.errorPaso.set('Para rechazar escribe el motivo (mínimo 10 caracteres).');
      return;
    }
    this.ejecutar(this.solicitudesService.rechazar(s.id, motivo, s.version), () => 'Solicitud rechazada.');
  }

  // Paso 2c: el solicitante la retira
  onCancelar() {
    const s = this.solicitud();
    if (!s) return;
    this.ejecutar(this.solicitudesService.cancelar(s.id, s.version), () => 'Retiraste tu solicitud.');
  }

  private ejecutar(peticion: Observable<Solicitud>, exito: (s: Solicitud) => string) {
    this.enviando.set(true);
    this.errorPaso.set('');
    this.mensajePaso.set('');
    peticion.subscribe({
      next: (data) => {
        this.solicitud.set(data);
        this.mensajePaso.set(exito(data));
        this.enviando.set(false);
      },
      error: (err) => {
        this.enviando.set(false);
        this.errorPaso.set(mensajeError(err));
        if (err.status === 409) {
          this.cargar();   // otra persona la decidió antes: se muestra el estado real
        }
      },
    });
  }
}
