import { Component, inject, OnInit, signal } from '@angular/core';
import { NgForm, FormsModule } from '@angular/forms';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Paginador } from '../paginador/paginador';
import { PaginaTickets, TicketsRest } from '../servicios/tickets-rest';
import { AuthRest, mensajeError } from '../servicios/auth-rest';
import { ESTADOS, PRIORIDADES, SLA, clase } from '../servicios/etiquetas';

// Formulario 2 (de plantilla): filtro de tickets -> GET /tickets?status=&mine=&page=&size=
// Un técnico abre por defecto su bandeja (mine=true): los tickets que tiene asignados (flujo 2, asignación)
@Component({
  selector: 'app-tickets',
  imports: [CommonModule, FormsModule, RouterLink, Paginador],
  templateUrl: './tickets.html',
  styleUrl: './tickets.css',
})
export class Tickets implements OnInit {

  private ticketsService = inject(TicketsRest);
  auth = inject(AuthRest);

  readonly estados = ESTADOS;
  readonly prioridades = PRIORIDADES;
  readonly sla = SLA;
  readonly clase = clase;

  pagina = signal<PaginaTickets | null>(null);
  error = signal('');

  // Último filtro enviado: lo reutilizan los botones Anterior / Siguiente
  private status = '';
  private size = 5;
  mine = false;

  ngOnInit() {
    this.mine = this.auth.esTecnico();
    this.cargar(0);
  }

  onBuscar(form: NgForm) {
    this.status = form.value.status;
    this.size = form.value.size;
    this.mine = !!form.value.mine;
    this.cargar(0);
  }

  // El 401 (sesión vencida) lo maneja el interceptor: cierra la sesión y manda al login
  cargar(page: number) {
    this.ticketsService.getTickets(this.status, page, this.size, this.mine).subscribe({
      next: (data) => {
        this.pagina.set(data);
        this.error.set('');
      },
      error: (err) => this.error.set(mensajeError(err)),
    });
  }
}
