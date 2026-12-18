import { useEffect, useRef, useState } from "react";
import "../styles/rental.css";

function secondsLeft(end) {
  return Math.max(0, Math.ceil((end - Date.now()) / 1000));
}

// <Countdown to="2026-12-14T08:16:00Z" onExpire={...} /> → "mm:ss".
// Tính lại từ đồng hồ mỗi lần tick (không trừ dần) nên tab ẩn rồi mở lại vẫn đúng.
// onExpire chỉ gọi một lần khi đồng hồ đang chạy rồi về 0. Lúc mount đã quá giờ thì hiện 00:00 và không gọi
// (đồng hồ máy khách lệch server vài giây sẽ không làm trang gọi lại API liên tục).
// to rỗng hoặc không đọc được thì không hiện gì.
export default function Countdown({ to, onExpire }) {
  const end = to ? Date.parse(to) : NaN;
  const valid = !Number.isNaN(end);
  const [secs, setSecs] = useState(() => (valid ? secondsLeft(end) : 0));
  const onExpireRef = useRef(onExpire);
  onExpireRef.current = onExpire;

  useEffect(() => {
    if (Number.isNaN(end)) return;
    const first = secondsLeft(end);
    setSecs(first);
    if (first === 0) return; // đã quá giờ lúc mount
    const id = setInterval(() => {
      const s = secondsLeft(end);
      setSecs(s);
      if (s === 0) {
        clearInterval(id);
        onExpireRef.current?.();
      }
    }, 250);
    return () => clearInterval(id);
  }, [end]);

  if (!valid) return null;

  const mm = String(Math.floor(secs / 60)).padStart(2, "0");
  const ss = String(secs % 60).padStart(2, "0");
  return (
    <span className="countdown" role="timer">
      {mm}:{ss}
    </span>
  );
}
