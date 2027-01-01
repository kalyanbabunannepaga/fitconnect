import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { ChangeDetectionStrategy, Component, afterRenderEffect, computed, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { errorMessage } from '../../core/errors';
import { Slot } from '../../core/models';
import { Booker } from '../../core/booker';
import { poll } from '../../core/poll';
import { dateKey, day, hour, time } from '../../shared/format';
import { ClubInfo } from '../../shared/club-info/club-info';
import { CLASSES } from '../../shared/classes-info';
import { Icon } from '../../shared/icon/icon';

@Component({
  selector: 'app-classes',
  imports: [RouterLink, ClubInfo, Icon],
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
  private readonly route = inject(ActivatedRoute);
  private readonly query = toSignal(this.route.queryParamMap);
  /** The class a link asked for, shown with its details open. */
  protected readonly chosen = computed(() => Number(this.query()?.get('class')));
  private readonly loaded = signal<Slot[] | null>(null);
  protected readonly loading = computed(() => this.loaded() === null);
  protected readonly failed = signal(false);
  private readonly slots = computed(() => this.loaded() ?? []);
  protected readonly days = computed(() => [...new Set(this.slots().map(s => day(s.startsAt)))]);
  protected readonly current = computed(() => {
    const asked = this.slots().find(s => dateKey(s.startsAt) === this.query()?.get('day'));
    return asked ? day(asked.startsAt) : this.days()[0];
  });
  /** The chosen class once it is on the page. It changes only once, so live updates do not scroll again. */
  private readonly shown = computed(() => this.slots().some(s => s.id === this.chosen()) ? this.chosen() : 0);
  private readonly visible = computed(() => this.slots().filter(s => day(s.startsAt) === this.current()));
  /** The chosen day, split into parts of the day. */
  protected readonly parts = computed(() => [
    { name: 'Morning', slots: this.visible().filter(s => hour(s.startsAt) < 12) },
    { name: 'Afternoon', slots: this.visible().filter(s => hour(s.startsAt) >= 12 && hour(s.startsAt) < 17) },
    { name: 'Evening', slots: this.visible().filter(s => hour(s.startsAt) >= 17) }
  ].filter(p => p.slots.length));
  /** Classes this member already holds, so they show as booked. */
  protected readonly held = signal(new Set<number>());
  /** Classes whose seat is held for this member but not paid, such as one offered from the waitlist. */
  protected readonly owed = signal(new Set<number>());
  /** The member's place in each queue, by class. */
  protected readonly places = signal(new Map<number, number>());
  constructor() {
    poll(10_000, async () => {
      await this.loadSlots();
      if (this.auth.session() && !this.admin()) await this.loadHeld();
    });
    afterRenderEffect(() => {
      const id = this.shown();
      if (id) document.getElementById('class-' + id)?.scrollIntoView({ block: 'center' });
    });
    if (this.auth.session()) {
      this.api.membership().then(m => this.member.set(m.active)).catch(e => this.status.set(errorMessage(e)));
    }
  }

  protected async book(slot: Slot): Promise<void> {
    if (!this.auth.session()) { this.router.navigateByUrl('/login'); return; }
    if (this.member() === false) { this.router.navigateByUrl('/membership'); return; }
    if (this.busy()) return;
    this.busy.set(true);
    this.status.set('');
    try {
      this.status.set(await this.booker.book(slot));
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      await this.loadSlots();
      await this.loadHeld();
      this.busy.set(false);
    }
  }

  protected async queue(slot: Slot, join: boolean): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      if (join) {
        const place = await this.api.joinWaitlist(slot.id);
        this.status.set(`You are number ${place.position} for ${slot.title}. A freed seat is held for you for 10 minutes.`);
      } else {
        await this.api.leaveWaitlist(slot.id);
        this.status.set(`You left the waitlist for ${slot.title}.`);
      }
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      await this.loadSlots();
      await this.loadHeld();
      this.busy.set(false);
    }
  }

  protected pick(d: string): void {
    const slot = this.slots().find(s => day(s.startsAt) === d);
    if (!slot) return;
    // Only the list changes, so the page stays where it is instead of jumping to the top.
    this.router.navigate([], { relativeTo: this.route, queryParams: { day: dateKey(slot.startsAt) }, scroll: 'manual' });
  }

  protected end(startsAt: string, minutes: number): string {
    return time(new Date(Date.parse(startsAt) + minutes * 60_000).toISOString());
  }

  protected info(title: string) {
    return this.guide.find(c => c.name === title);
  }

  protected label(d: string): string {
    const now = Date.now();
    if (d === day(new Date(now).toISOString())) return `Today · ${d}`;
    return d === day(new Date(now + 86_400_000).toISOString()) ? `Tomorrow · ${d}` : d;
  }

  private async loadSlots(): Promise<void> {
    try {
      this.loaded.set(await this.api.slots());
      this.failed.set(false);
    } catch {
      this.failed.set(true);
    }
  }

  private async loadHeld(): Promise<void> {
    try {
      const [mine, places] = await Promise.all([this.api.mine(), this.api.waitlist()]);
      this.places.set(new Map(places.map(p => [p.sessionId, p.position])));
      this.owed.set(new Set(mine.filter(b => b.status === 'PENDING').map(b => b.sessionId)));
      this.held.set(new Set(mine.filter(b => b.status === 'CONFIRMED').map(b => b.sessionId)));
    } catch { /* the Book button still works; the server refuses a second booking */ }
  }
}
