import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Api } from '../../../core/api';
import { Confirm } from '../../../core/confirm';
import { errorMessage } from '../../../core/errors';
import { Member } from '../../../core/models';
import { poll } from '../../../core/poll';
import { day } from '../../../shared/format';

@Component({
  selector: 'app-admin-members',
  templateUrl: './members.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminMembers {
  private readonly api = inject(Api);
  private readonly dialog = inject(Confirm);
  protected readonly day = day;
  protected readonly search = signal('');
  protected readonly status = signal('');
  protected readonly members = signal<Member[] | null>(null);
  protected readonly until = signal(new Map<string, string>());
  protected readonly shown = computed(() => {
    const wanted = this.search().trim().toLowerCase();
    return (this.members() ?? []).filter(m => `${m.name} ${m.email}`.toLowerCase().includes(wanted));
  });

  constructor() {
    poll(10_000, () => this.load());
  }

  protected async grant(member: Member): Promise<void> {
    if (!await this.dialog.ask('Add 30 free days?', `${member.name} gets 30 more days of membership.`, 'Add days', 'Back')) return;
    await this.run(() => this.api.grantMembership(member.email), `Added 30 days for ${member.name}.`);
  }

  protected async toggleBlock(member: Member): Promise<void> {
    const block = !member.blocked;
    if (block && !await this.dialog.ask(`Block ${member.name}?`,
        'They cannot log in again until you unblock them. A session already open ends within 15 minutes.',
        'Block', 'Back')) return;
    await this.run(() => this.api.setBlocked(member.id, block), `${member.name} is ${block ? 'blocked' : 'unblocked'}.`);
  }

  private async run(action: () => Promise<unknown>, done: string): Promise<void> {
    try {
      await action();
      this.status.set(done);
      await this.load();
    } catch (e) {
      this.status.set(errorMessage(e));
    }
  }

  private async load(): Promise<void> {
    const [members, active] = await Promise.all([this.api.members(), this.api.memberships()]);
    this.members.set(members);
    this.until.set(new Map(active.map(a => [a.email, a.validUntil])));
  }
}
