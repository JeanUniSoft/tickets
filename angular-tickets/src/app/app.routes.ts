import { Routes } from '@angular/router';
import { Login } from './login/login';
import { Tickets } from './tickets/tickets';
import { TicketNuevo } from './ticket-nuevo/ticket-nuevo';
import { TicketDetalle } from './ticket-detalle/ticket-detalle';
import { Categorias } from './categorias/categorias';
import { UsuarioNuevo } from './usuario-nuevo/usuario-nuevo';
import { Solicitudes } from './solicitudes/solicitudes';
import { SolicitudNueva } from './solicitud-nueva/solicitud-nueva';
import { SolicitudDetalle } from './solicitud-detalle/solicitud-detalle';
import { Satisfaccion } from './satisfaccion/satisfaccion';
import { NoEncontrado } from './no-encontrado/no-encontrado';

export const routes: Routes = [
  { path: '', redirectTo: '/tickets', pathMatch: 'full' },
  {
    path: 'login',
    component: Login,
    title: 'Iniciar sesión',
  },
  {
    path: 'tickets',
    component: Tickets,
    title: 'Tickets',
  },
  {
    path: 'tickets/nuevo',
    component: TicketNuevo,
    title: 'Nuevo ticket',
  },
  {
    path: 'tickets/:id',
    component: TicketDetalle,
    title: 'Detalle del ticket',
  },
  // Flujo 2 · Solicitud de requerimiento con aprobación
  {
    path: 'solicitudes',
    component: Solicitudes,
    title: 'Solicitudes',
  },
  {
    path: 'solicitudes/nueva',
    component: SolicitudNueva,
    title: 'Nueva solicitud',
  },
  {
    path: 'solicitudes/:id',
    component: SolicitudDetalle,
    title: 'Detalle de la solicitud',
  },
  // Flujo 3 · Encuesta de satisfacción y seguimiento
  {
    path: 'satisfaccion',
    component: Satisfaccion,
    title: 'Satisfacción',
  },
  {
    path: 'categorias',
    component: Categorias,
    title: 'Categorías',
  },
  {
    path: 'usuarios/nuevo',
    component: UsuarioNuevo,
    title: 'Nuevo usuario',
  },
  {
    path: '**',
    component: NoEncontrado,
    title: 'Página no encontrada',
  },
];
