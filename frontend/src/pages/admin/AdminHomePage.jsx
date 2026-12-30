import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import BarChart from "../../components/dashboard/BarChart.jsx";
import DownloadButton from "../../components/DownloadButton.jsx";
import JobsPanel from "../../components/dashboard/JobsPanel.jsx";
import StatCard from "../../components/dashboard/StatCard.jsx";
import StatusBreakdown from "../../components/dashboard/StatusBreakdown.jsx";
import { addDays, readDate, todayVN } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { ORDER_CHANNEL, ORDER_STATUS } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/dashboard-home.css";

const PRESETS = [7, 30, 90];

function resolveRange(params) {
  const rawFrom = readDate(params.get("from"));
  const rawTo = readDate(params.get("to"));
  if (rawFrom && rawTo) {
    return { mode: "custom", range: null, from: rawFrom, to: rawTo };
  }
  const rawRange = Number.parseInt(params.get("range") ?? "", 10);
  const range = PRESETS.includes(rawRange) ? rawRange : 30;
  const to = todayVN();
  const from = addDays(to, -(range - 1));
  return { mode: "preset", range, from, to };
}

function RevenueDelta({ total, previous }) {
  if (!previous) {
    return <span className="dh-rev-delta dh-rev-delta--flat">Chưa có dữ liệu kỳ trước</span>;
  }
  const pct = ((total - previous) / previous) * 100;
  const absFormatted = Math.abs(pct).toFixed(1).replace(".", ",");
  const up = pct >= 0;
  return (
    <span className={`dh-rev-delta ${up ? "dh-rev-delta--up" : "dh-rev-delta--down"}`}>
      {up ? "▲" : "▼"} {absFormatted}% so với kỳ trước
    </span>
  );
}

