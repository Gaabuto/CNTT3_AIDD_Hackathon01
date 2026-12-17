import { Fragment, useEffect, useState } from "react";
import {
  cancelStay,
  createStay,
  fetchHealth,
  fetchRescheduleHistory,
  fetchStays,
  rescheduleStay,
} from "./api/staysApi";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [nameFilter, setNameFilter] = useState("");
  const [banner, setBanner] = useState(null);
  const [rescheduleDates, setRescheduleDates] = useState({});
  const [expandedHistoryId, setExpandedHistoryId] = useState(null);
  const [historyByStay, setHistoryByStay] = useState({});
  const [loadingHistoryId, setLoadingHistoryId] = useState(null);

  async function refreshList(nextStatus = statusFilter, nextName = nameFilter) {
    try {
      const [healthData, staysData] = await Promise.all([
        fetchHealth(),
        fetchStays({ status: nextStatus, name: nextName }),
      ]);
      setToday(healthData.today);
      setStays(staysData.stays);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    async function loadInitialData() {
      try {
        const [healthData, staysData] = await Promise.all([
          fetchHealth(),
          fetchStays(),
        ]);
        setToday(healthData.today);
        setStays(staysData.stays);
      } catch (err) {
        setBanner({ type: "err", text: err.message });
      }
    }

    loadInitialData();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createStay({ ...form, nights: Number(form.nights) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.stay.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleCancel(stayId) {
    try {
      await cancelStay(stayId);
      setBanner({ type: "ok", text: `Đã hủy đơn #${stayId}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleReschedule(event, stayId) {
    event.preventDefault();
    const newDate = rescheduleDates[stayId] || "";
    try {
      const data = await rescheduleStay(stayId, newDate);
      setBanner({ type: "ok", text: `Đã đổi lịch đơn #${stayId}; phí: ${data.fee.toLocaleString("vi-VN")} VND` });
      setHistoryByStay((current) => {
        const next = { ...current };
        delete next[stayId];
        return next;
      });
      await refreshList();
      if (expandedHistoryId === stayId) {
        await loadHistory(stayId);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function loadHistory(stayId) {
    setLoadingHistoryId(stayId);
    try {
      const data = await fetchRescheduleHistory(stayId);
      setHistoryByStay((current) => ({ ...current, [stayId]: data.history }));
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    } finally {
      setLoadingHistoryId(null);
    }
  }

  async function toggleHistory(stayId) {
    if (expandedHistoryId === stayId) {
      setExpandedHistoryId(null);
      return;
    }
    setExpandedHistoryId(stayId);
    await loadHistory(stayId);
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <div className="filter-row">
          <input
            type="search"
            placeholder="Tìm tên thú cưng"
            aria-label="Lọc theo tên thú cưng"
            value={nameFilter}
            onChange={(e) => setNameFilter(e.target.value)}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="button" onClick={() => refreshList(statusFilter, nameFilter)}>
            Lọc
          </button>
        </div>

        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Thú cưng</th>
              <th>Chủ nuôi</th>
              <th>Chuồng</th>
              <th>Ngày nhận</th>
              <th>Số đêm</th>
              <th>Tổng tiền</th>
              <th>Phí đổi</th>
              <th>Số lần đổi</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {stays.map((stay) => (
              <Fragment key={stay.id}>
              <tr>
                <td>{stay.id}</td>
                <td>{stay.petName}</td>
                <td>{stay.ownerName}</td>
                <td>{stay.kennelType}</td>
                <td>{stay.checkInDate}</td>
                <td>{stay.nights}</td>
                <td>{stay.totalPrice.toLocaleString("vi-VN")}</td>
                <td>{(stay.totalFee || 0).toLocaleString("vi-VN")}</td>
                <td>{stay.rescheduleCount || 0}</td>
                <td>{stay.status}</td>
                <td>
                  {stay.status === "BOOKED" && (
                    <>
                      <form className="row-action-form" onSubmit={(event) => handleReschedule(event, stay.id)}>
                        <input
                          type="date"
                          aria-label={`Ngày đổi lịch đơn ${stay.id}`}
                          value={rescheduleDates[stay.id] || ""}
                          onChange={(event) => setRescheduleDates({
                            ...rescheduleDates,
                            [stay.id]: event.target.value,
                          })}
                          required
                        />
                        <button type="submit" className="secondary">Reschedule</button>
                      </form>
                      <button
                        type="button"
                        className="secondary"
                        onClick={() => handleCancel(stay.id)}
                      >
                        Hủy
                      </button>
                    </>
                  )}
                  <button
                    type="button"
                    className="secondary"
                    onClick={() => toggleHistory(stay.id)}
                  >
                    {expandedHistoryId === stay.id ? "Hide history" : "History"}
                  </button>
                </td>
              </tr>
              {expandedHistoryId === stay.id && (
                <tr>
                  <td colSpan="11" className="history-cell">
                    <strong>Lịch sử đổi lịch - đơn #{stay.id}</strong>
                    {loadingHistoryId === stay.id ? (
                      <p>Đang tải...</p>
                    ) : historyByStay[stay.id]?.length ? (
                      <ul className="history-list">
                        {historyByStay[stay.id].map((history) => (
                          <li key={history.id}>
                            {history.oldDate} → {history.newDate}; báo trước {history.noticeDays} ngày;
                            phí {history.fee.toLocaleString("vi-VN")} VND; tạo ngày {history.createdDate}
                          </li>
                        ))}
                      </ul>
                    ) : (
                      <p>Chưa có lịch sử đổi lịch.</p>
                    )}
                  </td>
                </tr>
              )}
              </Fragment>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
