import { Client, ReconnectionTimeMode } from '@stomp/stompjs';
import type { MatchStatus, Sport } from './matches';

/** The JSON of the live gateway. Keep it equal to LiveMatchUpdate there. */

export type MatchEventType =
  | 'MATCH_SCHEDULED'
  | 'MATCH_RESCHEDULED'
  | 'MATCH_CANCELLED'
  | 'MATCH_STARTED'
  | 'SCORE_CHANGED'
  | 'STATUS_CHANGED'
  | 'CLOCK_UPDATED'
  | 'MATCH_FINISHED';

export interface LiveMatchUpdate {
  matchId: string;
  type: MatchEventType;
  sport: Sport;
  league: string;
  homeTeam: string;
  awayTeam: string;
  /** Both scores are set or both are null. Null means "no score yet", not 0. */
  homeScore: number | null;
  awayScore: number | null;
  /** The gateway sends the real status, never UNKNOWN: that is the match service's guess. */
  status: Exclude<MatchStatus, 'UNKNOWN'>;
  clock: string | null;
  /** ISO 8601 in UTC. */
  occurredAt: string;
}

export interface LiveListener {
  /** Called after every connect, the first one and each reconnect. */
  onConnect: () => void;
  onDisconnect: () => void;
  onUpdate: (update: LiveMatchUpdate) => void;
}

const LIVE_MATCHES = '/topic/matches/live';
const FIRST_RECONNECT_DELAY_MS = 1_000;
const MAX_RECONNECT_DELAY_MS = 30_000;

/**
 * Connects to the live gateway and keeps reconnecting, waiting twice as long after each failure.
 * Returns a function that closes the connection for good.
 */
export function connectLiveUpdates(listener: LiveListener): () => void {
  const client = new Client({
    // WebSocket needs an absolute URL. The Vite proxy forwards /ws on the same origin to the gateway.
    brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
    reconnectDelay: FIRST_RECONNECT_DELAY_MS,
    maxReconnectDelay: MAX_RECONNECT_DELAY_MS,
    reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
    onConnect: () => {
      client.subscribe(LIVE_MATCHES, (message) => {
        let update: LiveMatchUpdate;
        try {
          update = JSON.parse(message.body) as LiveMatchUpdate;
        } catch (error) {
          // Live push is best effort: the next update of the match carries the full state again.
          console.error('Skipped a live update that is not valid JSON', error);
          return;
        }
        listener.onUpdate(update);
      });
      listener.onConnect();
    },
    // Called for every closed or failed connection, also while reconnecting.
    onWebSocketClose: () => listener.onDisconnect(),
  });
  client.activate();
  return () => void client.deactivate();
}
