const ZONE = 'Asia/Kolkata';

export const day = (iso: string) =>
  new Date(iso).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short', timeZone: ZONE });

export const hour = (iso: string) =>
  Number(new Date(iso).toLocaleTimeString('en-GB', { hour: '2-digit', hourCycle: 'h23', timeZone: ZONE }).slice(0, 2));

export const time = (iso: string) =>
  new Date(iso).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit', timeZone: ZONE })
    .replace(/^0:/, '12:');

/** yyyy-mm-dd in India, for links to one day. */
export const dateKey = (iso: string) => new Date(iso).toLocaleDateString('en-CA', { timeZone: ZONE });
