import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Comentario, PasoHistorial, Ticket, TicketsRest } from '../servicios/tickets-rest';
import { Usuario, UsuariosRest } from '../servicios/usuarios-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { Encuesta, EncuestasRest } from '../servicios/encuestas-rest';
import { ACCIONES, ESTADOS, NOTAS, PRIORIDADES, SLA, clase, estrellas } from '../servicios/etiquetas';

// Pantalla del flujo de atención. Según el rol y el estado muestra el siguiente paso del proceso:
//   Flujo 1 (asignación) (ADMIN):        asignar técnico         -> PUT /tickets/{id}/assignment
//   Flujo 1 (resolución) (técnico):      registrar la solución   -> PUT /tickets/{id}/resolution
//   Flujo 1 (resolución) (solicitante):  aceptar o rechazar      -> PUT /tickets/{id}/confirmation
//   Flujo 3 (solicitante):    calificar la atención   -> POST /tickets/{id}/survey  (cuando está cerrado)
// Además: historial (GET /tickets/{id}/history) y comentarios (GET/POST /tickets/{id}/comments)
@Component({
  selector: 'app-ticket-detalle',
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './ticket-detalle.html',
  styleUrl: './ticket-detalle.css',
})
export class TicketDetalle implements OnInit {

  private ticketsService = inject(TicketsRest);
  private usuariosService = inject(UsuariosRest);
  private encuestasService = inject(EncuestasRest);
  private route = inject(ActivatedRoute);
  private fb = inject(FormBuilder);
  auth = inject(AuthRest);

  readonly estados = ESTADOS;
  readonly prioridades = PRIORIDADES;
  readonly sla = SLA;
  readonly acciones = ACCIONES;
  readonly clase = clase;
  readonly notas = NOTAS;
  readonly estrellas = estrellas;
  readonly valores = [1, 2, 3, 4, 5];
  readonly pasos = ['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'];

  id = 0;
  ticket = signal<Ticket | null>(null);
  historial = signal<PasoHistorial[]>([]);
  comentarios = signal<Comentario[]>([]);
  tecnicos = signal<Usuario[]>([]);
  error = signal('');
  errorPaso = signal('');
  mensajePaso = signal('');
  errorComentario = signal('');
  enviando = signal(false);
  // Flujo 3: encuesta del ticket (undefined = aún no se consultó; null = no calificado)
  encuesta = signal<Encuesta | null | undefined>(undefined);
  errorEncuesta = signal('');

  asignarForm!: FormGroup;
  resolverForm!: FormGroup;
  conformidadForm!: FormGroup;
  comentarioForm!: FormGroup;
  encuestaForm!: FormGroup;

  // ¿Qué paso del proceso le toca a quien está mirando?
  puedeAsignar = computed(() => {
    const t = this.ticket();
    return !!t && this.auth.esAdmin() && (t.status === 'OPEN' || t.status === 'IN_PROGRESS');
  });
  puedeResolver = computed(() => {
    const t = this.ticket();
    return !!t && t.status === 'IN_PROGRESS' && (t.assignee === this.auth.usuario() || this.auth.esAdmin());
  });
  puedeConfirmar = computed(() => {
    const t = this.ticket();
    return !!t && t.status === 'RESOLVED' && t.creator === this.auth.usuario();
  });
  // Flujo 3: solo el solicitante califica, solo si está cerrado y aún no lo calificó
  puedeCalificar = computed(() => {
    const t = this.ticket();
    return !!t && t.status === 'CLOSED' && t.creator === this.auth.usuario() && this.encuesta() === null;
  });
  esperando = computed(() => {
    const t = this.ticket();
    if (!t) return '';
    switch (t.status) {
      case 'OPEN': return 'Esperando que la mesa de ayuda asigne un técnico.';
      case 'IN_PROGRESS': return 'El técnico ' + t.assignee + ' está atendiendo el ticket.';
      case 'RESOLVED': return 'Esperando la conformidad de ' + t.creator + '.';
      default: return 'Ticket cerrado: el proceso terminó.';
    }
  });

