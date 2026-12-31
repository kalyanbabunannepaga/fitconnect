import { DestroyRef, Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { Auth } from './auth';

const FIRST_WAIT = 1000;
const LONGEST_WAIT = 60_000;
/** A connection that lasted this long was healthy, so the next loss starts again with a short wait. */
const HEALTHY = 10_000;
const SLOW_POLL = 60_000;

/**
 * Knows when something changed on the server. The server only says "changed"; whoever cares reads the usual
 * addresses again. It listens only while the tab is visible. A slow poll covers whatever the stream misses.
 */
@Injectable({ providedIn: 'root' })
export class Live {
  private readonly auth = inject(Auth);
  private readonly token = computed(() => this.auth.session()?.token ?? null);
  private readonly visible = signal(!document.hidden);
  private readonly count = signal(0);
  /** Goes up with every change. Read it inside an effect to run again. */
  readonly changes = this.count.asReadonly();

  constructor() {
    const look = () => this.visible.set(!document.hidden);
    document.addEventListener('visibilitychange', look);
    inject(DestroyRef).onDestroy(() => document.removeEventListener('visibilitychange', look));

    effect(onCleanup => {
      const token = this.token();
      if (!token || !this.visible()) return;
      const stop = new AbortController();
      this.listen(token, stop.signal);
      const timer = setInterval(() => this.changed(), SLOW_POLL);
      onCleanup(() => {
        stop.abort();
        clearInterval(timer);
      });
    });
  }

  private changed(): void {
    this.count.update(n => n + 1);
  }

  /** Keeps a stream open, and waits longer after each failure so a struggling server is not flooded. */
  private async listen(token: string, stop: AbortSignal): Promise<void> {
    let wait = FIRST_WAIT;
    while (!stop.aborted) {
      const started = Date.now();
      try {
        // Not EventSource: it cannot send the Authorization header.
        const response = await fetch('/api/updates', {
          headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' }, signal: stop
        });
        // This token is finished. Auth renews it or logs out, and a new token starts a new stream.
        if (response.status === 401 || response.status === 403) return;
        if (response.ok && response.body) {
          // Something may have happened while nobody was listening.
          this.changed();
          await this.read(response.body);
        }
      } catch { /* the connection was lost, or stopped on purpose */ }
      if (Date.now() - started > HEALTHY) wait = FIRST_WAIT;
      await pause(wait, stop);
      wait = Math.min(wait * 2, LONGEST_WAIT);
    }
  }

  private async read(body: ReadableStream<Uint8Array>): Promise<void> {
    const reader = body.getReader();
    const decoder = new TextDecoder();
    let rest = '';
    for (let part = await reader.read(); !part.done; part = await reader.read()) {
      const lines = (rest + decoder.decode(part.value, { stream: true })).split('\n');
      // The last piece may be half a line.
      rest = lines.pop() ?? '';
      if (lines.some(line => line.startsWith('data:'))) this.changed();
    }
  }
}

/** Runs a task now and after every change, until the component that asked is destroyed. */
export function refreshLive(task: () => Promise<unknown>): void {
  const live = inject(Live);
  effect(() => {
    live.changes();
    untracked(() => { task().catch(() => { /* the next change or the slow poll retries */ }); });
  });
}

function pause(milliseconds: number, stop: AbortSignal): Promise<void> {
  return new Promise(resolve => {
    if (stop.aborted) { resolve(); return; }
    const done = () => {
      clearTimeout(timer);
      stop.removeEventListener('abort', done);
      resolve();
    };
    const timer = setTimeout(done, milliseconds);
    stop.addEventListener('abort', done);
  });
}
