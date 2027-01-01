import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Account, Plan, PlanRequest, ActiveMembership, Member, Slot, Booking, MyBooking, Notice, Message, Presence, Events, Membership, Order, Config, Session, Turn, RaceResult, PaymentApproval, NewSlot, Answer, LoginOptions, Demand, Place, TraceStep } from './models';

/** Every call the app makes to the server. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  config() { return this.get<Config>('/api/config'); }
  login(email: string, password: string, code?: string) { return this.post<Session | null>('/api/auth/login', { email, password, code }); }
  loginOptions() { return this.get<LoginOptions>('/api/auth/options'); }
  sendCode(email: string) { return this.post<void>('/api/auth/code', { email }); }
  resetPassword(email: string, code: string, password: string) { return this.post<Session>('/api/auth/password/reset', { email, code, password }); }
  codeLogin(email: string, code: string) { return this.post<Session>('/api/auth/code/verify', { email, code }); }
  logout() { return this.post<void>('/api/auth/logout', null); }
  sendSignupCode(email: string) { return this.post<void>('/api/auth/register/code', { email }); }
  register(name: string, email: string, password: string, code?: string) { return this.post<Session>('/api/auth/register', { name, email, password, code }); }
  profile() { return this.get<Account>('/api/profile'); }
  rename(name: string) { return firstValueFrom(this.http.put<Account>('/api/profile', { name })); }
  changePassword(current: string, next: string) { return firstValueFrom(this.http.put<Session>('/api/profile/password', { current, next })); }
  photo() { return this.get<{ photo: string | null }>('/api/profile/photo'); }
  setPhoto(photo: string | null) { return firstValueFrom(this.http.put<{ photo: string | null }>('/api/profile/photo', { photo })); }
  membership() { return this.get<Membership>('/api/membership'); }
  cancelMembership() { return firstValueFrom(this.http.delete<Membership>('/api/membership')); }
  startTrial() { return this.post<Membership>('/api/membership/trial', null); }
  subscribe() { return this.post<Order>('/api/membership', null); }
  simulateMembership(id: string) { return this.post<PaymentApproval>(`/api/membership/${id}/simulate-payment`, null); }
  activate(id: string, paymentId: string, signature: string) { return this.post<Membership>(`/api/membership/${id}/confirm`, { paymentId, signature }); }
  plan(request: PlanRequest) { return this.post<Plan>('/api/plan', request); }
  slots() { return this.get<Slot[]>('/api/sessions'); }
  mine() { return this.get<MyBooking[]>('/api/bookings'); }
  book(key: string, sessionId: number) { return this.post<Booking>('/api/bookings', { sessionId }, { 'Idempotency-Key': key }); }
  simulate(id: string) { return this.post<PaymentApproval>(`/api/bookings/${id}/simulate-payment`, null); }
  confirm(id: string, paymentId: string, signature: string) { return this.post<Booking>(`/api/bookings/${id}/confirm`, { paymentId, signature }); }
  move(id: string, sessionId: number) { return firstValueFrom(this.http.put<Booking>(`/api/bookings/${id}/slot`, { sessionId })); }
  cancel(id: string) { return firstValueFrom(this.http.delete<void>(`/api/bookings/${id}`)); }
  order(id: string) { return this.post<Booking>(`/api/bookings/${id}/order`, null); }
  waitlist() { return this.get<Place[]>('/api/waitlist'); }
  joinWaitlist(sessionId: number) { return this.post<Place>(`/api/waitlist/${sessionId}`, null); }
  leaveWaitlist(sessionId: number) { return firstValueFrom(this.http.delete<void>(`/api/waitlist/${sessionId}`)); }
  insights() { return this.get<Demand[]>('/api/admin/insights'); }
  trace() { return this.post<TraceStep[]>('/api/demo/trace', null); }
  inbox() { return this.get<Notice[]>('/api/notifications'); }
  messages() { return this.get<Message[]>('/api/support'); }
  sendMessage(body: string) { return this.post<Message>('/api/support', { body }); }
  messagesReceived(ids: string[]) { return this.post<void>('/api/support/received', { ids }); }
  deskPresence() { return this.get<Presence>('/api/support/presence'); }
  ask(message: string, history: Turn[]) { return this.post<Answer>('/api/assistant', { message, history }); }
  deskMessages() { return this.get<Message[]>('/api/admin/chat'); }
  deskReceived(ids: string[]) { return this.post<void>('/api/admin/chat/received', { ids }); }
  reply(to: { userId: number; name: string; email: string }, body: string) { return this.post<Message>(`/api/admin/chat/${to.userId}`, { name: to.name, email: to.email, body }); }
  memberPresence() { return this.get<Record<string, Presence>>('/api/admin/chat/presence'); }
  addSlot(slot: NewSlot) { return this.post<void>('/api/admin/slots', slot); }
  members() { return this.get<Member[]>('/api/admin/members'); }
  setBlocked(id: number, blocked: boolean) { return firstValueFrom(this.http.put<void>(`/api/admin/members/${id}/blocked`, { blocked })); }
  memberships() { return this.get<ActiveMembership[]>('/api/admin/memberships'); }
  grantMembership(email: string) { return this.post<void>('/api/admin/memberships', { email }); }
  setCapacity(id: number, capacity: number) { return firstValueFrom(this.http.put<void>(`/api/admin/slots/${id}`, { capacity })); }
  cancelSlot(id: number) { return firstValueFrom(this.http.delete<void>(`/api/admin/slots/${id}`)); }
  events() { return this.get<Events>('/api/admin/events'); }
  race() { return this.post<RaceResult>('/api/demo/race', null); }

  private get<T>(url: string) {
    return firstValueFrom(this.http.get<T>(url));
  }

  private post<T>(url: string, data: unknown, headers: Record<string, string> = {}) {
    return firstValueFrom(this.http.post<T>(url, data, { headers }));
  }
}
