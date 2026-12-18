import { useCallback, useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import MediaUploader from "../../components/staff/MediaUploader.jsx";
import "../../styles/forms.css";
import "../../styles/staff-media.css";

function splitMedia(list) {
  const images = [];
  const videos = [];
  for (const item of Array.isArray(list) ? list : []) {
    if (item?.type === "VIDEO") videos.push({ type: "VIDEO", url: item.url });
    else if (item?.type === "IMAGE") images.push({ type: "IMAGE", url: item.url });
  }
  return { images, videos };
}

function makeSavedKey(images, videos) {
  return JSON.stringify({ images, videos });
}

export default function StaffProductMediaPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const createdNotice = Boolean(location.state?.created);

  const [productName, setProductName] = useState("");
  const [images, setImages] = useState([]);
  const [videos, setVideos] = useState([]);
  const [savedKey, setSavedKey] = useState(() => makeSavedKey([], []));

  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [loadError, setLoadError] = useState("");

  const [linkType, setLinkType] = useState("IMAGE");
  const [linkUrl, setLinkUrl] = useState("");
  const [linkError, setLinkError] = useState("");

  const [uploading, setUploading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState("");
  const [saveInfo, setSaveInfo] = useState("");
  const [pendingTo, setPendingTo] = useState(null);

  const dirty = makeSavedKey(images, videos) !== savedKey;

  const loadData = useCallback(async () => {
    setLoading(true);
    setNotFound(false);
    setLoadError("");
    setSaveError("");
    setSaveInfo("");

    try {
      const [mediaList, product] = await Promise.all([
        api.get(`/staff/products/${id}/media`),
        api.get(`/staff/products/${id}`),
      ]);
      const next = splitMedia(mediaList);
      setProductName(product?.name ?? "");
      setImages(next.images);
      setVideos(next.videos);
      setSavedKey(makeSavedKey(next.images, next.videos));
    } catch (err) {
      if (err?.status === 404 || err?.code === "NOT_FOUND") {
        setNotFound(true);
      } else {
        setLoadError(err?.message || "Không tải được ảnh và video");
      }
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Cảnh báo trình duyệt khi rời trang nếu có thay đổi chưa lưu
  useEffect(() => {
    if (!dirty) return undefined;
    const onBeforeUnload = (event) => {
      event.preventDefault();
      event.returnValue = "";
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => window.removeEventListener("beforeunload", onBeforeUnload);
  }, [dirty]);

  // Chặn click thẻ <a href> nội bộ khi chưa lưu (nút Đăng xuất là <button> và nút Back trình duyệt không xử lý ở đây)
  useEffect(() => {
    if (!dirty) return undefined;
    const onClickCapture = (event) => {
      const anchor = event.target?.closest?.("a[href]");
      if (!anchor) return;
      if (
        event.defaultPrevented ||
        event.button !== 0 ||
        event.metaKey ||
        event.ctrlKey ||
        event.shiftKey ||
        event.altKey ||
        anchor.target === "_blank" ||
        anchor.hasAttribute("download") ||
        anchor.closest(".modal")
      ) {
        return;
      }
      const url = new URL(anchor.href);
      if (url.origin !== window.location.origin) return;
      const to = url.pathname + url.search + url.hash;
      if (to === location.pathname + location.search) return;
      event.preventDefault();
      event.stopPropagation();
      setPendingTo(to);
    };
    document.addEventListener("click", onClickCapture, true);
    return () => document.removeEventListener("click", onClickCapture, true);
  }, [dirty, location.pathname, location.search]);

  const moveItem = (setter, index, delta) => {
    setter((list) => {
      const target = index + delta;
      if (target < 0 || target >= list.length) return list;
      const next = [...list];
      [next[index], next[target]] = [next[target], next[index]];
      return next;
    });
    setSaveInfo("");
    setSaveError("");
  };

  const setPrimaryImage = (index) => {
    if (index <= 0) return;
    setImages((list) => {
      const target = list[index];
      if (!target) return list;
      return [target, ...list.filter((_, i) => i !== index)];
    });
    setSaveInfo("");
    setSaveError("");
  };

  const removeItem = (setter, index) => {
    setter((list) => list.filter((_, i) => i !== index));
    setSaveInfo("");
    setSaveError("");
  };

  const handleUploaded = useCallback((item) => {
    if (item.type === "VIDEO") {
      setVideos((list) => (list.length >= 2 ? list : [...list, item]));
    } else {
      setImages((list) => (list.length >= 8 ? list : [...list, item]));
    }
    setSaveInfo("");
    setSaveError("");
  }, []);

  const handleAddLink = () => {
    const url = linkUrl.trim();
    if (!/^https?:\/\/.+/.test(url)) {
      setLinkError("Link phải bắt đầu bằng http:// hoặc https://");
      return;
    }
    if (url.length > 500) {
      setLinkError("Link tối đa 500 ký tự");
      return;
    }
    const allUrls = new Set([...images, ...videos].map((item) => item.url));
    if (allUrls.has(url)) {
      setLinkError("Link này đã có");
      return;
    }
    if (linkType === "IMAGE" && images.length >= 8) {
      setLinkError("Tối đa 8 ảnh và 2 video");
      return;
    }
    if (linkType === "VIDEO" && videos.length >= 2) {
      setLinkError("Tối đa 8 ảnh và 2 video");
      return;
    }

    setLinkError("");
    setSaveInfo("");
    setSaveError("");
    if (linkType === "VIDEO") {
      setVideos((list) => [...list, { type: "VIDEO", url }]);
    } else {
      setImages((list) => [...list, { type: "IMAGE", url }]);
    }
    setLinkUrl("");
  };

  const handleSave = async () => {
    if (!dirty || saving || uploading) return;
    setSaving(true);
    setSaveError("");
    setSaveInfo("");
    try {
      const saved = await api.put(`/staff/products/${id}/media`, {
        media: [...images, ...videos],
      });
      const next = splitMedia(saved);
      setImages(next.images);
      setVideos(next.videos);
      setSavedKey(makeSavedKey(next.images, next.videos));
      setSaveInfo("Đã lưu");
    } catch (err) {
      setSaveError(err?.message || "Không lưu được ảnh và video");
    } finally {
      setSaving(false);
    }
  };

  const navigateOrConfirm = (to) => {
    if (dirty) {
      setPendingTo(to);
      return;
    }
    navigate(to);
  };

  const handleBack = () => {
    navigateOrConfirm(`/staff/products/${id}/edit`);
  };

  if (loading) {
    return (
      <div className="state">
        <b>Đang tải...</b>
      </div>
    );
  }

  if (notFound) {
    return (
      <div className="state">
        <b>Không tìm thấy sản phẩm</b>
        <p>
          <Link className="btn" to="/staff/products">
            Quay lại danh sách
          </Link>
        </p>
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="media-page">
        <div className="form-alert" role="alert">
          {loadError}
        </div>
        <div>
          <button type="button" className="btn" onClick={loadData}>
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="media-page">
      <div className="media-head">
        <h1>Ảnh &amp; video – {productName}</h1>
        <button type="button" className="btn" onClick={handleBack} disabled={saving}>
          Quay lại
        </button>
      </div>

      {createdNotice && (
        <div className="form-info media-created-banner" role="status">
          <span>
            Đã tạo sản phẩm (đang Ẩn). Bước 2: thêm ảnh/video rồi bấm Lưu. Bước 3–4: bấm &apos;Tiếp: thêm bộ đồ&apos; để thêm bộ đồ và chuyển sang Đang bán.
          </span>
          <button
            type="button"
            className="btn pri sm"
            disabled={saving}
            onClick={() => navigateOrConfirm(`/staff/products/${id}/edit`)}
          >
            Tiếp: thêm bộ đồ
          </button>
        </div>
      )}

      <section className="card">
        <div className="cardh">
          <h2>Ảnh ({images.length}/8)</h2>
        </div>
        <div className="card__body">
          {images.length === 0 ? (
            <p className="media-empty">Chưa có ảnh</p>
          ) : (
            <div className="media-grid">
              {images.map((item, index) => (
                <div className="media-item" key={`${item.url}-${index}`}>
                  <div className="media-thumb">
                    <img src={item.url} loading="lazy" alt={`Ảnh ${index + 1}`} />
                    {index === 0 && <span className="media-badge">Ảnh chính</span>}
                  </div>
                  <div className="media-actions">
                    <button
                      type="button"
                      className="btn sm"
                      disabled={index === 0 || saving}
                      onClick={() => moveItem(setImages, index, -1)}
                      aria-label={`Đưa ảnh ${index + 1} lên trên`}
                    >
                      ↑
                    </button>
                    <button
                      type="button"
                      className="btn sm"
                      disabled={index === images.length - 1 || saving}
                      onClick={() => moveItem(setImages, index, 1)}
                      aria-label={`Đưa ảnh ${index + 1} xuống dưới`}
                    >
                      ↓
                    </button>
                    {index > 0 && (
                      <button
                        type="button"
                        className="btn sm"
                        disabled={saving}
                        onClick={() => setPrimaryImage(index)}
                      >
                        Đặt làm ảnh chính
                      </button>
                    )}
                    <button
                      type="button"
                      className="btn sm"
                      disabled={saving}
                      onClick={() => removeItem(setImages, index)}
                    >
                      Xóa
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="card">
        <div className="cardh">
          <h2>Video ({videos.length}/2)</h2>
        </div>
        <div className="card__body">
          {videos.length === 0 ? (
            <p className="media-empty">Chưa có video</p>
          ) : (
            <div className="media-grid">
              {videos.map((item, index) => (
                <div className="media-item" key={`${item.url}-${index}`}>
                  <div className="media-thumb">
                    <video src={item.url} preload="metadata" controls playsInline />
                  </div>
                  <div className="media-actions">
                    <button
                      type="button"
                      className="btn sm"
                      disabled={index === 0 || saving}
                      onClick={() => moveItem(setVideos, index, -1)}
                      aria-label={`Đưa video ${index + 1} lên trên`}
                    >
                      ↑
                    </button>
                    <button
                      type="button"
                      className="btn sm"
                      disabled={index === videos.length - 1 || saving}
                      onClick={() => moveItem(setVideos, index, 1)}
                      aria-label={`Đưa video ${index + 1} xuống dưới`}
                    >
                      ↓
                    </button>
                    <button
                      type="button"
                      className="btn sm"
                      disabled={saving}
                      onClick={() => removeItem(setVideos, index)}
                    >
                      Xóa
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      <section className="card">
        <div className="cardh">
          <h2>Thêm ảnh/video</h2>
        </div>
        <div className="card__body">
          <MediaUploader
            productId={id}
            imageSlots={8 - images.length}
            videoSlots={2 - videos.length}
            disabled={saving}
            onUploaded={handleUploaded}
            onBusyChange={setUploading}
          />

          <div
            className="media-link-form"
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                handleAddLink();
              }
            }}
          >
            <strong>Thêm bằng link</strong>
            <div className="media-link-form__row">
              <select
                className="inp"
                aria-label="Loại media"
                value={linkType}
                onChange={(e) => {
                  setLinkType(e.target.value);
                  setLinkError("");
                }}
              >
                <option value="IMAGE">Ảnh</option>
                <option value="VIDEO">Video</option>
              </select>
              <input
                className="inp"
                type="url"
                aria-label="Link ảnh hoặc video"
                placeholder="https://..."
                value={linkUrl}
                onChange={(e) => {
                  setLinkUrl(e.target.value);
                  setLinkError("");
                }}
              />
              <button type="button" className="btn" onClick={handleAddLink} disabled={saving || uploading}>
                Thêm
              </button>
            </div>
            {linkError && (
              <span className="field-error" role="alert">
                {linkError}
              </span>
            )}
          </div>
        </div>
      </section>

      {saveError && (
        <div className="form-alert" role="alert">
          {saveError}
        </div>
      )}

      <div className="media-savebar">
        <span className={`media-savebar__status${dirty ? " media-savebar__status--dirty" : ""}`}>
          {dirty ? "Có thay đổi chưa lưu" : saveInfo || "Chưa có thay đổi"}
        </span>
        <button
          type="button"
          className="btn pri"
          disabled={!dirty || saving || uploading}
          onClick={handleSave}
        >
          {saving ? "Đang lưu..." : "Lưu"}
        </button>
      </div>

      <Modal
        open={pendingTo !== null}
        title="Bỏ thay đổi chưa lưu?"
        onClose={() => setPendingTo(null)}
        footer={
          <>
            <button type="button" className="btn" onClick={() => setPendingTo(null)}>
              Ở lại
            </button>
            <button
              type="button"
              className="btn pri"
              onClick={() => {
                const to = pendingTo;
                setPendingTo(null);
                navigate(to);
              }}
            >
              Bỏ thay đổi
            </button>
          </>
        }
      >
        <p>Bạn có thay đổi ảnh hoặc video chưa lưu. Rời trang sẽ mất các thay đổi này.</p>
      </Modal>
    </div>
  );
}
