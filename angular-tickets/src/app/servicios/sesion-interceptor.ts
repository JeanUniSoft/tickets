import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthRest } from './auth-rest';

// Si cualquier llamada responde 401 (token vencido o inválido), se cierra la sesión y se va al login.
// Así la regla "si la sesión expiró, manda al login" vale para todas las páginas, no solo para una.
export const sesionInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthRest);
  const router = inject(Router);
  return next(req).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status === 401 && !req.url.endsWith('/auth/login')) {
        auth.cerrarSesion();
        router.navigate(['/login']);
      }
      return throwError(() => err);
    }),
  );
};
