import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { Api } from './api';
import { Auth } from './auth';
import { Chats } from './chats';
import { refreshLive } from './live';
import { Notice } from './models';

/** The notice sent with every admin reply. The reply itself is counted in the chat, so it is not counted twice. */
const REPLY_NOTICE = 'The gym admin replied to your message';

interface Seen { notice: number; reply: number; }

/** A member's updates and admin chat, with how many of each have not been opened in this browser. */
@Injectable({ providedIn: 'root' })
export class Inbox {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly chats = inject(Chats);
  private readonly email = computed(() => this.auth.session()?.role === 'MEMBER' ? this.auth.session()!.email : null);
  private readonly seen = signal<Seen>({ notice: 0, reply: 0 });

  readonly notices = signal<Notice[]>([]);
  readonly messages = computed(() => this.email() ? this.chats.messages() : []);
  readonly newUpdates = computed(() =>
    this.notices().filter(n => n.id > this.seen().notice && n.message !== REPLY_NOTICE).length);
  readonly newReplies = computed(() => this.messages().filter(m => m.fromAdmin && Date.parse(m.sentAt) > this.seen().reply).length);
  readonly unread = computed(() => this.newUpdates() + this.newReplies());

  constructor() {
    // Start again whenever a different person logs in.
    effect(() => {
      const email = this.email();
      untracked(() => {
        this.notices.set([]);
        this.seen.set(load(email));
      });
    });
    // A new login opens a new live stream, and that asks for the first refresh.
    refreshLive(() => this.refresh());
  }

  async refresh(): Promise<void> {
    const email = this.email();
    if (!email) return;
    try {
      const notices = await this.api.inbox();
      if (email !== this.email()) return;
      this.notices.set(notices);
    } catch { /* the next change or the slow poll retries */ }
  }

  seeUpdates(): void {
    this.remember({ notice: Math.max(0, ...this.notices().map(n => n.id)) });
  }

  seeReplies(): void {
    this.remember({ reply: Math.max(0, ...this.messages().map(m => Date.parse(m.sentAt))) });
  }

  private remember(latest: Partial<Seen>): void {
    const email = this.email();
    const now = untracked(this.seen);
    const next = { notice: Math.max(now.notice, latest.notice ?? 0), reply: Math.max(now.reply, latest.reply ?? 0) };
    if (!email || (next.notice === now.notice && next.reply === now.reply)) return;
    this.seen.set(next);
    try {
      localStorage.setItem(key(email), JSON.stringify(next));
    } catch { /* blocked storage */ }
  }
}

function key(email: string): string {
  return `fitconnect.seen.${email}`;
}

function load(email: string | null): Seen {
  try {
    return (email && JSON.parse(localStorage.getItem(key(email)) ?? 'null')) || { notice: 0, reply: 0 };
  } catch {
    return { notice: 0, reply: 0 };
  }
}
