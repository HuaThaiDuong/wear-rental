import { useEffect, useMemo, useState } from "react";
import { addDays, formatDate, monthGrid, rentalDays } from "../../utils/dates.js";

const WEEKDAYS = ["T2", "T3", "T4", "T5", "T6", "T7", "CN"];

// Tháng tính bằng một số (năm × 12 + tháng − 1) để cộng trừ, so sánh thẳng
const monthOf = (iso) => Number(iso.slice(0, 4)) * 12 + Number(iso.slice(5, 7)) - 1;
const yearMonth = (n) => [Math.floor(n / 12), (n % 12) + 1];

/**
 * Chọn ngày nhận – ngày trả. Không tự gọi API: days = [{ date, freeCount }] do trang đưa vào,
 * trang tải thêm khi onMonthChange(year, month) báo tháng đầu đang hiện (hiện 2 tháng, mobile 1 tháng).
 * Ngày chưa có trong days coi như chưa chọn được. children: nút thêm ở chân lịch (vd. "Đóng").
 */
export default function DateRangePicker({
  days, firstStartDate, lastStartDate, minDays, maxDays, quantity, start, end, onChange, onMonthChange, children,
}) {
  const [month, setMonth] = useState(() => monthOf(start ?? firstStartDate));
  const free = useMemo(() => new Map(days.map((d) => [d.date, d.freeCount])), [days]);

  useEffect(() => {
    onMonthChange(...yearMonth(month));
  }, [month, onMonthChange]);

  const isFree = (date) => date >= firstStartDate && free.get(date) >= quantity;
  const canStart = (date) => isFree(date) && date <= lastStartDate;
  // Lần bấm thứ hai: đủ số ngày và không có ngày nào bị mờ ở giữa
  const canEnd = (date) => {
    if (!start || end || date < start) return false;
    const length = rentalDays(start, date);
    if (length < minDays || length > maxDays) return false;
    for (let d = start; d <= date; d = addDays(d, 1)) {
      if (!isFree(d)) return false;
    }
    return true;
  };

  // Đang chọn ngày trả: ngày quá maxDays tính từ ngày nhận thì mờ hẳn, không thành ngày nhận mới
  const tooFar = (date) => start && !end && date > addDays(start, maxDays - 1);

  const pick = (date) => onChange(canEnd(date) ? { start, end: date } : { start: date, end: null });

  const renderMonth = (n) => {
    const [y, m] = yearMonth(n);
    return (
      <div className="calendar__month" key={n}>
        <h3>Tháng {m} năm {y}</h3>
        <div className="calendar__grid">
          {WEEKDAYS.map((w) => <span className="calendar__weekday" key={w}>{w}</span>)}
          {monthGrid(y, m).flat().map((date, i) => {
            if (!date) return <span key={i} />;
            const selected = date === start || date === end;
            const inRange = start && end && date > start && date < end;
            // Dải nền nối ngày nhận với ngày trả: nửa phải ở ngày nhận, nửa trái ở ngày trả
            const edge = start && end && start !== end && (date === start ? " is-start" : date === end ? " is-end" : "");
            return (
              <button
                type="button"
                key={date}
                className={`calendar__day${selected ? " is-selected" : ""}${inRange ? " is-between" : ""}${edge || ""}`}
                aria-label={formatDate(date)}
                aria-pressed={selected}
                disabled={tooFar(date) || (!canStart(date) && !canEnd(date))}
                onClick={() => pick(date)}
              >
                <span>{Number(date.slice(8))}</span>
              </button>
            );
          })}
        </div>
      </div>
    );
  };

  return (
    <div className="calendar">
      <div className="calendar__nav">
        <button type="button" aria-label="Tháng trước" disabled={month <= monthOf(firstStartDate)} onClick={() => setMonth(month - 1)}>‹</button>
        <button type="button" aria-label="Tháng sau" disabled={month >= monthOf(addDays(lastStartDate, maxDays - 1))} onClick={() => setMonth(month + 1)}>›</button>
      </div>
      <div className="calendar__months">
        {renderMonth(month)}
        {renderMonth(month + 1)}
      </div>
      <div className="calendar__foot">
        <div className="calendar__legend">
          <span><i className="is-selected" />Đang chọn</span>
          <span><i className="is-free" />Còn trống</span>
          <span><i className="is-off" />Không thuê được</span>
        </div>
        <div className="calendar__actions">
          {start && (
            <button type="button" className="calendar__clear" onClick={() => onChange({ start: null, end: null })}>Xóa ngày</button>
          )}
          {children}
        </div>
      </div>
    </div>
  );
}
