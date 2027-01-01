import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Api } from '../../../core/api';
import { Confirm } from '../../../core/confirm';
import { errorMessage } from '../../../core/errors';
import { Slot } from '../../../core/models';
import { poll } from '../../../core/poll';
import { day, time } from '../../../shared/format';

@Component({
  selector: 'app-admin-classes',
  templateUrl: './classes.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminClasses {
  private readonly api = inject(Api);
  private readonly dialog = inject(Confirm);
  protected readonly day = day;
  protected readonly time = time;
  protected readonly slots = signal<Slot[] | null>(null);
  protected readonly status = signal('');

  constructor() {
    poll(10_000, () => this.load());
  }

  protected async resize(slot: Slot, value: string): Promise<void> {
    await this.run(() => this.api.setCapacity(slot.id, Number(value)), `${slot.title} now has ${value} seats.`);
  }

  protected async cancel(slot: Slot): Promise<void> {
    if (!await this.dialog.ask(`Cancel ${slot.title}?`,
        `${day(slot.startsAt)}, ${time(slot.startsAt)}. ${slot.booked} booking(s) will be cancelled and any payment refunded.`,
        'Cancel class', 'Keep it')) return;
    await this.run(() => this.api.cancelSlot(slot.id), `${slot.title} was cancelled.`);
  }

  private async run(action: () => Promise<unknown>, done: string): Promise<void> {
    try {
      await action();
      this.status.set(done);
    } catch (e) {
      this.status.set(errorMessage(e));
    }
    await this.load();
  }

  private async load(): Promise<void> {
    this.slots.set(await this.api.slots());
  }
}
