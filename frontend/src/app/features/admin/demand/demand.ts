import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Api } from '../../../core/api';
import { errorMessage } from '../../../core/errors';
import { Demand, NewSlot } from '../../../core/models';
import { pollAndWatch } from '../../../core/poll';
import { Timetable } from '../../../core/timetable';
import { day, time } from '../../../shared/format';

/** Which classes fill up, and a one-tap way to add a slot where they do. */
@Component({
  selector: 'app-admin-demand',
  templateUrl: './demand.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminDemand {
  private readonly api = inject(Api);
  private readonly timetable = inject(Timetable);
  protected readonly day = day;
  protected readonly time = time;
  protected readonly classes = signal<Demand[] | null>(null);
  protected readonly status = signal('');
  protected readonly busy = signal(false);

  constructor() {
    pollAndWatch(15_000, this.timetable.changes, () => this.load());
  }

  protected async add(slot: NewSlot): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await this.api.addSlot(slot);
      this.timetable.changed();
      this.status.set(`Added ${slot.title} on ${day(slot.startsAt)}, ${time(slot.startsAt)}.`);
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      await this.load();
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    this.classes.set(await this.api.insights());
  }
}
