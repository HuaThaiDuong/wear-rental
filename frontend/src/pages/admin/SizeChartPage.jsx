import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { SIZES } from "../../utils/catalog.js";
import "../../styles/forms.css";
import "../../styles/size-chart.css";

const COLUMNS = [
  { key: "heightCm", label: "Chiều cao (cm)" },
  { key: "weightKg", label: "Cân nặng (kg)" },
  { key: "bustCm", label: "Ngực (cm)" },
  { key: "waistCm", label: "Eo (cm)" },
  { key: "hipCm", label: "Mông (cm)" },
];

const VALID = /^\d{2,3}([–-]\d{2,3})?$/;
const INVALID_MSG = "Số đo dạng 84 hoặc 84–87";
const MAX_NOTE = 500;

function isValidCell(value) {
  const clean = value.replace(/\s/g, "");
  return (
    clean === "" ||
    (VALID.test(clean) &&
      (() => {
        const [from, to] = clean.split(/[–-]/).map(Number);
        return to === undefined || from <= to;
      })())
  );
}

function emptyDraft() {
  const rows = {};
  for (const s of SIZES) {
    rows[s.value] = {
      heightCm: "",
      weightKg: "",
      bustCm: "",
      waistCm: "",
      hipCm: "",
    };
  }
  return { note: "", rows };
}

function draftFromChart(chart) {
  const draft = emptyDraft();
  draft.note = chart?.note ?? "";
  for (const r of chart?.rows ?? []) {
    if (!draft.rows[r.size]) continue;
    for (const c of COLUMNS) {
      draft.rows[r.size][c.key] = r[c.key] ?? "";
    }
  }
  return draft;
}

function serializeDraft(draft) {
  return JSON.stringify({
    note: draft.note.trim(),
    rows: SIZES.map((s) =>
      COLUMNS.map((c) => draft.rows[s.value][c.key].replace(/\s/g, ""))
    ),
  });
}

function cellKey(size, colKey) {
  return `${size}.${colKey}`;
}

function validateDraft(draft) {
  const errors = {};
  for (const s of SIZES) {
    for (const c of COLUMNS) {
      const value = draft.rows[s.value][c.key];
      if (!isValidCell(value)) {
        errors[cellKey(s.value, c.key)] = INVALID_MSG;
      }
    }
  }
  return errors;
}

function toRequestBody(draft) {
  const rows = [];
  for (const s of SIZES) {
    const raw = draft.rows[s.value];
    const hasAny = COLUMNS.some((c) => raw[c.key].replace(/\s/g, "") !== "");
    if (!hasAny) continue;
    const row = { size: s.value };
    for (const c of COLUMNS) {
      const clean = raw[c.key].replace(/\s/g, "");
      row[c.key] = clean === "" ? null : clean;
    }
    rows.push(row);
  }
  const note = draft.note.trim();
  return { note: note === "" ? null : note, rows };
}

