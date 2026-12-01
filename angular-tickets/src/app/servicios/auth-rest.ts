import { computed, inject, Injectable, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';

// URL base del backend Spring Boot (la usan todos los servicios)
export const URL_API = 'http://localhost:8080/api/v1';

export interface Credenciales {
  username: string;
  password: string;
}

// POST /auth/login devuelve el token y, además, quién es y qué roles tiene
export interface TokenResponse {
  token: string;
  username: string;
  fullName: string;
  roles: string[];
}

@Injectable({
  providedIn: 'root',
})
export class AuthRest {

  private http = inject(HttpClient);

  // Usuario con sesión iniciada ('' si no hay). Son signals para que el menú se actualice solo.
  usuario = signal<string>(localStorage.getItem('usuario') ?? '');
  nombre = signal<string>(localStorage.getItem('nombre') ?? '');
  roles = signal<string[]>(JSON.parse(localStorage.getItem('roles') ?? '[]'));

  // Los roles solo deciden qué botones se muestran: la seguridad real la aplica el backend
  esAdmin = computed(() => this.roles().includes('ROLE_ADMIN'));
  esTecnico = computed(() => this.roles().includes('ROLE_AGENT'));
  rolVisible = computed(() => (this.esAdmin() ? 'Mesa de ayuda' : this.esTecnico() ? 'Técnico' : 'Solicitante'));

  // POST /auth/login  (AuthController)
  login(credenciales: Credenciales): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(URL_API + '/auth/login', credenciales);
  }

  guardarSesion(respuesta: TokenResponse) {
    localStorage.setItem('token', respuesta.token);
    localStorage.setItem('usuario', respuesta.username);
    localStorage.setItem('nombre', respuesta.fullName);
    localStorage.setItem('roles', JSON.stringify(respuesta.roles));
    this.usuario.set(respuesta.username);
    this.nombre.set(respuesta.fullName);
    this.roles.set(respuesta.roles);
  }

  cerrarSesion() {
    ['token', 'usuario', 'nombre', 'roles'].forEach((clave) => localStorage.removeItem(clave));
    this.usuario.set('');
    this.nombre.set('');
    this.roles.set([]);
  }

  // Cabecera que exige el backend en todas las operaciones protegidas: Authorization: Bearer <token>
  cabeceras(): HttpHeaders {
    const token = localStorage.getItem('token');
    return token ? new HttpHeaders({ Authorization: 'Bearer ' + token }) : new HttpHeaders();
  }
}

// Convierte el error HTTP del backend en un mensaje para mostrar en pantalla
export function mensajeError(err: HttpErrorResponse): string {
  if (err.status === 0) {
    return 'No se pudo conectar con el servidor (¿está encendido el backend en el puerto 8080?)';
  }
  if (err.status === 401) {
    return err.error?.detail ?? 'Sesión no iniciada o vencida. Inicia sesión nuevamente.';
  }
  if (err.status === 403) {
    // Los pasos de los procesos explican por qué no te corresponde (por ejemplo, "Solo el técnico asignado...")
    return err.error?.detail ?? 'No tienes permiso para esta operación.';
  }
  let mensaje = err.error?.detail ?? 'Error ' + err.status;
  const campos = err.error?.errors;
  if (campos) {
    mensaje += ': ' + Object.keys(campos).map((campo) => campo + ' ' + campos[campo]).join(', ');
  }
  return mensaje;
}
