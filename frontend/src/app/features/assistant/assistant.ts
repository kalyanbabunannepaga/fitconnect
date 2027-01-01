import { Router } from '@angular/router';
import { ChangeDetectionStrategy, Component, effect, inject, signal } from '@angular/core';
import { AdminActions } from '../../core/admin-actions';
import { Api } from '../../core/api';
import { Auth } from '../../core/auth';
import { errorMessage } from '../../core/errors';
import { Choice, Turn } from '../../core/models';
import { AssistantIcon } from '../../shared/assistant-icon/assistant-icon';
import { NewestInView } from '../../shared/newest-in-view/newest-in-view';

interface Line extends Turn { choices?: Choice[]; }

/** The server refuses longer lines of history. */
const MAX_LINE = 4000;

const START: Choice[] = [
  { label: 'Classes today', send: 'classes today' }, { label: 'Tomorrow', send: 'classes tomorrow' },
  { label: 'My bookings', send: 'my bookings' }, { label: 'Prices', send: 'price' }
];

const ADMIN_START: Choice[] = [
  { label: 'Classes today', send: 'classes today' }, { label: 'Add a class', send: 'I want to add a class' },
  { label: 'Give free days', send: 'I want to give a member free days' }
];

@Component({
  selector: 'app-assistant',
  imports: [AssistantIcon, NewestInView],
  templateUrl: './assistant.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Assistant {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);
  private readonly admin = inject(AdminActions);
  protected readonly open = signal(false);
  protected readonly busy = signal(false);
  protected readonly member = signal(false);
  protected readonly lines = signal<Line[]>([]);
  private owner: string | null = null;

  constructor() {
    // Logging out or switching account closes the chat.
    effect(() => {
      if ((this.auth.session()?.email ?? null) !== this.owner) this.open.set(false);
    });
  }

  /** Always opens, and says why if chatting is not possible yet. */
  protected async show(): Promise<void> {
    const session = this.auth.session();
    const email = session?.email ?? null;
    if (email !== this.owner) { this.owner = email; this.lines.set([]); }
    this.open.set(true);
    const could = this.member();
    let can: boolean;
    try {
      can = !!session && (session.role === 'ADMIN' || (await this.api.membership()).active);
    } catch (e) {
      this.say(errorMessage(e));
      return;
    }
    this.member.set(can);
    if (!session) {
      this.lines.set([{ role: 'assistant', text: 'Hi! Log in and I can find classes and manage your bookings.',
        choices: [{ label: 'Log in', send: '@login' }] }]);
    } else if (!can) {
      this.lines.set([{ role: 'assistant', text: 'Chat is for members. New here? You get 7 days free.',
        choices: [{ label: 'Start free trial', send: '@membership' }] }]);
    } else if (!could || !this.lines().length) {
      this.lines.set([{ role: 'assistant', text: `Hi ${session.name.split(' ')[0]}! What would you like to do?`,
        choices: session.role === 'ADMIN' ? ADMIN_START : START }]);
    }
  }

  protected choose(c: Choice): void {
    if (c.action) {
      this.apply(c);
    } else if (c.send.startsWith('@')) {
      this.open.set(false);
      this.router.navigate([c.send.slice(1)]);
    } else {
      this.ask(c.send, c.label);
    }
  }

  private async apply(c: Choice): Promise<void> {
    // One change per tap: a second tap while it runs would add or grant twice.
    if (this.busy()) return;
    this.busy.set(true);
    this.lines.update(l => [...l, { role: 'user', text: c.label }]);
    try {
      this.say(await this.admin.run(c.action!));
    } catch (e) {
      this.say(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected send(event: Event, box: HTMLInputElement): void {
    event.preventDefault();
    const text = box.value.trim();
    if (!text || this.busy()) return;
    box.value = '';
    this.ask(text, text);
  }

  private async ask(message: string, shown: string): Promise<void> {
    if (this.busy()) return;
    const history = this.lines().slice(-10).map(({ role, text }) => ({ role, text: text.slice(0, MAX_LINE) }));
    this.lines.update(l => [...l, { role: 'user', text: shown }]);
    this.busy.set(true);
    try {
      const answer = await this.api.ask(message, history);
      this.say(answer.reply, answer.choices);
    } catch (e) {
      this.say(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  private say(text: string, choices?: Choice[]): void {
    this.lines.update(l => [...l, { role: 'assistant', text, choices }]);
  }
}
