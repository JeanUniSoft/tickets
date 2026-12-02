import { Component, input, output } from '@angular/core';
import { Pagina } from '../servicios/pagina';

// Botones Anterior / Siguiente reutilizables: las tres bandejas paginan igual y se ven igual.
// El componente no llama al backend; solo avisa a qué página ir y la pantalla que lo usa la carga.
@Component({
  selector: 'app-paginador',
  template: `
    <div class="paginacion">
      <button type="button" class="secundario" [disabled]="pagina().page === 0"
        (click)="irA.emit(pagina().page - 1)">Anterior</button>
      <span>Página {{ pagina().page + 1 }} de {{ pagina().totalPages || 1 }} · {{ pagina().totalElements }} {{ unidad() }}</span>
      <button type="button" class="secundario" [disabled]="pagina().page + 1 >= pagina().totalPages"
        (click)="irA.emit(pagina().page + 1)">Siguiente</button>
    </div>
  `,
})
export class Paginador {
  pagina = input.required<Pagina<unknown>>();
  unidad = input('registros');   // texto del total: "tickets", "solicitudes", "encuestas"
  irA = output<number>();
}
