import { useRef, useState } from "react";
import Icon from "../Icon.jsx";

// media: [{ type: "IMAGE" | "VIDEO", url }] theo đúng thứ tự API trả
export default function ProductGallery({ media, name }) {
  const [index, setIndex] = useState(0);
  const stripRef = useRef(null);
  const current = media[index];

  // Chỉ mũi tên mới cuộn dãy ảnh: cuộn cả khi rê chuột thì ảnh chạy dưới con trỏ và tự đổi liên tục
  const step = (delta) => {
    const next = (index + delta + media.length) % media.length;
    setIndex(next);
    const strip = stripRef.current;
    const thumb = strip.children[next];
    strip.scrollLeft = thumb.offsetLeft - (strip.clientWidth - thumb.clientWidth) / 2;
  };

  return (
    <div className="gallery">
      <div className="gallery__main">
        {!current && <Icon name="i-hanger" size={64} />}
        {current?.type === "IMAGE" && <img src={current.url} alt={name} />}
        {current?.type === "VIDEO" && (
          <video key={current.url} src={current.url} controls preload="metadata" playsInline aria-label={`Video ${name}`} />
        )}
        {media.length > 1 && <span className="gallery__count">{index + 1}/{media.length}</span>}
      </div>
      {media.length > 1 && (
        <div className="gallery__strip">
          <button type="button" className="gallery__arrow" aria-label="Ảnh trước" onClick={() => step(-1)}>‹</button>
          <div className="gallery__thumbs" ref={stripRef}>
            {media.map((m, i) => (
              <button
                type="button"
                key={m.url}
                className={`gallery__thumb${i === index ? " is-active" : ""}`}
                aria-label={`Xem ${m.type === "VIDEO" ? "video" : "ảnh"} ${i + 1}`}
                aria-current={i === index}
                onClick={() => setIndex(i)}
                onMouseEnter={() => setIndex(i)}
              >
                {m.type === "VIDEO" ? <span aria-hidden="true">▶</span> : <img src={m.url} alt="" loading="lazy" />}
              </button>
            ))}
          </div>
          <button type="button" className="gallery__arrow" aria-label="Ảnh sau" onClick={() => step(1)}>›</button>
        </div>
      )}
    </div>
  );
}
