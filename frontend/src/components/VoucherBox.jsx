import { useEffect, useRef, useState } from "react";
import { api } from "../api/client.js";
import { formatVND } from "../utils/format.js";
import { toQuery } from "../utils/query.js";
import "../styles/vouchers.css";

export default function VoucherBox({
  cartItemIds,
  applied,
  onApply,
  onRemove,
  error,
  setError,
}) {
  const [code, setCode] = useState("");
  const [checking, setChecking] = useState(false);
  const [suggestions, setSuggestions] = useState([]);
  const checkSeqRef = useRef(0);
  const cartKey = cartItemIds.join(",");

  useEffect(() => {
    let ignore = false;
    if (!cartKey) {
      setSuggestions([]);
      return () => {
        ignore = true;
      };
    }
    api
      .get("/me/vouchers" + toQuery({ cartItemIds }))
      .then((res) => {
        if (!ignore) {
          setSuggestions(Array.isArray(res) ? res : []);
        }
      })
      .catch(() => {
        if (!ignore) setSuggestions([]);
      });
    return () => {
      ignore = true;
    };
  }, [cartKey]);

  async function applyCode(rawCode) {
    const clean = String(rawCode ?? "").trim();
    if (!clean) return;
    const seq = ++checkSeqRef.current;
    setChecking(true);
    setError("");
    try {
      const quote = await api.post("/me/vouchers/check", {
        code: clean,
        cartItemIds,
      });
      if (seq !== checkSeqRef.current) return;
      setCode("");
      onApply(quote);
    } catch (err) {
      if (seq !== checkSeqRef.current) return;
      setError(err?.message || "Không áp dụng được mã giảm giá");
    } finally {
      if (seq === checkSeqRef.current) {
        setChecking(false);
      }
    }
  }

  return (
    <div className="vb-box">
      <span className="vb-title">Mã giảm giá</span>

      {applied ? (
        <div className="vb-applied">
          <div className="vb-applied__info">
            <span className="vb-applied__code">{applied.code}</span>
            <span className="vb-applied__amt">−{formatVND(applied.discountAmount)}</span>
          </div>
          <button
            type="button"
            className="vb-remove"
            onClick={() => {
              checkSeqRef.current += 1;
              setChecking(false);
              setError("");
              onRemove();
            }}
          >
            Bỏ
          </button>
        </div>
      ) : (
        <>
          <div className="vb-row">
            <input
              type="text"
              className="vb-input"
              aria-label="Nhập mã giảm giá"
              placeholder="Nhập mã giảm giá..."
              value={code}
              onChange={(e) => {
                setCode(e.target.value);
                if (error) setError("");
              }}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  applyCode(code);
                }
              }}
            />
            <button
              type="button"
              className="vb-apply"
              disabled={checking}
              onClick={() => applyCode(code)}
            >
              {checking ? "Đang kiểm..." : "Áp dụng"}
            </button>
          </div>

          {error && (
            <p className="field-error vb-error" role="alert">
              {error}
            </p>
          )}

          {suggestions.length > 0 && (
            <div className="vb-suggestions" aria-label="Mã giảm giá gợi ý">
              {suggestions.map((item) => {
                const canUse = item.applicable === true;
                return (
                  <button
                    key={item.code}
                    type="button"
                    disabled={!canUse || checking}
                    className={`vb-chip${canUse ? "" : " is-disabled"}`}
                    onClick={() => {
                      if (canUse) applyCode(item.code);
                    }}
                  >
                    <span className="vb-chip__left">
                      <span className="vb-chip__code">{item.code}</span>
                      <span className="vb-chip__name">{item.name}</span>
                    </span>
                    <span className="vb-chip__right">
                      {canUse ? `−${formatVND(item.discountAmount)}` : item.reason}
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </>
      )}
    </div>
  );
}
