import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import ImageUrlsField from "../../components/staff/ImageUrlsField.jsx";
import ProductItemsTable from "../../components/staff/ProductItemsTable.jsx";
import { PRODUCT_STATUS, slugify } from "../../utils/catalog.js";
import { formatVND } from "../../utils/format.js";
import "../../styles/forms.css";
import "../../styles/staff-product-form.css";

const EMPTY_FORM = {
  name: "",
  slug: "",
  description: "",
  categoryId: "",
  pricePerDay: "",
  depositAmount: "",
  status: "HIDDEN",
  occasionIds: [],
  imageUrls: [],
};

function formFromDetail(detail) {
  return {
    name: detail.name ?? "",
    slug: detail.slug ?? "",
    description: detail.description ?? "",
    categoryId: detail.categoryId == null ? "" : String(detail.categoryId),
    pricePerDay: detail.pricePerDay == null ? "" : String(detail.pricePerDay),
    depositAmount: detail.depositAmount == null ? "" : String(detail.depositAmount),
    status: detail.status ?? "HIDDEN",
    occasionIds: Array.isArray(detail.occasionIds) ? detail.occasionIds.map(Number) : [],
    imageUrls: Array.isArray(detail.imageUrls) ? detail.imageUrls : [],
  };
}

function validateMoney(value, minimum, maximum, message) {
  if (value === "") return "Trường này là bắt buộc";
  const amount = Number(value);
  if (!Number.isFinite(amount) || !Number.isInteger(amount) ||
      amount < minimum || amount > maximum || amount % 1000 !== 0) {
    return message;
  }
  return "";
}

// Bỏ dòng trống; trả { urls, error }. Số thứ tự trong lỗi theo dòng đang hiện trong ô ảnh.
function cleanImageUrls(rawUrls) {
  const urls = [];
  for (const [index, raw] of rawUrls.entries()) {
    const url = raw.trim();
    if (!url) continue;
    if (!/^https?:\/\/.+/.test(url)) {
      return { urls, error: `Link ảnh ${index + 1} phải bắt đầu bằng http:// hoặc https://` };
    }
    if (url.length > 500) return { urls, error: `Link ảnh ${index + 1} tối đa 500 ký tự` };
    urls.push(url);
  }
  if (urls.length > 8) return { urls, error: "Tối đa 8 link ảnh" };
  return { urls, error: "" };
}

function validateForm(form) {
  const errors = {};
  const name = form.name.trim();
  const slug = form.slug.trim();

  if (name.length < 3 || name.length > 150) {
    errors.name = "Tên sản phẩm từ 3 đến 150 ký tự";
  }
  if (slug.length > 160 || (slug !== "" &&
      (!/^[a-z0-9]+(-[a-z0-9]+)*$/.test(slug) || slug === "search"))) {
    errors.slug = "Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang";
  }
  if (!form.categoryId) errors.categoryId = "Vui lòng chọn danh mục";
  const priceError = validateMoney(
    form.pricePerDay,
    10000,
    50000000,
    "Giá thuê từ 10.000đ đến 50.000.000đ, làm tròn nghìn",
  );
  if (priceError) errors.pricePerDay = priceError;
  const depositError = validateMoney(
    form.depositAmount,
    0,
    200000000,
    "Tiền cọc từ 0 đến 200.000.000đ, làm tròn nghìn",
  );
  if (depositError) errors.depositAmount = depositError;
  if (form.description.length > 2000) errors.description = "Mô tả tối đa 2000 ký tự";
  if (!["ACTIVE", "HIDDEN"].includes(form.status)) errors.status = "Trạng thái không hợp lệ";
  if (form.occasionIds.length > 10) errors.occasionIds = "Tối đa 10 dịp sử dụng";
  const { error: imageError } = cleanImageUrls(form.imageUrls);
  if (imageError) errors.imageUrls = imageError;
  return errors;
}

function amountLabel(value) {
  if (value === "" || !Number.isFinite(Number(value))) return "";
  return formatVND(Number(value));
}

function displayError(error, fallback) {
  return error?.message || fallback;
}

