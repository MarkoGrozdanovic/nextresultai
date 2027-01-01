import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, test, vi } from 'vitest';
import { startAuth } from '../auth';
import { logIn, UserManager } from '../testOidcClient';
import { UserMenu } from './UserMenu';

vi.mock('oidc-client-ts', () => import('../testOidcClient'));

afterEach(() => act(() => UserManager.instance.removeUser()));

const menuButton = () => screen.getByRole('button', { name: 'fan' });

test('offers the sign-in only after the check for an older login', async () => {
  const onSignIn = vi.fn();
  render(<UserMenu onSignIn={onSignIn} />);
  const button = screen.getByRole<HTMLButtonElement>('button', { name: 'Sign in' });
  expect(button.disabled).toBe(true);

  await act(() => startAuth());
  fireEvent.click(button);

  expect(onSignIn).toHaveBeenCalledOnce();
});

test('the menu has the account page and the logout', () => {
  render(<UserMenu onSignIn={() => undefined} />);
  logIn('fan');
  expect(screen.queryByRole('link')).toBeNull();

  fireEvent.click(menuButton());
  expect(screen.getByRole('link', { name: 'Account' }).getAttribute('href')).toBe(
    'https://id.example/realms/test/account',
  );
  const before = UserManager.instance.signouts;
  fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));
  expect(UserManager.instance.signouts).toBe(before + 1);
});

test('closes with Escape, which does not reach the page, and with a click outside', () => {
  render(<UserMenu onSignIn={() => undefined} />);
  logIn('fan');

  fireEvent.click(menuButton());
  // fireEvent returns false if the default was prevented.
  expect(fireEvent.keyDown(menuButton(), { key: 'Escape' })).toBe(false);
  expect(screen.queryByRole('link')).toBeNull();

  fireEvent.click(menuButton());
  fireEvent.pointerDown(document.body);
  expect(screen.queryByRole('link')).toBeNull();
});
