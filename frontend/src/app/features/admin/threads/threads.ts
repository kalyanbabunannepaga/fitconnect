import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Api } from '../../../core/api';
import { Chats } from '../../../core/chats';
import { errorMessage } from '../../../core/errors';
import { day, time } from '../../../shared/format';
import { Message, Presence, Thread } from '../../../core/models';
import { poll } from '../../../core/poll';
import { NewestInView } from '../../../shared/newest-in-view/newest-in-view';
import { PresenceLabel } from '../../../shared/presence/presence';

/** The front desk's conversations with members. */
@Component({
  selector: 'app-admin-threads',
  imports: [NewestInView, PresenceLabel, ReactiveFormsModule],
  templateUrl: './threads.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminThreads {
  protected readonly day = day;
  protected readonly time = time;
  private readonly api = inject(Api);
  private readonly chats = inject(Chats);
  protected readonly open = signal(0);
  protected readonly sending = signal(false);
  protected readonly error = signal('');
  protected readonly presence = signal<Record<string, Presence>>({});
  protected readonly answer = new FormControl('', { nonNullable: true });
  /** One line per member, the one who wrote or was written to last first. */
  protected readonly threads = computed(() => {
    const latest = new Map<number, Message>();
    for (const message of this.chats.messages()) latest.set(message.userId, message);
    return [...latest.values()].reverse().map((m): Thread =>
      ({ userId: m.userId, name: m.name, email: m.email, lastMessage: m.body, waiting: !m.fromAdmin, automatic: !!m.automatic }));
  });
  protected readonly current = computed(() => this.threads().find(t => t.userId === this.open()));
  protected readonly messages = computed(() => this.chats.messages().filter(m => m.userId === this.open()));

  constructor() {
    poll(15_000, async () => this.presence.set(await this.api.memberPresence()));
  }

  protected select(userId: number): void {
    if (userId === this.open()) return;
    // A half-written reply must not reach someone else.
    this.open.set(userId);
    this.answer.reset();
    this.error.set('');
  }

  protected async reply(): Promise<void> {
    const to = this.current();
    const body = this.answer.value.trim();
    if (!to || !body || this.sending()) return;
    this.sending.set(true);
    try {
      this.chats.sent(await this.api.reply(to, body));
      if (to.userId === this.open()) this.answer.reset();
      this.error.set('');
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.sending.set(false);
    }
  }
}
