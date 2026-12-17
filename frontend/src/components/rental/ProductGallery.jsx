import { useRef, useState } from "react";
import Icon from "../Icon.jsx";

const ZOOM = 2.5;

// media: [{ type: "IMAGE" | "VIDEO", url }] theo đúng thứ tự API trả
export default function ProductGallery({ media, name }) {
  const [index, setIndex] = useState(0);
  const stripRef = useRef(null);
  const [zoom, setZoom] = useState(null); // style của khung phóng to, null = đang ẩn
  const current = media[index];

  // Chỉ mũi tên mới cuộn dãy ảnh: cuộn cả khi rê chuột thì ảnh chạy dưới con trỏ và tự đổi liên tục
  const step = (delta) => {
    const next = (index + delta + media.length) % media.length;
    setIndex(next);
    const strip = stripRef.current;
    const thumb = strip.children[next];
    strip.scrollLeft = thumb.offsetLeft - (strip.clientWidth - thumb.clientWidth) / 2;
  };

  // Ảnh hiện kiểu contain (có viền trống), nên tính vị trí chuột trên phần ảnh thật chứ không trên cả khung
  const moveZoom = (e) => {
    const img = e.currentTarget;
    const box = img.getBoundingClientRect();
    const scale = Math.min(box.width / img.naturalWidth, box.height / img.naturalHeight);
    const w = img.naturalWidth * scale;
    const h = img.naturalHeight * scale;
    const x = Math.min(Math.max((e.clientX - box.left - (box.width - w) / 2) / w, 0), 1);
    const y = Math.min(Math.max((e.clientY - box.top - (box.height - h) / 2) / h, 0), 1);
    setZoom({
      backgroundImage: `url(${JSON.stringify(img.src)})`,
      backgroundSize: `${(w / box.width) * ZOOM * 100}% ${(h / box.height) * ZOOM * 100}%`,
      backgroundPosition: `${x * 100}% ${y * 100}%`,
    });
  };

  return (
    <div className="gallery">
      <div className="gallery__main">
        {!current && <Icon name="i-hanger" size={64} />}
        {current?.type === "IMAGE" && (
          <img src={current.url} alt={name} onMouseMove={moveZoom} onMouseLeave={() => setZoom(null)} />
        )}
        {current?.type === "VIDEO" && (
          <video key={current.url} src={current.url} controls preload="metadata" playsInline aria-label={`Video ${name}`} />
        )}
        {media.length > 1 && <span className="gallery__count">{index + 1}/{media.length}</span>}
      </div>
      {zoom && current?.type === "IMAGE" && <div className="gallery__zoom" style={zoom} aria-hidden="true" />}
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
