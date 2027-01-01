import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Api } from '../../core/api';
import { Chats } from '../../core/chats';
import { errorMessage } from '../../core/errors';
import { Inbox } from '../../core/inbox';
import { Presence } from '../../core/models';
import { poll } from '../../core/poll';
import { ClubInfo } from '../../shared/club-info/club-info';
import { NewestInView } from '../../shared/newest-in-view/newest-in-view';
import { day, time } from '../../shared/format';
import { PresenceLabel } from '../../shared/presence/presence';

@Component({
  selector: 'app-support',
  imports: [ClubInfo, NewestInView, PresenceLabel, ReactiveFormsModule],
  templateUrl: './support.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Support {
  protected readonly day = day;
  protected readonly time = time;
  private readonly api = inject(Api);
  protected readonly automatic = signal(false);
  protected readonly questions = [
    'Can I change the time of a class I booked?',
    'My payment went through but the booking is not showing.',
    'When does my membership end?',
    'Which class suits a beginner?'
  ];
  protected readonly messages = inject(Inbox).messages;
  private readonly chats = inject(Chats);
  protected readonly desk = signal<Presence | null>(null);
  protected readonly error = signal('');
  protected readonly sending = signal(false);
  protected readonly draft = new FormControl('', { nonNullable: true });

  constructor() {
    this.api.config().then(c => this.automatic.set(c.assistant === 'ai')).catch(() => { /* each AI reply is labelled anyway */ });
    poll(15_000, async () => this.desk.set(await this.api.deskPresence()));
  }

  protected async send(): Promise<void> {
    const body = this.draft.value.trim();
    if (!body || this.sending()) return;
    this.sending.set(true);
    try {
      this.chats.sent(await this.api.sendMessage(body));
      this.draft.reset();
      this.error.set('');
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.sending.set(false);
    }
  }
}
