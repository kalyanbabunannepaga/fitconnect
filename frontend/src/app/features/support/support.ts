import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Api } from '../../core/api';
import { errorMessage } from '../../core/errors';
import { Inbox } from '../../core/inbox';
import { ClubInfo } from '../../shared/club-info/club-info';

@Component({
  selector: 'app-support',
  imports: [ClubInfo, ReactiveFormsModule],
  templateUrl: './support.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Support {
  private readonly api = inject(Api);
  protected readonly questions = [
    'Can I change the time of a class I booked?',
    'My payment went through but the booking is not showing.',
    'When does my membership end?',
    'Which class suits a beginner?'
  ];
  protected readonly messages = inject(Inbox).messages;
  private readonly inbox = inject(Inbox);
  protected readonly error = signal('');
  protected readonly draft = new FormControl('', { nonNullable: true });

  protected async send(): Promise<void> {
    const body = this.draft.value.trim();
    if (!body) return;
    try {
      await this.api.sendMessage(body);
      this.draft.reset();
      this.error.set('');
      await this.inbox.refresh();
    } catch (e) {
      this.error.set(errorMessage(e));
    }
  }
}
