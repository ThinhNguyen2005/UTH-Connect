"use client";

import React, { useEffect, useMemo, useRef, useState } from "react";
import { Calendar, ChevronLeft, ChevronRight, Clock, X } from "lucide-react";
import {
  clampDateTimeToBounds,
  formatVnDateTime,
  getMonthCalendarCells,
  isDateDayDisabled,
  isTimeOptionDisabled,
  parseLocalDateTimeValue,
  roundUpToStep,
} from "@/utils/eventDateTime";

export interface DateTimeQuickAction {
  label: string;
  value: string;
}

interface EventDateTimeFieldProps {
  id: string;
  label: string;
  value: string;
  onChange: (next: string) => void;
  min?: string;
  max?: string;
  placeholder?: string;
  allowClear?: boolean;
  disabled?: boolean;
  align?: "left" | "right";
  helperText?: string;
  quickActions?: DateTimeQuickAction[];
}

const WEEKDAYS = ["T2", "T3", "T4", "T5", "T6", "T7", "CN"];
const HOURS = Array.from({ length: 24 }, (_, idx) => idx);
const BASE_MINUTES = Array.from({ length: 12 }, (_, idx) => idx * 5);

const pad2 = (value: number): string => String(value).padStart(2, "0");

function formatDatePart(year: number, monthIndex: number, day: number): string {
  return `${year}-${pad2(monthIndex + 1)}-${pad2(day)}`;
}

