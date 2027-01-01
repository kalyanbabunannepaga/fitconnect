import { Injectable, inject } from '@angular/core';
import { Api } from './api';
import { Confirm } from './confirm';
import { AdminAction, Member } from './models';

/**
 * Carries out a change the assistant proposed, after the admin tapped it. It uses the same calls as the admin page,
 * so the server checks the admin's login and the values as it does there.
 */
@Injectable({ providedIn: 'root' })
export class AdminActions {
  private readonly api = inject(Api);
  private readonly dialog = inject(Confirm);

  /** Says what was done. Throws if the server refuses. */
  async run(action: AdminAction): Promise<string> {
    switch (action.type) {
      case 'add_class':
        await this.api.addSlot({ title: action.title!, trainer: action.trainer!, startsAt: action.startsAt!, capacity: action.capacity! });
        return 'Class added.';
      case 'set_seats':
        await this.api.setCapacity(action.slotId!, action.capacity!);
        return 'Seats changed.';
      case 'cancel_class':
        await this.api.cancelSlot(action.slotId!);
        return 'Class cancelled.';
      default:
        return this.onMember(action.type, action.member!);
    }
  }

  /** The admin typed a name, so show exactly who it matched before changing anything. */
  private async onMember(type: 'give_days' | 'block' | 'unblock', wanted: string): Promise<string> {
    const found = matches(await this.api.members(), wanted);
    if (!found.length) return `No member matches "${wanted}".`;
    if (found.length > 1) return `Several members match: ${found.map(m => m.email).join(', ')}. Ask again with the email.`;
    const member = found[0];
    const verb = { give_days: 'Give 30 free days to', block: 'Block', unblock: 'Unblock' }[type];
    if (!await this.dialog.ask(`${verb} ${member.name}?`, member.email, 'Yes', 'Back')) return 'Nothing was changed.';
    if (type === 'give_days') await this.api.grantMembership(member.email);
    else await this.api.setBlocked(member.id, type === 'block');
    return `Done for ${member.name}.`;
  }
}

/** An exact email wins; otherwise every member whose name or email contains the words. */
function matches(members: Member[], wanted: string): Member[] {
  const text = wanted.toLowerCase();
  const exact = members.filter(m => m.email.toLowerCase() === text);
  return exact.length ? exact : members.filter(m => `${m.name} ${m.email}`.toLowerCase().includes(text));
}
