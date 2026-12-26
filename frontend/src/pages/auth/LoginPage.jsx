import { useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import { homePathFor, safeRedirect } from "../../auth/redirect.js";
import RetryCountdown from "../../components/RetryCountdown.jsx";
import { validateEmail, validateRequiredPassword } from "../../utils/validators.js";
import "../../styles/forms.css";

export default function LoginPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { login } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [errors, setErrors] = useState({});
  const [dirty, setDirty] = useState({});
  const [touched, setTouched] = useState({});
  const [alert, setAlert] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [blocked, setBlocked] = useState(null); // lỗi 429 đang phải chờ

  const validateField = (name, value) => {
    if (name === "email") return validateEmail(value);
    if (name === "password") return validateRequiredPassword(value);
    return "";
  };

  const updateField = (name, value) => {
    if (name === "email") {
      setEmail(value);
      // Khóa tạm tính theo email: đổi sang email khác thì đăng nhập được ngay
      if (blocked?.code === "LOGIN_LOCKED") setBlocked(null);
    }
    if (name === "password") setPassword(value);
    setDirty((current) => ({ ...current, [name]: true }));
    if (dirty[name] || touched[name]) {
      setErrors((current) => ({ ...current, [name]: validateField(name, value) }));
    } else {
      setErrors((current) => ({ ...current, [name]: "" }));
    }
    setAlert("");
  };

  const handleBlur = (name, value) => {
    if (!dirty[name]) return;
    setTouched((current) => ({ ...current, [name]: true }));
    setErrors((current) => ({ ...current, [name]: validateField(name, value) }));
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting || blocked) return;

    setAlert("");
    const normalizedEmail = email.trim();
    const nextErrors = {
      email: validateEmail(normalizedEmail),
      password: validateRequiredPassword(password),
    };
    setErrors(nextErrors);
    setTouched({ email: true, password: true });
    if (Object.values(nextErrors).some(Boolean)) return;

    setIsSubmitting(true);
    try {
      const response = await api.post("/auth/login", {
        email: normalizedEmail,
        password,
      });
      login(response);

      const destination =
        safeRedirect(searchParams.get("redirect")) ??
        homePathFor(response.user.role);
      navigate(destination, { replace: true });
    } catch (error) {
      if (error?.retryAfterSeconds) setBlocked(error);
      setAlert(
        error?.code === "NETWORK_ERROR"
          ? "Không kết nối được máy chủ, vui lòng thử lại"
          : error?.message || "Đăng nhập không thành công. Vui lòng thử lại.",
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const reason = searchParams.get("reason");
  const resetSucceeded = searchParams.get("reset") === "success";

  return (
    <main className="container flow-page">
      <form
        className="flow-card flow-form"
        aria-labelledby="login-title"
        noValidate
        onSubmit={handleSubmit}
      >
        <span className="flow-kicker">TÀI KHOẢN</span>
        <h1 id="login-title">Đăng nhập</h1>
        <p>Đăng nhập để xem hồ sơ và quản lý đơn thuê của bạn.</p>

        {reason === "expired" && (
          <div className="form-info" role="status">
            Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại
          </div>
        )}
        {reason === "revoked" && (
          <div className="form-info" role="status">
            Phiên đăng nhập đã hết hiệu lực, vui lòng đăng nhập lại
          </div>
        )}
        {reason === "logout-all" && (
          <div className="form-info" role="status">
            Đã đăng xuất khỏi mọi thiết bị
          </div>
        )}
        {resetSucceeded && (
          <div className="form-info" role="status">
            Đặt lại mật khẩu thành công, vui lòng đăng nhập
          </div>
        )}
        {alert && <div className="form-alert" role="alert">{alert}</div>}

        <label htmlFor="login-email">Email</label>
        <input
          id="login-email"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(event) => updateField("email", event.target.value)}
          onBlur={(event) => handleBlur("email", event.target.value.trim())}
          aria-invalid={Boolean(errors.email)}
          aria-describedby={errors.email ? "login-email-error" : undefined}
          required
        />
        {errors.email && (
          <span id="login-email-error" className="field-error" role="alert">
            {errors.email}
          </span>
        )}

        <label htmlFor="login-password">Mật khẩu</label>
        <input
          id="login-password"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(event) => updateField("password", event.target.value)}
          onBlur={(event) => handleBlur("password", event.target.value)}
          aria-invalid={Boolean(errors.password)}
          aria-describedby={errors.password ? "login-password-error" : undefined}
          required
        />
        {errors.password && (
          <span id="login-password-error" className="field-error" role="alert">
            {errors.password}
          </span>
        )}

        <div className="form-links">
          <Link className="flow-link" to="/forgot-password">Quên mật khẩu?</Link>
          <Link className="flow-link" to="/register">Chưa có tài khoản? Đăng ký</Link>
        </div>

        <RetryCountdown error={blocked} onDone={() => { setBlocked(null); setAlert(""); }} />
        <button className="btn-primary" type="submit" disabled={isSubmitting || Boolean(blocked)}>
          {isSubmitting ? "Đang xử lý..." : "Đăng nhập"}
        </button>
      </form>
    </main>
  );
}
