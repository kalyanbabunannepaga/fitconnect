import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { Slot } from '../../core/models';
import { day, time } from '../format';

/** The next classes with free places, for screens that would otherwise be half empty. */
@Component({
  selector: 'app-upcoming-classes',
  imports: [RouterLink],
  templateUrl: './upcoming-classes.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class UpcomingClasses {
  protected readonly day = day;
  protected readonly time = time;
  protected readonly slots = signal<Slot[] | null>(null);
  protected readonly failed = signal(false);

  constructor() {
    inject(Api).slots()
      .then(slots => this.slots.set(slots.filter(s => s.booked < s.capacity).slice(0, 4)))
      .catch(() => this.failed.set(true));
  }
}
