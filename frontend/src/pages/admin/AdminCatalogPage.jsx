import { useCallback, useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { slugify } from "../../utils/catalog.js";
import "../../styles/forms.css";
import "../../styles/admin-catalog.css";

// Cấu hình cho 2 tab: danh mục và dịp sử dụng
const KINDS = {
  categories: {
    path: "/admin/categories",
    tabLabel: "Danh mục",
    noun: "danh mục",
    hasIcon: true,
    empty: "Chưa có danh mục nào.",
  },
  occasions: {
    path: "/admin/occasions",
    tabLabel: "Dịp sử dụng",
    noun: "dịp",
    hasIcon: false,
    empty: "Chưa có dịp nào.",
  },
};

const SLUG_RE = /^[a-z0-9]+(-[a-z0-9]+)*$/;
const EMPTY_VALUES = { name: "", slug: "", description: "", iconUrl: "", sortOrder: "" };

// Kiểm tra form theo contract mục 6 (message trùng với backend)
function validate(values, hasIcon) {
  const errors = {};
  const name = values.name.trim();
  if (name.length < 2 || name.length > 80) errors.name = "Tên từ 2 đến 80 ký tự";

  const slug = values.slug.trim();
  if (slug.length > 80) errors.slug = "Slug tối đa 80 ký tự";
  else if (slug && !SLUG_RE.test(slug)) errors.slug = "Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang";

  if (values.description.trim().length > 255) errors.description = "Mô tả tối đa 255 ký tự";

  if (hasIcon) {
    const icon = values.iconUrl.trim();
    if (icon.length > 500) errors.iconUrl = "Link icon tối đa 500 ký tự";
    else if (icon && !/^https?:\/\/.+/.test(icon)) {
      errors.iconUrl = "Link icon phải bắt đầu bằng http:// hoặc https://";
    }
  }

  const sort = values.sortOrder.trim();
  if (sort && (!/^\d+$/.test(sort) || Number(sort) > 999)) errors.sortOrder = "Thứ tự từ 0 đến 999";

  return errors;
}

// Body gửi lên API (contract mục 5)
function toBody(values, hasIcon) {
  const body = {
    name: values.name.trim(),
    slug: values.slug.trim(),
    description: values.description.trim() || null,
    sortOrder: values.sortOrder.trim() === "" ? null : Number(values.sortOrder.trim()),
  };
  if (hasIcon) body.iconUrl = values.iconUrl.trim() || null;
  return body;
}

// Một ô nhập trong form, kèm lỗi và ghi chú bên dưới
function Field({ id, label, error, full, children }) {
  return (
    <div className={full ? "cat-field cat-field--full" : "cat-field"}>
      <label htmlFor={id}>{label}</label>
      {children}
      {error && (
        <span id={`${id}-error`} className="field-error" role="alert">
          {error}
        </span>
      )}
    </div>
  );
}

// Form dùng chung cho thêm/sửa
function CatalogForm({ kind, form, saving, onChange, onSubmit, onCancel }) {
  const cfg = KINDS[kind];
  const { mode, values, errors, alert, originalName, originalSlug } = form;
  const title = mode === "add" ? `Thêm ${cfg.noun}` : `Sửa ${cfg.noun}: ${originalName}`;

  const slugTrim = values.slug.trim();
  const autoSlug = slugify(values.name);
  // Chỉ cảnh báo khi sửa danh mục và thật sự đổi sang slug khác (để trống thì backend giữ slug cũ)
  const slugChanged = cfg.hasIcon && mode === "edit" && slugTrim !== "" && slugTrim !== originalSlug;

  const input = (name, props = {}) => (
    <input
      id={`cat-${name}`}
      className="inp"
      value={values[name]}
      onChange={(e) => onChange(name, e.target.value)}
      aria-invalid={Boolean(errors[name])}
      aria-describedby={errors[name] ? `cat-${name}-error` : undefined}
      {...props}
    />
  );

  return (
    <form className="card cat-form" noValidate onSubmit={onSubmit}>
      <div className="cardh">
        <h2>{title}</h2>
      </div>
      <div className="card__body cat-form-body">
        {alert && (
          <div className="form-alert" role="alert">
            {alert}
          </div>
        )}

        <div className="cat-form-grid">
          <Field id="cat-name" label="Tên *" error={errors.name}>
            {input("name", { autoFocus: true })}
          </Field>

          <Field id="cat-slug" label="Slug" error={errors.slug}>
            {input("slug", { placeholder: mode === "edit" ? originalSlug : "" })}
            {mode === "add" && !slugTrim && autoSlug && (
              <small className="form-hint">Để trống sẽ tự tạo: {autoSlug}</small>
            )}
            {slugChanged && (
              <small className="cat-warn">
                Đổi slug sẽ làm hỏng các link cũ tới danh mục này (vd link đã chia sẻ)
              </small>
            )}
          </Field>

          <Field id="cat-description" label="Mô tả" error={errors.description} full>
            {input("description")}
          </Field>

          {cfg.hasIcon && (
            <Field id="cat-iconUrl" label="Link icon" error={errors.iconUrl}>
              {input("iconUrl", { placeholder: "https://..." })}
            </Field>
          )}

          <Field id="cat-sortOrder" label="Thứ tự" error={errors.sortOrder}>
            {input("sortOrder", { inputMode: "numeric", placeholder: "0" })}
          </Field>
        </div>

        <div className="cat-form-actions">
          <button className="btn pri" type="submit" disabled={saving}>
            {saving ? "Đang lưu..." : "Lưu"}
          </button>
          <button className="btn" type="button" onClick={onCancel}>
            Hủy
          </button>
        </div>
      </div>
    </form>
  );
}

// Bảng danh sách
function CatalogTable({ kind, rows, busy, onEdit, onDelete }) {
  const cfg = KINDS[kind];
  if (rows.length === 0) return <p className="cat-empty">{cfg.empty}</p>;

  return (
    <div className="cat-table-wrap">
      <table className="t">
        <thead>
          <tr>
            <th>Thứ tự</th>
            {cfg.hasIcon && <th>Icon</th>}
            <th>Tên</th>
            <th>Slug</th>
            <th className="r">Số sản phẩm</th>
            <th>Thao tác</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.id}>
              <td className="num">{row.sortOrder ?? "—"}</td>
              {cfg.hasIcon && (
                <td>{row.iconUrl ? <img className="cat-icon" src={row.iconUrl} alt="" /> : "—"}</td>
              )}
              <td>
                <b>{row.name}</b>
                <span className="sub">{row.description || "—"}</span>
              </td>
              <td>
                <code className="cat-slug">{row.slug}</code>
              </td>
              <td className="r num">{row.productCount}</td>
              <td>
                <div className="cat-actions">
                  <button className="btn sm" type="button" disabled={busy} onClick={() => onEdit(row)}>
                    Sửa
                  </button>
                  <button
                    className="btn sm"
                    type="button"
                    disabled={busy || row.productCount > 0}
                    title={row.productCount > 0 ? `Còn ${row.productCount} sản phẩm, không xóa được` : undefined}
                    onClick={() => onDelete(row)}
                  >
                    Xóa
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

export default function AdminCatalogPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = searchParams.get("tab") === "occasions" ? "occasions" : "categories";
  const cfg = KINDS[tab];

  // Danh sách mỗi tab: null = đang tải
  const [lists, setLists] = useState({ categories: null, occasions: null });
  const [loadErrors, setLoadErrors] = useState({ categories: "", occasions: "" });
  // Thông báo phía trên bảng: { kind, type: "info" | "alert", text }
  const [notice, setNotice] = useState(null);
  // Form đang mở: { kind, mode, id, originalName, originalSlug, values, errors, alert }
  const [form, setForm] = useState(null);
  const [saving, setSaving] = useState(false);
  const [deletingId, setDeletingId] = useState(null);

  const load = useCallback(async (kind) => {
    setLoadErrors((prev) => ({ ...prev, [kind]: "" }));
    try {
      const data = await api.get(KINDS[kind].path);
      setLists((prev) => ({ ...prev, [kind]: data }));
    } catch (error) {
      setLists((prev) => ({ ...prev, [kind]: null }));
      setLoadErrors((prev) => ({ ...prev, [kind]: error?.message || "Không tải được dữ liệu" }));
    }
  }, []);

  // Tải cả 2 danh sách để tab nào cũng có số lượng
  useEffect(() => {
    load("categories");
    load("occasions");
  }, [load]);

  const changeTab = (next) => {
    if (next === tab) return;
    setSearchParams(next === "occasions" ? { tab: "occasions" } : {});
    setForm(null);
    setNotice(null);
  };

  const retry = () => {
    setLists((prev) => ({ ...prev, [tab]: null }));
    load(tab);
  };

  const openAdd = () => {
    setNotice(null);
    setForm({ kind: tab, mode: "add", values: { ...EMPTY_VALUES }, errors: {}, alert: "" });
  };

  const openEdit = (row) => {
    setNotice(null);
    setForm({
      kind: tab,
      mode: "edit",
      id: row.id,
      originalName: row.name,
      originalSlug: row.slug,
      values: {
        name: row.name ?? "",
        slug: row.slug ?? "",
        description: row.description ?? "",
        iconUrl: row.iconUrl ?? "",
        sortOrder: row.sortOrder == null ? "" : String(row.sortOrder),
      },
      errors: {},
      alert: "",
    });
  };

  // Gõ lại ô nào thì xóa lỗi của ô đó
  const changeField = (name, value) => {
    setForm((prev) => ({
      ...prev,
      values: { ...prev.values, [name]: value },
      errors: { ...prev.errors, [name]: "" },
      alert: "",
    }));
  };

  const submit = async (event) => {
    event.preventDefault();
    if (saving || !form) return;

    const errors = validate(form.values, cfg.hasIcon);
    if (Object.keys(errors).length > 0) {
      setForm((prev) => ({ ...prev, errors, alert: "" }));
      return;
    }

    setSaving(true);
    try {
      const body = toBody(form.values, cfg.hasIcon);
      if (form.mode === "add") await api.post(cfg.path, body);
      else await api.put(`${cfg.path}/${form.id}`, body);
      setForm(null);
      setNotice({ kind: tab, type: "info", text: "Đã lưu" });
      load(tab);
    } catch (error) {
      if (error?.code === "SLUG_EXISTS") {
        setForm((prev) => ({ ...prev, errors: { ...prev.errors, slug: error.message } }));
      } else {
        setForm((prev) => ({ ...prev, alert: error?.message || "Không lưu được, vui lòng thử lại" }));
      }
    } finally {
      setSaving(false);
    }
  };

  const remove = async (row) => {
    if (!window.confirm(`Xóa ${cfg.noun} ${row.name}?`)) return;
    setNotice(null);
    setDeletingId(row.id);
    try {
      await api.del(`${cfg.path}/${row.id}`);
      if (form?.id === row.id) setForm(null);
      setNotice({ kind: tab, type: "info", text: "Đã xóa" });
      load(tab);
    } catch (error) {
      // CATEGORY_IN_USE, OCCASION_IN_USE, NOT_FOUND... đều hiện message của backend
      setNotice({ kind: tab, type: "alert", text: error?.message || "Không xóa được, vui lòng thử lại" });
    } finally {
      setDeletingId(null);
    }
  };

  const rows = lists[tab];
  const loadError = loadErrors[tab];
  const openForm = form?.kind === tab ? form : null;
  const shownNotice = notice?.kind === tab ? notice : null;

  return (
    <>
      <div className="ph">
        <h1>Danh mục &amp; dịp sử dụng</h1>
      </div>

      <div className="tabs" role="tablist">
        {Object.entries(KINDS).map(([key, k]) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={tab === key}
            className={tab === key ? "tab on" : "tab"}
            onClick={() => changeTab(key)}
          >
            {k.tabLabel}
            {lists[key] && <span className="c">{lists[key].length}</span>}
          </button>
        ))}
      </div>

      <div className="cat-toolbar">
        <button className="btn pri sm" type="button" onClick={openAdd}>
          {tab === "categories" ? "Thêm danh mục" : "Thêm dịp"}
        </button>
      </div>

      {openForm && (
        <CatalogForm
          kind={tab}
          form={openForm}
          saving={saving}
          onChange={changeField}
          onSubmit={submit}
          onCancel={() => setForm(null)}
        />
      )}

      {shownNotice && (
        <div
          className={shownNotice.type === "info" ? "form-info cat-notice" : "form-alert cat-notice"}
          role={shownNotice.type === "info" ? "status" : "alert"}
        >
          {shownNotice.text}
        </div>
      )}

      <div className="card">
        {loadError ? (
          <div className="cat-load-error">
            <div className="form-alert" role="alert">
              {loadError}
            </div>
            <button className="btn sm" type="button" onClick={retry}>
              Thử lại
            </button>
          </div>
        ) : rows === null ? (
          <p className="cat-empty">Đang tải...</p>
        ) : (
          <CatalogTable
            kind={tab}
            rows={rows}
            busy={deletingId !== null || saving}
            onEdit={openEdit}
            onDelete={remove}
          />
        )}
      </div>
    </>
  );
}
