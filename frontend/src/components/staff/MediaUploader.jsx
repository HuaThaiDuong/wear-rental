import { useRef, useState } from "react";
import { api } from "../../api/client.js";

const IMAGE_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);
const VIDEO_TYPES = new Set(["video/mp4", "video/webm", "video/quicktime"]);
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const MAX_VIDEO_BYTES = 50 * 1024 * 1024;

// Upload file lên Cloudinary bằng XMLHttpRequest riêng (không gửi Authorization)
function uploadToCloudinary(file, sig, onProgress) {
  return new Promise((resolve, reject) => {
    const formData = new FormData();
    formData.append("file", file);
    formData.append("api_key", sig.apiKey);
    formData.append("timestamp", String(sig.timestamp));
    formData.append("folder", sig.folder);
    formData.append("allowed_formats", sig.allowedFormats);
    formData.append("signature", sig.signature);

    const xhr = new XMLHttpRequest();
    xhr.open("POST", sig.uploadUrl);
    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable && event.total > 0) {
        onProgress(Math.round((event.loaded / event.total) * 100));
      }
    };
    xhr.onload = () => {
      if (xhr.status === 200) {
        try {
          const data = JSON.parse(xhr.responseText);
          if (data?.secure_url) {
            resolve(data.secure_url);
            return;
          }
        } catch {
          // rơi xuống reject bên dưới
        }
      }
      reject(new Error(`Tải lên thất bại: ${file.name}`));
    };
    xhr.onerror = () => reject(new Error(`Tải lên thất bại: ${file.name}`));
    xhr.onabort = () => reject(new Error(`Tải lên thất bại: ${file.name}`));
    xhr.send(formData);
  });
}

export default function MediaUploader({
  productId,
  imageSlots,
  videoSlots,
  disabled = false,
  onUploaded,
  onBusyChange,
}) {
  const inputRef = useRef(null);
  const [unavailableMsg, setUnavailableMsg] = useState("");
  const [busy, setBusy] = useState(false);
  const [tasks, setTasks] = useState([]);
  const [doneNotice, setDoneNotice] = useState("");

  const noSlotsLeft = imageSlots <= 0 && videoSlots <= 0;

  const setTaskPatch = (id, patch) => {
    setTasks((list) => list.map((t) => (t.id === id ? { ...t, ...patch } : t)));
  };

  const handleSelectFiles = async (event) => {
    const files = Array.from(event.target.files ?? []);
    // Reset input để chọn lại cùng file vẫn kích hoạt onChange
    event.target.value = "";
    if (files.length === 0 || busy || disabled || unavailableMsg) return;

    setDoneNotice("");

    let remImages = imageSlots;
    let remVideos = videoSlots;
    const initialTasks = [];
    const validQueue = [];

    // Kiểm toàn bộ file trước khi gọi API signature
    files.forEach((file, index) => {
      const id = `${Date.now()}-${index}`;
      const isImage = IMAGE_TYPES.has(file.type);
      const isVideo = VIDEO_TYPES.has(file.type);

      if (!isImage && !isVideo) {
        initialTasks.push({ id, name: file.name, percent: 0, error: "Định dạng không hỗ trợ" });
        return;
      }
      if ((isImage && file.size > MAX_IMAGE_BYTES) || (isVideo && file.size > MAX_VIDEO_BYTES)) {
        initialTasks.push({ id, name: file.name, percent: 0, error: "Ảnh tối đa 5 MB, video tối đa 50 MB" });
        return;
      }
      if ((isImage && remImages <= 0) || (isVideo && remVideos <= 0)) {
        initialTasks.push({ id, name: file.name, percent: 0, error: "Tối đa 8 ảnh và 2 video" });
        return;
      }

      if (isImage) remImages -= 1;
      else remVideos -= 1;

      initialTasks.push({ id, name: file.name, percent: 0, error: "" });
      validQueue.push({
        id,
        file,
        resourceType: isImage ? "image" : "video",
        mediaType: isImage ? "IMAGE" : "VIDEO",
      });
    });

    setTasks(initialTasks);
    if (validQueue.length === 0) return;

    setBusy(true);
    onBusyChange?.(true);
    let uploadedCount = 0;

    try {
      for (const item of validQueue) {
        try {
          const sig = await api.post("/staff/media/signature", {
            productId: Number(productId),
            resourceType: item.resourceType,
          });
          const url = await uploadToCloudinary(item.file, sig, (percent) => {
            setTaskPatch(item.id, { percent });
          });
          setTaskPatch(item.id, { percent: 100 });
          onUploaded?.({ type: item.mediaType, url });
          uploadedCount += 1;
        } catch (err) {
          if (err?.code === "MEDIA_UNAVAILABLE") {
            setUnavailableMsg(err.message || "Chưa cấu hình nơi lưu ảnh, hãy dán link ảnh");
            setTasks((list) => list.filter((t) => Boolean(t.error)));
            return;
          }
          setTaskPatch(item.id, {
            error: err?.message || `Tải lên thất bại: ${item.file.name}`,
          });
        }
      }
      if (uploadedCount > 0) {
        setDoneNotice("Đã tải lên, bấm Lưu để áp dụng");
      }
    } finally {
      setBusy(false);
      onBusyChange?.(false);
    }
  };

  return (
    <div className="media-uploader">
      <input
        ref={inputRef}
        type="file"
        multiple
        hidden
        accept="image/jpeg,image/png,image/webp,video/mp4,video/webm,video/quicktime"
        onChange={handleSelectFiles}
      />

      {unavailableMsg ? (
        <div className="form-alert" role="alert">
          {unavailableMsg}
        </div>
      ) : (
        <div className="media-uploader__row">
          <button
            type="button"
            className="btn"
            disabled={disabled || busy || noSlotsLeft}
            onClick={() => inputRef.current?.click()}
          >
            {busy ? "Đang tải lên..." : "Tải ảnh/video lên"}
          </button>
          <span className="media-uploader__hint">
            Ảnh JPG/PNG/WebP tối đa 5 MB · Video MP4/WebM/MOV tối đa 50 MB
          </span>
        </div>
      )}

      {tasks.length > 0 && (
        <ul className="media-upload-list">
          {tasks.map((task) => (
            <li className="media-upload-row" key={task.id}>
              <div className="media-upload-row__top">
                <span className="media-upload-row__name">{task.name}</span>
                {!task.error && <span>{task.percent}%</span>}
              </div>
              {task.error ? (
                <span className="field-error" role="alert">
                  {task.error}
                </span>
              ) : (
                <div className="media-progress">
                  <div style={{ width: `${task.percent}%` }} />
                </div>
              )}
            </li>
          ))}
        </ul>
      )}

      {doneNotice && <div className="media-info">{doneNotice}</div>}
    </div>
  );
}