  ngOnInit() {
    this.asignarForm = this.fb.group({ assigneeId: ['', Validators.required] });
    this.resolverForm = this.fb.group({
      resolution: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(1000)]],
    });
    this.conformidadForm = this.fb.group({ comment: ['', Validators.maxLength(1000)] });
    this.comentarioForm = this.fb.group({
      content: ['', [Validators.required, Validators.maxLength(1000)]],
    });
    this.encuestaForm = this.fb.group({
      rating: [null, Validators.required],
      comment: ['', Validators.maxLength(1000)],
    });

    if (this.auth.esAdmin()) {
      this.usuariosService.getTecnicos().subscribe({ next: (data) => this.tecnicos.set(data) });
    }
    // Lee el parámetro :id de la ruta tickets/:id (Semana 12)
    this.route.params.subscribe((params) => {
      this.id = Number(params['id']);
      this.cargarTicket();
      this.cargarHistorial();
      this.cargarComentarios();
    });
  }

  cargarTicket() {
    this.ticketsService.getTicket(this.id).subscribe({
      next: (data) => {
        this.ticket.set(data);
        this.error.set('');
        this.cargarEncuesta();
      },
      error: (err) => {
        this.ticket.set(null);
        this.error.set(mensajeError(err));
      },
    });
  }

  // Flujo 3: si el ticket está cerrado, ¿ya tiene encuesta? (204 -> null)
  cargarEncuesta() {
    if (this.ticket()?.status !== 'CLOSED') {
      this.encuesta.set(undefined);
      return;
    }
    this.encuestasService.getEncuestaDeTicket(this.id).subscribe({ next: (data) => this.encuesta.set(data) });
  }

  // ───── Flujo 3, paso 1: el solicitante califica la atención ─────
  onCalificar() {
    const nota = Number(this.encuestaForm.value.rating);
    const comentario = (this.encuestaForm.value.comment ?? '').trim();
    if (nota <= 2 && comentario.length < 10) {
      this.errorEncuesta.set('Con una nota de ' + nota + ' cuéntanos qué salió mal (mínimo 10 caracteres).');
      return;
    }
    this.enviando.set(true);
    this.errorEncuesta.set('');
    this.encuestasService.calificar(this.id, nota, comentario).subscribe({
      next: (data) => {
        this.enviando.set(false);
        this.encuesta.set(data);
        this.cargarHistorial();
      },
      error: (err) => {
        this.enviando.set(false);
        this.errorEncuesta.set(mensajeError(err));
        if (err.status === 409) this.cargarEncuesta();
      },
    });
  }

  cargarHistorial() {
    this.ticketsService.getHistorial(this.id).subscribe({ next: (data) => this.historial.set(data) });
  }

  cargarComentarios() {
    this.ticketsService.getComentarios(this.id).subscribe({ next: (data) => this.comentarios.set(data) });
  }

  pasoAlcanzado(paso: string): boolean {
    const actual = this.ticket()?.status ?? 'OPEN';
    return this.pasos.indexOf(paso) <= this.pasos.indexOf(actual);
  }

  // ───── Flujo 1 (asignación): asignar técnico ─────
  onAsignar() {
    const t = this.ticket();
    if (!t) return;
    this.ejecutar(this.ticketsService.asignar(t.id, Number(this.asignarForm.value.assigneeId), t.version),
      (nuevo) => 'Ticket asignado a ' + nuevo.assignee + '. Estado: ' + ESTADOS[nuevo.status],
      () => this.asignarForm.reset({ assigneeId: '' }));
  }

  // ───── Flujo 1 (solución): registrar la solución ─────
  onResolver() {
    const t = this.ticket();
    if (!t) return;
    this.ejecutar(this.ticketsService.resolver(t.id, this.resolverForm.value.resolution, t.version),
      () => 'Solución registrada. Ahora el solicitante debe dar su conformidad.',
      () => this.resolverForm.reset());
  }

  // ───── Flujo 1 (conformidad): conformidad del solicitante ─────
  onConfirmar(aceptada: boolean) {
    const t = this.ticket();
    if (!t) return;
    const comentario = (this.conformidadForm.value.comment ?? '').trim();
    if (!aceptada && !comentario) {
      this.errorPaso.set('Para rechazar la solución escribe el motivo.');
      this.conformidadForm.get('comment')?.markAsTouched();
      return;
    }
    this.ejecutar(this.ticketsService.confirmar(t.id, aceptada, comentario, t.version),
      () => (aceptada ? 'Gracias: el ticket quedó cerrado.' : 'Se reabrió el ticket y volvió al técnico.'),
      () => this.conformidadForm.reset());
  }

  // Envía el paso, actualiza el ticket (con su nueva versión) y recarga el historial
  private ejecutar(peticion: ReturnType<TicketsRest['asignar']>, exito: (t: Ticket) => string,
      limpiar: () => void) {
    this.enviando.set(true);
    this.errorPaso.set('');
    this.mensajePaso.set('');
    peticion.subscribe({
      next: (data) => {
        this.ticket.set(data);
        this.cargarEncuesta();
        this.mensajePaso.set(exito(data));
        this.enviando.set(false);
        limpiar();
        this.cargarHistorial();
      },
      error: (err) => {
        this.enviando.set(false);
        this.errorPaso.set(mensajeError(err));
        // 409: alguien lo cambió antes (versión) o la regla no lo permite: se recarga el estado real
        if (err.status === 409) {
          this.cargarTicket();
          this.cargarHistorial();
        }
      },
    });
  }

  onComentar() {
    this.ticketsService.crearComentario(this.id, this.comentarioForm.value.content).subscribe({
      next: () => {
        this.errorComentario.set('');
        this.comentarioForm.reset();
        this.cargarComentarios();
      },
      error: (err) => this.errorComentario.set(mensajeError(err)),
    });
  }
}
