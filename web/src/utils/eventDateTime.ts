const pad2 = (value: number): string => String(value).padStart(2, "0");

export function toLocalDateTimeValue(date: Date): string {
  if (Number.isNaN(date.getTime())) return "";
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(
    date.getDate()
  )}T${pad2(date.getHours())}:${pad2(date.getMinutes())}`;
}

export function parseLocalDateTimeValue(value: string): Date | null {
  if (!value) return null;
  const match = value
    .trim()
    .match(/^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/);
  if (!match) return null;
  const [, y, m, d, h, min] = match;
  const year = Number(y);
  const month = Number(m) - 1;
  const day = Number(d);
  const hour = Number(h);
  const minute = Number(min);
  const date = new Date(year, month, day, hour, minute, 0, 0);
  if (
    date.getFullYear() !== year ||
    date.getMonth() !== month ||
    date.getDate() !== day ||
    date.getHours() !== hour ||
    date.getMinutes() !== minute
  ) {
    return null;
  }
  return date;
}

export function formatVnDateTime(value: string): string {
  const date = parseLocalDateTimeValue(value);
  if (!date) return "";
  return `${pad2(date.getDate())}/${pad2(
    date.getMonth() + 1
  )}/${date.getFullYear()} · ${pad2(date.getHours())}:${pad2(
    date.getMinutes()
  )}`;
}

export function addMinutesToLocalDateTime(
  value: string,
  minutes: number
): string {
  const date = parseLocalDateTimeValue(value);
  if (!date) return "";
  return toLocalDateTimeValue(new Date(date.getTime() + minutes * 60_000));
}

export function roundUpToStep(date: Date, stepMinutes: number): Date {
  const stepMs = stepMinutes * 60_000;
  return new Date(Math.ceil(date.getTime() / stepMs) * stepMs);
}

/**
 * Gợi ý khung giờ mặc định cho sự kiện mới: bắt đầu sau 60 phút (làm tròn lên
 * bội số 15 phút), kết thúc sau đó 2 giờ — luôn ở tương lai.
 */
export function getDefaultEventDateRange(now: Date = new Date()): {
  startAt: string;
  endAt: string;
} {
  const start = roundUpToStep(new Date(now.getTime() + 60 * 60_000), 15);
  const end = new Date(start.getTime() + 120 * 60_000);
  return {
    startAt: toLocalDateTimeValue(start),
    endAt: toLocalDateTimeValue(end),
  };
}

/**
 * Tự đẩy giờ kết thúc khi giờ bắt đầu thay đổi mà kết thúc chưa chọn hoặc
 * rơi vào trước/bằng giờ bắt đầu, giữ nguyên thời lượng cũ (mặc định 2 giờ).
 */
export function shiftEndAfterStart(
  newStartAt: string,
  prevStartAt: string,
  currentEndAt: string
): string {
  const newStart = parseLocalDateTimeValue(newStartAt);
  if (!newStart) return currentEndAt;

  const currentEnd = parseLocalDateTimeValue(currentEndAt);
  if (currentEnd && currentEnd.getTime() > newStart.getTime()) {
    return currentEndAt;
  }

  const prevStart = parseLocalDateTimeValue(prevStartAt);
  const durationMinutes =
    prevStart && currentEnd && currentEnd.getTime() > prevStart.getTime()
      ? Math.round((currentEnd.getTime() - prevStart.getTime()) / 60_000)
      : 120;

  return toLocalDateTimeValue(
    new Date(newStart.getTime() + Math.max(durationMinutes, 15) * 60_000)
  );
}

export function clampDateTimeToBounds(
  value: string,
  minValue?: string,
  maxValue?: string
): string {
  const date = parseLocalDateTimeValue(value);
  if (!date) return value;
  const minDate = minValue ? parseLocalDateTimeValue(minValue) : null;
  const maxDate = maxValue ? parseLocalDateTimeValue(maxValue) : null;

  if (minDate && date.getTime() < minDate.getTime()) {
    return toLocalDateTimeValue(minDate);
  }
  if (maxDate && date.getTime() > maxDate.getTime()) {
    return toLocalDateTimeValue(maxDate);
  }
  return value;
}

function dayKey(year: number, monthIndex: number, day: number): number {
  return year * 10000 + (monthIndex + 1) * 100 + day;
}

export function isDateDayDisabled(
  year: number,
  monthIndex: number,
  day: number,
  minValue?: string,
  maxValue?: string
): boolean {
  const target = dayKey(year, monthIndex, day);
  const minDate = minValue ? parseLocalDateTimeValue(minValue) : null;
  if (
    minDate &&
    target < dayKey(minDate.getFullYear(), minDate.getMonth(), minDate.getDate())
  ) {
    return true;
  }
  const maxDate = maxValue ? parseLocalDateTimeValue(maxValue) : null;
  if (
    maxDate &&
    target > dayKey(maxDate.getFullYear(), maxDate.getMonth(), maxDate.getDate())
  ) {
    return true;
  }
  return false;
}

export function isTimeOptionDisabled(
  datePart: string,
  hour: number,
  minute: number,
  minValue?: string,
  maxValue?: string
): boolean {
  const candidate = parseLocalDateTimeValue(
    `${datePart}T${pad2(hour)}:${pad2(minute)}`
  );
  if (!candidate) return true;
  const minDate = minValue ? parseLocalDateTimeValue(minValue) : null;
  if (minDate && candidate.getTime() < minDate.getTime()) return true;
  const maxDate = maxValue ? parseLocalDateTimeValue(maxValue) : null;
  if (maxDate && candidate.getTime() > maxDate.getTime()) return true;
  return false;
}

/** Lịch tháng bắt đầu từ Thứ 2 (T2 → CN). */
export function getMonthCalendarCells(
  year: number,
  monthIndex: number
): Array<number | null> {
  const firstDay = new Date(year, monthIndex, 1);
  const daysInMonth = new Date(year, monthIndex + 1, 0).getDate();
  const leadingBlanks = (firstDay.getDay() + 6) % 7;
  const cells: Array<number | null> = Array.from(
    { length: leadingBlanks },
    () => null
  );
  for (let day = 1; day <= daysInMonth; day += 1) {
    cells.push(day);
  }
  return cells;
}
