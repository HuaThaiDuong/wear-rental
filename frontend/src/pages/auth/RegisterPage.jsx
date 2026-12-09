import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import {
  normalizePhone,
  validateConfirm,
  validateEmail,
  validateFullName,
  validateNewPassword,
  validatePhone,
} from "../../utils/validators.js";
import "../../styles/forms.css";

const INITIAL_VALUES = {
  fullName: "",
  email: "",
  phone: "",
  password: "",
  confirmPassword: "",
};

function validateField(name, values) {
  if (name === "fullName") return validateFullName(values.fullName);
  if (name === "email") return validateEmail(values.email);
  if (name === "phone") return validatePhone(values.phone);
  if (name === "password") return validateNewPassword(values.password);
  if (name === "confirmPassword") {
    return validateConfirm(values.confirmPassword, values.password);
  }
  return "";
}

function apiErrorMessage(error) {
  if (error?.code === "NETWORK_ERROR") {
    return "Không kết nối được máy chủ, vui lòng thử lại";
  }
  return error?.message || "Không thể đăng ký. Vui lòng thử lại.";
}

export default function RegisterPage() {
  const navigate = useNavigate();
  const { login } = useAuth();
  const [values, setValues] = useState(INITIAL_VALUES);
  const [errors, setErrors] = useState({});
  const [dirty, setDirty] = useState({});
  const [touched, setTouched] = useState({});
  const [alert, setAlert] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const updateField = (name, value) => {
    const nextValues = { ...values, [name]: value };
    setValues(nextValues);
    setDirty((current) => ({ ...current, [name]: true }));
    setErrors((current) => ({
      ...current,
      [name]: dirty[name] || touched[name] ? validateField(name, nextValues) : "",
      ...(name === "password" && (dirty.confirmPassword || touched.confirmPassword)
        ? { confirmPassword: validateField("confirmPassword", nextValues) }
        : {}),
    }));
    setAlert("");
  };

  const handleBlur = (name) => {
    if (!dirty[name]) return;
    setTouched((current) => ({ ...current, [name]: true }));
    setErrors((current) => ({ ...current, [name]: validateField(name, values) }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting) return;
    setAlert("");

    const nextErrors = Object.fromEntries(
      Object.keys(INITIAL_VALUES).map((name) => [name, validateField(name, values)]),
    );
    setErrors(nextErrors);
    setTouched(Object.fromEntries(Object.keys(INITIAL_VALUES).map((name) => [name, true])));
    if (Object.values(nextErrors).some(Boolean)) return;

    setIsSubmitting(true);
    try {
      const response = await api.post("/auth/register", {
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        phone: normalizePhone(values.phone),
        password: values.password,
      });
      login(response);
      navigate("/", { replace: true });
    } catch (error) {
      if (error?.code === "EMAIL_EXISTS") {
        setErrors((current) => ({
          ...current,
          email: error.message || "Email này đã được đăng ký",
        }));
        setTouched((current) => ({ ...current, email: true }));
      } else {
        setAlert(apiErrorMessage(error));
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <main className="container flow-page">
      <form
        className="flow-card flow-form"
        aria-labelledby="register-title"
        noValidate
        onSubmit={handleSubmit}
      >
        <span className="flow-kicker">TÀI KHOẢN</span>
        <h1 id="register-title">Tạo tài khoản</h1>
        <p>Đăng ký để đặt thuê và theo dõi các đơn hàng của bạn.</p>

        {alert && <div className="form-alert" role="alert">{alert}</div>}

        <label htmlFor="register-full-name">Họ và tên</label>
        <input
          id="register-full-name"
          type="text"
          autoComplete="name"
          value={values.fullName}
          onChange={(event) => updateField("fullName", event.target.value)}
          onBlur={() => handleBlur("fullName")}
          aria-invalid={Boolean(errors.fullName)}
          aria-describedby={errors.fullName ? "register-full-name-error" : undefined}
          required
        />
        {errors.fullName && (
          <span id="register-full-name-error" className="field-error" role="alert">
            {errors.fullName}
          </span>
        )}

        <label htmlFor="register-email">Email</label>
        <input
          id="register-email"
          type="email"
          autoComplete="email"
          value={values.email}
          onChange={(event) => updateField("email", event.target.value)}
          onBlur={() => handleBlur("email")}
          aria-invalid={Boolean(errors.email)}
          aria-describedby={errors.email ? "register-email-error" : undefined}
          required
        />
        {errors.email && (
          <span id="register-email-error" className="field-error" role="alert">
            {errors.email}
          </span>
        )}

        <label htmlFor="register-phone">Số điện thoại</label>
        <input
          id="register-phone"
          type="tel"
          autoComplete="tel"
          inputMode="tel"
          value={values.phone}
          onChange={(event) => updateField("phone", event.target.value)}
          onBlur={() => handleBlur("phone")}
          aria-invalid={Boolean(errors.phone)}
          aria-describedby={errors.phone ? "register-phone-error" : undefined}
          required
        />
        {errors.phone && (
          <span id="register-phone-error" className="field-error" role="alert">
            {errors.phone}
          </span>
        )}

        <label htmlFor="register-password">Mật khẩu</label>
        <input
          id="register-password"
          type="password"
          autoComplete="new-password"
          value={values.password}
          onChange={(event) => updateField("password", event.target.value)}
          onBlur={() => handleBlur("password")}
          aria-invalid={Boolean(errors.password)}
          aria-describedby={errors.password ? "register-password-error" : "register-password-hint"}
          required
        />
        <small id="register-password-hint" className="form-hint">
          8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng.
        </small>
        {errors.password && (
          <span id="register-password-error" className="field-error" role="alert">
            {errors.password}
          </span>
        )}

        <label htmlFor="register-confirm-password">Nhập lại mật khẩu</label>
        <input
          id="register-confirm-password"
          type="password"
          autoComplete="new-password"
          value={values.confirmPassword}
          onChange={(event) => updateField("confirmPassword", event.target.value)}
          onBlur={() => handleBlur("confirmPassword")}
          aria-invalid={Boolean(errors.confirmPassword)}
          aria-describedby={errors.confirmPassword ? "register-confirm-password-error" : undefined}
          required
        />
        {errors.confirmPassword && (
          <span id="register-confirm-password-error" className="field-error" role="alert">
            {errors.confirmPassword}
          </span>
        )}

        <button className="btn-primary" type="submit" disabled={isSubmitting}>
          {isSubmitting ? "Đang xử lý..." : "Đăng ký"}
        </button>
        <div className="form-links">
          <Link className="flow-link" to="/login">Đã có tài khoản? Đăng nhập</Link>
        </div>
      </form>
    </main>
  );
}
