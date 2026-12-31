import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { Inbox } from '../../core/inbox';
import { day, time } from '../../shared/format';
import { UpcomingClasses } from '../../shared/upcoming-classes/upcoming-classes';
import { ClubInfo } from '../../shared/club-info/club-info';
import { Support } from '../support/support';

@Component({
  selector: 'app-messages',
  imports: [ClubInfo, Support, UpcomingClasses],
  templateUrl: './messages.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Messages {
  protected readonly inbox = inject(Inbox);
  protected readonly day = day;
  protected readonly time = time;
  protected readonly tab = signal<'updates' | 'admin'>('updates');

  constructor() {
    // Opening a tab marks what it shows as read, including anything that arrives while it is open.
    effect(() => this.tab() === 'updates' ? this.inbox.seeUpdates() : this.inbox.seeReplies());
  }
}
