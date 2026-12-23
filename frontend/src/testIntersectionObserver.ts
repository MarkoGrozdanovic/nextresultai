import { act } from '@testing-library/react';

/** Stands in for the IntersectionObserver, which jsdom does not have. Nothing is visible at first. */
export class FakeIntersectionObserver {
  static instances: FakeIntersectionObserver[] = [];
  readonly targets = new Set<Element>();
  readonly callback: (entries: { isIntersecting: boolean }[]) => void;

  constructor(callback: (entries: { isIntersecting: boolean }[]) => void) {
    this.callback = callback;
    FakeIntersectionObserver.instances.push(this);
  }

  observe(element: Element) {
    this.targets.add(element);
  }

  disconnect() {
    this.targets.clear();
  }
}

export function scrollIntoView(...elements: (Element | undefined)[]) {
  report(elements, true);
}

export function scrollOut(...elements: (Element | undefined)[]) {
  report(elements, false);
}

function report(elements: (Element | undefined)[], isIntersecting: boolean) {
  act(() => {
    for (const element of elements) {
      const observers = FakeIntersectionObserver.instances.filter(
        ({ targets }) => element && targets.has(element),
      );
      if (observers.length === 0) {
        throw new Error('Nobody observes this element');
      }
      observers.forEach(({ callback }) => callback([{ isIntersecting }]));
    }
  });
}
