import { useEffect, useRef, useState } from "react";
import "../styles/rental.css";

function secondsLeft(end) {
  return Math.max(0, Math.ceil((end - Date.now()) / 1000));
}

// <Countdown to="2026-12-14T08:16:00Z" onExpire={...} /> → "mm:ss".
// Tính lại từ đồng hồ mỗi lần tick (không trừ dần) nên tab ẩn rồi mở lại vẫn đúng.
// Về 0 thì dừng và gọi onExpire một lần (kể cả khi lúc mở đã quá giờ).
export default function Countdown({ to, onExpire }) {
  const end = Date.parse(to);
  const [secs, setSecs] = useState(() => secondsLeft(end));
  const onExpireRef = useRef(onExpire);
  onExpireRef.current = onExpire;

  useEffect(() => {
    const tick = () => {
      const s = secondsLeft(end);
      setSecs(s);
      if (s === 0) {
        clearInterval(id);
        onExpireRef.current?.();
      }
    };
    const id = setInterval(tick, 250);
    tick();
    return () => clearInterval(id);
  }, [end]);

  const mm = String(Math.floor(secs / 60)).padStart(2, "0");
  const ss = String(secs % 60).padStart(2, "0");
  return (
    <span className="countdown" role="timer">
      {mm}:{ss}
    </span>
  );
}
