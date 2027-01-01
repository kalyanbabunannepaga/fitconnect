import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { Auth } from './auth';

/** Adds the access token, and renews it once when the server says it has expired. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  const token = auth.session()?.token;
  if (!token || !request.url.startsWith('/api/') || request.url.startsWith('/api/auth/')) return next(request);
  if (auth.endIfOver()) return throwError(() => new HttpErrorResponse({ status: 401, url: request.url }));

  const withToken = (value: string) => next(request.clone({ setHeaders: { Authorization: `Bearer ${value}` } }));
  return withToken(token).pipe(catchError(error => {
    if (error.status !== 401) return throwError(() => error);
    return auth.renew().pipe(
      catchError(refusal => {
        auth.endIfRefused(refusal);
        return throwError(() => error);
      }),
      switchMap(session => withToken(session.token)));
  }));
};
