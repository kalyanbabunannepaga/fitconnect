import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, Signal, effect, inject, signal } from '@angular/core';
import { Observable, finalize, firstValueFrom, shareReplay, tap } from 'rxjs';
import { Session } from './models';

const KEY = 'fitconnect.session';
/** When the login cookie ends, so other tabs know whether to ask for it. It holds no token. */
const REMEMBER = 'fitconnect.remember';

/** A session and when it ends by this browser's clock, in milliseconds. */
interface Login extends Session { ends: number; }

/** Who is logged in. The access token stays in this tab; the refresh cookie brings the login back in new ones. */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);
  private readonly current = signal<Login | null>(read());
  private renewing: Observable<Session> | null = null;

  readonly session: Signal<Session | null> = this.current.asReadonly();

  constructor() {
    // The browser tells other tabs when the note is removed, so logging out in one tab logs out all of them.
    addEventListener('storage', event => {
      if (event.key === REMEMBER && event.newValue === null) this.set(null);
    });
    // The token lasts exactly as long as the login, so nothing is left to renew when it runs out.
    effect(onCleanup => {
      const login = this.current();
      if (!login) return;
      const timer = setTimeout(() => this.endIfOver(), Math.max(login.ends - Date.now(), 0));
      onCleanup(() => clearTimeout(timer));
    });
    // Timers stop while a phone sleeps, so look again when the page comes back.
    document.addEventListener('visibilitychange', () => this.endIfOver());
  }

  set(session: Session | null): void {
    const login = session && { ...session, ends: Date.now() + lifetime(session.token) };
    this.current.set(login);
    try {
      if (login) {
        sessionStorage.setItem(KEY, JSON.stringify(login));
        localStorage.setItem(REMEMBER, String(login.ends));
      } else {
        sessionStorage.removeItem(KEY);
        localStorage.removeItem(REMEMBER);
      }
    } catch { /* blocked storage */ }
  }

  /** Logs back in from the refresh cookie when this tab has no session yet. */
  async restore(): Promise<void> {
    try {
      const ends = localStorage.getItem(REMEMBER);
      if (this.current() || !ends) return;
      if (Number(ends) <= Date.now()) {
        this.set(null);
        return;
      }
      await firstValueFrom(this.renew());
    } catch (error) {
      this.endIfRefused(error);
    }
  }

  /** Logs out once the time is up, without sending requests the server would refuse. Says whether it did. */
  endIfOver(): boolean {
    const login = this.current();
    if (!login || login.ends > Date.now()) return false;
    this.set(null);
    return true;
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

/** How long a new token lasts, in milliseconds. A length is right even when this device's clock is wrong. */
function lifetime(token: string): number {
  const claims = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
  return (claims.exp - claims.iat) * 1000;
}

/** The login this tab had before a reload, unless it has ended since. */
function read(): Login | null {
  try {
    const login: Login | null = JSON.parse(sessionStorage.getItem(KEY) ?? 'null');
    return login && login.ends > Date.now() ? login : null;
  } catch {
    return null;
  }
}
