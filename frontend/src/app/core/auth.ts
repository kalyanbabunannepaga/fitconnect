import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, effect, inject, signal } from '@angular/core';
import { Observable, finalize, firstValueFrom, shareReplay, tap } from 'rxjs';
import { Session } from './models';

const KEY = 'fitconnect.session';
/** Only a yes/no note that a login cookie should exist. It holds no token. */
const REMEMBER = 'fitconnect.remember';

/** Who is logged in. The access token stays in this tab; the refresh cookie brings the login back in new ones. */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly current = signal<Session | null>(read());
  private renewing: Observable<Session> | null = null;

  readonly session = this.current.asReadonly();

  constructor() {
    // The browser tells other tabs when the note is removed, so logging out in one tab logs out all of them.
    addEventListener('storage', event => {
      if (event.key === REMEMBER && event.newValue === null) this.set(null);
    });
    // Ask the server again when the token runs out, so an idle screen is logged out on time too.
    effect(onCleanup => {
      const end = expiry(this.current());
      if (!end) return;
      const timer = setTimeout(() => this.renew().subscribe({ error: error => this.endIfRefused(error) }),
        Math.max(end - Date.now() + 1000, 5000));
      onCleanup(() => clearTimeout(timer));
    });
  }

  set(session: Session | null): void {
    this.current.set(session);
    try {
      if (session) {
        sessionStorage.setItem(KEY, JSON.stringify(session));
        localStorage.setItem(REMEMBER, '1');
      } else {
        sessionStorage.removeItem(KEY);
        localStorage.removeItem(REMEMBER);
      }
    } catch { /* blocked storage */ }
  }

  /** Logs back in from the refresh cookie when this tab has no session yet. */
  async restore(): Promise<void> {
    try {
      if (this.current() || !localStorage.getItem(REMEMBER)) return;
      await firstValueFrom(this.renew());
    } catch (error) {
      this.endIfRefused(error);
    }
  }

  /** Only the server saying no ends the login. A restart or a lost connection does not. */
  endIfRefused(error: unknown): void {
    if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) this.set(null);
  }

  async logout(): Promise<void> {
    this.set(null);
    try {
      await firstValueFrom(this.http.post('/api/auth/logout', null));
    } catch { /* the cookie still expires by itself */ }
  }

  /** Swaps the refresh cookie for a new access token. Requests that fail together share one call. */
  renew(): Observable<Session> {
    return this.renewing ??= this.http.post<Session>('/api/auth/refresh', null).pipe(
      tap(session => this.set(session)),
      finalize(() => this.renewing = null),
      shareReplay(1));
  }
}

/** When the access token stops working, in milliseconds. */
function expiry(session: Session | null): number | null {
  try {
    const claims = JSON.parse(atob(session!.token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    return claims.exp * 1000;
  } catch {
    return null;
  }
}

function read(): Session | null {
  try {
    return JSON.parse(sessionStorage.getItem(KEY) ?? 'null');
  } catch {
    return null;
  }
}