export default function AdminHomePage() {
  const [params, setParams] = useSearchParams();
  const { mode, range, from, to } = resolveRange(params);

  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  const dateInvalid = from > to;

  useEffect(() => {
    let ignore = false;
    if (dateInvalid) {
      setError("Ngày bắt đầu không được sau ngày kết thúc");
      setLoading(false);
      return () => {
        ignore = true;
      };
    }
    setLoading(true);
    setError("");
    api
      .get("/admin/dashboard" + toQuery({ from, to }))
      .then((res) => {
        if (ignore) return;
        setData(res);
        setLoading(false);
      })
      .catch((err) => {
        if (ignore) return;
        setError(err?.message || "Không tải được tổng quan quản trị");
        setLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [from, to, dateInvalid, reloadKey]);

  function selectPreset(days) {
    setParams(days === 30 ? {} : { range: String(days) });
  }

  function updateCustomDate(patch) {
    const nextFrom = patch.from ?? from;
    const nextTo = patch.to ?? to;
    setParams(toQuery({ from: nextFrom, to: nextTo }));
  }

  return (
    <div className="dh-page">
      <div className="dh-head">
        <div>
          <h1>Tổng quan quản trị</h1>
        </div>
        <div className="dh-range-bar">
          <div className="dh-presets" role="group" aria-label="Khoảng thời gian">
            {PRESETS.map((days) => {
              const active = mode === "preset" && range === days;
              return (
                <button
                  key={days}
                  type="button"
                  className={`btn sm ${active ? "pri" : ""}`}
                  aria-pressed={active}
                  onClick={() => selectPreset(days)}
                >
                  {days} ngày
                </button>
              );
            })}
          </div>
          <label className="dh-date-field">
            Từ ngày
            <input
              className="inp"
              type="date"
              value={from}
              onChange={(e) => e.target.value && updateCustomDate({ from: e.target.value })}
            />
          </label>
          <label className="dh-date-field">
            Đến ngày
            <input
              className="inp"
              type="date"
              value={to}
              onChange={(e) => e.target.value && updateCustomDate({ to: e.target.value })}
            />
          </label>
          <DownloadButton className="btn" path={`/admin/reports/export${toQuery({ from, to })}`} filename={`bao-cao-${from}-den-${to}.xlsx`} disabled={dateInvalid}>
            Xuất Excel
          </DownloadButton>
        </div>
      </div>

      {loading ? (
        <div className="card">
          <div className="state" role="status">
            Đang tải...
          </div>
        </div>
      ) : error ? (
        <div className="card">
          <div className="card__body">
            <div className="form-alert" role="alert" style={{ marginBottom: 10 }}>
              {error}
            </div>
            <button type="button" className="btn" onClick={() => setReloadKey((k) => k + 1)}>
              Thử lại
            </button>
          </div>
        </div>
      ) : (
        <>
          <section className="card dh-card">
            <div className="cardh">
              <h2>Doanh thu</h2>
            </div>
            <div className="card__body">
              <div className="dh-rev-main">
                <b className="dh-rev-total">{formatVND(data.revenue?.total ?? 0)}</b>
                <RevenueDelta
                  total={data.revenue?.total ?? 0}
                  previous={data.previousRevenueTotal ?? 0}
                />
              </div>
              <div className="dh-rev-parts">
                <div className="dh-rev-part">
                  <span>Tiền thuê</span>
                  <b>{formatVND(data.revenue?.rental ?? 0)}</b>
                </div>
                <div className="dh-rev-part">
                  <span>Phí trễ</span>
                  <b>{formatVND(data.revenue?.lateFees ?? 0)}</b>
                </div>
                <div className="dh-rev-part">
                  <span>Phí hư hỏng</span>
                  <b>{formatVND(data.revenue?.damageFees ?? 0)}</b>
                </div>
                <div className="dh-rev-part">
                  <span>Phí hủy</span>
                  <b>{formatVND(data.revenue?.cancelFees ?? 0)}</b>
                </div>
              </div>
            </div>
          </section>

          <div className="dh-kpis">
            <StatCard
              label="Tỉ lệ sử dụng kho"
              value={`${data.utilization?.percent ?? 0}%`}
              sub={`${data.utilization?.bookedItemDays ?? 0}/${data.utilization?.availableItemDays ?? 0} ngày-bộ`}
            />
            <StatCard label="Tỉ lệ không tới nhận" value={`${data.noShowRate ?? 0}%`} />
            <StatCard label="Số ngày thuê TB" value={data.avgRentalDays ?? 0} />
            <StatCard label="Khách mới" value={data.newCustomers ?? 0} />
          </div>

          <section className="card dh-card">
            <div className="cardh">
              <h2>Dòng tiền theo ngày</h2>
            </div>
            <div className="card__body">
              <BarChart data={data.cashFlow} />
            </div>
          </section>

          <div className="dh-grid-2">
            <StatusBreakdown
              title="Đơn theo trạng thái"
              data={data.ordersByStatus}
              labels={ORDER_STATUS}
            />
            <StatusBreakdown
              title="Đơn theo kênh"
              data={data.ordersByChannel}
              labels={ORDER_CHANNEL}
            />
          </div>

          <section className="card dh-card">
            <div className="cardh">
              <h2>Top 5 sản phẩm</h2>
            </div>
            {!data.topProducts?.length ? (
              <div className="state">Chưa có dữ liệu sản phẩm</div>
            ) : (
              <div className="dh-scroll">
                <table className="t">
                  <thead>
                    <tr>
                      <th>Sản phẩm</th>
                      <th className="r">Số lượt thuê</th>
                      <th className="r">Tiền thuê</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.topProducts.map((p) => (
                      <tr key={p.productId}>
                        <td>
                          <div className="dh-prod-cell">
                            {p.thumbnailUrl && (
                              <img
                                className="dh-prod-thumb"
                                src={p.thumbnailUrl}
                                alt={p.name}
                                loading="lazy"
                              />
                            )}
                            <span>{p.name}</span>
                          </div>
                        </td>
                        <td className="r num">{p.itemsRented}</td>
                        <td className="r num">{formatVND(p.rentalRevenue ?? 0)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}

      <JobsPanel />
    </div>
  );
}
