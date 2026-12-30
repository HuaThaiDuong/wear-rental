import { useCallback, useEffect, useState } from "react";
import { api } from "../../api/client.js";
import Modal from "../Modal.jsx";
import { formatDateTime } from "../../utils/format.js";
import { JOB_LABEL } from "../../utils/orders.js";

const TRIGGER_LABEL = {
  SCHEDULE: "Tự động",
  SCHEDULED: "Tự động",
  LAZY: "Khi truy cập",
  MANUAL: "Thủ công",
};

export default function JobsPanel() {
  const [jobs, setJobs] = useState(null);
  const [error, setError] = useState("");
  const [confirmJob, setConfirmJob] = useState(null);
  const [runningJob, setRunningJob] = useState("");
  const [runFeedback, setRunFeedback] = useState({});

  const [historyJob, setHistoryJob] = useState(null);
  const [runs, setRuns] = useState(null);
  const [runsError, setRunsError] = useState("");

  const loadJobs = useCallback(async () => {
    setError("");
    try {
      const data = await api.get("/admin/jobs");
      setJobs(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.message || "Không tải được danh sách job");
    }
  }, []);

  useEffect(() => {
    loadJobs();
  }, [loadJobs]);

  async function handleRunConfirm() {
    if (!confirmJob || runningJob) return;
    const job = confirmJob;
    setRunningJob(job);
    try {
      const res = await api.post(`/admin/jobs/${job}/run`);
      await loadJobs();
      const msg =
        res?.status === "OK"
          ? `Xong: ${res.affected ?? 0} đơn bị ảnh hưởng`
          : res?.message || "Chạy thất bại";
      setRunFeedback((prev) => ({
        ...prev,
        [job]: { ok: res?.status === "OK", text: msg },
      }));
      setConfirmJob(null);
    } catch (err) {
      setRunFeedback((prev) => ({
        ...prev,
        [job]: { ok: false, text: err?.message || "Không chạy được job" },
      }));
      setConfirmJob(null);
    } finally {
      setRunningJob("");
    }
  }

  async function openHistory(job) {
    setHistoryJob(job);
    setRuns(null);
    setRunsError("");
    try {
      const data = await api.get(`/admin/jobs/${job}/runs?limit=20`);
      setRuns(Array.isArray(data) ? data : []);
    } catch (err) {
      setRunsError(err?.message || "Không tải được lịch sử chạy");
    }
  }

  return (
    <section className="card dh-card">
      <div className="cardh">
        <h2>Tác vụ định kỳ (Jobs)</h2>
      </div>

      {error ? (
        <div className="card__body">
          <div className="form-alert" role="alert" style={{ marginBottom: 10 }}>
            {error}
          </div>
          <button type="button" className="btn" onClick={loadJobs}>
            Thử lại
          </button>
        </div>
      ) : !jobs ? (
        <div className="state" role="status">
          Đang tải...
        </div>
      ) : (
        <div className="dh-scroll">
          <table className="t">
            <thead>
              <tr>
                <th>Job</th>
                <th>Lần chạy cuối</th>
                <th>Kiểu chạy</th>
                <th>Kết quả</th>
                <th className="r">Ảnh hưởng</th>
                <th>Lần chạy tới</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {jobs.map((j) => {
                const label = JOB_LABEL[j.job]?.label ?? j.job;
                const fb = runFeedback[j.job];
                return (
                  <tr key={j.job}>
                    <td>
                      <b>{label}</b>
                      <span className="sub">{j.job}</span>
                      {fb && (
                        <span className={`dh-job-msg ${fb.ok ? "" : "dh-job-msg--err"}`}>
                          {fb.text}
                        </span>
                      )}
                    </td>
                    <td>{formatDateTime(j.lastRunAt) || "—"}</td>
                    <td>{TRIGGER_LABEL[j.lastTrigger] ?? j.lastTrigger ?? "—"}</td>
                    <td>
                      {j.lastStatus ? (
                        <span className={`pill ${j.lastStatus === "OK" ? "p-ok" : "p-bad"}`}>
                          {j.lastStatus === "OK" ? "Thành công" : "Lỗi"}
                        </span>
                      ) : (
                        "—"
                      )}
                      {j.lastMessage && <span className="sub">{j.lastMessage}</span>}
                    </td>
                    <td className="r num">{j.lastAffected ?? "—"}</td>
                    <td>{formatDateTime(j.nextRunAt) || "—"}</td>
                    <td>
                      <div className="dh-job-actions">
                        <button
                          type="button"
                          className="btn sm pri"
                          disabled={runningJob === j.job}
                          onClick={() => setConfirmJob(j.job)}
                        >
                          {runningJob === j.job ? "Đang chạy..." : "Chạy ngay"}
                        </button>
                        <button
                          type="button"
                          className="btn sm"
                          onClick={() => openHistory(j.job)}
                        >
                          Xem lịch sử
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <Modal
        open={Boolean(confirmJob)}
        title="Xác nhận chạy job"
        onClose={() => {
          if (!runningJob) setConfirmJob(null);
        }}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={Boolean(runningJob)}
              onClick={() => setConfirmJob(null)}
            >
              Hủy
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              disabled={Boolean(runningJob)}
              onClick={handleRunConfirm}
            >
              {runningJob ? "Đang chạy..." : "Chạy ngay"}
            </button>
          </>
        }
      >
        <p className="dh-modal-note">
          Chạy <b>{JOB_LABEL[confirmJob]?.label ?? confirmJob}</b> ngay bây giờ?
        </p>
      </Modal>

      <Modal
        open={Boolean(historyJob)}
        title={`Lịch sử: ${JOB_LABEL[historyJob]?.label ?? historyJob}`}
        onClose={() => setHistoryJob(null)}
        footer={
          <button type="button" className="rental-btn" onClick={() => setHistoryJob(null)}>
            Đóng
          </button>
        }
      >
        {runsError ? (
          <div className="form-alert" role="alert">
            {runsError}
          </div>
        ) : !runs ? (
          <div className="state" role="status">
            Đang tải...
          </div>
        ) : runs.length === 0 ? (
          <div className="state">Chưa có lần chạy nào</div>
        ) : (
          <div className="dh-modal-scroll">
            <table className="t">
              <thead>
                <tr>
                  <th>Bắt đầu</th>
                  <th>Kết thúc</th>
                  <th>Kiểu chạy</th>
                  <th className="r">Ảnh hưởng</th>
                  <th>Kết quả</th>
                  <th>Thông báo</th>
                </tr>
              </thead>
              <tbody>
                {runs.map((r) => (
                  <tr key={r.id}>
                    <td>{formatDateTime(r.startedAt) || "—"}</td>
                    <td>{formatDateTime(r.finishedAt) || "—"}</td>
                    <td>{TRIGGER_LABEL[r.trigger] ?? r.trigger ?? "—"}</td>
                    <td className="r num">{r.affected}</td>
                    <td>
                      <span className={`pill ${r.status === "OK" ? "p-ok" : "p-bad"}`}>
                        {r.status === "OK" ? "Thành công" : "Lỗi"}
                      </span>
                    </td>
                    <td>{r.message || "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Modal>
    </section>
  );
}
