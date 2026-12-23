import { render, screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import type { Match } from '../api/matches';
import type { Prediction } from '../api/predictions';
import { testMatch } from '../testMatch';
import { testPrediction } from '../testPrediction';
import { teamColor } from '../team';
import { WinProbability } from './WinProbability';

function parts(match: Match, prediction: Prediction) {
  const { container } = render(<WinProbability match={match} prediction={prediction} />);
  const bar = [...container.querySelectorAll<HTMLElement>('.probability-part')];
  const values = [...(container.querySelector('.probability-values')?.children ?? [])];
  return {
    widths: bar.map((part) => part.style.width),
    colors: bar.map((part) => part.style.getPropertyValue('--team-color')),
    texts: values.map((value) => value.textContent),
  };
}

test('football has three parts in the colors of the teams', () => {
  const { widths, colors, texts } = parts(testMatch(), testPrediction());

  expect(widths).toEqual(['50%', '30%', '20%']);
  expect(colors).toEqual([teamColor('Arsenal'), '', teamColor('Chelsea')]);
  expect(texts).toEqual(['Arsenal 50%', 'Draw 30%', 'Chelsea 20%']);
  expect(screen.getByText(/Expected final/).textContent).toBe('Expected final 2–1');
});

test('basketball has two parts and no draw', () => {
  const { widths, texts } = parts(
    testMatch({ sport: 'BASKETBALL' }),
    testPrediction({ probabilities: { homeWin: 0.655, draw: 0, awayWin: 0.345 } }),
  );

  expect(widths).toHaveLength(2);
  expect(widths.reduce((sum, width) => sum + parseInt(width), 0)).toBe(100);
  expect(texts.join()).not.toContain('Draw');
});

test('the parts stay mounted when the numbers change, so their width can move', () => {
  const match = testMatch();
  const { container, rerender } = render(
    <WinProbability match={match} prediction={testPrediction()} />,
  );
  const home = container.querySelector<HTMLElement>('.probability-part.home');

  const goal = testPrediction({ probabilities: { homeWin: 0.8, draw: 0.15, awayWin: 0.05 } });
  rerender(<WinProbability match={match} prediction={goal} />);

  expect(container.querySelector('.probability-part.home')).toBe(home);
  expect(home?.style.width).toBe('80%');
});
