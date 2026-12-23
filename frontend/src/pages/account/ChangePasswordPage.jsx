import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import { homePathFor } from "../../auth/redirect.js";
import { validateConfirm, validateNewPassword, validateRequiredPassword } from "../../utils/validators.js";
import "../../styles/forms.css";

const INITIAL_VALUES = { currentPassword: "", newPassword: "", confirmPassword: "" };

function validateField(name, values) {
  if (name === "currentPassword") return validateRequiredPassword(values.currentPassword);
  if (name === "newPassword") {
    const error = validateNewPassword(values.newPassword);
    if (error) return error;
    if (values.newPassword === values.currentPassword) {
      return "Mật khẩu mới phải khác mật khẩu hiện tại";
    }
    return "";
  }
  if (name === "confirmPassword") return validateConfirm(values.confirmPassword, values.newPassword);
  return "";
}

function apiErrorMessage(error) {
  if (error?.code === "NETWORK_ERROR") {
    return "Không kết nối được máy chủ, vui lòng thử lại";
  }
  return error?.message || "Không thể đổi mật khẩu. Vui lòng thử lại.";
}

export default function ChangePasswordPage() {
  const [values, setValues] = useState(INITIAL_VALUES);
  const [errors, setErrors] = useState({});
  const [dirty, setDirty] = useState({});
  const [touched, setTouched] = useState({});
  const [alert, setAlert] = useState("");
  const [info, setInfo] = useState("");
  const { user, login, logout } = useAuth();
  const navigate = useNavigate();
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
    if (name === "currentPassword" && (dirty.newPassword || touched.newPassword)) {
      setErrors((previous) => ({ ...previous, newPassword: validateField("newPassword", nextValues) }));
    }
    if (name === "newPassword" && (dirty.confirmPassword || touched.confirmPassword)) {
      setErrors((previous) => ({
        ...previous,
        confirmPassword: validateField("confirmPassword", nextValues),
      }));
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

    const nextErrors = {
      currentPassword: validateField("currentPassword", values),
      newPassword: validateField("newPassword", values),
      confirmPassword: validateField("confirmPassword", values),
    };
    setErrors(nextErrors);
    setTouched({ currentPassword: true, newPassword: true, confirmPassword: true });
    if (Object.values(nextErrors).some(Boolean)) return;

    setIsSubmitting(true);
    try {
      const response = await api.put("/me/password", {
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      });
      // Token cũ đã bị thu hồi, response mang token mới nên không phải đăng nhập lại
      login(response);
      if (user.mustChangePassword) {
        navigate(homePathFor(response.user.role), { replace: true });
        return;
      }
      setValues(INITIAL_VALUES);
      setDirty({});
      setTouched({});
      setInfo("Đã đổi mật khẩu. Các thiết bị khác phải đăng nhập lại bằng mật khẩu mới.");
    } catch (error) {
      if (error?.code === "WRONG_PASSWORD") {
        setErrors((previous) => ({ ...previous, currentPassword: error.message }));
      } else if (error?.code === "SAME_PASSWORD") {
        setErrors((previous) => ({ ...previous, newPassword: error.message }));
      } else {
        setAlert(apiErrorMessage(error));
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <main className="container flow-page">
      <form className="flow-card flow-form" aria-labelledby="change-password-title" noValidate onSubmit={handleSubmit}>
        <span className="flow-kicker">TÀI KHOẢN</span>
        <h1 id="change-password-title">Đổi mật khẩu</h1>
        <p>Nhập mật khẩu hiện tại và tạo mật khẩu mới cho tài khoản.</p>

        {user.mustChangePassword && (
          <div className="form-alert" role="status">Bạn đang dùng mật khẩu tạm, vui lòng đổi mật khẩu</div>
        )}
        {alert && <div className="form-alert" role="alert">{alert}</div>}
        {info && <div className="form-info" role="status">{info}</div>}

          <label htmlFor="current-password">Mật khẩu hiện tại</label>
          <input
            id="current-password"
            type="password"
            autoComplete="current-password"
            value={values.currentPassword}
            onChange={(event) => updateField("currentPassword", event.target.value)}
            onBlur={() => handleBlur("currentPassword")}
            aria-invalid={Boolean(errors.currentPassword)}
            aria-describedby={errors.currentPassword ? "current-password-error" : undefined}
            required
          />
          {errors.currentPassword && <span id="current-password-error" className="field-error" role="alert">{errors.currentPassword}</span>}

          <label htmlFor="new-password">Mật khẩu mới</label>
          <input
            id="new-password"
            type="password"
            autoComplete="new-password"
            value={values.newPassword}
            onChange={(event) => updateField("newPassword", event.target.value)}
            onBlur={() => handleBlur("newPassword")}
            aria-invalid={Boolean(errors.newPassword)}
            aria-describedby={errors.newPassword ? "new-password-error" : "new-password-hint"}
            required
          />
          <small id="new-password-hint" className="form-hint">
            8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng.
          </small>
          {errors.newPassword && <span id="new-password-error" className="field-error" role="alert">{errors.newPassword}</span>}

          <label htmlFor="confirm-new-password">Nhập lại mật khẩu mới</label>
          <input
            id="confirm-new-password"
            type="password"
            autoComplete="new-password"
            value={values.confirmPassword}
            onChange={(event) => updateField("confirmPassword", event.target.value)}
            onBlur={() => handleBlur("confirmPassword")}
            aria-invalid={Boolean(errors.confirmPassword)}
            aria-describedby={errors.confirmPassword ? "confirm-new-password-error" : undefined}
            required
          />
          {errors.confirmPassword && <span id="confirm-new-password-error" className="field-error" role="alert">{errors.confirmPassword}</span>}

          <button className="btn-primary" type="submit" disabled={isSubmitting}>
            {isSubmitting ? "Đang xử lý..." : "Đổi mật khẩu"}
          </button>
          {user.mustChangePassword ? (
            <button type="button" className="flow-link" onClick={logout}>Đăng xuất</button>
          ) : (
            <Link className="flow-link" to="/account/profile">Quay lại hồ sơ</Link>
          )}
      </form>
    </main>
  );
}
