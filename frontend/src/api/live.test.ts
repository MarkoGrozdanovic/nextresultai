import { afterEach, expect, test, vi } from 'vitest';
import { Client, connectStomp, sendStomp, stompClient } from '../testStompClient';
import { connectLiveUpdates, type LiveListener } from './live';

vi.mock('@stomp/stompjs', () => import('../testStompClient'));

afterEach(() => {
  Client.instances = [];
  vi.restoreAllMocks();
});

function listener(): LiveListener {
  return { onConnect: vi.fn(), onDisconnect: vi.fn(), onUpdate: vi.fn(), onPrediction: vi.fn() };
}

test('connects on the same origin and subscribes to all live matches and predictions', () => {
  const live = listener();
  connectLiveUpdates(live);

  expect(stompClient().config.brokerURL).toBe(`ws://${location.host}/ws`);
  expect(stompClient().active).toBe(true);
  connectStomp();
  expect(live.onConnect).toHaveBeenCalledOnce();

  sendStomp('/topic/matches/live', '{"matchId":"sim:1"}');
  expect(live.onUpdate).toHaveBeenCalledWith({ matchId: 'sim:1' });
  sendStomp('/topic/predictions/live', '{"matchId":"sim:2"}');
  expect(live.onPrediction).toHaveBeenCalledExactlyOnceWith({ matchId: 'sim:2' });
});

test('skips a message that is not JSON', () => {
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  const live = listener();
  connectLiveUpdates(live);
  connectStomp();

  sendStomp('/topic/matches/live', 'not json');

  expect(live.onUpdate).not.toHaveBeenCalled();
});

test('stops for good when closed', () => {
  const close = connectLiveUpdates(listener());

  close();

  expect(stompClient().active).toBe(false);
});
