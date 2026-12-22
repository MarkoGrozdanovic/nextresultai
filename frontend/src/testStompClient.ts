import type { IFrame, IMessage, StompConfig, messageCallbackType } from '@stomp/stompjs';
import { act } from '@testing-library/react';

/**
 * Stands in for the Client of @stomp/stompjs in tests, which use it with
 * `vi.mock('@stomp/stompjs', () => import('./testStompClient'))`.
 */
export class Client {
  static instances: Client[] = [];
  readonly config: StompConfig;
  readonly subscriptions = new Map<string, messageCallbackType>();
  active = false;

  constructor(config: StompConfig) {
    this.config = config;
    Client.instances.push(this);
  }

  activate() {
    this.active = true;
  }

  deactivate() {
    this.active = false;
    return Promise.resolve();
  }

  subscribe(destination: string, callback: messageCallbackType) {
    this.subscriptions.set(destination, callback);
    return { id: destination, unsubscribe: () => this.subscriptions.delete(destination) };
  }
}

export const ReconnectionTimeMode = { LINEAR: 0, EXPONENTIAL: 1 };

/** The client that the code under test created last. */
export function stompClient(): Client {
  const client = Client.instances.at(-1);
  if (!client) {
    throw new Error('No STOMP client was created');
  }
  return client;
}

/** The gateway accepts the connection. */
export function connectStomp() {
  act(() => stompClient().config.onConnect?.({} as IFrame));
}

/** The connection is lost, or a reconnect failed. */
export function disconnectStomp() {
  act(() => stompClient().config.onWebSocketClose?.({} as CloseEvent));
}

/** The gateway sends a message to one destination. */
export function sendStomp(destination: string, body: string) {
  const callback = stompClient().subscriptions.get(destination);
  if (!callback) {
    throw new Error(`Nobody subscribed to ${destination}`);
  }
  act(() => callback({ body } as IMessage));
}
