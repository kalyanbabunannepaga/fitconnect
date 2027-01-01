export interface Slot { id: number; title: string; trainer: string; startsAt: string; capacity: number; booked: number; }
export interface Booking { id: string; sessionId: number; status: string; amountPaise: number; orderId: string | null; }
export interface MyBooking extends Booking { title: string; trainer: string; startsAt: string; payBy: string | null; }
export interface Place { sessionId: number; position: number; }
export interface TraceStep { name: string; detail: string; millis: number; done: boolean; }
export interface Demand { title: string; classes: number; booked: number; seats: number; waiting: number; advice: 'ADD_SLOT' | 'QUIET' | 'FINE'; suggestion: NewSlot | null; }
export interface Notice { id: number; email: string; message: string; source: string; createdAt: string; }
export interface Message { id: string; userId: number; name: string; email: string; fromAdmin: boolean; body: string; sentAt: string; automatic?: boolean; }
export interface Thread { userId: number; name: string; email: string; lastMessage: string; waiting: boolean; automatic: boolean; }
export interface Presence { online: boolean; minutesAgo: number | null; }
export interface Events { outbox: { status: string; total: number }[]; delivered: Notice[]; }
export interface Membership { active: boolean; validUntil: string | null; pricePaise: number; days: number; trialAvailable: boolean; trialDays: number; }
export interface Order { id: string; orderId: string; amountPaise: number; }
export interface Config { gateway: string; paymentKey: string; assistant: string; }
export interface Session { token: string; name: string; email: string; role: 'MEMBER' | 'ADMIN'; }
export interface Turn { role: string; text: string; }
export interface AdminAction { type: 'add_class' | 'set_seats' | 'cancel_class' | 'give_days' | 'block' | 'unblock'; slotId: number | null; capacity: number | null; title: string | null; trainer: string | null; startsAt: string | null; member: string | null; }
export interface Choice { label: string; send: string; action?: AdminAction | null; }
export interface RaceResult { people: number; seats: number; confirmed: number; rejectedFull: number; seatsTaken: number; millis: number; }
export interface Account { id: number; name: string; email: string; role: Session['role']; }
export interface Member { id: number; name: string; email: string; blocked: boolean; }
export interface ActiveMembership { email: string; validUntil: string; }
export interface Plan {
  source: string; summary: string; items: { session: Slot; reason: string }[];
  body: { bmi: number; band: string } | null; notes: string[];
  meals: { source: string; days: DayMenu[]; reasons: string[]; tips: string[] };
}
export interface DayMenu { date: string; dishes: { id: number; time: string; name: string }[]; }
export interface PlanRequest {
  goal: string; time: string; days: number; food: string;
  heightCm: number | null; weightKg: number | null; conditions: string[];
}
export interface PaymentApproval { paymentId: string; signature: string; }
export interface NewSlot { title: string; trainer: string; startsAt: string; capacity: number; }
export interface Answer { reply: string; choices: Choice[]; mode: string; }
export interface LoginOptions { emailCode: boolean; }
export type Page = 'home' | 'classes' | 'bookings' | 'membership' | 'messages' | 'admin' | 'lab' | 'login' | 'profile' | 'plan';
