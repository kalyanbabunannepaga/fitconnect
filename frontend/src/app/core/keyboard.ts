/** Less than this is a browser bar moving, not a keyboard. */
const SMALLEST_KEYBOARD = 150;

/**
 * iPhone and iPad Safari draw the keyboard over the page without making the page shorter, so a chat's reply box
 * and newest messages end up behind it. This tells the styles how much is still visible, and brings the chat being
 * typed in into that part. Where the browser shortens the page itself, as Android does, it changes nothing.
 */
export function fitChatsAboveKeyboard(): void {
  const view = window.visualViewport;
  if (!view) return;
  const root = document.documentElement;
  const measure = () => {
    root.style.setProperty('--view-height', `${view.height}px`);
    root.style.setProperty('--view-top', `${view.offsetTop}px`);
  };
  view.addEventListener('scroll', measure);
  view.addEventListener('resize', () => {
    measure();
    // Zooming with two fingers also shrinks the visible part; that is not a keyboard.
    const open = view.scale < 1.1 && window.innerHeight - view.height > SMALLEST_KEYBOARD;
    root.classList.toggle('keyboard-open', open);
    // Marked here and not with :focus-within, which would resize the chat under a finger that is tapping Send.
    const chat = open ? document.activeElement?.closest<HTMLElement>('.chat-panel') : null;
    document.querySelectorAll('.chat-panel.typing').forEach(panel => panel.classList.remove('typing'));
    if (!chat) return;
    chat.classList.add('typing');
    requestAnimationFrame(() => {
      // The assistant is fixed to the screen and needs no scrolling.
      if (!chat.classList.contains('bot')) window.scrollBy(0, chat.getBoundingClientRect().top - view.offsetTop - 4);
      const lines = chat.querySelector('.chat');
      if (lines) lines.scrollTop = lines.scrollHeight;
    });
  });
}
