import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import { SIZES } from "../../utils/catalog.js";
import "../../styles/size-chart.css";

const COLUMNS = [
  { key: "heightCm", label: "Chiều cao (cm)" },
  { key: "weightKg", label: "Cân nặng (kg)" },
  { key: "bustCm", label: "Ngực (cm)" },
  { key: "waistCm", label: "Eo (cm)" },
  { key: "hipCm", label: "Mông (cm)" },
];

// Bảng size của một danh mục. imageUrl: ảnh bảng size riêng của sản phẩm (có thể không có)
export default function SizeChart({ categorySlug, imageUrl }) {
  const [chart, setChart] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    setError("");
    api.get(`/categories/${encodeURIComponent(categorySlug)}/size-chart`)
      .then((data) => { if (!cancelled) setChart(data); })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [categorySlug]);

  if (error) return <p className="detail-error">Không tải được bảng size: {error}</p>;
  if (!chart) return <p className="detail-muted">Đang tải bảng size...</p>;

  // Cột nào cả bảng đều trống thì bỏ (vd trẻ em chỉ có chiều cao, cân nặng)
  const columns = COLUMNS.filter((c) => chart.rows.some((r) => r[c.key]));
  return (
    <div className="size-table">
      {chart.rows.length > 0 && (
        <div className="size-table__scroll">
          <table>
            <thead>
              <tr>
                <th scope="col">Size</th>
                {columns.map((c) => <th scope="col" key={c.key}>{c.label}</th>)}
              </tr>
            </thead>
            <tbody>
              {chart.rows.map((r) => (
                <tr key={r.size}>
                  <th scope="row">{SIZES.find((s) => s.value === r.size)?.label ?? r.size}</th>
                  {columns.map((c) => <td key={c.key}>{r[c.key] ?? "—"}</td>)}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {chart.note && <p className="detail-muted">{chart.note}</p>}
      {chart.rows.length === 0 && !chart.note && !imageUrl && (
        <p className="detail-muted">Danh mục này chưa có bảng size, vui lòng hỏi cửa hàng.</p>
      )}
      {imageUrl && <img className="size-chart" src={imageUrl} alt="Bảng size của sản phẩm" />}
    </div>
  );
}
