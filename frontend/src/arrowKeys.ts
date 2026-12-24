import type { KeyboardEvent } from 'react';

/** Moves the focus between the buttons of a list with the arrow keys, Home and End. Tab still works. */
export function moveFocusWithArrows(event: KeyboardEvent<HTMLElement>) {
  const buttons = [...event.currentTarget.querySelectorAll<HTMLElement>('button')];
  const current = buttons.indexOf(document.activeElement as HTMLElement);
  const target = {
    ArrowDown: buttons[current + 1],
    ArrowUp: buttons[Math.max(0, current - 1)],
    Home: buttons[0],
    End: buttons.at(-1),
  }[event.key];
  if (current !== -1 && target) {
    event.preventDefault();
    target.focus();
  }
}