export const EventDateTimeField: React.FC<EventDateTimeFieldProps> = ({
  id,
  label,
  value,
  onChange,
  min,
  max,
  placeholder = "Chọn ngày & giờ",
  allowClear = false,
  disabled = false,
  align = "left",
  helperText,
  quickActions,
}) => {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const panelRef = useRef<HTMLDivElement | null>(null);

  const parsedValue = useMemo(() => parseLocalDateTimeValue(value), [value]);
  const parsedMin = useMemo(
    () => (min ? parseLocalDateTimeValue(min) : null),
    [min]
  );
  const parsedMax = useMemo(
    () => (max ? parseLocalDateTimeValue(max) : null),
    [max]
  );

  const initialAnchor = parsedValue ?? parsedMin ?? new Date();
  const [viewYear, setViewYear] = useState(initialAnchor.getFullYear());
  const [viewMonth, setViewMonth] = useState(initialAnchor.getMonth());

  useEffect(() => {
    if (!open) return;
    const anchor = parsedValue ?? parsedMin ?? new Date();
    setViewYear(anchor.getFullYear());
    setViewMonth(anchor.getMonth());
    requestAnimationFrame(() => {
      panelRef.current?.scrollIntoView({ block: "nearest", behavior: "smooth" });
    });
  }, [open, parsedValue, parsedMin]);

  useEffect(() => {
    if (!open) return;
    const handlePointerDown = (event: MouseEvent) => {
      if (
        containerRef.current &&
        !containerRef.current.contains(event.target as Node)
      ) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        event.stopPropagation();
        setOpen(false);
      }
    };
    document.addEventListener("mousedown", handlePointerDown);
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("mousedown", handlePointerDown);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [open]);

  const cells = useMemo(
    () => getMonthCalendarCells(viewYear, viewMonth),
    [viewYear, viewMonth]
  );

  const today = new Date();
  const todayY = today.getFullYear();
  const todayM = today.getMonth();
  const todayD = today.getDate();

  const canGoPrevMonth = useMemo(() => {
    if (!parsedMin) return true;
    const prevMonthEnd = new Date(viewYear, viewMonth, 0);
    return (
      prevMonthEnd.getFullYear() > parsedMin.getFullYear() ||
      (prevMonthEnd.getFullYear() === parsedMin.getFullYear() &&
        prevMonthEnd.getMonth() >= parsedMin.getMonth())
    );
  }, [parsedMin, viewYear, viewMonth]);

  const canGoNextMonth = useMemo(() => {
    if (!parsedMax) return true;
    const nextMonthStart = new Date(viewYear, viewMonth + 1, 1);
    return (
      nextMonthStart.getFullYear() < parsedMax.getFullYear() ||
      (nextMonthStart.getFullYear() === parsedMax.getFullYear() &&
        nextMonthStart.getMonth() <= parsedMax.getMonth())
    );
  }, [parsedMax, viewYear, viewMonth]);

  const activeDate = parsedValue ?? parsedMin ?? roundUpToStep(new Date(), 5);
  const selectedDatePart = formatDatePart(
    activeDate.getFullYear(),
    activeDate.getMonth(),
    activeDate.getDate()
  );
  const selectedHour = activeDate.getHours();
  const selectedMinute = activeDate.getMinutes();

  const minuteOptions = useMemo(() => {
    const set = new Set(BASE_MINUTES);
    set.add(selectedMinute);
    if (parsedMin) set.add(parsedMin.getMinutes());
    if (parsedMax) set.add(parsedMax.getMinutes());
    return Array.from(set).sort((a, b) => a - b);
  }, [selectedMinute, parsedMin, parsedMax]);

  const selectDay = (day: number) => {
    if (isDateDayDisabled(viewYear, viewMonth, day, min, max)) return;
    const datePart = formatDatePart(viewYear, viewMonth, day);
    const preferredHour = parsedValue ? parsedValue.getHours() : 8;
    const preferredMinute = parsedValue ? parsedValue.getMinutes() : 0;
    const raw = `${datePart}T${pad2(preferredHour)}:${pad2(preferredMinute)}`;
    const clamped = clampDateTimeToBounds(raw, min, max);
    onChange(clamped);
  };

  const selectHour = (hour: number) => {
    let nextMinute = selectedMinute;
    if (isTimeOptionDisabled(selectedDatePart, hour, nextMinute, min, max)) {
      const valid = minuteOptions.find(
        (m) => !isTimeOptionDisabled(selectedDatePart, hour, m, min, max)
      );
      if (valid === undefined) return;
      nextMinute = valid;
    }
    onChange(
      clampDateTimeToBounds(
        `${selectedDatePart}T${pad2(hour)}:${pad2(nextMinute)}`,
        min,
        max
      )
    );
  };

  const selectMinute = (minute: number) => {
    if (isTimeOptionDisabled(selectedDatePart, selectedHour, minute, min, max)) {
      return;
    }
    onChange(
      clampDateTimeToBounds(
        `${selectedDatePart}T${pad2(selectedHour)}:${pad2(minute)}`,
        min,
        max
      )
    );
  };

  const displayText = formatVnDateTime(value);

  return (
    <div ref={containerRef} className="relative">
      <label
        htmlFor={id}
        className="block text-[11px] font-semibold text-slate-700 mb-1"
      >
        {label}
      </label>

      <div className="relative flex items-center">
        <button
          id={id}
          type="button"
          disabled={disabled}
          aria-expanded={open}
          aria-haspopup="dialog"
          onClick={() => setOpen((prev) => !prev)}
          className={`w-full flex items-center justify-between gap-2 px-3 py-2 rounded-lg text-xs text-left transition tabular-nums disabled:opacity-50 ${
            open
              ? "bg-white ring-1 ring-slate-900"
              : "bg-[#F8FAFC] hover:bg-[#F1F5F9]"
          }`}
        >
          <span
            className={`truncate ${
              displayText ? "text-slate-900 font-medium" : "text-slate-400"
            }`}
          >
            {displayText || placeholder}
          </span>
          <span className="flex items-center gap-1 shrink-0 text-slate-400">
            {allowClear && value ? (
              <span className="w-4" aria-hidden="true" />
            ) : null}
            <Calendar className="w-3.5 h-3.5 stroke-[1.75]" />
          </span>
        </button>

        {allowClear && value && !disabled && (
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onChange("");
            }}
            aria-label={`Xóa ${label}`}
            className="absolute right-8 h-5 w-5 rounded flex items-center justify-center text-slate-400 hover:bg-slate-200 hover:text-slate-700 transition"
          >
            <X className="w-3 h-3 stroke-[2]" />
          </button>
        )}
      </div>

      {quickActions && quickActions.length > 0 && (
        <div className="mt-1.5 flex flex-wrap gap-1">
          {quickActions.map((action) => {
            const isActive = value === action.value;
            return (
              <button
                key={action.label}
                type="button"
                disabled={disabled}
                onClick={() => onChange(action.value)}
                className={`px-2 py-0.5 rounded text-[10px] font-semibold transition active:scale-[0.98] disabled:opacity-50 ${
                  isActive
                    ? "bg-slate-900 text-white"
                    : "bg-[#F1F5F9] text-slate-600 hover:bg-slate-200"
                }`}
              >
                {action.label}
              </button>
            );
          })}
        </div>
      )}

      {helperText && (
        <p className="mt-1 text-[11px] text-slate-400">{helperText}</p>
      )}

      {open && !disabled && (
        <div
          ref={panelRef}
          className={`absolute top-full mt-1.5 z-40 w-[276px] max-w-[calc(100vw-3rem)] rounded-xl bg-white shadow-ambient border border-slate-200 p-3 space-y-3 ${
            align === "right" ? "left-0 md:left-auto md:right-0" : "left-0"
          }`}
        >
          <div className="flex items-center justify-between">
            <button
              type="button"
              disabled={!canGoPrevMonth}
              onClick={() => {
                if (viewMonth === 0) {
                  setViewYear((y) => y - 1);
                  setViewMonth(11);
                } else {
                  setViewMonth((m) => m - 1);
                }
              }}
              aria-label="Tháng trước"
              className="h-7 w-7 rounded-lg flex items-center justify-center text-slate-600 hover:bg-slate-100 disabled:opacity-30 disabled:pointer-events-none transition"
            >
              <ChevronLeft className="w-4 h-4 stroke-[1.75]" />
            </button>
            <span className="text-xs font-bold text-slate-900 tabular-nums">
              Tháng {viewMonth + 1}, {viewYear}
            </span>
            <button
              type="button"
              disabled={!canGoNextMonth}
              onClick={() => {
                if (viewMonth === 11) {
                  setViewYear((y) => y + 1);
                  setViewMonth(0);
                } else {
                  setViewMonth((m) => m + 1);
                }
              }}
              aria-label="Tháng sau"
              className="h-7 w-7 rounded-lg flex items-center justify-center text-slate-600 hover:bg-slate-100 disabled:opacity-30 disabled:pointer-events-none transition"
            >
              <ChevronRight className="w-4 h-4 stroke-[1.75]" />
            </button>
          </div>

          <div className="grid grid-cols-7 gap-1 text-center">
            {WEEKDAYS.map((dayName) => (
              <div
                key={dayName}
                className="text-[10px] font-semibold text-slate-400 py-0.5"
              >
                {dayName}
              </div>
            ))}
            {cells.map((day, index) => {
              if (day === null) {
                return <div key={`empty-${index}`} />;
              }
              const dayDisabled = isDateDayDisabled(
                viewYear,
                viewMonth,
                day,
                min,
                max
              );
              const isSelected =
                parsedValue !== null &&
                parsedValue.getFullYear() === viewYear &&
                parsedValue.getMonth() === viewMonth &&
                parsedValue.getDate() === day;
              const isToday =
                viewYear === todayY && viewMonth === todayM && day === todayD;

              return (
                <button
                  key={`${viewYear}-${viewMonth}-${day}`}
                  type="button"
                  disabled={dayDisabled}
                  onClick={() => selectDay(day)}
                  className={`h-8 w-full rounded-lg text-xs tabular-nums transition ${
                    isSelected
                      ? "bg-slate-900 text-white font-semibold"
                      : dayDisabled
                      ? "text-slate-300 cursor-not-allowed"
                      : isToday
                      ? "ring-1 ring-uth-navy text-uth-navy font-semibold hover:bg-uth-navy-subtle"
                      : "text-slate-700 hover:bg-slate-100"
                  }`}
                >
                  {day}
                </button>
              );
            })}
          </div>

          <div className="pt-2 border-t border-slate-100 flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5">
              <Clock className="w-3.5 h-3.5 text-slate-400 stroke-[1.75]" />
              <select
                aria-label="Chọn giờ (24h)"
                value={selectedHour}
                onChange={(e) => selectHour(Number(e.target.value))}
                className="px-2 py-1 rounded-lg bg-[#F1F5F9] text-xs font-semibold text-slate-900 tabular-nums focus:outline-none focus:ring-1 focus:ring-slate-900"
              >
                {HOURS.map((h) => {
                  const hourDisabled = minuteOptions.every((m) =>
                    isTimeOptionDisabled(selectedDatePart, h, m, min, max)
                  );
                  return (
                    <option key={h} value={h} disabled={hourDisabled}>
                      {pad2(h)} giờ
                    </option>
                  );
                })}
              </select>
              <span className="text-xs font-bold text-slate-400">:</span>
              <select
                aria-label="Chọn phút"
                value={selectedMinute}
                onChange={(e) => selectMinute(Number(e.target.value))}
                className="px-2 py-1 rounded-lg bg-[#F1F5F9] text-xs font-semibold text-slate-900 tabular-nums focus:outline-none focus:ring-1 focus:ring-slate-900"
              >
                {minuteOptions.map((m) => (
                  <option
                    key={m}
                    value={m}
                    disabled={isTimeOptionDisabled(
                      selectedDatePart,
                      selectedHour,
                      m,
                      min,
                      max
                    )}
                  >
                    {pad2(m)}
                  </option>
                ))}
              </select>
            </div>

            <button
              type="button"
              onClick={() => setOpen(false)}
              className="px-2.5 py-1 rounded-lg bg-slate-900 hover:bg-slate-800 text-white text-[11px] font-semibold transition"
            >
              Xong
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
