import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Api } from '../../../core/api';
import { Confirm } from '../../../core/confirm';
import { errorMessage } from '../../../core/errors';
import { Slot } from '../../../core/models';
import { pollAndWatch } from '../../../core/poll';
import { Timetable } from '../../../core/timetable';
import { day, time } from '../../../shared/format';

@Component({
  selector: 'app-admin-classes',
  templateUrl: './classes.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminClasses {
  private readonly api = inject(Api);
  private readonly timetable = inject(Timetable);
  private readonly dialog = inject(Confirm);
  protected readonly day = day;
  protected readonly time = time;
  protected readonly slots = signal<Slot[] | null>(null);
  protected readonly status = signal('');

  constructor() {
    pollAndWatch(10_000, this.timetable.changes, () => this.load());
  }

  protected async resize(slot: Slot, input: HTMLInputElement): Promise<void> {
    const seats = Number(input.value);
    if (!Number.isInteger(seats) || seats < 1 || seats > 200) {
      this.status.set('Seats must be a whole number from 1 to 200.');
    } else {
      await this.run(() => this.api.setCapacity(slot.id, seats),
        `${slot.title} now has ${seats} ${seats === 1 ? 'seat' : 'seats'}.`);
    }
    // A refused number must not stay in the box as if it had been saved.
    input.value = String(this.slots()?.find(s => s.id === slot.id)?.capacity ?? slot.capacity);
  }

  protected async cancel(slot: Slot): Promise<void> {
    const bookings = `${slot.booked} ${slot.booked === 1 ? 'booking' : 'bookings'}`;
    if (!await this.dialog.ask(`Cancel ${slot.title}?`,
        `${day(slot.startsAt)}, ${time(slot.startsAt)}. ${bookings} will be cancelled and any payment refunded.`,
        'Cancel class', 'Keep it')) return;
    await this.run(() => this.api.cancelSlot(slot.id), `${slot.title} was cancelled.`);
  }

  private async run(action: () => Promise<unknown>, done: string): Promise<void> {
    try {
      await action();
      this.status.set(done);
      this.timetable.changed();
    } catch (e) {
      this.status.set(errorMessage(e));
    }
    await this.load();
  }

  private async load(): Promise<void> {
    this.slots.set(await this.api.slots());
  }
}
