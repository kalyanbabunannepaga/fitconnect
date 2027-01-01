import { Injectable, inject } from '@angular/core';
import { Api } from './api';
import { Auth } from './auth';
import { Checkout } from './checkout';
import { Booking, PaymentApproval } from './models';

interface Due { orderId: string | null; amountPaise: number; }
interface RazorpayResult { razorpay_payment_id: string; razorpay_signature: string; }
type RazorpayWindow = Window & { Razorpay?: new (options: object) => { open(): void } };

/** Takes a payment. The server checks the signature before anything is confirmed. */
@Injectable({ providedIn: 'root' })
export class Payments {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly checkout = inject(Checkout);

  async pay(booking: Booking) {
    // A seat given from the waitlist has no order yet.
    const due = await this.api.order(booking.id);
    await this.collect(due, 'Class fee. Your seat is held for 10 minutes.',
      () => this.api.simulate(booking.id), (p, s) => this.api.confirm(booking.id, p, s));
  }

  async subscribe() {
    const order = await this.api.subscribe();
    await this.collect(order, '30 days of membership.',
      () => this.api.simulateMembership(order.id), (p, s) => this.api.activate(order.id, p, s));
  }

  private async collect(order: Due, what: string,
                        simulate: () => Promise<PaymentApproval>,
                        confirm: (paymentId: string, signature: string) => Promise<unknown>) {
    const config = await this.api.config();
    if (config.gateway !== 'razorpay') {
      await this.checkout.pay(order.amountPaise / 100, what, async () => {
        const approval = await simulate();
        await confirm(approval.paymentId, approval.signature);
        return approval.paymentId;
      });
      return;
    }
    await this.script('https://checkout.razorpay.com/v1/checkout.js');
    await new Promise<void>((resolve, reject) => {
      const Checkout = (window as RazorpayWindow).Razorpay!;
      new Checkout({
        key: config.paymentKey,
        order_id: order.orderId,
        amount: order.amountPaise,
        currency: 'INR',
        name: 'FitConnect (test mode)',
        prefill: { email: this.auth.session()?.email },
        handler: (r: RazorpayResult) => confirm(r.razorpay_payment_id, r.razorpay_signature).then(() => resolve(), reject),
        modal: { ondismiss: () => reject(new Error('Payment cancelled.')) }
      }).open();
    });
  }

  private script(src: string) {
    if ((window as RazorpayWindow).Razorpay) return Promise.resolve();
    return new Promise<void>((resolve, reject) => {
      const tag = Object.assign(document.createElement('script'), { src, onload: () => resolve(), onerror: () => reject(new Error('Could not load the payment window.')) });
      document.head.appendChild(tag);
    });
  }
}
