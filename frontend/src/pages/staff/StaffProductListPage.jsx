import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Icon from "../../components/Icon.jsx";
import Pagination from "../../components/Pagination.jsx";
import { PRODUCT_STATUS } from "../../utils/catalog.js";
import { formatVND } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/forms.css";
import "../../styles/staff-products.css";

const LIMIT = 20;

const VN_TIME = new Intl.DateTimeFormat("en-GB", {
  timeZone: "Asia/Ho_Chi_Minh",
  day: "2-digit",
  month: "2-digit",
  hour: "2-digit",
  minute: "2-digit",
  hourCycle: "h23",
});

// "2026-12-10T03:00:00Z" → "10/12 10:00" (giờ Việt Nam)
function formatUpdated(iso) {
  if (!iso) return "—";
  const p = Object.fromEntries(VN_TIME.formatToParts(new Date(iso)).map((x) => [x.type, x.value]));
  return `${p.day}/${p.month} ${p.hour}:${p.minute}`;
}

export default function StaffProductListPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("q") ?? "";
  const category = params.get("category") ?? "";
  const status = Object.hasOwn(PRODUCT_STATUS, params.get("status") ?? "") ? params.get("status") : "";
  const page = Math.max(1, Number.parseInt(params.get("page"), 10) || 1);
  const filtering = Boolean(q || category || status);

  const [draft, setDraft] = useState(q);
  const [categories, setCategories] = useState([]);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [alert, setAlert] = useState("");

  // Back/Xóa bộ lọc đổi q trên URL thì ô tìm theo
  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    api.get("/categories").then(setCategories).catch((err) => setAlert(err.message));
  }, []);

  useEffect(() => {
    let ignore = false;
    setData(null);
    setError("");
    api
      .get("/staff/products" + toQuery({ q, category, status, page, limit: LIMIT }))
      .then((res) => !ignore && setData(res))
      .catch((err) => !ignore && setError(err.message));
    return () => {
      ignore = true;
    };
  }, [q, category, status, page]);

  // Đổi bộ lọc thì về trang 1; chỉ giữ trang khi patch có page
  function update(patch) {
    const next = { q, category, status, page: 1, ...patch };
    setParams(toQuery({ ...next, page: next.page > 1 ? next.page : null }));
  }

  function updateRow(id, patch) {
    setData((d) => d && { ...d, items: d.items.map((row) => (row.id === id ? { ...row, ...patch } : row)) });
  }

  async function toggleStatus(row) {
    setAlert("");
    updateRow(row.id, { pending: true });
    try {
      const res = await api.patch(`/staff/products/${row.id}/status`, {
        status: row.status === "ACTIVE" ? "HIDDEN" : "ACTIVE",
      });
      updateRow(row.id, { status: res.status, pending: false });
    } catch (err) {
      updateRow(row.id, { pending: false });
      setAlert(err.message);
    }
  }

  const clearButton = filtering && (
    <button type="button" className="btn" onClick={() => update({ q: "", category: "", status: "" })}>
      Xóa bộ lọc
    </button>
  );

  let body;
  if (error) {
    body = (
      <div className="state">
        <p>{error}</p>
        {clearButton}
      </div>
    );
  } else if (!data) {
    body = <div className="state">Đang tải...</div>;
  } else if (data.items.length === 0) {
    body = (
      <div className="state">
        <b>Không có sản phẩm nào</b>
        {clearButton}
      </div>
    );
  } else {
    body = (
      <div className="staff-products__scroll">
        <table className="t">
          <thead>
            <tr>
              <th>Ảnh</th>
              <th>Tên</th>
              <th>Danh mục</th>
              <th className="r">Giá/ngày</th>
              <th className="r">Cọc</th>
              <th>Bộ đồ</th>
              <th>Trạng thái</th>
              <th>Cập nhật</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => (
              <tr key={row.id}>
                <td>
                  {row.thumbnailUrl ? (
                    <img className="staff-products__thumb" src={row.thumbnailUrl} alt="" loading="lazy" />
                  ) : (
                    <span className="staff-products__thumb">
                      <Icon name="i-hanger" size={24} />
                    </span>
                  )}
                </td>
                <td>
                  {row.name}
                  <span className="sub">{row.slug}</span>
                </td>
                <td>{row.categoryName}</td>
                <td className="r num">{formatVND(row.pricePerDay)}</td>
                <td className="r num">{formatVND(row.depositAmount)}</td>
                <td className="num">
                  {row.availableCount} sẵn / {row.itemCount}
                </td>
                <td>
                  <span className={`pill ${row.status === "ACTIVE" ? "p-ok" : "p-mute"}`}>
                    {PRODUCT_STATUS[row.status]}
                  </span>
                </td>
                <td className="num">{formatUpdated(row.updatedAt)}</td>
                <td>
                  <div className="staff-products__actions">
                    <Link className="btn sm" to={`/staff/products/${row.id}/edit`}>
                      Sửa
                    </Link>
                    <Link className="btn sm" to={`/staff/products/${row.id}/media`}>
                      Ảnh
                    </Link>
                    <button type="button" className="btn sm" disabled={row.pending} onClick={() => toggleStatus(row)}>
                      {row.status === "ACTIVE" ? "Ẩn" : "Hiện"}
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <div className="staff-products">
      <div className="ph">
        <h1>Sản phẩm</h1>
      </div>

      {alert && (
        <div className="form-alert" role="alert">
          {alert}
        </div>
      )}

      <div className="staff-products__toolbar">
        <form
          className="staff-products__search"
          role="search"
          onSubmit={(e) => {
            e.preventDefault();
            update({ q: draft.trim() });
          }}
        >
          <input
            className="inp"
            type="search"
            aria-label="Tìm sản phẩm"
            placeholder="Tìm theo tên hoặc slug"
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
          />
          <button type="submit" className="btn">
            Tìm
          </button>
        </form>
        <select
          className="inp"
          aria-label="Danh mục"
          value={category}
          onChange={(e) => update({ category: e.target.value })}
        >
          <option value="">Tất cả danh mục</option>
          {categories.map((c) => (
            <option key={c.id} value={c.slug}>
              {c.name}
            </option>
          ))}
        </select>
        <select
          className="inp"
          aria-label="Trạng thái"
          value={status}
          onChange={(e) => update({ status: e.target.value })}
        >
          <option value="">Tất cả trạng thái</option>
          {Object.entries(PRODUCT_STATUS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <Link className="btn pri staff-products__add" to="/staff/products/new">
          + Thêm sản phẩm
        </Link>
      </div>

      <div className="card">{body}</div>

      {data && <Pagination page={page} totalPages={data.totalPages} onChange={(n) => update({ page: n })} />}
    </div>
  );
}
