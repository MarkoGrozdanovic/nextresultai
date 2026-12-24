import { describe, expect, test } from 'vitest';
import { teamCode, teamColor, teamHue } from './team';

describe('team code', () => {
  test.each([
    ['Arsenal', 'ARS'],
    ['Boston Celtics', 'BOC'],
    ['Miami Heat', 'MIH'],
    ['Golden State Warriors', 'GSW'],
    ['Los Angeles Lakers', 'LAL'],
    ['One Two Three Four', 'OTT'],
    ['FC Augsburg', 'AUG'],
    ['1. FC Köln', 'KÖL'],
    ['TSC', 'TSC'],
    ['', '?'],
  ])('of %s follows the rule: %s', (name, expected) => {
    expect(teamCode(name)).toBe(expected);
  });

  test.each([
    ['Manchester United', 'MUN'],
    ['Manchester City', 'MCI'],
    ['Tottenham Hotspur', 'TOT'],
    ['Newcastle United', 'NEW'],
    ['Liverpool', 'LIV'],
    ['Barcelona', 'BAR'],
    ['Real Madrid', 'RMA'],
    ['Real Betis', 'RBE'],
    ['Paris Saint-Germain', 'PSG'],
    ['Aston Villa', 'AVL'],
    ['West Ham United', 'WHU'],
    ['Real Sociedad', 'RSO'],
    ['Atletico Madrid', 'ATM'],
    ['Bayer Leverkusen', 'B04'],
    ['Bayern Munich', 'FCB'],
    ['Borussia Dortmund', 'BVB'],
    ['Inter', 'INT'],
    ['AC Milan', 'ACM'],
    ['Crvena Zvezda', 'CZV'],
    ['Partizan', 'PAR'],
  ])('of %s is the known code %s', (name, expected) => {
    expect(teamCode(name)).toBe(expected);
  });

  test.each([
    ['FC Barcelona', 'BAR'],
    ['Real Madrid CF', 'RMA'],
    [' manchester  city ', 'MCI'],
  ])('finds the known code of "%s" despite filler words, case and spacing', (name, expected) => {
    expect(teamCode(name)).toBe(expected);
  });
});

describe('team color', () => {
  test('is the same for the same team, also with other spacing or case', () => {
    expect(teamColor('Aston Villa')).toBe(teamColor('Aston Villa'));
    expect(teamColor(' aston villa ')).toBe(teamColor('Aston Villa'));
  });

  test('differs between teams', () => {
    const hues = new Set(['Arsenal', 'Chelsea', 'Liverpool', 'Everton', 'Fulham'].map(teamHue));
    expect(hues.size).toBe(5);
  });

  test('is a hue between 0 and 359', () => {
    for (const name of ['Arsenal', 'Bayern München', 'Los Angeles Lakers', 'x', '']) {
      const hue = teamHue(name);
      expect(Number.isInteger(hue)).toBe(true);
      expect(hue).toBeGreaterThanOrEqual(0);
      expect(hue).toBeLessThan(360);
    }
  });

  test('keeps the lightness fixed and changes only the hue', () => {
    expect(teamColor('Arsenal')).toBe(`oklch(0.7 0.13 ${teamHue('Arsenal')})`);
  });
});
