import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { Api } from './api';
import { Auth } from './auth';
import { refreshLive } from './live';
import { Message } from './models';

/** How many lines of one member's conversation a device keeps. */
const KEPT = 500;

/**
 * The chat history of whoever is logged in. It lives only on this device: the server holds a message until the
 * device says it has saved it, and then forgets it.
 */
@Injectable({ providedIn: 'root' })
export class Chats {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly owner = computed(() => this.auth.session()?.email ?? null);
  private readonly admin = computed(() => this.auth.session()?.role === 'ADMIN');
  /** The lines with whose they are, so one account's chat can never be shown to, or saved for, another. */
  private readonly loaded = signal<{ owner: string | null; lines: Message[] }>({ owner: null, lines: [] });
  /** Every saved line, oldest first. An admin's holds all members' conversations. */
  readonly messages = computed(() => this.loaded().owner === this.owner() ? this.loaded().lines : []);

  constructor() {
    effect(() => {
      const owner = this.owner();
      untracked(() => {
        this.loaded.set({ owner, lines: read(owner) });
        // Fetch at once on login, without waiting for the live stream to open.
        this.pull().catch(() => { /* the next change retries */ });
      });
    });
    // Another tab of this browser saved something.
    addEventListener('storage', event => {
      const owner = this.owner();
      if (owner && event.key === key(owner)) this.loaded.set({ owner, lines: read(owner) });
    });
    refreshLive(() => this.pull());
  }

  /** Fetches what is waiting. The server is only told it arrived once it is saved here. */
  async pull(): Promise<void> {
    const owner = this.owner();
    if (!owner) return;
    const admin = this.admin();
    const waiting = await (admin ? this.api.deskMessages() : this.api.messages());
    if (!waiting.length || owner !== this.owner() || !this.keep(owner, waiting)) return;
    const ids = waiting.map(m => m.id);
    await (admin ? this.api.deskReceived(ids) : this.api.messagesReceived(ids));
  }

  /** Saves a line this device has just sent. */
  sent(message: Message): void {
    const owner = this.owner();
    if (owner) this.keep(owner, [message]);
  }

  /** Adds lines, each once. Says whether they are safely stored. */
  private keep(owner: string, added: Message[]): boolean {
    // What is already on screen counts too, in case the browser refuses to store anything.
    const shown = this.loaded().owner === owner ? this.loaded().lines : [];
    const byId = new Map([...read(owner), ...shown, ...added].map(m => [m.id, m]));
    const count = new Map<number, number>();
    const kept = [...byId.values()]
      .sort((a, b) => Date.parse(b.sentAt) - Date.parse(a.sentAt))
      .filter(m => {
        const n = (count.get(m.userId) ?? 0) + 1;
        count.set(m.userId, n);
        return n <= KEPT;
      })
      .reverse();
    this.loaded.set({ owner, lines: kept });
    try {
      localStorage.setItem(key(owner), JSON.stringify(kept));
      return true;
    } catch {
      return false;
    }
  }
}

function key(owner: string): string {
  return `fitconnect.chat.${owner}`;
}

function read(owner: string | null): Message[] {
  try {
    return (owner && JSON.parse(localStorage.getItem(key(owner)) ?? 'null')) || [];
  } catch {
    return [];
  }
}
