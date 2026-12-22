import { useEffect, useRef, useState } from "react";
import Banner from "./Banner.jsx";

const AUTOPLAY_MS = 5000;

// Khung cuộn ngang có scroll-snap: vuốt trên điện thoại là của trình duyệt, nút và chấm chỉ gọi scrollTo.
// Trượt mượt hay nhảy thẳng (prefers-reduced-motion) do scroll-behavior trong CSS quyết định.
export default function HeroCarousel({ banners }) {
  const trackRef = useRef(null);
  const settleTimer = useRef(0);
  const [index, setIndex] = useState(0);
  const [paused, setPaused] = useState(false); // đang rê chuột, chạm, hoặc focus bằng bàn phím
  const [hidden, setHidden] = useState(document.hidden);

  const go = (target) => {
    const next = (target + banners.length) % banners.length;
    setIndex(next);
    trackRef.current.scrollTo({ left: next * trackRef.current.clientWidth });
  };

  // Cuộn xong (vuốt tay, Tab vào slide khác) thì chấm theo slide đang đứng
  const handleScroll = (event) => {
    const track = event.currentTarget;
    clearTimeout(settleTimer.current);
    settleTimer.current = setTimeout(() => setIndex(Math.round(track.scrollLeft / track.clientWidth)), 120);
  };
  useEffect(() => () => clearTimeout(settleTimer.current), []);

  useEffect(() => {
    const sync = () => setHidden(document.hidden);
    document.addEventListener("visibilitychange", sync);
    return () => document.removeEventListener("visibilitychange", sync);
  }, []);

  useEffect(() => {
    if (paused || hidden || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const timer = setInterval(() => go(index + 1), AUTOPLAY_MS);
    return () => clearInterval(timer);
  }, [paused, hidden, index]);

  return (
    <section
      className="hero"
      aria-roledescription="carousel"
      aria-label="Banner nổi bật"
      // Chỉ tính chuột: chạm trên điện thoại cũng sinh pointerenter nhưng không có lúc rời ra
      onPointerEnter={(e) => e.pointerType === "mouse" && setPaused(true)}
      onPointerLeave={(e) => e.pointerType === "mouse" && setPaused(false)}
      onTouchStart={() => setPaused(true)}
      onTouchEnd={() => setPaused(false)}
      onTouchCancel={() => setPaused(false)}
      onFocus={(e) => e.target.matches(":focus-visible") && setPaused(true)}
      onBlur={() => setPaused(false)}
    >
      <div className="hero__frame">
        <div className="hero__track" ref={trackRef} onScroll={handleScroll}>
          {banners.map((banner, i) => (
            <div className="hero__slide" key={banner.title} role="group" aria-roledescription="slide" aria-label={`${i + 1} / ${banners.length}`}>
              <Banner banner={banner} lazy={i !== 0} />
            </div>
          ))}
        </div>
        <button type="button" className="hero__arrow" aria-label="Banner trước" onClick={() => go(index - 1)}>‹</button>
        <button type="button" className="hero__arrow hero__arrow--next" aria-label="Banner sau" onClick={() => go(index + 1)}>›</button>
      </div>
      <div className="hero__dots">
        {banners.map((banner, i) => (
          <button
            key={banner.title}
            type="button"
            className="hero__dot"
            aria-label={`Banner ${i + 1}: ${banner.title}`}
            aria-current={i === index}
            onClick={() => go(i)}
          />
        ))}
      </div>
    </section>
  );
}
