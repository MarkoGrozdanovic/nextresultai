const PATHS = {
  menu: 'M3 5.5h14M3 10h14M3 14.5h9',
  search: 'm17 17-3.6-3.6M15 9A6 6 0 1 1 3 9a6 6 0 0 1 12 0Z',
  close: 'm5 5 10 10M15 5 5 15',
  grid: 'M3.5 3.5h5v5h-5zM11.5 3.5h5v5h-5zM3.5 11.5h5v5h-5zM11.5 11.5h5v5h-5z',
  user: 'M13.5 6.5a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0ZM3.5 17c.6-3.2 3.2-5 6.5-5s5.9 1.8 6.5 5',
  chevron: 'm6 8 4 4 4-4',
};

/** A line icon. It only decorates, so the button around it needs a label. */
export function Icon({ name }: { name: keyof typeof PATHS }) {
  return (
    <svg className={`icon icon-${name}`} viewBox="0 0 20 20" aria-hidden="true">
      <path d={PATHS[name]} />
    </svg>
  );
}
