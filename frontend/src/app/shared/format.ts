const ZONE = 'Asia/Kolkata';

export const day = (iso: string) =>
  new Date(iso).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short', timeZone: ZONE });

export const hour = (iso: string) =>
  Number(new Date(iso).toLocaleTimeString('en-GB', { hour: '2-digit', hourCycle: 'h23', timeZone: ZONE }).slice(0, 2));

export const time = (iso: string) =>
  new Date(iso).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', timeZone: ZONE });
