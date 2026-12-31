import { Router, RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { errorMessage } from '../../core/errors';
import { Slot } from '../../core/models';
import { Booker } from '../../core/booker';
import { poll } from '../../core/poll';
import { day, hour, time } from '../../shared/format';
import { ClubInfo } from '../../shared/club-info/club-info';
import { CLASSES } from '../../shared/classes-info';

@Component({
  selector: 'app-classes',
  imports: [RouterLink, ClubInfo],
  templateUrl: './classes.html',
  styleUrl: './classes.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Classes {
  private readonly router = inject(Router);
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly booker = inject(Booker);
  protected readonly admin = computed(() => this.auth.session()?.role === 'ADMIN');
  protected readonly time = time;
  protected readonly guide = CLASSES;
  protected readonly member = signal<boolean | null>(null);
  protected readonly busy = signal(false);
  protected readonly status = signal('');
  protected readonly picked = signal('');
  private readonly slots = signal<Slot[]>([]);
  protected readonly days = computed(() => [...new Set(this.slots().map(s => day(s.startsAt)))]);
  protected readonly current = computed(() => this.days().includes(this.picked()) ? this.picked() : this.days()[0]);
  private readonly visible = computed(() => this.slots().filter(s => day(s.startsAt) === this.current()));
  /** The chosen day, split into parts of the day. */
  protected readonly parts = computed(() => [
    { name: 'Morning', slots: this.visible().filter(s => hour(s.startsAt) < 12) },
    { name: 'Afternoon', slots: this.visible().filter(s => hour(s.startsAt) >= 12 && hour(s.startsAt) < 17) },
    { name: 'Evening', slots: this.visible().filter(s => hour(s.startsAt) >= 17) }
  ].filter(p => p.slots.length));
  /** Classes this member already holds, so they show as booked. */
  protected readonly held = signal(new Set<number>());
  constructor() {
    poll(10_000, async () => this.slots.set(await this.api.slots()));
    if (this.auth.session()) {
      if (!this.admin()) this.loadHeld();
      this.api.membership().then(m => this.member.set(m.active)).catch(e => this.status.set(errorMessage(e)));
    }
  }

  protected async book(slot: Slot): Promise<void> {
    if (!this.auth.session()) { this.router.navigateByUrl('/login'); return; }
    if (this.member() === false) { this.router.navigateByUrl('/membership'); return; }
    this.busy.set(true);
    this.status.set('');
    try {
      this.status.set(await this.booker.book(slot));
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      this.busy.set(false);
      this.slots.set(await this.api.slots());
      await this.loadHeld();
    }
  }

  protected info(title: string) {
    return this.guide.find(c => c.name === title);
  }

  protected label(d: string): string {
    const now = Date.now();
    if (d === day(new Date(now).toISOString())) return `Today · ${d}`;
    return d === day(new Date(now + 86_400_000).toISOString()) ? `Tomorrow · ${d}` : d;
  }

  private async loadHeld(): Promise<void> {
    try {
      const mine = await this.api.mine();
      this.held.set(new Set(mine.filter(b => b.status === 'CONFIRMED').map(b => b.sessionId)));
    } catch { /* the Book button still works; the server refuses a second booking */ }
  }
}
