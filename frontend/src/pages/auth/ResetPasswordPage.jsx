import { useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { validateConfirm, validateNewPassword } from "../../utils/validators.js";
import "../../styles/forms.css";

const INITIAL_VALUES = { newPassword: "", confirmPassword: "" };

function validateField(name, values) {
  if (name === "newPassword") return validateNewPassword(values.newPassword);
  if (name === "confirmPassword") return validateConfirm(values.confirmPassword, values.newPassword);
  return "";
}

function apiErrorMessage(error) {
  if (error?.code === "NETWORK_ERROR") {
    return "Không kết nối được máy chủ, vui lòng thử lại";
  }
  return error?.message || "Không thể đặt lại mật khẩu. Vui lòng thử lại.";
}

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const token = searchParams.get("token")?.trim() ?? "";
  const [values, setValues] = useState(INITIAL_VALUES);
  const [errors, setErrors] = useState({});
  const [dirty, setDirty] = useState({});
  const [touched, setTouched] = useState({});
  const [alert, setAlert] = useState("");
  const [showRetryLink, setShowRetryLink] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const updateField = (name, value) => {
    const nextValues = { ...values, [name]: value };
    setValues(nextValues);
    setDirty((previous) => ({ ...previous, [name]: true }));

    if (dirty[name] || touched[name]) {
      setErrors((previous) => ({ ...previous, [name]: validateField(name, nextValues) }));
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
    setShowRetryLink(false);

    const nextErrors = {
      newPassword: validateField("newPassword", values),
      confirmPassword: validateField("confirmPassword", values),
    };
    setErrors(nextErrors);
    setTouched({ newPassword: true, confirmPassword: true });
    if (Object.values(nextErrors).some(Boolean)) return;

    setIsSubmitting(true);
    try {
      await api.post("/auth/reset-password", {
        token,
        newPassword: values.newPassword,
      });
      navigate("/login?reset=success", { replace: true });
    } catch (error) {
      setAlert(apiErrorMessage(error));
      setShowRetryLink(error?.code === "INVALID_RESET_TOKEN");
    } finally {
      setIsSubmitting(false);
    }
  };

  if (!token) {
    return (
      <main className="container flow-page">
        <section className="flow-card flow-form" aria-labelledby="reset-invalid-title">
          <span className="flow-kicker">TÀI KHOẢN</span>
          <h1 id="reset-invalid-title">Link không hợp lệ</h1>
          <p>Link đặt lại mật khẩu không hợp lệ hoặc đã hết hạn. Hãy yêu cầu gửi link mới.</p>
          <Link className="flow-link" to="/forgot-password">Gửi lại link đặt lại mật khẩu</Link>
        </section>
      </main>
    );
  }

  return (
    <main className="container flow-page">
      <form className="flow-card flow-form" aria-labelledby="reset-password-title" noValidate onSubmit={handleSubmit}>
        <span className="flow-kicker">TÀI KHOẢN</span>
        <h1 id="reset-password-title">Đặt lại mật khẩu</h1>
        <p>Tạo mật khẩu mới để tiếp tục sử dụng tài khoản.</p>

        {alert && <div className="form-alert" role="alert">{alert}</div>}
        {showRetryLink && (
          <Link className="flow-link" to="/forgot-password">Gửi lại link đặt lại mật khẩu</Link>
        )}

          <label htmlFor="reset-new-password">Mật khẩu mới</label>
          <input
            id="reset-new-password"
            type="password"
            autoComplete="new-password"
            value={values.newPassword}
            onChange={(event) => updateField("newPassword", event.target.value)}
            onBlur={() => handleBlur("newPassword")}
            aria-invalid={Boolean(errors.newPassword)}
            aria-describedby={errors.newPassword ? "reset-new-password-error" : "reset-password-hint"}
            required
          />
          <small id="reset-password-hint" className="form-hint">
            8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng.
          </small>
          {errors.newPassword && (
            <span id="reset-new-password-error" className="field-error" role="alert">
              {errors.newPassword}
            </span>
          )}

          <label htmlFor="reset-confirm-password">Nhập lại mật khẩu mới</label>
          <input
            id="reset-confirm-password"
            type="password"
            autoComplete="new-password"
            value={values.confirmPassword}
            onChange={(event) => updateField("confirmPassword", event.target.value)}
            onBlur={() => handleBlur("confirmPassword")}
            aria-invalid={Boolean(errors.confirmPassword)}
            aria-describedby={errors.confirmPassword ? "reset-confirm-password-error" : undefined}
            required
          />
          {errors.confirmPassword && (
            <span id="reset-confirm-password-error" className="field-error" role="alert">
              {errors.confirmPassword}
            </span>
          )}

          <button className="btn-primary" type="submit" disabled={isSubmitting}>
            {isSubmitting ? "Đang xử lý..." : "Đặt lại mật khẩu"}
          </button>
          <Link className="flow-link" to="/login">Quay lại đăng nhập</Link>
      </form>
    </main>
  );
}
