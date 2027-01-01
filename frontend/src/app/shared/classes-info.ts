import type { IconName } from './icon/icon';

/** What the gym teaches. */
export const CLASSES: { name: string; icon: IconName; coach: string; text: string; minutes: number; level: string; bring: string }[] = [
  { name: 'Strength Basics', icon: 'strength', coach: 'Ravi', text: 'Squat, hinge, press and pull with a coach watching your form.', minutes: 60, level: 'Beginner', bring: 'Training shoes and water' },
  { name: 'Spin Class', icon: 'spin', coach: 'Meera', text: 'Indoor cycling in intervals. You set your own resistance.', minutes: 45, level: 'All levels', bring: 'Water and a towel' },
  { name: 'HIIT Burn', icon: 'hiit', coach: 'Arjun', text: 'Short, hard rounds with short rests. Scaled to your level.', minutes: 30, level: 'Intermediate', bring: 'Training shoes, water and a towel' },
  { name: 'Morning Yoga', icon: 'yoga', coach: 'Asha', text: 'Mobility and breathing before work.', minutes: 60, level: 'All levels', bring: 'A mat and comfortable clothes' },
  { name: 'Evening Yoga', icon: 'evening', coach: 'Asha', text: 'A slower session to finish the day.', minutes: 60, level: 'All levels', bring: 'A mat and comfortable clothes' }
];