export default function StaffProductFormPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const isEditing = Boolean(id);
  const [form, setForm] = useState(EMPTY_FORM);
  const [detail, setDetail] = useState(null);
  const [categories, setCategories] = useState([]);
  const [occasions, setOccasions] = useState([]);
  const [occasionLoadError, setOccasionLoadError] = useState("");
  const [errors, setErrors] = useState({});
  const [alert, setAlert] = useState("");
  const [info, setInfo] = useState("");
  const [isLoading, setIsLoading] = useState(Boolean(id));
  const [isSaving, setIsSaving] = useState(false);
  const [isNotFound, setIsNotFound] = useState(false);
  const [categoryLoadError, setCategoryLoadError] = useState("");

  useEffect(() => {
    let active = true;

    setForm(EMPTY_FORM);
    setDetail(null);
    setErrors({});
    setAlert("");
    setInfo(location.state?.created
      ? "Đã tạo sản phẩm. Thêm bộ đồ bên dưới rồi chuyển sang Đang bán."
      : "");
    setIsLoading(Boolean(id));
    setIsNotFound(false);
    setCategoryLoadError("");
    setOccasionLoadError("");

    const requests = [
      api.get("/categories"),
      api.get("/occasions"),
      ...(id ? [api.get(`/staff/products/${id}`)] : []),
    ];

    Promise.allSettled(requests).then(([categoryResult, occasionResult, detailResult]) => {
      if (!active) return;

      if (categoryResult.status === "fulfilled") {
        setCategories(Array.isArray(categoryResult.value) ? categoryResult.value : []);
      } else {
        setCategoryLoadError(displayError(categoryResult.reason, "Không tải được danh mục"));
      }

      // Lỗi tải dịp: ẩn nhóm dịp; trang sửa vẫn gửi lại occasionIds đang có nên không mất dịp cũ.
      if (occasionResult.status === "fulfilled" && Array.isArray(occasionResult.value)) {
        setOccasions(occasionResult.value);
      } else {
        setOccasions([]);
        setOccasionLoadError(displayError(occasionResult.reason, "Dữ liệu không hợp lệ"));
      }

      if (id) {
        if (detailResult.status === "fulfilled") {
          setDetail(detailResult.value);
          setForm(formFromDetail(detailResult.value));
        } else if (detailResult.reason?.status === 404 || detailResult.reason?.code === "NOT_FOUND") {
          setIsNotFound(true);
        } else {
          setAlert(displayError(detailResult.reason, "Không tải được sản phẩm"));
        }
        setIsLoading(false);
      }
    });

    return () => {
      active = false;
    };
  }, [id, location.state?.created]);

  const updateField = (field, value) => {
    setForm((current) => ({ ...current, [field]: value }));
    setErrors((current) => ({ ...current, [field]: "" }));
    setAlert("");
    setInfo("");
  };

  const toggleOccasion = (occasionId) => {
    const selected = form.occasionIds.includes(occasionId);
    const nextIds = selected
      ? form.occasionIds.filter((value) => value !== occasionId)
      : [...form.occasionIds, occasionId];

    if (nextIds.length > 10) {
      setErrors((current) => ({ ...current, occasionIds: "Tối đa 10 dịp sử dụng" }));
      return;
    }
    updateField("occasionIds", nextIds);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSaving) return;

    const nextErrors = validateForm(form);
    setErrors(nextErrors);
    setAlert("");
    setInfo("");
    if (Object.values(nextErrors).some(Boolean)) return;

    const payload = {
      name: form.name.trim(),
      slug: form.slug.trim() || null,
      description: form.description.trim(),
      categoryId: Number(form.categoryId),
      pricePerDay: Number(form.pricePerDay),
      depositAmount: Number(form.depositAmount),
      status: form.status,
      occasionIds: [...new Set(form.occasionIds.map(Number))],
      imageUrls: cleanImageUrls(form.imageUrls).urls,
    };

    setIsSaving(true);
    try {
      if (isEditing) {
        const saved = await api.put(`/staff/products/${id}`, payload);
        setDetail(saved);
        setForm(formFromDetail(saved));
        setInfo("Đã lưu");
      } else {
        const created = await api.post("/staff/products", payload);
        navigate(`/staff/products/${created.id}/edit`, {
          replace: true,
          state: { created: true },
        });
      }
    } catch (error) {
      if (error?.code === "SLUG_EXISTS") {
        setErrors((current) => ({ ...current, slug: error.message || "Slug này đã được dùng" }));
      } else {
        setAlert(displayError(error, "Không thể lưu sản phẩm. Vui lòng thử lại."));
      }
    } finally {
      setIsSaving(false);
    }
  };

  const goBack = () => {
    const historyIndex = window.history.state?.idx;
    if (Number.isInteger(historyIndex) && historyIndex > 0) navigate(-1);
    else navigate("/staff/products");
  };

  const slugChanged = Boolean(detail) && form.slug.trim() !== "" && form.slug.trim() !== detail.slug;

  if (isLoading) {
    return <div className="state"><b>Đang tải...</b></div>;
  }

  if (isNotFound) {
    return (
      <section className="state">
        <b>Không tìm thấy sản phẩm</b>
        <p>Sản phẩm có thể đã bị xóa hoặc đường dẫn không chính xác.</p>
        <Link className="btn pri" to="/staff/products">Quay lại danh sách</Link>
      </section>
    );
  }

  return (
    <div className="staff-product-page">
      <div className="ph staff-product-page__heading">
        <div>
          <h1>{isEditing ? "Sửa sản phẩm" : "Thêm sản phẩm"}</h1>
          <p>{isEditing ? "Cập nhật thông tin sản phẩm trong kho." : "Tạo sản phẩm mới cho cửa hàng."}</p>
        </div>
        <button type="button" className="btn" onClick={goBack}>Quay lại danh sách</button>
      </div>

      <form className="card staff-product-form" noValidate onSubmit={handleSubmit}>
        <div className="cardh"><h2>Thông tin sản phẩm</h2></div>
        <div className="card__body staff-product-form__body">
          {alert && <div className="form-alert" role="alert">{alert}</div>}
          {info && <div className="form-info" role="status">{info}</div>}
          {categoryLoadError && (
            <div className="form-alert" role="alert">
              Không tải được danh mục: {categoryLoadError}
            </div>
          )}
          {occasionLoadError && (
            <div className="form-alert" role="alert">
              Không tải được dịp sử dụng: {occasionLoadError}
            </div>
          )}

          <div className="staff-product-form__grid">
            <div className="staff-product-form__field staff-product-form__field--wide">
              <label htmlFor="product-name">Tên sản phẩm <span aria-hidden="true">*</span></label>
              <input
                id="product-name"
                className="inp"
                type="text"
                maxLength={150}
                value={form.name}
                onChange={(event) => updateField("name", event.target.value)}
                aria-invalid={Boolean(errors.name)}
                aria-describedby={errors.name ? "product-name-error" : undefined}
                required
              />
              {errors.name && <span id="product-name-error" className="field-error" role="alert">{errors.name}</span>}
            </div>

            <div className="staff-product-form__field staff-product-form__field--wide">
              <label htmlFor="product-slug">Slug <span className="staff-product-form__optional">(không bắt buộc)</span></label>
              <input
                id="product-slug"
                className="inp"
                type="text"
                maxLength={160}
                value={form.slug}
                onChange={(event) => updateField("slug", event.target.value)}
                aria-invalid={Boolean(errors.slug)}
                aria-describedby={[
                  errors.slug ? "product-slug-error" : "product-slug-hint",
                  slugChanged && "product-slug-warning",
                ].filter(Boolean).join(" ")}
              />
              {errors.slug
                ? <span id="product-slug-error" className="field-error" role="alert">{errors.slug}</span>
                : <span id="product-slug-hint" className="form-hint">
                    {isEditing
                      ? "Để trống sẽ giữ slug hiện tại."
                      : <>Để trống sẽ tự tạo: <strong>{slugify(form.name) || "slug-san-pham"}</strong></>}
                  </span>}
              {slugChanged && (
                <span id="product-slug-warning" className="staff-product-form__warning" role="status">
                  Đổi slug sẽ làm hỏng link cũ tới sản phẩm này
                </span>
              )}
            </div>

            <div className="staff-product-form__field staff-product-form__field--wide">
              <label htmlFor="product-category">Danh mục <span aria-hidden="true">*</span></label>
              <select
                id="product-category"
                className="inp"
                value={form.categoryId}
                onChange={(event) => updateField("categoryId", event.target.value)}
                aria-invalid={Boolean(errors.categoryId)}
                aria-describedby={errors.categoryId ? "product-category-error" : undefined}
                required
              >
                <option value="">Chọn danh mục</option>
                {categories.map((category) => (
                  <option key={category.id} value={category.id}>{category.name}</option>
                ))}
              </select>
              {errors.categoryId && <span id="product-category-error" className="field-error" role="alert">{errors.categoryId}</span>}
            </div>

            <div className="staff-product-form__field">
              <label htmlFor="product-price">Giá thuê/ngày <span aria-hidden="true">*</span></label>
              <div className="staff-product-form__money">
                <input
                  id="product-price"
                  className="inp"
                  type="number"
                  min="10000"
                  max="50000000"
                  step="1000"
                  inputMode="numeric"
                  value={form.pricePerDay}
                  onChange={(event) => updateField("pricePerDay", event.target.value)}
                  aria-invalid={Boolean(errors.pricePerDay)}
                  aria-describedby={errors.pricePerDay ? "product-price-error" : "product-price-formatted"}
                  required
                />
                <span id="product-price-formatted" className="num">{amountLabel(form.pricePerDay)}</span>
              </div>
              {errors.pricePerDay && <span id="product-price-error" className="field-error" role="alert">{errors.pricePerDay}</span>}
            </div>

            <div className="staff-product-form__field">
              <label htmlFor="product-deposit">Tiền cọc <span aria-hidden="true">*</span></label>
              <div className="staff-product-form__money">
                <input
                  id="product-deposit"
                  className="inp"
                  type="number"
                  min="0"
                  max="200000000"
                  step="1000"
                  inputMode="numeric"
                  value={form.depositAmount}
                  onChange={(event) => updateField("depositAmount", event.target.value)}
                  aria-invalid={Boolean(errors.depositAmount)}
                  aria-describedby={errors.depositAmount ? "product-deposit-error" : "product-deposit-formatted"}
                  required
                />
                <span id="product-deposit-formatted" className="num">{amountLabel(form.depositAmount)}</span>
              </div>
              {errors.depositAmount && <span id="product-deposit-error" className="field-error" role="alert">{errors.depositAmount}</span>}
            </div>

            <div className="staff-product-form__field staff-product-form__field--wide">
              <label htmlFor="product-description">Mô tả</label>
              <textarea
                id="product-description"
                className="inp"
                rows={5}
                maxLength={2000}
                value={form.description}
                onChange={(event) => updateField("description", event.target.value)}
                aria-invalid={Boolean(errors.description)}
                aria-describedby={errors.description ? "product-description-error" : "product-description-count"}
              />
              <span className={errors.description ? "field-error" : "form-hint"} id={errors.description ? "product-description-error" : "product-description-count"}>
                {errors.description || `${form.description.length}/2000 ký tự`}
              </span>
            </div>

            {!occasionLoadError && (
              <fieldset className="staff-product-form__field staff-product-form__field--wide staff-product-form__occasions">
                <legend>Dịp sử dụng <span className="staff-product-form__optional">(không bắt buộc, tối đa 10)</span></legend>
                <div className="staff-product-form__occasion-grid">
                  {occasions.map((occasion) => (
                    <label className="staff-product-form__check" key={occasion.id}>
                      <input
                        type="checkbox"
                        checked={form.occasionIds.includes(Number(occasion.id))}
                        onChange={() => toggleOccasion(Number(occasion.id))}
                      />
                      <span>{occasion.name}</span>
                    </label>
                  ))}
                </div>
                {errors.occasionIds && <span className="field-error" role="alert">{errors.occasionIds}</span>}
              </fieldset>
            )}

            <fieldset className="staff-product-form__field staff-product-form__field--wide staff-product-form__images">
              <legend>Ảnh <span className="staff-product-form__optional">(không bắt buộc, tối đa 8, ảnh đầu là ảnh chính)</span></legend>
              <ImageUrlsField
                value={form.imageUrls}
                onChange={(urls) => updateField("imageUrls", urls)}
                max={8}
                error={errors.imageUrls}
              />
            </fieldset>

            <div className="staff-product-form__field staff-product-form__field--wide">
              <label htmlFor="product-status">Trạng thái</label>
              <select
                id="product-status"
                className="inp"
                value={form.status}
                onChange={(event) => updateField("status", event.target.value)}
                aria-invalid={Boolean(errors.status)}
                aria-describedby={errors.status ? "product-status-error" : undefined}
              >
                {Object.entries(PRODUCT_STATUS).map(([value, label]) => (
                  <option key={value} value={value}>{label}</option>
                ))}
              </select>
              {errors.status && <span id="product-status-error" className="field-error" role="alert">{errors.status}</span>}
              {!isEditing && <span className="form-hint">Sản phẩm mới mặc định ở trạng thái Đang ẩn.</span>}
            </div>
          </div>

          <div className="staff-product-form__actions">
            <button className="btn pri" type="submit" disabled={isSaving}>
              {isSaving ? "Đang lưu..." : "Lưu"}
            </button>
            <button className="btn" type="button" onClick={goBack} disabled={isSaving}>
              Quay lại danh sách
            </button>
          </div>
        </div>
      </form>

      {detail && (
        <ProductItemsTable
          productId={detail.id}
          items={detail.items ?? []}
          onItemsChange={(items) => setDetail((current) => ({ ...current, items }))}
        />
      )}
    </div>
  );
}
