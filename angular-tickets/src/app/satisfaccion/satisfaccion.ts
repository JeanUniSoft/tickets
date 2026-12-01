import { Component, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, FormGroup, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Encuesta, EncuestasRest, ResultadoTecnico } from '../servicios/encuestas-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { NOTAS, estrellas } from '../servicios/etiquetas';

// Flujo 3 · Resultados de satisfacción y seguimiento (ADMIN y técnicos)
//   GET /surveys/summary            -> promedio por técnico
//   GET /surveys?pending=           -> encuestas (todas o solo las que esperan seguimiento)
//   PUT /surveys/{id}/follow-up     -> la mesa de ayuda registra el seguimiento de una nota baja
@Component({
  selector: 'app-satisfaccion',
  imports: [CommonModule, FormsModule, ReactiveFormsModule, RouterLink],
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
  encuestas = signal<Encuesta[]>([]);
  seleccionada = signal<Encuesta | null>(null);
  error = signal('');
  errorSeguimiento = signal('');
  mensaje = signal('');
  enviando = signal(false);
  soloPendientes = false;

  seguimientoForm!: FormGroup;

  ngOnInit() {
    this.seguimientoForm = this.fb.group({
      note: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(1000)]],
    });
    // La mesa de ayuda entra directo a lo pendiente
    this.soloPendientes = this.auth.esAdmin();
    this.cargar();
  }

  cargar() {
    this.encuestasService.getResumen().subscribe({
      next: (data) => this.resumen.set(data),
      error: (err) => this.error.set(mensajeError(err)),
    });
    this.encuestasService.getEncuestas(this.soloPendientes).subscribe({
      next: (data) => {
        this.encuestas.set(data);
        this.error.set('');
      },
      error: (err) => this.error.set(mensajeError(err)),
    });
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
        this.cargar();
      },
      error: (err) => {
        this.enviando.set(false);
        this.errorSeguimiento.set(mensajeError(err));
        if (err.status === 409) this.cargar();
      },
    });
  }
}
