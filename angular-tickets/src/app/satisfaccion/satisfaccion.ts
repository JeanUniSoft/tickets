import { Component, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, FormGroup, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Paginador } from '../paginador/paginador';
import { Pagina } from '../servicios/pagina';
import { Encuesta, EncuestasRest, ResultadoTecnico } from '../servicios/encuestas-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { NOTAS, estrellas } from '../servicios/etiquetas';

// Flujo 3 · Resultados de satisfacción y seguimiento (ADMIN y técnicos)
//   GET /surveys/summary            -> promedio por técnico
//   GET /surveys?pending=&page=&size= -> encuestas paginadas (todas o solo las que esperan seguimiento)
//   PUT /surveys/{id}/follow-up     -> la mesa de ayuda registra el seguimiento de una nota baja
@Component({
  selector: 'app-satisfaccion',
  imports: [CommonModule, FormsModule, ReactiveFormsModule, RouterLink, Paginador],
  templateUrl: './satisfaccion.html',
  styleUrl: './satisfaccion.css',
})
export class Satisfaccion implements OnInit {

  private encuestasService = inject(EncuestasRest);
  private fb = inject(FormBuilder);
  auth = inject(AuthRest);

  readonly notas = NOTAS;
  readonly estrellas = estrellas;

  resumen = signal<ResultadoTecnico[]>([]);
  pagina = signal<Pagina<Encuesta> | null>(null);
  seleccionada = signal<Encuesta | null>(null);
  error = signal('');
  errorSeguimiento = signal('');
  mensaje = signal('');
  enviando = signal(false);
  soloPendientes = false;
  private readonly size = 10;

  seguimientoForm!: FormGroup;

  ngOnInit() {
    this.seguimientoForm = this.fb.group({
      note: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(1000)]],
    });
    // La mesa de ayuda entra directo a lo pendiente
    this.soloPendientes = this.auth.esAdmin();
    this.cargar(0);
  }

  // Buscar vuelve a la página 0; Anterior / Siguiente (app-paginador) piden otra con el mismo filtro
  cargar(page: number) {
    this.encuestasService.getResumen().subscribe({
      next: (data) => this.resumen.set(data),
      error: (err) => this.error.set(mensajeError(err)),
    });
    this.encuestasService.getEncuestas(this.soloPendientes, page, this.size).subscribe({
      next: (data) => {
        // Si la página quedó vacía (p. ej. se atendió la última pendiente de la página), retrocede una
        if (data.content.length === 0 && data.page > 0) {
          this.cargar(data.page - 1);
          return;
        }
        this.pagina.set(data);
        this.error.set('');
      },
      error: (err) => this.error.set(mensajeError(err)),
    });
  }

  private paginaActual(): number {
    return this.pagina()?.page ?? 0;
  }

  elegir(encuesta: Encuesta) {
    this.seleccionada.set(encuesta);
    this.seguimientoForm.reset();
    this.errorSeguimiento.set('');
    this.mensaje.set('');
  }

  // Paso 2: registrar qué se hizo con la calificación baja
  onSeguimiento() {
    const e = this.seleccionada();
    if (!e) return;
    this.enviando.set(true);
    this.encuestasService.registrarSeguimiento(e.id, this.seguimientoForm.value.note).subscribe({
      next: () => {
        this.enviando.set(false);
        this.seleccionada.set(null);
        this.mensaje.set('Seguimiento registrado para el ticket #' + e.ticketId + '.');
        this.cargar(this.paginaActual());
      },
      error: (err) => {
        this.enviando.set(false);
        this.errorSeguimiento.set(mensajeError(err));
        if (err.status === 409) this.cargar(this.paginaActual());
      },
    });
  }
}