export default function SizeChartPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [categories, setCategories] = useState(null);
  const [catError, setCatError] = useState("");
  const [catRetryKey, setCatRetryKey] = useState(0);

  const [draft, setDraft] = useState(emptyDraft);
  const [snapshot, setSnapshot] = useState(() => serializeDraft(emptyDraft()));
  const [chartLoading, setChartLoading] = useState(false);
  const [chartError, setChartError] = useState("");
  const [chartRetryKey, setChartRetryKey] = useState(0);

  const [cellErrors, setCellErrors] = useState({});
  const [saveError, setSaveError] = useState("");
  const [notice, setNotice] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let ignore = false;
    setCategories(null);
    setCatError("");
    api
      .get("/categories")
      .then((res) => {
        if (!ignore) setCategories(Array.isArray(res) ? res : []);
      })
      .catch((err) => {
        if (!ignore) setCatError(err?.message || "Không tải được danh sách danh mục");
      });
    return () => {
      ignore = true;
    };
  }, [catRetryKey]);

  const urlSlug = searchParams.get("category");
  const selectedCategory = useMemo(() => {
    if (!categories || categories.length === 0) return null;
    return categories.find((c) => c.slug === urlSlug) ?? categories[0];
  }, [categories, urlSlug]);

  // Nếu URL chưa có ?category=... hoặc slug không hợp lệ, đồng bộ về danh mục mặc định
  useEffect(() => {
    if (selectedCategory && urlSlug !== selectedCategory.slug) {
      setSearchParams({ category: selectedCategory.slug }, { replace: true });
    }
  }, [selectedCategory, urlSlug, setSearchParams]);

  const applyChart = useCallback((chart) => {
    const next = draftFromChart(chart);
    setDraft(next);
    setSnapshot(serializeDraft(next));
    setCellErrors({});
  }, []);

  useEffect(() => {
    if (!selectedCategory) return;
    let ignore = false;
    setChartLoading(true);
    setChartError("");
    setSaveError("");
    setNotice("");
    setCellErrors({});
    api
      .get(`/categories/${encodeURIComponent(selectedCategory.slug)}/size-chart`)
      .then((data) => {
        if (ignore) return;
        applyChart(data);
        setChartLoading(false);
      })
      .catch((err) => {
        if (ignore) return;
        setChartError(err?.message || "Không tải được bảng size");
        setChartLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [selectedCategory, chartRetryKey, applyChart]);

  const dirty = serializeDraft(draft) !== snapshot;

  const handleCategoryChange = (e) => {
    const nextSlug = e.target.value;
    if (!selectedCategory || nextSlug === selectedCategory.slug) return;
    if (dirty && !window.confirm("Bỏ các thay đổi chưa lưu?")) return;
    setNotice("");
    setSaveError("");
    setSearchParams({ category: nextSlug });
  };

  const handleCellChange = (size, colKey, value) => {
    setDraft((prev) => ({
      ...prev,
      rows: {
        ...prev.rows,
        [size]: { ...prev.rows[size], [colKey]: value },
      },
    }));
    setNotice("");
    setSaveError("");
    const key = cellKey(size, colKey);
    setCellErrors((prev) => {
      const valid = isValidCell(value);
      if (valid && !prev[key]) return prev;
      if (!valid && prev[key] === INVALID_MSG) return prev;
      const next = { ...prev };
      if (valid) delete next[key];
      else next[key] = INVALID_MSG;
      return next;
    });
  };

  const handleNoteChange = (e) => {
    const value = e.target.value.slice(0, MAX_NOTE);
    setDraft((prev) => ({ ...prev, note: value }));
    setNotice("");
    setSaveError("");
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!selectedCategory || !dirty || saving || chartLoading) return;

    const errors = validateDraft(draft);
    if (Object.keys(errors).length > 0) {
      setCellErrors(errors);
      setNotice("");
      setSaveError("");
      return;
    }

    setSaving(true);
    setSaveError("");
    setNotice("");
    try {
      const updated = await api.put(
        `/admin/categories/${selectedCategory.id}/size-chart`,
        toRequestBody(draft)
      );
      applyChart(updated);
      setNotice("Đã lưu bảng size");
    } catch (err) {
      setSaveError(err?.message || "Không lưu được bảng size");
    } finally {
      setSaving(false);
    }
  };

  if (catError) {
    return (
      <div className="sc-page">
        <div className="ph">
          <h1>Bảng size</h1>
        </div>
        <div className="card sc-load-error">
          <div className="form-alert" role="alert">
            {catError}
          </div>
          <button
            type="button"
            className="btn sm"
            onClick={() => setCatRetryKey((k) => k + 1)}
          >
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  if (categories === null) {
    return (
      <div className="sc-page">
        <div className="ph">
          <h1>Bảng size</h1>
        </div>
        <div className="card">
          <p className="sc-empty" role="status">
            Đang tải...
          </p>
        </div>
      </div>
    );
  }

  if (categories.length === 0) {
    return (
      <div className="sc-page">
        <div className="ph">
          <h1>Bảng size</h1>
        </div>
        <div className="card">
          <p className="sc-empty">Chưa có danh mục nào.</p>
        </div>
      </div>
    );
  }

  return (
    <div className="sc-page">
      <div className="ph">
        <h1>Bảng size</h1>
      </div>

      <div className="card">
        <div className="card__body sc-toolbar">
          <label htmlFor="sc-category">Danh mục</label>
          <select
            id="sc-category"
            className="inp sc-select"
            value={selectedCategory?.slug ?? ""}
            disabled={saving}
            onChange={handleCategoryChange}
          >
            {categories.map((c) => (
              <option key={c.id} value={c.slug}>
                {c.name}
              </option>
            ))}
          </select>
        </div>
      </div>

      {notice && (
        <div className="form-info" role="status">
          {notice}
        </div>
      )}
      {saveError && (
        <div className="form-alert" role="alert">
          {saveError}
        </div>
      )}

      <div className="card">
        {chartError ? (
          <div className="sc-load-error">
            <div className="form-alert" role="alert">
              {chartError}
            </div>
            <button
              type="button"
              className="btn sm"
              onClick={() => setChartRetryKey((k) => k + 1)}
            >
              Thử lại
            </button>
          </div>
        ) : chartLoading ? (
          <p className="sc-empty" role="status">
            Đang tải...
          </p>
        ) : (
          <form className="card__body" noValidate onSubmit={handleSubmit}>
            <div className="sc-scroll">
              <table className="t sc-table">
                <thead>
                  <tr>
                    <th scope="col">Size</th>
                    {COLUMNS.map((c) => (
                      <th scope="col" key={c.key}>
                        {c.label}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {SIZES.map((s) => (
                    <tr key={s.value}>
                      <th scope="row">{s.label}</th>
                      {COLUMNS.map((c) => {
                        const key = cellKey(s.value, c.key);
                        const err = cellErrors[key];
                        const inputId = `sc-${s.value}-${c.key}`;
                        return (
                          <td className="sc-cell" key={c.key}>
                            <input
                              id={inputId}
                              type="text"
                              className="inp"
                              aria-label={`${s.label} – ${c.label}`}
                              aria-invalid={Boolean(err)}
                              aria-describedby={err ? `${inputId}-err` : undefined}
                              placeholder="vd 84–87"
                              value={draft.rows[s.value][c.key]}
                              disabled={saving}
                              onChange={(e) =>
                                handleCellChange(s.value, c.key, e.target.value)
                              }
                            />
                            {err && (
                              <span
                                id={`${inputId}-err`}
                                className="field-error"
                                role="alert"
                              >
                                {err}
                              </span>
                            )}
                          </td>
                        );
                      })}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="sc-note">
              <label htmlFor="sc-note-input">Lưu ý</label>
              <textarea
                id="sc-note-input"
                maxLength={MAX_NOTE}
                placeholder="Ghi chú hướng dẫn chọn size cho danh mục này..."
                value={draft.note}
                disabled={saving}
                onChange={handleNoteChange}
              />
              <div className="sc-note__foot">
                <span className="form-hint">
                  Số đo nhập dạng 84 hoặc 84–87. Bỏ trống cả dòng sẽ xóa size đó khi lưu.
                </span>
                <span>
                  {draft.note.length}/{MAX_NOTE}
                </span>
              </div>
            </div>

            <div className="sc-actions">
              <button
                type="submit"
                className="btn pri"
                disabled={!dirty || saving}
              >
                {saving ? "Đang lưu..." : "Lưu"}
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}
