import { useEffect, useEffectEvent, useState } from 'react';
import { connectLiveUpdates, type LiveMatchUpdate, type PredictionEvent } from './api/live';

/**
 * The state of the live connection. It stays "connecting" until the first connect succeeds, so a
 * page that just opened never says it lost a connection it never had.
 */
export type Connection = 'connecting' | 'connected' | 'reconnecting';

/**
 * Keeps a connection to the live gateway while the component is mounted, and tells its state. The
 * handlers may change on every render without a reconnect.
 */
export function useLiveUpdates(
  onConnect: () => void,
  onUpdate: (update: LiveMatchUpdate) => void,
  onPrediction: (event: PredictionEvent) => void,
): Connection {
  const [connection, setConnection] = useState<Connection>('connecting');
  const handleConnect = useEffectEvent(() => {
    setConnection('connected');
    onConnect();
  });
  const handleUpdate = useEffectEvent(onUpdate);
  const handlePrediction = useEffectEvent(onPrediction);

  useEffect(
    () =>
      connectLiveUpdates({
        onConnect: handleConnect,
        // A failed first attempt is still connecting: only a lost connection is reconnecting.
        onDisconnect: () =>
          setConnection((previous) => (previous === 'connecting' ? previous : 'reconnecting')),
        onUpdate: handleUpdate,
        onPrediction: handlePrediction,
      }),
    [],
  );

  return connection;
}
