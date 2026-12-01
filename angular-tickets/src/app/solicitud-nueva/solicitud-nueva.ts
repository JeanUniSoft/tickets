import { Component, inject, OnInit, signal } from '@angular/core';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { SolicitudesRest } from '../servicios/solicitudes-rest';
import { mensajeError } from '../servicios/auth-rest';
import { TIPOS_SOLICITUD } from '../servicios/etiquetas';

// Flujo 1, paso 1 · Formulario reactivo: registrar una solicitud -> POST /requests
@Component({
  selector: 'app-solicitud-nueva',
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './solicitud-nueva.html',
  styleUrl: './solicitud-nueva.css',
})
export class SolicitudNueva implements OnInit {

  private solicitudesService = inject(SolicitudesRest);
  private router = inject(Router);
  private fb = inject(FormBuilder);

  readonly tipos = TIPOS_SOLICITUD;
  readonly limite = 1500;   // igual que ServiceRequest.COMMENT_REQUIRED_ABOVE en el backend

  miForm!: FormGroup;
  error = signal('');
  enviando = signal(false);

  ngOnInit() {
    this.miForm = this.fb.group({
      type: ['EQUIPMENT', Validators.required],
      title: ['', [Validators.required, Validators.maxLength(150)]],
      justification: ['', [Validators.required, Validators.minLength(20), Validators.maxLength(1000)]],
      estimatedCost: [null, [Validators.required, Validators.min(0), Validators.max(99999999.99)]],
    });
  }

  onSubmit() {
    this.enviando.set(true);
    this.solicitudesService.crear({
      type: this.miForm.value.type,
      title: this.miForm.value.title,
      justification: this.miForm.value.justification,
      estimatedCost: Number(this.miForm.value.estimatedCost),
    }).subscribe({
      next: (data) => this.router.navigate(['/solicitudes', data.id]),
      error: (err) => {
        this.enviando.set(false);
        this.error.set(mensajeError(err));
      },
    });
  }
}
