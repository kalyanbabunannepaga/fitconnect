import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { errorMessage } from '../../core/errors';
import { Membership } from '../../core/models';
import { Payments } from '../../core/payments';
import { Confirm } from '../../core/confirm';
import { day } from '../../shared/format';
import { ClubInfo } from '../../shared/club-info/club-info';

@Component({
  selector: 'app-membership',
  imports: [ClubInfo],
  templateUrl: './membership.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class MembershipPage {
  private readonly api = inject(Api);
  private readonly payments = inject(Payments);
  private readonly dialog = inject(Confirm);
  protected readonly day = day;
  protected readonly info = signal<Membership | null>(null);
  protected readonly busy = signal(false);
  protected readonly status = signal('');

  constructor() {
    this.load();
  }

  protected async trial(): Promise<void> {
    this.busy.set(true);
    try {
      this.info.set(await this.api.startTrial());
      this.status.set('Your free trial has started.');
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected async cancel(): Promise<void> {
    const sure = await this.dialog.ask('Cancel membership?',
      'It ends now, including any days paid ahead, with no refund. Classes you already booked stay booked.',
      'Cancel membership', 'Keep it');
    if (!sure) return;
    this.busy.set(true);
    try {
      this.info.set(await this.api.cancelMembership());
      this.status.set('Your membership is cancelled.');
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected async buy(): Promise<void> {
    this.busy.set(true);
    this.status.set('');
    try {
      await this.payments.subscribe();
      this.status.set('Membership is active. You can book classes now.');
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      await this.load();
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      this.info.set(await this.api.membership());
    } catch (e) {
      this.status.set(errorMessage(e));
    }
  }
}
