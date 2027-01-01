export interface Slot { id: number; title: string; trainer: string; startsAt: string; capacity: number; booked: number; }
export interface Booking { id: string; sessionId: number; status: string; amountPaise: number; orderId: string | null; }
export interface MyBooking extends Booking { title: string; trainer: string; startsAt: string; }
export interface Notice { id: number; email: string; message: string; source: string; createdAt: string; }
export interface Message { id: number; fromAdmin: boolean; body: string; createdAt: string; }
export interface Thread { userId: number; name: string; email: string; lastMessage: string; waiting: boolean; }
export interface Events { outbox: { status: string; total: number }[]; delivered: Notice[]; }
export interface Membership { active: boolean; validUntil: string | null; pricePaise: number; days: number; trialAvailable: boolean; trialDays: number; }
export interface Order { id: string; orderId: string; amountPaise: number; }
export interface Config { gateway: string; paymentKey: string; assistant: string; }
export interface Session { token: string; name: string; email: string; role: 'MEMBER' | 'ADMIN'; }
export interface Turn { role: string; text: string; }
export interface Choice { label: string; send: string; }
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
