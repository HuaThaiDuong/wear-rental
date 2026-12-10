import { useEffect, useState } from "react";

// File tạm: Thịnh viết nội dung (products-6 mục 4). Giữ nguyên props.
// value: string[] (phần tử đầu là ảnh chính). Mỗi dòng một link; onChange trả mảng đã trim, bỏ dòng trống.
const parse = (text) => text.split("\n").map((s) => s.trim()).filter(Boolean);

export default function ImageUrlsField({ value = [], onChange, max = 8, error }) {
  // Giữ chữ đang gõ riêng (để gõ được dòng trống), chỉ đồng bộ lại khi value từ ngoài đổi khác (vd form sửa vừa tải xong)
  const [text, setText] = useState(value.join("\n"));
  useEffect(() => {
    if (parse(text).join("\n") !== value.join("\n")) setText(value.join("\n"));
  }, [value]);

  return (
    <label>
      Link ảnh (tối đa {max}, mỗi dòng một link, dòng đầu là ảnh chính)
      <textarea
        rows={4}
        value={text}
        aria-invalid={error ? true : undefined}
        onChange={(e) => {
          setText(e.target.value);
          onChange(parse(e.target.value));
        }}
      />
      {error && <span className="field-error">{error}</span>}
    </label>
  );
}
