import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { Slot } from '../../core/models';
import { CLASSES } from '../../shared/classes-info';
import { ClubInfo } from '../../shared/club-info/club-info';
import { dateKey, day, time } from '../../shared/format';

@Component({
  selector: 'app-home',
  imports: [RouterLink, ClubInfo],
  templateUrl: './home.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Home {
  private readonly api = inject(Api);
  protected readonly auth = inject(Auth);
  protected readonly classes = CLASSES;
  protected readonly day = day;
  protected readonly time = time;
  protected readonly dateKey = dateKey;
  private readonly slots = signal<Slot[]>([]);
  protected readonly next = computed(() => this.slots().slice(0, 4));

  constructor() {
    this.api.slots().then(slots => this.slots.set(slots)).catch(() => { /* the timetable page shows errors */ });
  }
}
