import { useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../../api/client.js";
import RetryCountdown from "../../components/RetryCountdown.jsx";
import { validateEmail } from "../../utils/validators.js";
import "../../styles/forms.css";

function apiErrorMessage(error) {
  if (error?.code === "NETWORK_ERROR") {
    return "Không kết nối được máy chủ, vui lòng thử lại";
  }
  return error?.message || "Không thể gửi yêu cầu. Vui lòng thử lại.";
}

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState("");
  const [emailError, setEmailError] = useState("");
  const [dirty, setDirty] = useState(false);
  const [touched, setTouched] = useState(false);
  const [alert, setAlert] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [blocked, setBlocked] = useState(null); // lỗi 429 đang phải chờ
  const [hasSent, setHasSent] = useState(false);

  const updateEmail = (value) => {
    setEmail(value);
    setDirty(true);
    setAlert("");
    setEmailError(dirty || touched ? validateEmail(value.trim()) : "");
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isSubmitting || blocked) return;
    setAlert("");

    const normalizedEmail = email.trim();
    const nextError = validateEmail(normalizedEmail);
    setEmailError(nextError);
    setTouched(true);
    if (nextError) return;

    setIsSubmitting(true);
    try {
      await api.post("/auth/forgot-password", { email: normalizedEmail });
      setHasSent(true);
    } catch (error) {
      if (error?.retryAfterSeconds) setBlocked(error);
      setAlert(apiErrorMessage(error));
    } finally {
      setIsSubmitting(false);
    }
  };

  if (hasSent) {
    return (
      <main className="container flow-page">
        <section className="flow-card flow-form" aria-labelledby="forgot-success-title">
          <span className="flow-kicker">TÀI KHOẢN</span>
          <h1 id="forgot-success-title">Kiểm tra email</h1>
          <div className="form-info" role="status">
            Nếu email đã đăng ký, link đặt lại mật khẩu đã được gửi.
          </div>
          <small className="form-hint">(Đang phát triển: link nằm trong log backend)</small>
          <Link className="flow-link" to="/login">Quay lại đăng nhập</Link>
        </section>
      </main>
    );
  }

  return (
    <main className="container flow-page">
      <form
        className="flow-card flow-form"
        aria-labelledby="forgot-title"
        noValidate
        onSubmit={handleSubmit}
      >
        <span className="flow-kicker">TÀI KHOẢN</span>
        <h1 id="forgot-title">Quên mật khẩu?</h1>
        <p>Nhập email đã đăng ký để nhận hướng dẫn đặt lại mật khẩu.</p>

        {alert && <div className="form-alert" role="alert">{alert}</div>}

        <label htmlFor="forgot-email">Email</label>
        <input
          id="forgot-email"
          type="email"
          autoComplete="email"
          value={email}
          onChange={(event) => updateEmail(event.target.value)}
          onBlur={() => {
            if (!dirty) return;
            setTouched(true);
            setEmailError(validateEmail(email.trim()));
          }}
          aria-invalid={Boolean(emailError)}
          aria-describedby={emailError ? "forgot-email-error" : undefined}
          required
        />
        {emailError && (
          <span id="forgot-email-error" className="field-error" role="alert">
            {emailError}
          </span>
        )}

        <RetryCountdown error={blocked} onDone={() => { setBlocked(null); setAlert(""); }} />
        <button className="btn-primary" type="submit" disabled={isSubmitting || Boolean(blocked)}>
          {isSubmitting ? "Đang xử lý..." : "Gửi link đặt lại"}
        </button>
        <Link className="flow-link" to="/login">Quay lại đăng nhập</Link>
      </form>
    </main>
  );
}
