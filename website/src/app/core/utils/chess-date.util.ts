/**
 * Parses an ISO calendar date string (`YYYY-MM-DD`) into a local midnight `Date`
 * without UTC timezone shift (`new Date("YYYY-MM-DD")` parses as UTC midnight).
 */
export function parseLocalDate(isoDate: string | undefined | null): Date | null {
  if (!isoDate) {
    return null;
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate.trim());
  if (!match) {
    const parsed = new Date(isoDate);
    return Number.isNaN(parsed.getTime()) ? null : parsed;
  }
  const year = Number(match[1]);
  const monthIndex = Number(match[2]) - 1;
  const day = Number(match[3]);
  const date = new Date(year, monthIndex, day, 0, 0, 0, 0);
  if (
    date.getFullYear() !== year ||
    date.getMonth() !== monthIndex ||
    date.getDate() !== day
  ) {
    return null;
  }
  return date;
}

/**
 * Formats a `Date` instance into a local `YYYY-MM-DD` string.
 */
export function formatLocalIsoDate(date: Date | undefined | null): string | undefined {
  if (!date || Number.isNaN(date.getTime())) {
    return undefined;
  }
  const year = String(date.getFullYear()).padStart(4, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}
