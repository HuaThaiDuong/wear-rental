import { useState } from 'react';
import '../../styles/image-urls-field.css';

// Ô nhập danh sách link ảnh cho form sản phẩm (nhân viên).
// value: string[]; phần tử đầu là ảnh chính. onChange: trả mảng mới mỗi khi người dùng sửa.
// Component không tự gọi API và không tự kiểm link đúng/sai: form cha kiểm.
// Dòng trống vẫn nằm trong value để người dùng đang gõ không bị mất dòng; form cha bỏ dòng trống khi gửi.

function Thumb({ url }) {
  const [failed, setFailed] = useState(false);
  const src = url.trim();

  if (!src || failed) {
    return <div className="iuf-thumb iuf-thumb--empty">Không tải được ảnh</div>;
  }
  return (
    <img
      className="iuf-thumb"
      src={src}
      alt=""
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
    />
  );
}

export default function ImageUrlsField({ value = [], onChange, max = 8, error }) {
  const urls = Array.isArray(value) ? value : [];
  const full = urls.length >= max;

  const update = (next) => onChange(next);

  const setUrl = (index, url) => update(urls.map((u, i) => (i === index ? url : u)));
  const remove = (index) => update(urls.filter((_, i) => i !== index));
  const add = () => {
    if (!full) update([...urls, '']);
  };
  const move = (index, delta) => {
    const target = index + delta;
    if (target < 0 || target >= urls.length) return;
    const next = [...urls];
    [next[index], next[target]] = [next[target], next[index]];
    update(next);
  };

  return (
    <div className="iuf">
      {urls.length === 0 && <p className="iuf-empty">Chưa có ảnh nào.</p>}

      <ul className="iuf-list">
        {urls.map((url, index) => (
          <li className="iuf-row" key={index}>
            {/* key={url}: đổi link thì tải lại ảnh xem trước và xóa trạng thái lỗi cũ */}
            <Thumb key={url} url={url} />

            <div className="iuf-main">
              {index === 0 && <span className="iuf-badge">Ảnh chính</span>}
              <input
                className="iuf-input"
                type="url"
                value={url}
                placeholder="https://..."
                aria-label={`Link ảnh ${index + 1}`}
                onChange={(e) => setUrl(index, e.target.value)}
              />
            </div>

            <div className="iuf-actions">
              <button
                type="button"
                className="iuf-btn"
                onClick={() => move(index, -1)}
                disabled={index === 0}
                aria-label={`Đưa ảnh ${index + 1} lên trên`}
              >
                ↑
              </button>
              <button
                type="button"
                className="iuf-btn"
                onClick={() => move(index, 1)}
                disabled={index === urls.length - 1}
                aria-label={`Đưa ảnh ${index + 1} xuống dưới`}
              >
                ↓
              </button>
              <button
                type="button"
                className="iuf-btn iuf-btn--danger"
                onClick={() => remove(index)}
                aria-label={`Xóa ảnh ${index + 1}`}
              >
                Xóa
              </button>
            </div>
          </li>
        ))}
      </ul>

      <div className="iuf-footer">
        <button type="button" className="iuf-add" onClick={add} disabled={full}>
          + Thêm link ảnh
        </button>
        {full && <span className="iuf-limit">Tối đa {max} ảnh</span>}
      </div>

      <p className="iuf-note">
        Dán link ảnh bắt đầu bằng http:// hoặc https://. Upload ảnh sẽ có ở bản sau.
      </p>

      {error && (
        <p className="field-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
