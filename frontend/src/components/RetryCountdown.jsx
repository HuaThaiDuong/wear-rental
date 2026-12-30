import { useMemo } from "react";
import Countdown from "./Countdown.jsx";

// <RetryCountdown error={lỗi 429 hoặc null} onDone={mở lại nút} /> → "Thử lại sau 14:59"
export default function RetryCountdown({ error, onDone }) {
  const until = useMemo(
    () => error && new Date(Date.now() + error.retryAfterSeconds * 1000).toISOString(),
    [error],
  );
  if (!error) return null;
  return (
    <span className="form-hint">
      Thử lại sau <Countdown to={until} onExpire={onDone} />
    </span>
  );
}
