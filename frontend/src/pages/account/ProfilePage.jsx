import { useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import Modal from "../../components/Modal.jsx";
import {
  MEASUREMENTS,
  normalizePhone,
  validateAddress,
  validateFullName,
  validateMeasurement,
  validatePhone,
} from "../../utils/validators.js";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";

const PROFILE_FIELDS = ["fullName", "phone", "address", ...MEASUREMENTS.map(({ key }) => key)];

function valuesFromUser(user) {
  const measurements = Object.fromEntries(
    MEASUREMENTS.map(({ key }) => {
      const value = user?.measurements?.[key];
      return [key, value == null ? "" : String(value)];
    }),
  );

  return {
    email: user?.email ?? "",
    fullName: user?.fullName ?? "",
    phone: user?.phone ?? "",
    address: user?.address ?? "",
    ...measurements,
  };
}

function validateField(name, values) {
  if (name === "fullName") return validateFullName(values.fullName);
  if (name === "phone") return validatePhone(values.phone);
  if (name === "address") return validateAddress(values.address);
  return validateMeasurement(name, values[name]);
}

function apiErrorMessage(error) {
  if (error?.code === "NETWORK_ERROR") {
    return "Không kết nối được máy chủ, vui lòng thử lại";
  }
  return error?.message || "Không thể lưu hồ sơ. Vui lòng thử lại.";
}

function errorId(name) {
  return `profile-${name}-error`;
}

export default function ProfilePage() {
  const { user, setUser } = useAuth();
  const [values, setValues] = useState(() => valuesFromUser(user));
  const [errors, setErrors] = useState({});
  const [dirty, setDirty] = useState({});
  const [touched, setTouched] = useState({});
  const [alert, setAlert] = useState("");
  const [info, setInfo] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const updateField = (name, value) => {
    const nextValues = { ...values, [name]: value };
    setValues(nextValues);
    setAlert("");
    setInfo("");
    setDirty((previous) => ({ ...previous, [name]: true }));

    if (dirty[name] || touched[name]) {
      setErrors((previous) => ({ ...previous, [name]: validateField(name, nextValues) }));
    }
  };

  const handleBlur = (name) => {
    if (!dirty[name]) return;
    setTouched((previous) => ({ ...previous, [name]: true }));
    setErrors((previous) => ({ ...previous, [name]: validateField(name, values) }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting) return;
    setAlert("");
    setInfo("");

    const nextErrors = Object.fromEntries(
      PROFILE_FIELDS.map((name) => [name, validateField(name, values)]),
    );
    setErrors(nextErrors);
    setTouched(Object.fromEntries(PROFILE_FIELDS.map((name) => [name, true])));
    if (Object.values(nextErrors).some(Boolean)) return;

    const measurements = Object.fromEntries(
      MEASUREMENTS.map(({ key }) => [key, values[key].trim() === "" ? null : Number(values[key])]),
    );
    const payload = {
      fullName: values.fullName.trim(),
      phone: normalizePhone(values.phone),
      address: values.address.trim() || null,
      measurements,
    };

    setIsSubmitting(true);
    try {
      const updatedUser = await api.put("/me", payload);
      setUser(updatedUser);
      setValues(valuesFromUser(updatedUser));
      setErrors({});
      setDirty({});
      setTouched({});
      setInfo("Đã lưu hồ sơ");
    } catch (error) {
      setAlert(apiErrorMessage(error));
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <main className="container flow-page">
      <form className="flow-card flow-form" aria-labelledby="profile-title" noValidate onSubmit={handleSubmit}>
        <span className="flow-kicker">TÀI KHOẢN</span>
        <h1 id="profile-title">Hồ sơ cá nhân</h1>
        <p>Cập nhật thông tin liên hệ và số đo để tiện cho các lần thuê sau.</p>

        {alert && <div className="form-alert" role="alert">{alert}</div>}
        {info && <div className="form-info" role="status">{info}</div>}

          <h2 className="form-section-title">Thông tin</h2>
          <label htmlFor="profile-email">Email</label>
          <input
            id="profile-email"
            type="email"
            autoComplete="email"
            value={values.email}
            disabled
          />
          <small className="form-hint">Chưa hỗ trợ đổi email.</small>

          <label htmlFor="profile-full-name">Họ và tên</label>
          <input
            id="profile-full-name"
            type="text"
            autoComplete="name"
            maxLength={100}
            value={values.fullName}
            onChange={(event) => updateField("fullName", event.target.value)}
            onBlur={() => handleBlur("fullName")}
            aria-invalid={Boolean(errors.fullName)}
            aria-describedby={errors.fullName ? errorId("fullName") : undefined}
            required
          />
          {errors.fullName && <span id={errorId("fullName")} className="field-error" role="alert">{errors.fullName}</span>}

          <label htmlFor="profile-phone">Số điện thoại</label>
          <input
            id="profile-phone"
            type="tel"
            autoComplete="tel"
            value={values.phone}
            onChange={(event) => updateField("phone", event.target.value)}
            onBlur={() => handleBlur("phone")}
            aria-invalid={Boolean(errors.phone)}
            aria-describedby={errors.phone ? errorId("phone") : undefined}
            required
          />
          {errors.phone && <span id={errorId("phone")} className="field-error" role="alert">{errors.phone}</span>}

          <label htmlFor="profile-address">Địa chỉ</label>
          <input
            id="profile-address"
            type="text"
            autoComplete="street-address"
            maxLength={255}
            value={values.address}
            onChange={(event) => updateField("address", event.target.value)}
            onBlur={() => handleBlur("address")}
            aria-invalid={Boolean(errors.address)}
            aria-describedby={errors.address ? errorId("address") : undefined}
          />
          {errors.address && <span id={errorId("address")} className="field-error" role="alert">{errors.address}</span>}

          <h2 className="form-section-title">Số đo cơ thể</h2>
          <small className="form-hint">Không bắt buộc. Dùng để gợi ý size khi thuê đồ.</small>
          <div className="form-grid">
            {MEASUREMENTS.map(({ key, label, unit, min, max }) => (
              <div key={key}>
                <label htmlFor={`profile-${key}`}>{label}</label>
                <div className="input-with-unit">
                  <input
                    id={`profile-${key}`}
                    type="number"
                    step="1"
                    min={min}
                    max={max}
                    inputMode="numeric"
                    value={values[key]}
                    onChange={(event) => updateField(key, event.target.value)}
                    onBlur={() => handleBlur(key)}
                    aria-invalid={Boolean(errors[key])}
                    aria-describedby={errors[key] ? errorId(key) : undefined}
                  />
                  <span>{unit}</span>
                </div>
                {errors[key] && <span id={errorId(key)} className="field-error" role="alert">{errors[key]}</span>}
              </div>
            ))}
          </div>

          <button className="btn-primary" type="submit" disabled={isSubmitting}>
            {isSubmitting ? "Đang xử lý..." : "Lưu hồ sơ"}
          </button>
          <Link className="flow-link" to="/account/password">Đổi mật khẩu</Link>
          <LogoutAll />
      </form>
    </main>
  );
}

function LogoutAll() {
  const { logout } = useAuth();
  const [open, setOpen] = useState(false);
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  const confirm = async () => {
    if (sending) return;
    setError("");
    setSending(true);
    try {
      await api.post("/me/logout-all");
      logout("/login?reason=logout-all");
    } catch (err) {
      setError(err.message);
      setSending(false);
    }
  };

  return (
    <>
      <button type="button" className="flow-link" style={{ alignSelf: "flex-start" }} onClick={() => { setError(""); setOpen(true); }}>
        Đăng xuất khỏi mọi thiết bị
      </button>
      <Modal
        open={open}
        title="Đăng xuất khỏi mọi thiết bị"
        onClose={() => !sending && setOpen(false)}
        footer={
          <>
            <button type="button" className="rental-btn" disabled={sending} onClick={() => setOpen(false)}>Không</button>
            <button type="button" className="rental-btn rental-btn--danger" disabled={sending} onClick={confirm}>
              {sending ? "Đang đăng xuất..." : "Đăng xuất tất cả"}
            </button>
          </>
        }
      >
        <p>Mọi điện thoại, máy tính đang đăng nhập tài khoản này, kể cả thiết bị bạn đang dùng, sẽ phải đăng nhập lại.</p>
        {error && <div className="form-alert" role="alert">{error}</div>}
      </Modal>
    </>
  );
}
